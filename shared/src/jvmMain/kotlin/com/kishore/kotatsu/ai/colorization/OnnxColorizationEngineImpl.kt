package com.kishore.kotatsu.ai.colorization

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

/**
 * Loaded inside IsolatedOrtClassLoader so ai.onnxruntime.* resolves against the on-demand ONNX Runtime JAR.
 * Automatically handles both FLOAT (FP32) and FLOAT16 (IEEE 754 half-precision) input/output tensors.
 */
class OnnxColorizationEngineImpl : ColorizationEngine {

    private var cachedModelPath: String? = null
    private var cachedThreads: Int = -1
    private var cachedDirectMl: Boolean = false
    private var session: OrtSession? = null
    private var providerUsed: String = "CPUExecutionProvider"

    @Synchronized
    private fun getOrCreateSession(modelFile: File, cpuThreads: Int, preferDirectMl: Boolean): OrtSession {
        val path = modelFile.absolutePath
        val existing = session
        if (existing != null && cachedModelPath == path && cachedThreads == cpuThreads && cachedDirectMl == preferDirectMl) {
            return existing
        }
        existing?.close()
        session = null

        val env = OrtEnvironment.getEnvironment()
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(cpuThreads.coerceIn(1, 16))
            setInterOpNumThreads(1)
            setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }

        var usedProvider = "CPUExecutionProvider"
        if (preferDirectMl) {
            val dmlResult = runCatching {
                val method = opts.javaClass.getMethod("addDirectML", Int::class.javaPrimitiveType)
                method.invoke(opts, 0)
            }
            if (dmlResult.isSuccess) {
                usedProvider = "DirectMLExecutionProvider"
            }
        }
        providerUsed = usedProvider

