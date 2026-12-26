package com.kishore.kotatsu.ai.colorization

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class ColorizationModelManager(
    appRootDir: File = File(System.getProperty("user.home"), ".kotatsu-desktop")
) {
    private val modelsDir = File(appRootDir, "colorization_models").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val availableModels: List<ColorizationModelSpec> = listOf(
        ColorizationModelSpec(
            id = "mini_unet_mobilenet_v3",
            name = "Mini-UNet MobileNetV3 (v3.0)",
            repoUrl = "https://huggingface.co/User-2468/mini-unet-colorizer",
            tier = ColorizationModelTier.LIGHTWEIGHT,
            formatLabel = "ONNX FP32 (MobileNetV3)",
            architecture = "MobileNetV3 UNet (4M)",
            bestFor = "Ultra-fast CPU / Low-RAM / Clean Ink",
            description = "Ultra-lightweight 4M-parameter CIELAB UNet (15.3 MB). Keeps exact original lightness/line art while predicting plausible natural color in ~200ms on CPU.",
            downloadUrl = "https://huggingface.co/User-2468/mini-unet-colorizer/resolve/main/colorizer.onnx",
            fileName = "mini-unet-colorizer-v3.onnx",
            expectedSizeBytes = 16_039_257L,
            sha256 = "911fb777328fcfbeeb89cc25dca70092cf2de4686ede1edd44a8ccebc89ea341",
            license = "Unlicense (User-2468/mini-unet-colorizer)",
            version = "v3.0",
            minRamGb = 1,
            adapterType = ColorizationAdapterType.LAB_L_MINUS1_1_TO_AB,
            inputName = "L",
            outputName = "ab",
            defaultLongSide = 256,
            alignmentMultiple = 32,
            fixedSquareSize = true,
            supportsHints = false,
            supportsReference = false
        ),
        ColorizationModelSpec(
            id = "manga_colorizer_v2_int8",
            name = "Manga Colorizer v2 (INT8)",
            repoUrl = "https://huggingface.co/lookx2/manga-colorization",
            tier = ColorizationModelTier.LIGHTWEIGHT,
            formatLabel = "ONNX INT8 (opset 17)",
            architecture = "MangaColorV2 Generator",
            bestFor = "Manga / Manhwa / Color Hints",
            description = "Fast quantized INT8 ONNX model converted from qweasdd/manga-colorization-v2. Best for low-RAM CPUs and fast browsing (~3s/page).",
            downloadUrl = "https://huggingface.co/lookx2/manga-colorization/resolve/main/manga-colorizer-int8.onnx",
            fileName = "manga-colorizer-int8.onnx",
            expectedSizeBytes = 32_536_990L,
            sha256 = "cbf5f19c289107f37de2add52b03c6ed713800a33ac2baf80ad3188c22c152f3",
            license = "MIT (qweasdd/manga-colorization-v2)",
            version = "v2-int8",
            minRamGb = 2,
            adapterType = ColorizationAdapterType.SKETCH_AND_HINTS_MINUS1_1,
            inputName = "sketch_and_hints",
            outputName = "rgb",
            defaultLongSide = 576,
            supportsHints = true,
            supportsReference = true
        ),
        ColorizationModelSpec(
            id = "manga_colorization_v2_fp16",
            name = "Manga Colorization v2 (FP16)",
            repoUrl = "https://huggingface.co/Faridzar/manga-colorization-v2-onnx",
            tier = ColorizationModelTier.BALANCED,
            formatLabel = "ONNX FP16",
            architecture = "MangaColorV2 Generator",
            bestFor = "Anime Manga / Expressive Styles & Hints",
            description = "Half-precision FP16 export of manga-colorization-v2 with richer tonal gradients and 5-channel color hints.",
            downloadUrl = "https://huggingface.co/Faridzar/manga-colorization-v2-onnx/resolve/main/manga-colorize-fp16.onnx",
            fileName = "manga-colorize-fp16.onnx",
            expectedSizeBytes = 61_650_260L,
            sha256 = "39660d0047ea6f1a0ddee6aa89054997f95ea566f4d56ff762f66dbcf1a1a7ef",
            license = "MIT (qweasdd/manga-colorization-v2)",
            version = "v2-fp16",
            minRamGb = 4,
            adapterType = ColorizationAdapterType.SKETCH_AND_HINTS_0_1,
            inputName = "input",
            outputName = "rgb",
            defaultLongSide = 576,
            supportsHints = true,
            supportsReference = true
        ),
        ColorizationModelSpec(
            id = "manga_colorization_v2_f16s",
            name = "Manga Colorization v2 (FP16-Safe)",
            repoUrl = "https://huggingface.co/Faridzar/manga-colorization-v2-onnx",
            tier = ColorizationModelTier.BALANCED,
            formatLabel = "ONNX FP16 (FP32-safe accum)",
            architecture = "MangaColorV2 Generator",
            bestFor = "Stable CPU FP16 Manga Colorization",
            description = "FP16 weights with FP32 accumulation nodes for maximum CPU numerical stability across hardware.",
            downloadUrl = "https://huggingface.co/Faridzar/manga-colorization-v2-onnx/resolve/main/manga-colorize-f16s.onnx",
            fileName = "manga-colorize-f16s.onnx",
            expectedSizeBytes = 61_712_454L,
            sha256 = "c7383a3ae181d863e0df7ac8a53bbdb2b889e1df44c5a91ced14ba5f3ced483d",
            license = "MIT (qweasdd/manga-colorization-v2)",
            version = "v2-f16s",
            minRamGb = 4,
            adapterType = ColorizationAdapterType.SKETCH_AND_HINTS_0_1,
            inputName = "input",
            outputName = "rgb",
            defaultLongSide = 576,
            supportsHints = true,
            supportsReference = true
        ),
        ColorizationModelSpec(
            id = "colorunet_manga_61m_fp16",
            name = "ColorUNet-Manga-61M (FP16)",
            repoUrl = "https://huggingface.co/PianoNic/ColorUNet-Manga-61M",
            tier = ColorizationModelTier.BALANCED,
            formatLabel = "ONNX FP16 (ConvNeXt-UNet)",
            architecture = "ConvNeXt-Tiny UNet (61M)",
            bestFor = "Screentone Manga / Manhwa Clean Ink",
            description = "61M-parameter ConvNeXt-Tiny U-Net trained directly on MangaDex color pages. Preserves pixel-exact lightness & screentones.",
            downloadUrl = "https://huggingface.co/PianoNic/ColorUNet-Manga-61M/resolve/main/onnx/colorizer-fp16.onnx",
            fileName = "colorizer-fp16.onnx",
            expectedSizeBytes = 66_146_262L,
            sha256 = "6635a423146e10d3e253fd15c118b187c159a7916fa29b8c2c49ccc1c472a552",
            license = "MIT (PianoNic/ColorUNet-Manga)",
            version = "61M-fp16",
            minRamGb = 4,
            adapterType = ColorizationAdapterType.COLORUNET_GRAY_SMALL,
            inputName = "gray",
            outputName = "rgb",
            defaultLongSide = 768,
            supportsHints = false,
            supportsReference = false
        ),
        ColorizationModelSpec(
            id = "ddcolor_tiny_512",
            name = "DDColor-Tiny (Dual-Decoder)",
            repoUrl = "https://huggingface.co/irhamtri/ddcolor-onnx",
            tier = ColorizationModelTier.BALANCED,
            formatLabel = "ONNX Mixed (ConvNeXt-T)",
            architecture = "DDColor-Tiny Dual-Decoder",
            bestFor = "Manhwa / Manhua / Webtoon & Illustrations",
            description = "ICCV 2023 Dual-Decoder Transformer+ConvNeXt colorizer in CIELAB. Keeps exact original luminance while painting cohesive, vivid multi-region color.",
            downloadUrl = "https://huggingface.co/irhamtri/ddcolor-onnx/resolve/main/ddcolor-tiny-512-mixed.onnx",
            fileName = "ddcolor-tiny-512-mixed.onnx",
            expectedSizeBytes = 122_952_682L,
            sha256 = "9b1cdc6b006d8802433349f7eebe16ac2a3f86f52d050d6ca5d8abd91c1b1a60",
            license = "Apache-2.0 (piddnad/DDColor)",
            version = "ddcolor-tiny-512",
            minRamGb = 4,
            adapterType = ColorizationAdapterType.DDCOLOR_LAB_RGB_TO_AB,
            inputName = "input",
            outputName = "output",
            defaultLongSide = 512,
            fixedSquareSize = true,
            supportsHints = false,
            supportsReference = false,
            abScale = 0.85f,
            abMaxChroma = 45f,
            abFaintThreshold = 10f
        ),
        ColorizationModelSpec(
            id = "colorunet_manga_61m_fp32",
            name = "ColorUNet-Manga-61M (FP32)",
            repoUrl = "https://huggingface.co/PianoNic/ColorUNet-Manga-61M",
            tier = ColorizationModelTier.HIGH_QUALITY,
            formatLabel = "ONNX FP32 (ConvNeXt-UNet)",
            architecture = "ConvNeXt-Tiny UNet (61M)",
            bestFor = "High-Res Manga / Fine Screentones",
            description = "Full-precision 32-bit ConvNeXt-UNet (768px) for highest fidelity colorization and fine screentone retention.",
            downloadUrl = "https://huggingface.co/PianoNic/ColorUNet-Manga-61M/resolve/main/onnx/colorizer-fp32.onnx",
            fileName = "colorizer-fp32.onnx",
            expectedSizeBytes = 132_059_210L,
            sha256 = "d05488e894996d2233905da83216cbd260d8b4f31a9b772e20eaa6dcd8c20328",
            license = "MIT (PianoNic/ColorUNet-Manga)",
            version = "61M-fp32",
            minRamGb = 8,
            adapterType = ColorizationAdapterType.COLORUNET_GRAY_SMALL,
            inputName = "gray",
            outputName = "rgb",
            defaultLongSide = 768,
            supportsHints = false,
            supportsReference = false
        ),
        ColorizationModelSpec(
            id = "manga_light_colorizer_v6",
            name = "Manga Light Colorizer v6 (GAN)",
            repoUrl = "https://huggingface.co/sharky172/manga-light-colorizer",
            tier = ColorizationModelTier.HIGH_QUALITY,
            formatLabel = "ONNX FP32 (FastViT-UNet GAN)",
            architecture = "FastViT-SA36 + UNet V6 GAN",
            bestFor = "Manga / Anime Character Lighting & Cel Look",
            description = "FastViT-SA36 GAN generator tuned specifically for Japanese manga and anime lighting contrast without needing a heavy PyTorch stack.",
            downloadUrl = "https://huggingface.co/sharky172/manga-light-colorizer/resolve/main/models/v6_generator.onnx",
            fileName = "manga-light-v6-generator.onnx",
            expectedSizeBytes = 191_335_312L,
            sha256 = "48284fcf0b7a606270702630f559af88eecf95bc6cdec1ff8bce8663d12b4bb6",
            license = "CC-BY-NC-SA-4.0 (sharky172)",
            version = "v6-gan",
            minRamGb = 8,
            adapterType = ColorizationAdapterType.MANGA_LIGHT_V6_GAN,
            inputName = "L_bw",
            outputName = "rgb",
            defaultLongSide = 512,
            fixedSquareSize = true,
            supportsHints = false,
            supportsReference = false
        ),
        ColorizationModelSpec(
            id = "ddcolor_artistic_large_512",
            name = "DDColor Artistic (Large Dual-Decoder)",
            repoUrl = "https://huggingface.co/irhamtri/ddcolor-onnx",
            tier = ColorizationModelTier.HIGH_QUALITY,
            formatLabel = "ONNX Mixed (ConvNeXt-L Artistic)",
            architecture = "DDColor-Large Artistic",
            bestFor = "Comics / Manhua / Fantasy Illustrations",
            description = "ConvNeXt-Large DDColor trained on artistic drawings & paintings — tuned to avoid washed-out tints and deliver expressive comic/illustration palettes.",
            downloadUrl = "https://huggingface.co/irhamtri/ddcolor-onnx/resolve/main/ddcolor-artistic-512-mixed.onnx",
            fileName = "ddcolor-artistic-512-mixed.onnx",
            expectedSizeBytes = 469_647_497L,
            sha256 = "57976ad3000f7028a63b0cdef433a369e8dadbaee93af48db510923e1d83c808",
            license = "Apache-2.0 (piddnad/DDColor)",
            version = "ddcolor-artistic-L",
            minRamGb = 8,
            adapterType = ColorizationAdapterType.DDCOLOR_LAB_RGB_TO_AB,
            inputName = "input",
            outputName = "output",
            defaultLongSide = 512,
            fixedSquareSize = true,
            supportsHints = false,
            supportsReference = false,
            abScale = 1.05f,
            abMaxChroma = 54f,
            abFaintThreshold = 8f
        ),
        ColorizationModelSpec(
            id = "ddcolor_paper_large_512",
            name = "DDColor Paper (Large Natural)",
            repoUrl = "https://huggingface.co/irhamtri/ddcolor-onnx",
            tier = ColorizationModelTier.HIGH_QUALITY,
            formatLabel = "ONNX Mixed (ConvNeXt-L Paper)",
            architecture = "DDColor-Large Paper",
            bestFor = "Painterly Manhua / Webtoon Backgrounds",
            description = "Official ICCV 2023 DDColor-L natural palette dual-decoder producing realistic environmental colors, skies & foliage on painted manhua/comics.",
            downloadUrl = "https://huggingface.co/irhamtri/ddcolor-onnx/resolve/main/ddcolor-paper-512-mixed.onnx",
            fileName = "ddcolor-paper-512-mixed.onnx",
            expectedSizeBytes = 469_662_620L,
            sha256 = "e527ae2b15e1101dfa12e1f8261af322d9ce531ea0b9a4cfcf291b9293e83a0a",
            license = "Apache-2.0 (piddnad/DDColor)",
            version = "ddcolor-paper-L",
            minRamGb = 8,
            adapterType = ColorizationAdapterType.DDCOLOR_LAB_RGB_TO_AB,
            inputName = "input",
            outputName = "output",
            defaultLongSide = 512,
            fixedSquareSize = true,
            supportsHints = false,
            supportsReference = false,
            abScale = 0.95f,
            abMaxChroma = 54f,
            abFaintThreshold = 10f
        )
    )

    private val _states = MutableStateFlow<Map<String, ModelDownloadState>>(
        availableModels.associate { spec ->
            val file = modelFile(spec)
            val part = partFile(spec)
            val state = when {
                file.exists() && file.length() == spec.expectedSizeBytes -> ModelDownloadState.Ready
                part.exists() && part.length() > 0L -> ModelDownloadState.Paused(part.length(), spec.expectedSizeBytes)
                else -> ModelDownloadState.NotDownloaded
            }
            spec.id to state
        }
    )
    val states: StateFlow<Map<String, ModelDownloadState>> = _states.asStateFlow()

    private val activeJobs = mutableMapOf<String, Job>()
    private val pausedIds = mutableSetOf<String>()

    fun modelFile(spec: ColorizationModelSpec): File = File(modelsDir, spec.fileName)
    private fun partFile(spec: ColorizationModelSpec): File = File(modelsDir, "${spec.fileName}.part")

    fun freeDiskSpaceBytes(): Long = modelsDir.usableSpace

    fun installedSizeBytes(modelId: String): Long {
        val f = modelFile(getSpec(modelId))
        return if (f.exists()) f.length() else 0L
    }

    fun recommendedModelId(): String {
        val maxRamMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
        val cores = Runtime.getRuntime().availableProcessors()
        return when {
            maxRamMb >= 2048 && cores >= 8 -> "colorunet_manga_61m_fp32"
            cores >= 4 -> "manga_colorization_v2_fp16"
            else -> "manga_colorizer_v2_int8"
        }
    }

    fun getSpec(modelId: String): ColorizationModelSpec =
        availableModels.find { it.id == modelId } ?: availableModels.first()

    fun isModelReady(modelId: String): Boolean {
        val spec = getSpec(modelId)
        val f = modelFile(spec)
        return f.exists() && f.length() == spec.expectedSizeBytes
    }

    fun verifyModelSha256(modelId: String): Result<String> = runCatching {
        val spec = getSpec(modelId)
        val f = modelFile(spec)
        require(f.exists()) { "Model file not found" }
        val actual = computeSha256(f)
        require(actual.equals(spec.sha256, ignoreCase = true)) {
            "SHA-256 mismatch (expected ${spec.sha256.take(12)}..., got ${actual.take(12)}...)"
        }
        _states.value = _states.value + (modelId to ModelDownloadState.Ready)
        "Verified SHA-256: ${actual.take(16)}..."
    }

    fun startOrResumeDownload(modelId: String) {
        val spec = getSpec(modelId)
        if (isModelReady(modelId)) {
            _states.value = _states.value + (modelId to ModelDownloadState.Ready)
            return
        }
        if (freeDiskSpaceBytes() < spec.expectedSizeBytes + 50L * 1024L * 1024L) {
            _states.value = _states.value + (modelId to ModelDownloadState.Error("Insufficient disk space (${freeDiskSpaceBytes() / (1024 * 1024)} MB free)"))
            return
        }
        pausedIds.remove(modelId)
        activeJobs[modelId]?.cancel()

        activeJobs[modelId] = scope.launch {
            val part = partFile(spec)
            val finalFile = modelFile(spec)
            try {
                var existingBytes = if (part.exists()) part.length() else 0L
                val reqBuilder = Request.Builder().url(spec.downloadUrl)
                if (existingBytes > 0L) {
                    reqBuilder.header("Range", "bytes=$existingBytes-")
                }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code == 416) {
                        part.delete()
                        existingBytes = 0L
                    } else if (!resp.isSuccessful && resp.code != 206) {
                        error("HTTP ${resp.code}")
                    }

                    val body = resp.body
                    val isAppend = resp.code == 206 && existingBytes > 0L
                    val totalBytes = if (isAppend) {
                        existingBytes + body.contentLength().coerceAtLeast(0L)
                    } else {
                        body.contentLength().takeIf { it > 0L } ?: spec.expectedSizeBytes
                    }

                    if (!isAppend) {
                        existingBytes = 0L
                        if (part.exists()) part.delete()
                    }

                    RandomAccessFile(part, "rw").use { raf ->
                        raf.seek(existingBytes)
                        body.byteStream().use { input ->
                            val buf = ByteArray(16 * 1024)
                            var downloaded = existingBytes
                            while (true) {
                                if (modelId in pausedIds) {
                                    _states.value = _states.value + (modelId to ModelDownloadState.Paused(downloaded, totalBytes))
                                    return@launch
                                }
                                ensureActive()
                                val read = input.read(buf)
                                if (read == -1) break
                                raf.write(buf, 0, read)
                                downloaded += read
                                _states.value = _states.value + (modelId to ModelDownloadState.Downloading(downloaded, totalBytes))
                            }
                        }
                    }
                }

                _states.value = _states.value + (modelId to ModelDownloadState.Verifying)
                val actualSha = computeSha256(part)
                if (!actualSha.equals(spec.sha256, ignoreCase = true)) {
                    part.delete()
                    error("SHA-256 mismatch (expected ${spec.sha256.take(12)}..., got ${actualSha.take(12)}...)")
                }
                if (finalFile.exists()) finalFile.delete()
                if (!part.renameTo(finalFile)) {
                    part.copyTo(finalFile, overwrite = true)
                    part.delete()
                }
                _states.value = _states.value + (modelId to ModelDownloadState.Ready)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _states.value = _states.value + (modelId to ModelDownloadState.Error(e.message ?: "Download failed"))
            } finally {
                activeJobs.remove(modelId)
            }
        }
    }

    fun pauseDownload(modelId: String) {
        pausedIds.add(modelId)
        activeJobs[modelId]?.cancel()
        val spec = getSpec(modelId)
        val part = partFile(spec)
        _states.value = _states.value + (modelId to ModelDownloadState.Paused(
            if (part.exists()) part.length() else 0L,
            spec.expectedSizeBytes
        ))
    }

    fun cancelDownload(modelId: String) {
        pausedIds.add(modelId)
        activeJobs[modelId]?.cancel()
        val spec = getSpec(modelId)
        partFile(spec).delete()
        _states.value = _states.value + (modelId to if (isModelReady(modelId)) ModelDownloadState.Ready else ModelDownloadState.NotDownloaded)
    }

    fun deleteModel(modelId: String) {
        pausedIds.add(modelId)
        activeJobs[modelId]?.cancel()
        val spec = getSpec(modelId)
        modelFile(spec).delete()
        partFile(spec).delete()
        _states.value = _states.value + (modelId to ModelDownloadState.NotDownloaded)
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n == -1) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
