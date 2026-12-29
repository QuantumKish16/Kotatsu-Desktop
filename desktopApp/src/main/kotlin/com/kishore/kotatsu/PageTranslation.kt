package com.kishore.kotatsu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// Step 1 of page translation: drag a box over the reader and preview that area.
@Composable
internal fun TranslationSelectionLayer(content: @Composable () -> Unit) {
    var selecting by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf(Offset.Zero) }
    var end by remember { mutableStateOf(Offset.Zero) }
    var crop by remember { mutableStateOf<ImageBitmap?>(null) }
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()

    fun reset() {
        selecting = false
        start = Offset.Zero
        end = Offset.Zero
    }

    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else if (event.key == Key.T && event.isCtrlPressed) {
                if (selecting) reset() else selecting = true
                true
            } else if (event.key == Key.Escape && selecting) {
                reset()
                true
            } else {
                false
            }
        }
    ) {
        // Only the reader is recorded, so the selection box never appears in the crop
        Box(
            Modifier.fillMaxSize().drawWithContent {
                if (selecting) {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                } else {
                    drawContent()
                }
            }
        ) { content() }

        if (selecting) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start = it; end = it },
                        onDrag = { change, _ -> change.consume(); end = change.position },
                        onDragEnd = {
                            val area = Rect(
                                min(start.x, end.x), min(start.y, end.y),
                                min(start.x, end.x) + abs(end.x - start.x),
                                min(start.y, end.y) + abs(end.y - start.y)
                            )
                            scope.launch {
                                crop = cropBitmap(layer.toImageBitmap(), area)
                                reset()
                            }
                        }
                    )
                }
            ) {
                drawRect(Color.Black.copy(alpha = 0.25f))
                if (start != end) {
                    val topLeft = Offset(min(start.x, end.x), min(start.y, end.y))
                    val box = Size(abs(end.x - start.x), abs(end.y - start.y))
                    drawRect(Color.White.copy(alpha = 0.15f), topLeft, box)
                    drawRect(Color.White, topLeft, box, style = Stroke(2.dp.toPx()))
                }
            }
            Surface(Modifier.align(Alignment.TopCenter).padding(16.dp), shape = MaterialTheme.shapes.medium) {
                Text(t("Drag a box around a speech bubble. Press Esc to cancel."), Modifier.padding(12.dp))
            }
        }

        SmallFloatingActionButton(
            onClick = { if (selecting) reset() else selecting = true },
            modifier = Modifier.align(Alignment.CenterStart).padding(8.dp)
        ) { Icon(Icons.Rounded.Translate, contentDescription = t("Translate")) }
    }

    crop?.let { image ->
        AlertDialog(
            onDismissRequest = { crop = null },
            title = { Text(t("Selected area")) },
            text = {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.background(Color.White).sizeIn(maxWidth = 480.dp, maxHeight = 420.dp)
                )
            },
            confirmButton = { TextButton(onClick = { crop = null }) { Text(t("Done")) } }
        )
    }
}

// Returns null for a box too small to hold text (usually an accidental click)
private fun cropBitmap(source: ImageBitmap, area: Rect): ImageBitmap? {
    val left = area.left.roundToInt().coerceIn(0, source.width)
    val top = area.top.roundToInt().coerceIn(0, source.height)
    val width = area.right.roundToInt().coerceIn(0, source.width) - left
    val height = area.bottom.roundToInt().coerceIn(0, source.height) - top
    if (width < 8 || height < 8) return null
    val result = ImageBitmap(width, height)
    androidx.compose.ui.graphics.Canvas(result).drawImageRect(
        image = source,
        srcOffset = IntOffset(left, top),
        srcSize = IntSize(width, height),
        dstSize = IntSize(width, height),
        paint = Paint()
    )
    return result
}