        val created = env.createSession(path, opts)
        session = created
        cachedModelPath = path
        cachedThreads = cpuThreads
        cachedDirectMl = preferDirectMl
        return created
    }

    override fun inspectModelSummary(modelFile: File): String {
        val env = OrtEnvironment.getEnvironment()
        val s = getOrCreateSession(modelFile, 2, false)
        val inputs = s.inputInfo.entries.joinToString(", ") { (k, v) ->
            val ti = v.info as? TensorInfo
            "$k:${ti?.shape?.toList()}:${ti?.type}"
        }
        val outputs = s.outputInfo.entries.joinToString(", ") { (k, v) ->
            val ti = v.info as? TensorInfo
            "$k:${ti?.shape?.toList()}:${ti?.type}"
        }
        return "ORT=${env.version} | Inputs=[$inputs] | Outputs=[$outputs]"
    }

    override fun runInference(
        modelFile: File,
        inputName: String,
        outputName: String,
        inputBuffer: FloatArray,
        inputShape: LongArray,
        smallBuffer: FloatArray?,
        cpuThreads: Int,
        preferDirectMl: Boolean
    ): Pair<FloatArray, LongArray> {
        val env = OrtEnvironment.getEnvironment()
        val ortSession = getOrCreateSession(modelFile, cpuThreads, preferDirectMl)
        val resolvedInputName = if (ortSession.inputNames.contains(inputName)) {
            inputName
        } else {
            ortSession.inputNames.first()
        }

        val createdTensors = mutableListOf<OnnxTensor>()
        try {
            val inputsMap = linkedMapOf<String, OnnxTensor>()
            inputsMap[resolvedInputName] = createTypedFloatTensor(
                env, ortSession, resolvedInputName, inputBuffer, inputShape, createdTensors
            )

            if (smallBuffer != null && ortSession.inputNames.contains("small")) {
                inputsMap["small"] = createTypedFloatTensor(
                    env, ortSession, "small", smallBuffer, longArrayOf(1L, 1L, 256L, 256L), createdTensors
                )
            }

            if (ortSession.inputNames.contains("sam_level0") && inputShape.size >= 4) {
                val h = inputShape[2].toInt().coerceAtLeast(32)
                val w = inputShape[3].toInt().coerceAtLeast(32)
                val sam0Shape = longArrayOf(1L, 256L, (h / 16).toLong().coerceAtLeast(1L), (w / 16).toLong().coerceAtLeast(1L))
                val sam0Size = (256 * sam0Shape[2] * sam0Shape[3]).toInt()
                inputsMap["sam_level0"] = createTypedFloatTensor(
                    env, ortSession, "sam_level0", FloatArray(sam0Size), sam0Shape, createdTensors
                )
            }

            if (ortSession.inputNames.contains("sam_level1") && inputShape.size >= 4) {
                val h = inputShape[2].toInt().coerceAtLeast(32)
                val w = inputShape[3].toInt().coerceAtLeast(32)
                val sam1Shape = longArrayOf(1L, 256L, (h / 32).toLong().coerceAtLeast(1L), (w / 32).toLong().coerceAtLeast(1L))
                val sam1Size = (256 * sam1Shape[2] * sam1Shape[3]).toInt()
                inputsMap["sam_level1"] = createTypedFloatTensor(
                    env, ortSession, "sam_level1", FloatArray(sam1Size), sam1Shape, createdTensors
                )
            }

            if (ortSession.inputNames.contains("wd14_embedding")) {
                inputsMap["wd14_embedding"] = createTypedFloatTensor(
                    env, ortSession, "wd14_embedding", FloatArray(1024), longArrayOf(1L, 1024L), createdTensors
                )
            }

            ortSession.run(inputsMap).use { result ->
                val outValue = if (ortSession.outputNames.contains(outputName)) {
                    result.get(outputName).get()
                } else {
                    result.get(0)
                }
                val outTensor = outValue as OnnxTensor
                val outShape = outTensor.info.shape
                val outFloats = extractFloatArray(outTensor)
                return outFloats to outShape
            }
        } finally {
            createdTensors.forEach { runCatching { it.close() } }
        }
    }

    private fun createTypedFloatTensor(
        env: OrtEnvironment,
        session: OrtSession,
        name: String,
        data: FloatArray,
        shape: LongArray,
        tracker: MutableList<OnnxTensor>
    ): OnnxTensor {
        val info = session.inputInfo[name]?.info as? TensorInfo
        val tensor = if (info?.type == OnnxJavaType.FLOAT16) {
            val bb = ByteBuffer.allocateDirect(data.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            val sb = bb.asShortBuffer()
            for (v in data) sb.put(floatToFloat16(v))
            sb.rewind()
            OnnxTensor.createTensor(env, sb, shape, OnnxJavaType.FLOAT16)
        } else {
            OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape)
        }
        tracker.add(tensor)
        return tensor
    }

    private fun extractFloatArray(tensor: OnnxTensor): FloatArray {
        return if (tensor.info.type == OnnxJavaType.FLOAT16) {
            val sb: ShortBuffer = tensor.shortBuffer
            val out = FloatArray(sb.remaining())
            var idx = 0
            while (sb.hasRemaining()) {
                out[idx++] = float16ToFloat(sb.get())
            }
            out
        } else {
            val fb = tensor.floatBuffer
            val out = FloatArray(fb.remaining())
            fb.get(out)
            out
        }
    }

    private fun floatToFloat16(value: Float): Short {
        val bits = java.lang.Float.floatToIntBits(value)
        val sign = (bits ushr 16) and 0x8000
        var valBits = (bits and 0x7FFFFFFF) + 0x1000
        if (valBits >= 0x47800000) {
            if ((bits and 0x7FFFFFFF) >= 0x47800000) {
                return if (valBits < 0x7F800000) (sign or 0x7C00).toShort()
                else (sign or 0x7C00 or ((bits and 0x007FFFFF) ushr 13)).toShort()
            }
            return (sign or 0x7BFF).toShort()
        }
        if (valBits >= 0x38800000) {
            return (sign or ((valBits - 0x38000000) ushr 13)).toShort()
        }
        if (valBits < 0x33000000) return sign.toShort()
        valBits = (bits and 0x7FFFFFFF) ushr 23
        return (sign or (((bits and 0x7FFFFF) or 0x800000) + (0x800000 ushr (valBits - 102)) ushr (126 - valBits))).toShort()
    }

    private fun float16ToFloat(h: Short): Float {
        val hBits = h.toInt() and 0xFFFF
        val sign = (hBits and 0x8000) shl 16
        val exp = (hBits ushr 10) and 0x1F
        val mant = hBits and 0x03FF
        val fBits = when (exp) {
            0 -> if (mant == 0) sign else {
                var m = mant
                var e = -1
                do {
                    e++
                    m = m shl 1
                } while ((m and 0x0400) == 0)
                sign or ((127 - 15 - e) shl 23) or ((m and 0x03FF) shl 13)
            }
            31 -> sign or 0x7F800000 or (mant shl 13)
            else -> sign or ((exp + 112) shl 23) or (mant shl 13)
        }
        return java.lang.Float.intBitsToFloat(fBits)
    }

    override fun activeExecutionProvider(): String = providerUsed

    @Synchronized
    override fun closeSession() {
        runCatching { session?.close() }
        session = null
        cachedModelPath = null
    }
}
