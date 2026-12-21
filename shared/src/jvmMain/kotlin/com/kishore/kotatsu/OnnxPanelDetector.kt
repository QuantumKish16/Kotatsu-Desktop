package com.kishore.kotatsu

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class NormalizedPanelRect(
    val left: Float,   // 0f..1f
    val top: Float,    // 0f..1f
    val right: Float,  // 0f..1f
    val bottom: Float, // 0f..1f
    val score: Float = 1f
) {
    val width: Float get() = (right - left).coerceAtLeast(0.01f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.01f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

object OnnxPanelDetector {

    /** The whole page as one panel; use as a fallback when detection returns nothing. */
    val FULL_PAGE = NormalizedPanelRect(0f, 0f, 1f, 1f)

    private val diagLogged = ConcurrentHashMap.newKeySet<PanelModelVariant>()

    /**
     * Decodes page bytes. ImageIO handles JPEG/PNG/GIF/BMP; anything it can't read
     * (WebP, CMYK JPEG, odd profiles) falls back to Skia, which ships with Compose Desktop.
     */
    fun decodeImage(bytes: ByteArray): BufferedImage? {
        runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull()?.let { return it }
        return runCatching {
            org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap().toAwtImage()
        }.onFailure { panelLog("Image decode failed: $it") }.getOrNull()
    }

    /**
     * Returns panels in reading order (possibly empty). Throws on real failures so the
     * caller can log them. Returns an empty list when the model is not installed/loadable.
     */
    suspend fun detectPanels(
        image: BufferedImage,
        variant: PanelModelVariant,
        modelManager: PanelModelManager,
        isRightToLeft: Boolean,
        confidenceThreshold: Float = 0.35f
    ): List<NormalizedPanelRect> = withContext(Dispatchers.Default) {
        if (image.width <= 0 || image.height <= 0) return@withContext emptyList()
        if (!modelManager.isInstalled(variant)) return@withContext emptyList()

        // Preprocessing + inference both run under the manager lock, so the session
        // cannot be closed underneath us by a model switch or delete.
        val raw = modelManager.withSession(variant) { env, session ->
            infer(env, session, image, variant, confidenceThreshold)
        } ?: return@withContext emptyList()

        val deduped = suppressContained(applyNms(raw, iouThreshold = 0.45f))
        sortPanelsInReadingOrder(deduped, isRightToLeft)
    }

    // ---------------------------------------------------------------------------------
    // Inference
    // ---------------------------------------------------------------------------------

    private class Prepared(
        val buffer: FloatBuffer,
        val inW: Int,
        val inH: Int,
        val scaleX: Float,
        val scaleY: Float,
        val padX: Int,
        val padY: Int,
        val origW: Float,
        val origH: Float
    )

    private fun infer(
        env: OrtEnvironment,
        session: OrtSession,
        image: BufferedImage,
        variant: PanelModelVariant,
        threshold: Float
    ): List<NormalizedPanelRect> {
        val inputName = session.inputNames.first()
        val (inW, inH) = resolveInputSize(session, inputName, variant.inputSize)
        val prep = preprocess(image, variant, inW, inH)
        val shape = longArrayOf(1L, 3L, inH.toLong(), inW.toLong())
        val rawBoxes = mutableListOf<NormalizedPanelRect>()

        OnnxTensor.createTensor(env, prep.buffer, shape).use { inputTensor ->
            session.run(mapOf(inputName to inputTensor)).use { outputs ->
                if (variant == PanelModelVariant.FAST_10MB) {
                    parseYoloOutput(variant, outputs[0].value, prep, threshold, rawBoxes)
                } else {
                    parseRfDetrOutput(variant, outputs, threshold, rawBoxes)
                }
            }
        }
        return rawBoxes
    }

    /** Uses the model's real (static) input size when it has one, else the variant default. */
    private fun resolveInputSize(session: OrtSession, name: String, fallback: Int): Pair<Int, Int> {
        val shape = (session.inputInfo[name]?.info as? TensorInfo)?.shape
        if (shape != null && shape.size == 4 && shape[2] > 0 && shape[3] > 0) {
            return shape[3].toInt() to shape[2].toInt() // (width, height)
        }
        return fallback to fallback
    }

    private fun preprocess(image: BufferedImage, variant: PanelModelVariant, inW: Int, inH: Int): Prepared {
        val origW = image.width.toFloat()
        val origH = image.height.toFloat()
        val letterbox = variant == PanelModelVariant.FAST_10MB

        var scaleX = inW / origW
        var scaleY = inH / origH
        var padX = 0
        var padY = 0

        val canvas = BufferedImage(inW, inH, BufferedImage.TYPE_INT_RGB)
        val g = canvas.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.color = Color(114, 114, 114)
            g.fillRect(0, 0, inW, inH)

            if (letterbox) {
                val s = min(inW / origW, inH / origH)
                val newW = (origW * s).roundToInt().coerceIn(1, inW)
                val newH = (origH * s).roundToInt().coerceIn(1, inH)
                padX = (inW - newW) / 2
                padY = (inH - newH) / 2
                // Use the real integer-rounded scales so un-letterboxing is exact.
                scaleX = newW / origW
                scaleY = newH / origH
                g.drawImage(image, padX, padY, newW, newH, null)
            } else {
                g.drawImage(image, 0, 0, inW, inH, null)
            }
        } finally {
            g.dispose()
        }

        // One bulk read instead of a million getRGB(x, y) calls.
        val pixels = canvas.getRGB(0, 0, inW, inH, null, 0, inW)
        val plane = inW * inH
        val buffer = ByteBuffer.allocateDirect(3 * plane * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

        val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
        val std = floatArrayOf(0.229f, 0.224f, 0.225f)

        for (i in 0 until plane) {
            val rgb = pixels[i]
            val r = ((rgb shr 16) and 0xFF) / 255f
            val gr = ((rgb shr 8) and 0xFF) / 255f
            val b = (rgb and 0xFF) / 255f
            if (letterbox) {
                // YOLO: plain 0..1 RGB, CHW
                buffer.put(i, r)
                buffer.put(plane + i, gr)
                buffer.put(2 * plane + i, b)
            } else {
                // RF-DETR: ImageNet mean/std, CHW
                buffer.put(i, (r - mean[0]) / std[0])
                buffer.put(plane + i, (gr - mean[1]) / std[1])
                buffer.put(2 * plane + i, (b - mean[2]) / std[2])
            }
        }
        buffer.rewind()

        return Prepared(buffer, inW, inH, scaleX, scaleY, padX, padY, origW, origH)
    }

    // ---------------------------------------------------------------------------------
    // YOLO parsing
    // ---------------------------------------------------------------------------------

    private class Candidate(val a: Float, val b: Float, val c: Float, val d: Float, val score: Float)

    /**
     * Supports both layouts:
     *  - end-to-end (NMS built in):  [1, N, 6]   -> x1, y1, x2, y2, score, classId
     *  - raw head, channels first:   [1, 4+C, A] -> cx, cy, w, h, class scores...
     * Class 0 is assumed to be "panel".
     */
    private fun parseYoloOutput(
        variant: PanelModelVariant,
        rawValue: Any?,
        prep: Prepared,
        threshold: Float,
        out: MutableList<NormalizedPanelRect>
    ) {
        val matrix = (rawValue as? Array<*>)?.firstOrNull() as? Array<*> ?: return
        if (matrix.isEmpty()) return
        val firstRow = matrix[0] as? FloatArray ?: return

        val channelsFirst = matrix.size < firstRow.size // [5, 21504] vs [300, 6]
        val candidates = ArrayList<Candidate>()

        if (channelsFirst) {
            if (matrix.size < 5) return
            val r0 = matrix[0] as FloatArray
            val r1 = matrix[1] as FloatArray
            val r2 = matrix[2] as FloatArray
            val r3 = matrix[3] as FloatArray
            val r4 = matrix[4] as FloatArray
            for (i in r0.indices) {
                if (r4[i] >= threshold) candidates.add(Candidate(r0[i], r1[i], r2[i], r3[i], r4[i]))
            }
        } else {
            for (rowAny in matrix) {
                val row = rowAny as? FloatArray ?: continue
                if (row.size < 5) continue
                if (row.size >= 6 && row[5].toInt() != 0) continue // keep class 0 (panel) only
                if (row[4] >= threshold) candidates.add(Candidate(row[0], row[1], row[2], row[3], row[4]))
            }
        }

        if (diagLogged.add(variant)) {
            panelLog(
                "${variant.id} output matrix=${matrix.size}x${firstRow.size} channelsFirst=$channelsFirst " +
                        "candidates>=$threshold: ${candidates.size} (input ${prep.inW}x${prep.inH})"
            )
        }
        if (candidates.isEmpty()) return

        // Decide ONCE per output whether coordinates are normalized (0..1) or input pixels.
        val normalized = candidates.all { max(max(it.a, it.b), max(it.c, it.d)) <= 1.5f }
        val sx = if (normalized) prep.inW.toFloat() else 1f
        val sy = if (normalized) prep.inH.toFloat() else 1f

        for (c in candidates) {
            val px1: Float
            val py1: Float
            val px2: Float
            val py2: Float
            if (channelsFirst) {
                px1 = (c.a - c.c / 2f) * sx
                py1 = (c.b - c.d / 2f) * sy
                px2 = (c.a + c.c / 2f) * sx
                py2 = (c.b + c.d / 2f) * sy
            } else {
                px1 = c.a * sx
                py1 = c.b * sy
                px2 = c.c * sx
                py2 = c.d * sy
            }

            // Undo letterbox padding and normalize to 0..1 of the original page.
            val x1 = ((px1 - prep.padX) / prep.scaleX / prep.origW).coerceIn(0f, 1f)
            val y1 = ((py1 - prep.padY) / prep.scaleY / prep.origH).coerceIn(0f, 1f)
            val x2 = ((px2 - prep.padX) / prep.scaleX / prep.origW).coerceIn(0f, 1f)
            val y2 = ((py2 - prep.padY) / prep.scaleY / prep.origH).coerceIn(0f, 1f)

            if (x2 - x1 > 0.03f && y2 - y1 > 0.03f) {
                out.add(NormalizedPanelRect(x1, y1, x2, y2, c.score))
            }
        }
    }

    // ---------------------------------------------------------------------------------
    // RF-DETR parsing
    // ---------------------------------------------------------------------------------

    /**
     * ASSUMPTION (verify with the log line printed on first run): logits are
     * [background, panel, text, body] for 4 classes, [panel, text, body] for 3,
     * [background, panel] for 2.
     */
    private fun panelClassIndex(numClasses: Int): Int = when {
        numClasses >= 4 -> 1
        numClasses == 3 -> 0
        numClasses == 2 -> 1
        else -> 0
    }

    private fun parseRfDetrOutput(
        variant: PanelModelVariant,
        outputs: OrtSession.Result,
        threshold: Float,
        out: MutableList<NormalizedPanelRect>
    ) {
        // Prefer the exported names ("dets" boxes, "labels" logits); fall back to index order.
        val boxesValue = outputs.get("dets").orElse(null)
            ?: if (outputs.size() > 0) outputs[0] else null
        val logitsValue = outputs.get("labels").orElse(null)
            ?: if (outputs.size() > 1) outputs[1] else null

        var boxes = (boxesValue?.value as? Array<*>)?.firstOrNull() as? Array<*> ?: return
        var logits = (logitsValue?.value as? Array<*>)?.firstOrNull() as? Array<*> ?: return

        // Guard against swapped outputs: boxes must have last dim 4.
        val boxDim = (boxes.firstOrNull() as? FloatArray)?.size
        val logitDim = (logits.firstOrNull() as? FloatArray)?.size
        if (boxDim != 4 && logitDim == 4) {
            val tmp = boxes; boxes = logits; logits = tmp
        }

        val numClasses = (logits.firstOrNull() as? FloatArray)?.size ?: return
        val panelIdx = panelClassIndex(numClasses)

        if (diagLogged.add(variant)) {
            val perClassMax = FloatArray(numClasses) { 0f }
            for (row in logits) {
                val s = row as? FloatArray ?: continue
                for (c in s.indices) perClassMax[c] = max(perClassMax[c], sigmoid(s[c]))
            }
            panelLog(
                "${variant.id} queries=${boxes.size} classes=$numClasses using panel index $panelIdx; " +
                        "max sigmoid per class=${perClassMax.joinToString { "%.2f".format(it) }}. " +
                        "If the real panel class has a different index, change panelClassIndex()."
            )
        }

        for (i in boxes.indices) {
            val box = boxes[i] as? FloatArray ?: continue
            val scores = logits.getOrNull(i) as? FloatArray ?: continue
            if (box.size < 4 || panelIdx >= scores.size) continue

            val prob = sigmoid(scores[panelIdx])
            if (prob < threshold) continue

            val cx = box[0]
            val cy = box[1]
            val w = box[2]
            val h = box[3]
            val x1 = (cx - w / 2f).coerceIn(0f, 1f)
            val y1 = (cy - h / 2f).coerceIn(0f, 1f)
            val x2 = (cx + w / 2f).coerceIn(0f, 1f)
            val y2 = (cy + h / 2f).coerceIn(0f, 1f)

            // Reject tiny noise only. Full-page boxes are legitimate (splash pages, single-panel pages).
            if (x2 - x1 > 0.03f && y2 - y1 > 0.03f) {
                out.add(NormalizedPanelRect(x1, y1, x2, y2, prob))
            }
        }
    }

    private fun sigmoid(x: Float): Float = 1f / (1f + exp(-x))

    // ---------------------------------------------------------------------------------
    // Post-processing
    // ---------------------------------------------------------------------------------

    private fun applyNms(boxes: List<NormalizedPanelRect>, iouThreshold: Float): List<NormalizedPanelRect> {
        val sorted = boxes.sortedByDescending { it.score }
        val kept = mutableListOf<NormalizedPanelRect>()
        for (candidate in sorted) {
            val overlaps = kept.any { existing -> computeIoU(existing, candidate) > iouThreshold }
            if (!overlaps) kept.add(candidate)
        }
        return kept
    }

    private fun intersectionArea(a: NormalizedPanelRect, b: NormalizedPanelRect): Float {
        val w = (min(a.right, b.right) - max(a.left, b.left)).coerceAtLeast(0f)
        val h = (min(a.bottom, b.bottom) - max(a.top, b.top)).coerceAtLeast(0f)
        return w * h
    }

    private fun computeIoU(a: NormalizedPanelRect, b: NormalizedPanelRect): Float {
        val inter = intersectionArea(a, b)
        val union = (a.width * a.height) + (b.width * b.height) - inter
        return if (union <= 0f) 0f else inter / union
    }

    /**
     * Drops a "group" box that swallows two or more smaller panels
     * (the detector sometimes outputs both the group and its members).
     */
    private fun suppressContained(boxes: List<NormalizedPanelRect>): List<NormalizedPanelRect> {
        if (boxes.size < 3) return boxes
        return boxes.filter { outer ->
            val outerArea = outer.width * outer.height
            val inside = boxes.count { other ->
                val otherArea = other.width * other.height
                other !== outer &&
                        otherArea < outerArea * 0.9f &&
                        intersectionArea(outer, other) / otherArea >= 0.9f
            }
            inside < 2
        }
    }

    /**
     * Recursive XY-cut: split by horizontal gaps (rows) first, then vertical gaps (columns,
     * right-to-left for manga), and recurse into each group. Handles staggered layouts
     * (a tall panel next to two stacked ones) correctly.
     */
    fun sortPanelsInReadingOrder(
        panels: List<NormalizedPanelRect>,
        isRightToLeft: Boolean
    ): List<NormalizedPanelRect> {
        if (panels.size <= 1) return panels
        val tol = 0.01f

        fun split(
            sorted: List<NormalizedPanelRect>,
            lo: (NormalizedPanelRect) -> Float,
            hi: (NormalizedPanelRect) -> Float
        ): List<List<NormalizedPanelRect>> {
            val groups = mutableListOf(mutableListOf(sorted[0]))
            var edge = hi(sorted[0])
            for (p in sorted.drop(1)) {
                if (lo(p) >= edge - tol) groups.add(mutableListOf(p)) else groups.last().add(p)
                edge = max(edge, hi(p))
            }
            return groups
        }

        val rows = split(panels.sortedBy { it.top }, { it.top }, { it.bottom })
        if (rows.size > 1) return rows.flatMap { sortPanelsInReadingOrder(it, isRightToLeft) }

        val cols = split(panels.sortedBy { it.left }, { it.left }, { it.right })
            .let { if (isRightToLeft) it.reversed() else it }
        if (cols.size > 1) return cols.flatMap { sortPanelsInReadingOrder(it, isRightToLeft) }

        // No clean cut (overlapping panels): top-to-bottom, then in reading direction.
        return panels.sortedWith(
            compareBy<NormalizedPanelRect> { (it.top * 20).toInt() }
                .thenBy { if (isRightToLeft) -it.right else it.left }
        )
    }
}