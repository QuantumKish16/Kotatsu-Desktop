package com.kishore.kotatsu

import androidx.compose.ui.window.Tray
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.koitharu.kotatsu.parsers.model.ContentRating
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import okio.Path.Companion.toOkioPath
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.request.maxBitmapSize
import coil3.size.Size
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koitharu.kotatsu.parsers.DirectParsersAccess
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaListFilterOptions
import org.koitharu.kotatsu.parsers.model.MangaPage
import org.koitharu.kotatsu.parsers.model.MangaParserSource
import org.koitharu.kotatsu.parsers.model.MangaTag
import org.koitharu.kotatsu.parsers.model.SortOrder
import java.awt.FileDialog
import java.awt.Frame
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.pow
import kotlin.time.Duration.Companion.milliseconds


private enum class AppTab {
    HISTORY, FAVORITES, UPDATES, BROWSE, DOWNLOADS, STATISTICS, SETTINGS
}

private enum class ReaderMode(val label: String) {
    WEBTOON("Webtoon Scroll"),
    SINGLE("Single Page"),
    DOUBLE("Two-Page Spread"),
    HORIZONTAL_STRIP("Horizontal Strip")
}

private enum class ReaderBackgroundOption(val label: String, val color: Color) {
    DARK_GRAY("Dark Gray", Color(0xFF0E0E0E)),
    PURE_BLACK("Pure Black", Color(0xFF000000)),
    SEPIA("Sepia Paper", Color(0xFFF4ECD8)),
    WHITE("Light White", Color(0xFFFFFFFF))
}

private enum class ReaderFitMode(val label: String, val contentScale: ContentScale) {
    FIT_SCREEN("Fit Screen", ContentScale.Fit),
    FIT_WIDTH("Fit Width", ContentScale.FillWidth),
    ORIGINAL("Original Size", ContentScale.None)
}

private enum class PageTransitionStyle(val label: String) {
    NONE("None"),
    SLIDE("Slide"),
    FADE("Fade"),
    CURL_DEPTH("Page Depth")
}

private fun extractChapterNumber(number: Float, title: String?): Float {
    if (number > 0f) return number
    if (title != null) {
        val match = Regex("(\\d+(?:\\.\\d+)?)").find(title)
        if (match != null) {
            return match.groupValues[1].toFloatOrNull() ?: 0f
        }
    }
    return 0f
}

private fun getEffectiveReadChapterIds(
    orderedFromFirstToLast: List<Pair<Long, Float>>, // (chapterId, chapterNumber)
    explicitReadIds: Set<Long>,
    lastChapterId: Long?
): Set<Long> {
    if (orderedFromFirstToLast.isEmpty()) return explicitReadIds
    if (lastChapterId == null) return explicitReadIds

    val reachedIndex = orderedFromFirstToLast.indexOfFirst { it.first == lastChapterId }
    if (reachedIndex < 0) return explicitReadIds

    val impliedIds = orderedFromFirstToLast.take(reachedIndex + 1).map { it.first }
    return explicitReadIds + impliedIds
}

private fun computeSeriesProgress(
    chaptersIdAndNum: List<Pair<Long, Float>>,
    explicitReadIds: Set<Long>,
    lastChapterId: Long?
): Triple<Set<Long>, Int, Float> {
    if (chaptersIdAndNum.isEmpty()) return Triple(explicitReadIds, 0, 0f)
    val oldestToNewest = if (
        chaptersIdAndNum.size >= 2 &&
        chaptersIdAndNum.first().second > chaptersIdAndNum.last().second
    ) {
        chaptersIdAndNum.asReversed()
    } else {
        chaptersIdAndNum
    }
    val effectiveIds = getEffectiveReadChapterIds(oldestToNewest, explicitReadIds, lastChapterId)
    val count = chaptersIdAndNum.count { it.first in effectiveIds }
    val fraction = (count.toFloat() / chaptersIdAndNum.size.toFloat()).coerceIn(0f, 1f)
    return Triple(effectiveIds, count, fraction)
}


private fun pickBackupFile(isSave: Boolean, titleOverride: String? = null): File? {
    val dialog = FileDialog(
        null as Frame?,
        titleOverride ?: if (isSave) "Export Kotatsu Backup (.json)" else "Import Backup (.json or .bk.zip)",
        if (isSave) FileDialog.SAVE else FileDialog.LOAD
    )
    if (isSave) {
        dialog.file = "kotatsu_backup_${LocalDate.now()}.json"
    }
    dialog.isVisible = true
    val dir = dialog.directory ?: return null
    val file = dialog.file ?: return null
    return File(dir, file)
}


private fun cleanHtmlDescription(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return raw.replace(Regex("(?i)<br\\s*/?>"), "\n").replace(Regex("(?i)</p>"), "\n\n").replace(Regex("<[^>]*>"), "")
        .replace("&quot;", "\"").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&#39;", "'")
        .replace("&nbsp;", " ").replace(Regex("\n{3,}"), "\n\n").trim()
}

private fun formatHistoryDateHeader(timestampMillis: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val date = java.time.Instant.ofEpochMilli(timestampMillis).atZone(zone).toLocalDate()
    val today = java.time.LocalDate.now(zone)
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM"))
    }
}

private fun openUrlCrossPlatform(url: String) {
    runCatching {
        if (java.awt.Desktop.isDesktopSupported() &&
            java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)
        ) {
            java.awt.Desktop.getDesktop().browse(java.net.URI(url))
        } else {
            val os = System.getProperty("os.name").lowercase()
            val cmd = when {
                os.contains("mac") -> listOf("open", url)
                os.contains("win") -> listOf("rundll32", "url.dll,FileProtocolHandler", url)
                else -> listOf("xdg-open", url)
            }
            ProcessBuilder(cmd).start()
        }
    }
}

private fun openFolderCrossPlatform(dir: File) {
    runCatching {
        dir.mkdirs()
        if (java.awt.Desktop.isDesktopSupported() &&
            java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN)
        ) {
            java.awt.Desktop.getDesktop().open(dir)
        } else {
            val os = System.getProperty("os.name").lowercase()
            val cmd = when {
                os.contains("mac") -> listOf("open", dir.absolutePath)
                os.contains("win") -> listOf("explorer", dir.absolutePath)
                else -> listOf("xdg-open", dir.absolutePath)
            }
            ProcessBuilder(cmd).start()
        }
    }
}

@Composable
fun MangaCoverWithBadge(
    coverUrl: String?,
    title: String,
    refererUrl: String = "",
    newChaptersCount: Int = 0,
    isDownloaded: Boolean = false,
    progressFraction: Float? = null,
    showSnowCap: Boolean = false,
    modifier: Modifier = Modifier
) {
    val platformContext = LocalPlatformContext.current
    val effectiveCoverUrl = remember(coverUrl) {
        val raw = coverUrl?.trim().orEmpty()
        if (raw.startsWith("http", ignoreCase = true) && raw.substringBefore('?').endsWith(".avif", ignoreCase = true)) {
            val encoded = java.net.URLEncoder.encode(raw, "UTF-8")
            "https://wsrv.nl"
        } else {
            coverUrl
        }
    }
    val coverRequest = remember(effectiveCoverUrl, refererUrl) {
        val candidate = if (refererUrl.startsWith("http", ignoreCase = true)) refererUrl else effectiveCoverUrl.orEmpty()
        val origin = runCatching {
            val uri = java.net.URI(candidate)
            if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) "${uri.scheme}://${uri.host}/" else null
        }.getOrNull()
        val builder = ImageRequest.Builder(platformContext).data(effectiveCoverUrl)
        if (origin != null) {
            builder.httpHeaders(NetworkHeaders.Builder().set("Referer", origin).build())
        }
        builder.build()
    }

    Box(modifier = modifier) {
        AsyncImage(
            model = coverRequest,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        CoverSnowCapOverlay(
            enabled = showSnowCap,
            seed = title.hashCode(),
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Top-Left: Offline / Downloaded Save Icon Badge
        if (isDownloaded) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shape = RoundedCornerShape(bottomEnd = 10.dp),
                shadowElevation = 4.dp,
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DownloadDone,
                    contentDescription = "Downloaded for offline reading",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp).size(15.dp)
                )
            }
        }

        // Top-Right: New Chapters Badge or Reading Progress Badge
        if (newChaptersCount > 0) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(bottomStart = 10.dp),
                shadowElevation = 4.dp,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Text(
                    text = if (newChaptersCount > 99) "99+" else "+$newChaptersCount",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        } else if (progressFraction != null) {
            CoverProgressBadge(
                progressFraction = progressFraction,
                modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)
            )
        }
    }
}

@Composable
private fun CoverProgressBadge(
    progressFraction: Float, modifier: Modifier = Modifier
) {
    val percent = (progressFraction.coerceIn(0f, 1f) * 100).toInt()
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(50),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (percent >= 100) "✓" else "$percent%",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun rememberIcoPainter(resourceName: String = "app_icon.ico"): Painter? {
    return remember(resourceName) {
        runCatching {
            val bytes = (Thread.currentThread().contextClassLoader?.getResourceAsStream(resourceName)
                ?: object {}.javaClass.classLoader?.getResourceAsStream(resourceName))
                ?.use { it.readBytes() }
                ?: return@runCatching null

            // 1. Check if .ico contains an embedded PNG
            val pngSig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            val pngOffset = (0..(bytes.size - pngSig.size)).firstOrNull { idx ->
                pngSig.indices.all { j -> bytes[idx + j] == pngSig[j] }
            }
            if (pngOffset != null) {
                val img = javax.imageio.ImageIO.read(bytes.copyOfRange(pngOffset, bytes.size).inputStream())
                if (img != null) return@runCatching img.toPainter()
            }

            // 2. Decode standard 32-bit BGRA BMP/DIB .ico entry (used by 192x192 .ico files)
            if (bytes.size >= 22) {
                val bb = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                val count = bb.getShort(4).toInt() and 0xFFFF
                if (count > 0) {
                    val width = (bytes[6].toInt() and 0xFF).let { if (it == 0) 256 else it }
                    val height = (bytes[7].toInt() and 0xFF).let { if (it == 0) 256 else it }
                    val imgOffset = bb.getInt(18)
                    val dibHeaderSize = bb.getInt(imgOffset)
                    val bpp = bb.getShort(imgOffset + 14).toInt() and 0xFFFF
                    val pixelOffset = imgOffset + dibHeaderSize
                    if (bpp == 32 && pixelOffset + width * height * 4 <= bytes.size) {
                        val buffered = java.awt.image.BufferedImage(
                            width,
                            height,
                            java.awt.image.BufferedImage.TYPE_INT_ARGB
                        )
                        for (y in 0 until height) {
                            val srcRow = pixelOffset + (height - 1 - y) * width * 4
                            for (x in 0 until width) {
                                val p = srcRow + x * 4
                                val b = bytes[p].toInt() and 0xFF
                                val g = bytes[p + 1].toInt() and 0xFF
                                val r = bytes[p + 2].toInt() and 0xFF
                                val a = bytes[p + 3].toInt() and 0xFF
                                buffered.setRGB(x, y, (a shl 24) or (r shl 16) or (g shl 8) or b)
                            }
                        }
                        return@runCatching buffered.toPainter()
                    }
                }
            }

            javax.imageio.ImageIO.read(bytes.inputStream())?.toPainter()
        }.getOrNull()
    }
}


@Composable
private fun AppSplashScreen(
    appIcon: Painter?,
    statusText: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            if (appIcon != null) {
                Image(
                    painter = appIcon,
                    contentDescription = "Kotatsu Desktop Logo",
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = "Kotatsu Desktop Logo",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Kotatsu Desktop",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "v${AppUpdateChecker.CURRENT_VERSION}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            LinearProgressIndicator(
                modifier = Modifier
                    .width(220.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
            )

            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

private fun startNativeSplashAnimation(): Thread? {
    val splash = runCatching { java.awt.SplashScreen.getSplashScreen() }.getOrNull() ?: return null
    return Thread {
        val bounds = splash.bounds
        val g = splash.createGraphics() ?: return@Thread
        g.setRenderingHint(
            java.awt.RenderingHints.KEY_ANTIALIASING,
            java.awt.RenderingHints.VALUE_ANTIALIAS_ON
        )
        val barWidth = 220
        val barHeight = 4
        val barX = (bounds.width - barWidth) / 2
        val barY = bounds.height - 28
        var step = 0

        try {
            while (!Thread.currentThread().isInterrupted && splash.isVisible) {
                // Track background
                g.color = java.awt.Color(48, 50, 62)
                g.fillRoundRect(barX, barY, barWidth, barHeight, 4, 4)

                // Smooth sweeping indicator
                val indicatorWidth = 70
                val travel = barWidth - indicatorWidth
                val phase = (step % 60) / 60.0
                val eased = if (phase < 0.5) 2 * phase * phase else 1 - (-2 * phase + 2).pow(2.0) / 2
                val offsetX = (eased * travel).toInt()

                g.color = java.awt.Color(130, 177, 255)
                g.fillRoundRect(barX + offsetX, barY, indicatorWidth, barHeight, 4, 4)

                splash.update()
                step++
                Thread.sleep(16L) // ~60 FPS animation
            }
        } catch (_: InterruptedException) {
            // Normal exit when Compose window takes over
        } finally {
            g.dispose()
        }
    }.apply {
        isDaemon = true
        start()
    }
}

@Composable
private fun rememberVisibleScrollbarStyle(): androidx.compose.foundation.ScrollbarStyle {
    val unhover = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val hover = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
    return remember(unhover, hover) {
        androidx.compose.foundation.ScrollbarStyle(
            minimalHeight = 24.dp,
            thickness = 8.dp,
            shape = RoundedCornerShape(4.dp),
            hoverDurationMillis = 300,
            unhoverColor = unhover,
            hoverColor = hover
        )
    }
}

fun Modifier.horizontalMouseWheelScroll(
    scrollState: androidx.compose.foundation.lazy.LazyListState
): Modifier = composed {
    val scope = rememberCoroutineScope()
    this.pointerInput(scrollState) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Scroll) {
                    val delta = event.changes.firstOrNull()?.scrollDelta ?: Offset.Zero
                    val move = if (kotlin.math.abs(delta.x) > kotlin.math.abs(delta.y)) delta.x else delta.y
                    if (move != 0f) {
                        scope.launch {
                            scrollState.scrollBy(move * 65f)
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            }
        }
    }
}



@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) = application {
    val startMinimized = remember { args.any { it.equals("--minimized", ignoreCase = true) } }
    val splashAnimThread = remember { if (startMinimized) null else startNativeSplashAnimation() }
    var userStore by remember { mutableStateOf<UserDataStore?>(null) }
    var preloadedService by remember { mutableStateOf<MangaService?>(null) }
    var appSettings by remember { mutableStateOf(AppSettings()) }
    var startupStatus by remember { mutableStateOf("Loading library & settings...") }
    val windowState = rememberWindowState(
        width = 1280.dp,
        height = 820.dp
    )
    var isWindowVisible by remember { mutableStateOf(!startMinimized) }
    var awtWindowRef by remember { mutableStateOf<java.awt.Window?>(null) }

    fun restoreMainWindow() {
        windowState.isMinimized = false
        isWindowVisible = true
        java.awt.EventQueue.invokeLater {
            awtWindowRef?.apply {
                isVisible = true
                if (this is java.awt.Frame && (extendedState and java.awt.Frame.ICONIFIED != 0)) {
                    extendedState = java.awt.Frame.NORMAL
                }
                toFront()
                requestFocus()
            }
        }
    }


    var isReadingChapter by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val loadedStore = UserDataStore()
            val loadedSettings = loadedStore.getSettings()
            userStore = loadedStore
            appSettings = loadedSettings
            val inSeason = isChristmasSeason()
            val normalizedSettings = when {
                // Auto-revert once Christmas season ends (after Jan 5)
                loadedSettings.appThemeMode == AppThemeMode.CHRISTMAS.name && !inSeason -> {
                    loadedSettings.copy(appThemeMode = loadedSettings.previousThemeMode.ifBlank { AppThemeMode.DARK.name })
                }
                // Auto-enable Christmas theme once in December (user can switch back anytime)
                inSeason && !loadedSettings.christmasAutoOffered2026 -> {
                    loadedSettings.copy(
                        previousThemeMode = loadedSettings.appThemeMode,
                        appThemeMode = AppThemeMode.CHRISTMAS.name,
                        christmasAutoOffered2026 = true
                    )
                }
                else -> loadedSettings
            }
            if (normalizedSettings != loadedSettings) {
                loadedStore.updateSettings(normalizedSettings)
            }
            appSettings = normalizedSettings

            startupStatus = "Initializing manga sources..."
            val loadedService = MangaService().apply {
                applyNetworkSettings(loadedSettings)
            }
            preloadedService = loadedService
        }
        delay(250L.milliseconds) // Brief smooth transition so the splash doesn't flash abruptly
    }


    val appIcon = rememberIcoPainter("app_icon.ico")

    // On Windows with undecorated = true, Maximized gives true borderless fullscreen without AWT exclusive-mode lockups!
    var isWindowMaximized by remember { mutableStateOf(false) }
    var isTrueFullscreen by remember { mutableStateOf(false) }
    var savedFloatingPos by remember { mutableStateOf(windowState.position) }
    var savedFloatingSize by remember { mutableStateOf(windowState.size) }
    val isBorderlessFullscreen = isWindowMaximized || isTrueFullscreen

    val trayState = androidx.compose.ui.window.rememberTrayState()
    LaunchedEffect(trayState, appSettings.runInBackgroundTray, startMinimized) {
        DesktopNotifier.composeTrayState = if (appSettings.runInBackgroundTray || startMinimized) trayState else null
    }

    if (appSettings.runInBackgroundTray || startMinimized) {
        val fallbackTrayIcon = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.AutoMirrored.Rounded.MenuBook)
        Tray(
            state = trayState,
            icon = appIcon ?: fallbackTrayIcon,
            tooltip = "Kotatsu Desktop (Background Updates Active)",
            onAction = { restoreMainWindow() },
            menu = {
                Item("Open Kotatsu Desktop", onClick = { restoreMainWindow() })
                Separator()
                Item("Quit Completely", onClick = {
                    exitApplication()
                    kotlin.system.exitProcess(0)
                })
            }
        )
    }

    Window(
        visible = isWindowVisible,
        onCloseRequest = {
            if (appSettings.runInBackgroundTray) {
                isWindowVisible = false
            } else {
                exitApplication()
            }
        },
        state = windowState,
        undecorated = true,
        icon = appIcon,
        title = "Kotatsu Desktop",
    ) {
        SideEffect { awtWindowRef = window }
        var availableAppUpdate by remember { mutableStateOf<AppReleaseInfo?>(null) }
        var showAppUpdateDialog by remember { mutableStateOf(false) }
        var isInstallingUpdate by remember { mutableStateOf(false) }
        var updateInstallStatus by remember { mutableStateOf("") }
        val appUpdateScope = rememberCoroutineScope()


        fun applyMaximizedBounds(fullscreen: Boolean) {
            val ge = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
            val screenConfig = window.graphicsConfiguration ?: ge.defaultScreenDevice.defaultConfiguration
            val bounds = if (fullscreen) {
                screenConfig.bounds
            } else {
                // Respects Windows taskbar cleanly without AWT undecorated bugs
                val insets = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(screenConfig)
                val b = screenConfig.bounds
                java.awt.Rectangle(
                    b.x + insets.left,
                    b.y + insets.top,
                    b.width - insets.left - insets.right,
                    b.height - insets.top - insets.bottom
                )
                ge.maximumWindowBounds
            }
            windowState.position = androidx.compose.ui.window.WindowPosition(bounds.x.dp, bounds.y.dp)
            windowState.size = androidx.compose.ui.unit.DpSize(bounds.width.dp, bounds.height.dp)
            window.setBounds(bounds.x, bounds.y, bounds.width, bounds.height)
        }

        fun toggleMaximizeWindow() {
            if (isWindowMaximized || isTrueFullscreen) {
                isWindowMaximized = false
                isTrueFullscreen = false
                windowState.position = savedFloatingPos
                windowState.size = savedFloatingSize
            } else {
                savedFloatingPos = windowState.position
                savedFloatingSize = windowState.size
                isWindowMaximized = true
                applyMaximizedBounds(fullscreen = false)
            }
        }

        fun toggleTrueFullscreen() {
            if (isTrueFullscreen) {
                isTrueFullscreen = false
                if (isWindowMaximized) {
                    applyMaximizedBounds(fullscreen = false)
                } else {
                    windowState.position = savedFloatingPos
                    windowState.size = savedFloatingSize
                }
            } else {
                if (!isWindowMaximized) {
                    savedFloatingPos = windowState.position
                    savedFloatingSize = windowState.size
                }
                isTrueFullscreen = true
                applyMaximizedBounds(fullscreen = true)
            }
        }




        LaunchedEffect(Unit) {
            if (appSettings.checkAppUpdatesOnStartup) {
                val update = AppUpdateChecker.checkForUpdate().getOrNull()
                if (update != null && update.versionTag != appSettings.skippedAppVersion) {
                    availableAppUpdate = update
                    DesktopNotifier.notifyNewChapters(
                        title = "Kotatsu Desktop Update Available",
                        message = "${update.title} (${update.versionTag}) is ready to download!"
                    )
                }
            }
        }

        val rootFocusRequester = remember { FocusRequester() }
        LaunchedEffect(isBorderlessFullscreen) {
            runCatching { rootFocusRequester.requestFocus() }
        }

        val activeThemeMode = remember(appSettings.appThemeMode, appSettings.darkTheme) {
            runCatching { AppThemeMode.valueOf(appSettings.appThemeMode) }
                .getOrDefault(if (appSettings.darkTheme) AppThemeMode.DARK else AppThemeMode.LIGHT)
        }
        MaterialTheme(
            colorScheme = resolveColorScheme(activeThemeMode, appSettings)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(rootFocusRequester)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            when {
                                event.key == Key.F11 -> {
                                    toggleTrueFullscreen()
                                    true
                                }
                                event.key == Key.Escape && isTrueFullscreen -> {
                                    toggleTrueFullscreen()
                                    true
                                }
                                else -> false
                            }
                        } else {
                            false
                        }
                    },
                color = MaterialTheme.colorScheme.background
            ) {
            LaunchedEffect(Unit) {
                    withFrameNanos { } // Wait until Compose renders frame 1
                    splashAnimThread?.interrupt()
                    runCatching { java.awt.SplashScreen.getSplashScreen()?.close() }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        //Dark Title Bar
                        if (!isTrueFullscreen) {
                            var lastTitleClickMillis by remember { mutableStateOf(0L) }
                            val titleBarContent: @Composable () -> Unit = {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(horizontal = 12.dp)
                                        .onPointerEvent(
                                            eventType = PointerEventType.Press,
                                            pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial
                                        ) { event ->
                                            if (event.buttons.isPrimaryPressed) {
                                                val now = System.currentTimeMillis()
                                                if (now - lastTitleClickMillis in 40L..350L) {
                                                    lastTitleClickMillis = 0L
                                                    toggleMaximizeWindow()
                                                } else {
                                                    lastTitleClickMillis = now
                                                }
                                            }
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.size(width = 24.dp, height = 24.dp),
                                        contentAlignment = Alignment.BottomStart
                                    ) {
                                        if (appIcon != null) {
                                            Image(
                                                painter = appIcon,
                                                contentDescription = "Kotatsu Logo",
                                                modifier = Modifier.size(18.dp).clip(RoundedCornerShape(4.dp))
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                                contentDescription = "Kotatsu Logo",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        if (activeThemeMode == AppThemeMode.CHRISTMAS) {
                                            SantaHatBadge(
                                                modifier = Modifier
                                                    .size(13.dp)
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = (-6).dp, y = 0.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Kotatsu Desktop",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { windowState.isMinimized = true },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Minimize", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = { toggleMaximizeWindow() },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isWindowMaximized) {
                                                Icons.Rounded.FilterNone
                                            } else {
                                                Icons.Rounded.CropSquare
                                            },
                                            contentDescription = if (isWindowMaximized) "Restore" else "Maximize",
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (appSettings.runInBackgroundTray) isWindowVisible = false else exitApplication()
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            if (isWindowMaximized) {
                                titleBarContent()
                            } else {
                                WindowDraggableArea {
                                    titleBarContent()
                                }
                            }
                        }

                    availableAppUpdate?.let { update ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null)
                                Text(
                                    text = "New update available: ${update.title} (${update.versionTag})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { showAppUpdateDialog = true }) {
                                    Text("What's New")
                                }
                                if (isInstallingUpdate) {
                                    Text(
                                        text = updateInstallStatus,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Button(
                                        onClick = {
                                            isInstallingUpdate = true
                                            appUpdateScope.launch {
                                                AppUpdateChecker.downloadAndInstallUpdate(update) { _, status ->
                                                    updateInstallStatus = status
                                                }.onSuccess {
                                                    isWindowVisible = false
                                                    appSettings = appSettings.copy(runInBackgroundTray = false)
                                                    exitApplication()
                                                    kotlin.system.exitProcess(0)
                                                }.onFailure {
                                                    isInstallingUpdate = false
                                                    openUrlCrossPlatform(AppUpdateChecker.getBestDownloadUrl(update))
                                                }
                                            }
                                        }
                                    ) {
                                        Text("Install & Restart")
                                    }
                                }
                                IconButton(
                                    onClick = { availableAppUpdate = null },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        val readyStore = userStore
                        val readyService = preloadedService
                        androidx.compose.animation.Crossfade(
                            targetState = readyStore != null && readyService != null,
                            animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
                            label = "StartupCrossfade"
                        ) { isReady ->
                            if (!isReady) {
                                AppSplashScreen(
                                    appIcon = appIcon,
                                    statusText = startupStatus
                                )
                            } else {
                                KotatsuApp(
                                    userStore = readyStore!!,
                                    preloadedService = readyService!!,
                                    appSettings = appSettings,
                                    isFullscreen = isBorderlessFullscreen,
                                    onToggleFullscreen = { toggleTrueFullscreen() },
                                    onReadingStateChanged = { isReadingChapter = it },
                                    onSettingsChanged = { updated ->
                                        readyStore.updateSettings(updated)
                                        appSettings = updated
                                    }
                                )
                            }
                        }
                    }

                    }
                    // Edge & Corner Resize Handles when floating (not maximized/fullscreen)
                    if (!isWindowMaximized && !isTrueFullscreen) {
                        val edgeSize = 7.dp
                        val minW = 720.dp
                        val minH = 520.dp

                        // Right edge
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .width(edgeSize)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val newW = (windowState.size.width + dragAmount.x.toDp()).coerceAtLeast(minW)
                                        windowState.size = windowState.size.copy(width = newW)
                                    }
                                }
                        )
                        // Bottom edge
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(edgeSize)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val newH = (windowState.size.height + dragAmount.y.toDp()).coerceAtLeast(minH)
                                        windowState.size = windowState.size.copy(height = newH)
                                    }
                                }
                        )
                        // Bottom-Right corner
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(14.dp)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val newW = (windowState.size.width + dragAmount.x.toDp()).coerceAtLeast(minW)
                                        val newH = (windowState.size.height + dragAmount.y.toDp()).coerceAtLeast(minH)
                                        windowState.size = androidx.compose.ui.unit.DpSize(newW, newH)
                                    }
                                }
                        )
                        // Left edge
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .width(edgeSize)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val dx = dragAmount.x.toDp()
                                        val newW = (windowState.size.width - dx).coerceAtLeast(minW)
                                        if (newW > minW) {
                                            windowState.size = windowState.size.copy(width = newW)
                                            windowState.position = androidx.compose.ui.window.WindowPosition(
                                                x = windowState.position.x + dx,
                                                y = windowState.position.y
                                            )
                                        }
                                    }
                                }
                        )
//                        // Top edge
//                        Box(
//                            modifier = Modifier
//                                .align(Alignment.TopCenter)
//                                .fillMaxWidth()
//                                .height(edgeSize)
//                                .pointerInput(Unit) {
//                                    detectDragGestures { change, dragAmount ->
//                                        change.consume()
//                                        val dy = dragAmount.y.toDp()
//                                        val newH = (windowState.size.height - dy).coerceAtLeast(minH)
//                                        if (newH > minH) {
//                                            windowState.size = windowState.size.copy(height = newH)
//                                            windowState.position = androidx.compose.ui.window.WindowPosition(
//                                                x = windowState.position.x,
//                                                y = windowState.position.y + dy
//                                            )
//                                        }
//                                    }
//                                }
//                        )
                    }

                }
            AnimatedVisibility(
                visible = appSettings.christmasSnowEnabled && !isReadingChapter,
                enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(durationMillis = 500)),
                exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(durationMillis = 450))
            ) {
                ChristmasSnowOverlay()
            }
        }
                if (showAppUpdateDialog && availableAppUpdate != null) {
                    val update = availableAppUpdate!!
                    AlertDialog(
                        onDismissRequest = { showAppUpdateDialog = false },
                        title = {
                            Column {
                                Text(update.title, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = "Current: v${AppUpdateChecker.CURRENT_VERSION} → Latest: ${update.versionTag}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        text = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = update.changelog.ifBlank { "Bug fixes and performance improvements." },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        },
                        confirmButton = {
                            if (isInstallingUpdate) {
                                Text(
                                    text = updateInstallStatus,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            } else {
                                Button(
                                    onClick = {
                                        isInstallingUpdate = true
                                        appUpdateScope.launch {
                                            AppUpdateChecker.downloadAndInstallUpdate(update) { _, status ->
                                                updateInstallStatus = status
                                            }.onSuccess {
                                                isWindowVisible = false
                                                appSettings = appSettings.copy(runInBackgroundTray = false)
                                                showAppUpdateDialog = false
                                                exitApplication()
                                                kotlin.system.exitProcess(0)
                                            }.onFailure {
                                            isInstallingUpdate = false
                                                openUrlCrossPlatform(AppUpdateChecker.getBestDownloadUrl(update))
                                                showAppUpdateDialog = false
                                            }
                                        }
                                    }
                                ) {
                                    Text("Install & Restart")
                                }
                            }
                        },
                        dismissButton = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        val updated = appSettings.copy(skippedAppVersion = update.versionTag)
                                        userStore?.updateSettings(updated)
                                        appSettings = updated
                                        availableAppUpdate = null
                                        showAppUpdateDialog = false
                                    }
                                ) {
                                    Text("Skip Version")
                                }
                                TextButton(onClick = { showAppUpdateDialog = false }) {
                                    Text("Later")
                                }
                            }
                        }
                    )
                }

                }
            }

}



@OptIn(DirectParsersAccess::class)
@Composable
fun KotatsuApp(
    userStore: UserDataStore,
    preloadedService: MangaService = remember { MangaService() },
    appSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    onReadingStateChanged: (Boolean) -> Unit = {},
) {
    LaunchedEffect(
        appSettings.proxyEnabled,
        appSettings.proxyType,
        appSettings.proxyHost,
        appSettings.proxyPort,
        appSettings.mangadexClearanceCookie,
        appSettings.dohProvider
    ) {
        preloadedService.applyNetworkSettings(appSettings)
    }
    val downloadManager = remember { ChapterDownloadManager(preloadedService) }

    val panelModelManager = remember {
        PanelModelManager(File(System.getProperty("user.home"), ".kotatsu-desktop"))
    }


    setSingletonImageLoaderFactory { context ->
        val cacheDir = File(System.getProperty("user.home"), ".kotatsu-desktop/image_cache").apply { mkdirs() }
        ImageLoader.Builder(context)
            .maxBitmapSize(Size.ORIGINAL)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { preloadedService.httpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25) // Uses 25% of desktop RAM so sprinting never evicts pages!
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.toOkioPath())
                    .maxSizeBytes(512L * 1024L * 1024L) // 512 MB persistent disk cache
                    .build()
            }
            .build()
    }

    // History is now the default first page
    var activeTab by remember { mutableStateOf(AppTab.HISTORY) }
    var favoritesList by remember { mutableStateOf(userStore.getFavorites()) }
    var historyList by remember { mutableStateOf(userStore.getHistory()) }
    var showFeedbackDialog by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    // Global top search bar state
    var globalSearchQuery by remember { mutableStateOf("") }
    var searchExecutionTick by remember { mutableStateOf(0) }

    fun refreshUserData() {
        favoritesList = userStore.getFavorites()
        historyList = userStore.getHistory()
    }

    var updateBannerText by remember { mutableStateOf<String?>(null) }
    val appScope = rememberCoroutineScope()
    var isScanningUpdates by remember { mutableStateOf(false) }
    var updateScanStatusText by remember { mutableStateOf<String?>(null) }

    fun triggerManualUpdateScan(targets: List<SavedManga> = userStore.getWatchedTitlesForUpdateCheck(appSettings.notifyAllTitles)) {
        if (isScanningUpdates) return
        if (targets.isEmpty()) {
            updateScanStatusText = "No watched titles in Favorites or History yet."
            return
        }
        appScope.launch {
            isScanningUpdates = true
            var checked = 0
            var totalNew = 0
            updateScanStatusText = "Checking ${targets.size} title(s) for new chapters..."

            try {
                preloadedService.checkFavoritesForUpdates(targets).collect { result ->
                    checked++
                    val freshChapters = result.freshDetails.chapters.orEmpty()
                    val newlyDetected = userStore.updateCachedDetails(
                        manga = result.freshDetails,
                        source = result.source,
                        freshChapters = freshChapters,
                        isBackgroundUpdateCheck = true
                    )
                    val baseline = result.savedManga.lastCheckedChapterCount
                    val countDiff = if (baseline > 0) (freshChapters.size - baseline).coerceAtLeast(0) else 0
                    val diff = maxOf(newlyDetected, countDiff)

                    if (diff > 0) {
                        totalNew += diff
                        userStore.updateFavoriteNewChapterCount(
                            mangaId = result.savedManga.id,
                            newCount = result.savedManga.newChaptersCount + diff,
                            latestTotalChapters = freshChapters.size
                        )
                        val latestChTitle = freshChapters.lastOrNull()?.title
                            ?: freshChapters.firstOrNull()?.title.orEmpty()
                        userStore.recordUpdateFeedItem(
                            manga = result.savedManga,
                            newChaptersCount = diff,
                            latestChapterTitle = latestChTitle
                        )
                    } else if (freshChapters.isNotEmpty() && baseline == 0) {
                        userStore.updateFavoriteNewChapterCount(
                            mangaId = result.savedManga.id,
                            newCount = result.savedManga.newChaptersCount,
                            latestTotalChapters = freshChapters.size
                        )
                    }

                    refreshUserData()
                    updateScanStatusText = "Checked $checked / ${targets.size} • Found $totalNew new chapter(s)..."
                }

                onSettingsChanged(userStore.getSettings().copy(lastAutoUpdateCheckMillis = System.currentTimeMillis()))
                refreshUserData()

                val summary = if (totalNew > 0) {
                    "Done! Found $totalNew new chapter(s)."
                } else {
                    "All ${targets.size} watched titles are up to date!"
                }
                updateScanStatusText = summary
                if (totalNew > 0) {
                    updateBannerText = summary
                    if (appSettings.notifyOnNewChapters) {
                        DesktopNotifier.notifyNewChapters("New Manga Chapters Available", summary)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateScanStatusText = "Update check error: ${e.message}"
            } finally {
                isScanningUpdates = false
            }
        }
    }


    LaunchedEffect(
        appSettings.autoCheckUpdatesEnabled,
        appSettings.updateCheckIntervalHours,
        appSettings.notifyAllTitles,
        favoritesList,
        historyList
    ) {
        val watchedTitles = userStore.getWatchedTitlesForUpdateCheck(appSettings.notifyAllTitles)
        if (!appSettings.autoCheckUpdatesEnabled || watchedTitles.isEmpty()) return@LaunchedEffect

        val intervalMillis = appSettings.updateCheckIntervalHours.coerceAtLeast(1) * 3_600_000L
        while (true) {
            val now = System.currentTimeMillis()
            if (now - appSettings.lastAutoUpdateCheckMillis >= intervalMillis) {
                val updatedTitles = mutableListOf<String>()
                var totalNewChapters = 0

                preloadedService.checkFavoritesForUpdates(watchedTitles).collect { result ->

                val freshChapters = result.freshDetails.chapters.orEmpty()
                    val latestCount = freshChapters.size
                    val newlyDetected = userStore.updateCachedDetails(
                        manga = result.freshDetails,
                        source = result.source,
                        freshChapters = freshChapters,
                        isBackgroundUpdateCheck = true
                    )
                    val baseline = result.savedManga.lastCheckedChapterCount
                    val countDiff = if (baseline > 0) (latestCount - baseline).coerceAtLeast(0) else 0
                    val diff = maxOf(newlyDetected, countDiff)

                    if (diff > 0) {
                        val combinedUnread = result.savedManga.newChaptersCount + diff
                        userStore.updateFavoriteNewChapterCount(
                            mangaId = result.savedManga.id,
                            newCount = combinedUnread,
                            latestTotalChapters = latestCount
                        )
                        updatedTitles.add("${result.savedManga.title} (+$diff)")
                        totalNewChapters += diff
                        val latestChTitle = freshChapters.lastOrNull()?.title
                            ?: freshChapters.firstOrNull()?.title.orEmpty()
                        userStore.recordUpdateFeedItem(
                            manga = result.savedManga,
                            newChaptersCount = diff,
                            latestChapterTitle = latestChTitle
                        )
                    } else if (latestCount > 0 && baseline == 0) {
                        userStore.updateFavoriteNewChapterCount(
                            mangaId = result.savedManga.id,
                            newCount = result.savedManga.newChaptersCount,
                            latestTotalChapters = latestCount
                        )
                    }
                }

                refreshUserData()
                onSettingsChanged(userStore.getSettings().copy(lastAutoUpdateCheckMillis = System.currentTimeMillis()))

                if (totalNewChapters > 0) {
                    val summary = if (updatedTitles.size == 1) {
                        "${updatedTitles.first()} is now available!"
                    } else {
                        "$totalNewChapters new chapters across ${updatedTitles.size} manga: ${updatedTitles.take(3).joinToString(", ")}"
                    }
                    updateBannerText = summary
                    if (appSettings.notifyOnNewChapters) {
                        DesktopNotifier.notifyNewChapters("New Manga Chapters Available", summary)
                    }
                }
            }
            delay((15 * 60_000L).milliseconds)
        }
    }

    LaunchedEffect(Unit) {
        delay(2000L.milliseconds)
        userStore.runPeriodicBackupIfDue(userStore.getSettings()) { updated ->
            onSettingsChanged(updated)
        }
        val now = System.currentTimeMillis()
        if (now - userStore.getSettings().lastParserCheckMillis >= 24 * 3_600_000L) {
            ParserAutoUpdater.checkAndDownloadParserUpdate(userStore.getSettings().installedParserVersion)
                .onSuccess { res ->
                    onSettingsChanged(
                        userStore.getSettings().copy(   // read AFTER the network call finished
                            lastParserCheckMillis = now,
                            installedParserVersion = res.latestVersion
                        )
                    )
                    if (res.updated) updateBannerText = res.message
                }
        }
    }
    LaunchedEffect(
        appSettings.kotatsuSyncEnabled,
        appSettings.kotatsuSyncToken,
        appSettings.kotatsuSyncIntervalHours
    ) {
        if (!appSettings.kotatsuSyncEnabled || appSettings.kotatsuSyncToken.isBlank()) return@LaunchedEffect
        val intervalMs = appSettings.kotatsuSyncIntervalHours.coerceAtLeast(1) * 3_600_000L
        while (true) {
            val current = userStore.getSettings()
            val now = System.currentTimeMillis()
            if (now - current.lastKotatsuSyncMillis >= intervalMs) {
                KotatsuSyncClient.syncAll(
                    appSettings = current,
                    userStore = userStore,
                    onSettingsUpdated = onSettingsChanged
                ).onSuccess { refreshUserData() }
            }
            delay((15 * 60_000L).milliseconds)
        }
    }

    var lockedSource by remember { mutableStateOf<MangaParserSource?>(null) }
    var selectedMangaPair by remember { mutableStateOf<Pair<Manga, MangaParserSource>?>(null) }
    var readerState by remember { mutableStateOf<Triple<Manga, List<MangaChapter>, Int>?>(null) }
    var initialReaderPage by remember { mutableStateOf(0) }

    val currentReader = readerState
    val currentPair = selectedMangaPair
    LaunchedEffect(currentReader != null && currentPair != null) {
        onReadingStateChanged(currentReader != null && currentPair != null)
    }
    when {
        currentReader != null && currentPair != null -> {
            val (manga, allChapters, chapterIndex) = currentReader
            MangaReaderScreen(
                manga = manga,
                chapters = allChapters,
                currentChapterIndex = chapterIndex,
                initialPageIndex = initialReaderPage,
                appSettings = appSettings,
                isFullscreen = isFullscreen,
                userStore = userStore,
                onToggleFullscreen = onToggleFullscreen,
                onSettingsChanged = onSettingsChanged,
                onOpenSettings = {
                    readerState = null
                    selectedMangaPair = null
                    activeTab = AppTab.SETTINGS
                },
                source = currentPair.second,
                service = preloadedService,
                downloadManager = downloadManager,
                onProgressUpdated = { chapter, pageIdx ->
                    // Respect Incognito Mode: do not record history when active
                    if (!appSettings.incognitoMode) {
                        userStore.recordReadingProgress(manga, currentPair.second, chapter, pageIdx)
                        refreshUserData()
                    }
                },
                onSelectChapterIndex = { newIndex ->
                    initialReaderPage = 0
                    readerState = Triple(manga, allChapters, newIndex)
                },
                onBack = {
                    initialReaderPage = 0
                    readerState = null
                },
                panelModelManager = panelModelManager,)
        }

        currentPair != null -> {
            MangaDetailsScreen(
                initialManga = currentPair.first,
                source = currentPair.second,
                service = preloadedService,
                userStore = userStore,
                appSettings = appSettings,
                onSettingsChanged = onSettingsChanged,
                downloadManager = downloadManager,
                onFavoriteToggled = { refreshUserData() },
                onReplaceManga = { replacementManga, replacementSource ->
                    userStore.migrateMangaSource(
                        oldMangaId = currentPair.first.id,
                        newManga = replacementManga,
                        newSource = replacementSource
                    )
                    refreshUserData()
                    selectedMangaPair = replacementManga to replacementSource
                },
                onChapterClick = { loadedManga, allChapters, index, startPage ->
                    initialReaderPage = startPage
                    readerState = Triple(loadedManga, allChapters, index)
                },
                onBack = { selectedMangaPair = null }
            )
        }


        else -> {
            Row(modifier = Modifier.fillMaxSize()) {
                // Sleek Left Navigation Rail (like your screenshot!)
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.height(12.dp))

                    NavigationRailItem(
                        selected = activeTab == AppTab.HISTORY,
                        onClick = {
                            refreshUserData()
                            activeTab = AppTab.HISTORY
                        },
                        icon = { Icon(Icons.Rounded.History, contentDescription = "History") },
                        label = { Text("History") },
                        alwaysShowLabel = false
                    )

                    NavigationRailItem(
                        selected = activeTab == AppTab.FAVORITES, onClick = {
                            refreshUserData()
                            activeTab = AppTab.FAVORITES
                        }, icon = {
                            Icon(
                                if (activeTab == AppTab.FAVORITES) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Favorites"
                            )
                        }, label = { Text("Favorites") }, alwaysShowLabel = false
                    )

                    val unreadFeedCount = remember(favoritesList, historyList) {
                        userStore.getUpdateFeed().size
                    }
                    NavigationRailItem(
                        selected = activeTab == AppTab.UPDATES,
                        onClick = {
                            refreshUserData()
                            activeTab = AppTab.UPDATES
                        },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (unreadFeedCount > 0) {
                                        Badge { Text(if (unreadFeedCount > 99) "99+" else "$unreadFeedCount") }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Notifications, contentDescription = "Updates")
                            }
                        },
                        label = { Text("Updates") },
                        alwaysShowLabel = false
                    )

                    NavigationRailItem(
                        selected = activeTab == AppTab.BROWSE,
                        onClick = { activeTab = AppTab.BROWSE },
                        icon = { Icon(Icons.Rounded.Explore, contentDescription = "Browse") },
                        label = { Text("Browse") },
                        alwaysShowLabel = false
                    )

                    NavigationRailItem(
                        selected = activeTab == AppTab.DOWNLOADS,
                        onClick = { activeTab = AppTab.DOWNLOADS },
                        icon = { Icon(Icons.Rounded.Download, contentDescription = "Downloads") },
                        label = { Text("Downloads") },
                        alwaysShowLabel = false
                    )


                    NavigationRailItem(
                        selected = activeTab == AppTab.STATISTICS,
                        onClick = {
                            refreshUserData()
                            activeTab = AppTab.STATISTICS
                        },
                        icon = { Icon(Icons.Rounded.BarChart, contentDescription = "Statistics") },
                        label = { Text("Stats") },
                        alwaysShowLabel = false
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    // Pinned at the bottom just like the gear icon in your screenshot!
                    NavigationRailItem(
                        selected = activeTab == AppTab.SETTINGS,
                        onClick = { activeTab = AppTab.SETTINGS },
                        icon = { Icon(Icons.Outlined.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") },
                        alwaysShowLabel = false
                    )

                    Spacer(modifier = Modifier.height(12.dp))


                }

                // Right Side: Clean Top Search Bar + Active Screen Content
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Surface(tonalElevation = 1.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = globalSearchQuery,
                                onValueChange = { globalSearchQuery = it },
                                placeholder = { Text("Search manga across sources...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                                        activeTab = AppTab.BROWSE
                                        searchExecutionTick++
                                        true
                                    } else {
                                        false
                                    }
                                })

                            if (appSettings.incognitoMode) {
                                AssistChip(
                                    onClick = { onSettingsChanged(appSettings.copy(incognitoMode = false)) },
                                    label = { Text("Incognito") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.VisibilityOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    })
                            }

                            // Clean 3-Dot Vector Icon Button
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                                }

                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                    modifier = Modifier.width(230.dp)
                                ) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                                contentDescription = null
                                            )
                                        },
                                        text = { Text(if (isFullscreen) "Exit Fullscreen (F11)" else "Fullscreen (F11)") },
                                        onClick = {
                                            onToggleFullscreen()
                                            menuExpanded = false
                                        }
                                    )

                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null) },
                                        text = { Text(if (appSettings.incognitoMode) "Incognito: ON" else "Incognito: OFF") },
                                        onClick = {
                                            onSettingsChanged(appSettings.copy(incognitoMode = !appSettings.incognitoMode))
                                            menuExpanded = false
                                        })
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                if (appSettings.compactGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                                contentDescription = null
                                            )
                                        },
                                        text = { Text(if (appSettings.compactGrid) "Switch to List View" else "Switch to Grid View") },
                                        onClick = {
                                            onSettingsChanged(appSettings.copy(compactGrid = !appSettings.compactGrid))
                                            menuExpanded = false
                                        })
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                                        text = { Text("Clear History") },
                                        onClick = {
                                            userStore.clearHistory()
                                            refreshUserData()
                                            menuExpanded = false
                                        })
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.BugReport, contentDescription = null) },
                                        text = { Text("Send Feedback / Report Bug") },
                                        onClick = {
                                            menuExpanded = false
                                            showFeedbackDialog = true
                                        }
                                    )

                                }
                            }
                        }
                    }

                    updateBannerText?.let { msg ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(text = msg, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    activeTab = AppTab.UPDATES
                                    updateBannerText = null
                                }) {
                                    Text("View")
                                }
                                IconButton(onClick = { updateBannerText = null }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
                                }
                            }
                        }
                    }


                    // Active Tab Screen
                    when (activeTab) {
                        AppTab.HISTORY -> ReadingHistoryScreen(
                            history = historyList,
                            isCompactGrid = appSettings.compactGrid,
                            userStore = userStore,
                            service = preloadedService,

                            downloadManager = downloadManager,
                            onDataChanged = { refreshUserData() },
                            onOpenEntry = { entry ->
                                val manga = entry.manga.toKotatsuManga()
                                val src = runCatching { MangaParserSource.valueOf(entry.manga.sourceName) }.getOrNull()
                                if (manga != null && src != null) {
                                    selectedMangaPair = manga to src
                                }
                            },
                            showSnowCap = appSettings.christmasSnowEnabled)

                        AppTab.FAVORITES -> SavedLibraryScreen(
                            title = "Saved Favorites",
                            emptyMessage = "No favorites yet. Search a manga above and click 'Add to Favorites'!",
                            items = favoritesList,
                            isCompactGrid = appSettings.compactGrid,
                            service = preloadedService,
                            userStore = userStore,
                            downloadManager = downloadManager,
                            isCheckingUpdates = isScanningUpdates,
                            updateStatusText = updateScanStatusText,
                            onCheckUpdates = { triggerManualUpdateScan(favoritesList) },
                            onDataChanged = { refreshUserData() },
                            onOpenManga = { saved ->
                                val manga = saved.toKotatsuManga()
                                val src = runCatching { MangaParserSource.valueOf(saved.sourceName) }.getOrNull()
                                if (manga != null && src != null) {
                                    selectedMangaPair = manga to src
                                }
                            },
                            showSnowCap = appSettings.christmasSnowEnabled)

                        AppTab.BROWSE -> MangaSearchScreen(
                            service = preloadedService,
                            appSettings = appSettings,
                            onSettingsChanged = onSettingsChanged,
                            searchQuery = globalSearchQuery,
                            searchTriggerTick = searchExecutionTick,
                            lockedSource = lockedSource,
                            onLockedSourceChanged = { newSource -> lockedSource = newSource },
                            onMangaClick = { clickedManga, mangaSource ->
                                selectedMangaPair = clickedManga to mangaSource
                            })

                        AppTab.STATISTICS -> StatisticsScreen(
                            favorites = favoritesList,
                            history = historyList,
                            onBackToHistory = { activeTab = AppTab.HISTORY })

                        AppTab.SETTINGS -> SettingsScreen(
                            appSettings = appSettings,
                            userStore = userStore,
                            service = preloadedService,
                            downloadManager = downloadManager,
                            isCheckingUpdates = isScanningUpdates,
                            externalUpdateStatus = updateScanStatusText,
                            onCheckUpdatesNow = { triggerManualUpdateScan() },
                            onSettingsChanged = onSettingsChanged,
                            onDataRestoredOrCleared = { refreshUserData() },
                            panelModelManager = panelModelManager,
                        )


                        AppTab.DOWNLOADS -> DownloadsScreen(
                            downloadManager = downloadManager, userStore = userStore, onOpenMangaById = { mangaId ->
                                val saved = userStore.getFavorites().find { it.id == mangaId } ?: userStore.getHistory()
                                    .find { it.manga.id == mangaId }?.manga
                                val manga = saved?.toKotatsuManga()
                                val src =
                                    saved?.let { runCatching { MangaParserSource.valueOf(it.sourceName) }.getOrNull() }
                                if (manga != null && src != null) {
                                    selectedMangaPair = manga to src
                                }
                            })

                        AppTab.UPDATES -> UpdatesFeedScreen(

                        userStore = userStore,
                        service = preloadedService,
                        appSettings = appSettings,
                        isCheckingFeeds = isScanningUpdates,
                        feedStatusText = updateScanStatusText,
                        onCheckFeeds = { triggerManualUpdateScan() },
                        onSettingsChanged = onSettingsChanged,
                        onDataChanged = { refreshUserData() },
                        onOpenMangaById = { mangaId ->
                            userStore.clearFavoriteNewChapterBadge(mangaId)
                            userStore.removeUpdateFeedItem(mangaId)
                            refreshUserData()
                            val saved = userStore.getFavorites().find { it.id == mangaId }
                                ?: userStore.getHistory().find { it.manga.id == mangaId }?.manga
                            val manga = saved?.toKotatsuManga()
                            val src = saved?.let { runCatching { MangaParserSource.valueOf(it.sourceName) }.getOrNull() }
                            if (manga != null && src != null) {
                                selectedMangaPair = manga to src
                            }
                        }
                    )
                    }
                }
            }
        }

    }
    if (showFeedbackDialog) {
        FeedbackReportDialog(
            appSettings = appSettings,
            onDismiss = { showFeedbackDialog = false }
        )
    }
}

@Composable
fun StatisticsScreen(
    favorites: List<SavedManga>, history: List<ReadingHistoryEntry>, onBackToHistory: () -> Unit
) {
    val totalChaptersRead = remember(history) { history.sumOf { it.readChapterIds.size } }
    val topSources = remember(favorites, history) {
        val counts = mutableMapOf<String, Int>()
        favorites.forEach { counts[it.sourceName] = (counts[it.sourceName] ?: 0) + 1 }
        history.forEach { counts[it.manga.sourceName] = (counts[it.manga.sourceName] ?: 0) + 1 }
        counts.entries.sortedByDescending { it.value }.take(5)
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Reading Statistics", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = onBackToHistory) {
                Text("← Back to History")
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Saved Favorites",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "${favorites.size}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Card(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Series Started",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "${history.size}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold
                    )
                }
            }
            Card(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Chapters Read",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "$totalChaptersRead",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Top Sources", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (topSources.isEmpty()) {
                    Text(
                        "Start reading or favouring manga to see source stats!",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    topSources.forEach { (sourceName, count) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(sourceName, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "$count title(s)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class SettingsSubScreen(
    val title: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    APPEARANCE("Appearance & General", "Dark theme, incognito mode, language, and content filters", Icons.Rounded.Palette),
    READER("Reader & Display", "Reading mode, RTL direction, page fit, background, and HUD", Icons.Rounded.AutoStories),
    TRACKERS("Tracking & Sync", "Kotatsu Sync (Android), AniList, and MangaBaka", Icons.Rounded.Sync),
    SOURCES("Sources & Parsers", "Manage sources, browse catalog, enable all, and auto-updates", Icons.Rounded.Extension),
    UPDATES("Updates & Notifications", "Auto-update schedule, Windows alerts, and manual check", Icons.Rounded.Notifications),
    DOWNLOADS("Downloads & Storage", "Offline folder location, image cache size, and storage cleanup", Icons.Rounded.Folder),
    PERFORMANCE("Performance & Search", "Parallel page preloading and global search scope", Icons.Rounded.Speed),
    NETWORK("Network & Proxy", "HTTP/SOCKS proxy, DNS-over-HTTPS, and image optimization proxy", Icons.Rounded.VpnLock),
    BACKUP("Backup & Data", "Export or restore desktop/Android backups and clear history", Icons.Rounded.Backup),
    ABOUT("About Kotatsu Desktop", "Version info, GitHub repository, system specs, and feedback", Icons.Rounded.Info),
}


@OptIn(DirectParsersAccess::class)
@Composable
fun SettingsScreen(
    appSettings: AppSettings,
    userStore: UserDataStore,
    service: MangaService,
    downloadManager: ChapterDownloadManager,
    panelModelManager: PanelModelManager, // <-- ADD THIS LINE
    isCheckingUpdates: Boolean = false,
    externalUpdateStatus: String? = null,
    onCheckUpdatesNow: () -> Unit = {},
    onSettingsChanged: (AppSettings) -> Unit,
    onDataRestoredOrCleared: () -> Unit
)
{
    var activeSubScreen by remember { mutableStateOf<SettingsSubScreen?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val scrollState = rememberScrollState()
    val settingsScope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val currentScreen = activeSubScreen
        if (currentScreen == null) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Choose a category to configure your desktop experience",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary
            )

            SettingsSubScreen.entries.forEach { screen ->
                Card(
                    onClick = {
                        statusMessage = null
                        activeSubScreen = screen
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = screen.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(screen.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                screen.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open ${screen.title}",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        } else {
            // Sub-screen Header with Back Button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(onClick = {
                    statusMessage = null
                    activeSubScreen = null
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Settings")
                }
                Text(currentScreen.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }

            when (currentScreen) {
                SettingsSubScreen.APPEARANCE -> {
                    var showCustomThemeDialog by remember { mutableStateOf(false) }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("App Theme", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val visibleThemes = AppThemeMode.entries.filter { !it.isSeasonal || isChristmasSeason() }
                                    visibleThemes.forEach { mode ->
                                        FilterChip(
                                            selected = appSettings.appThemeMode == mode.name,
                                            onClick = {
                                                val prev = if (mode == AppThemeMode.CHRISTMAS) appSettings.appThemeMode else appSettings.previousThemeMode
                                                onSettingsChanged(
                                                    appSettings.copy(
                                                        appThemeMode = mode.name,
                                                        previousThemeMode = prev,
                                                        darkTheme = mode != AppThemeMode.LIGHT
                                                    )
                                                )
                                                if (mode == AppThemeMode.CUSTOM) {
                                                    showCustomThemeDialog = true
                                                }
                                            },
                                            label = { Text(mode.label) }
                                        )
                                    }
                                    if (appSettings.appThemeMode == AppThemeMode.CUSTOM.name) {
                                        OutlinedButton(onClick = { showCustomThemeDialog = true }) {
                                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Edit Custom RGB Colors")
                                        }
                                    }
                                }
                                if (showCustomThemeDialog) {
                                    // 0 = Primary Accent, 1 = Secondary Accent, 2 = Background, 3 = Card Surface
                                    var activeTarget by remember { mutableStateOf(0) }

                                    val targetLabels = listOf("Primary Accent", "Secondary", "Background", "Card Surface")
                                    val currentTargetArgb: Long = when (activeTarget) {
                                        0 -> appSettings.customPrimaryColor
                                        1 -> appSettings.customSecondaryColor
                                        2 -> appSettings.customBackgroundColor
                                        else -> appSettings.customCardColor
                                    }

                                    val rVal = ((currentTargetArgb shr 16) and 0xFF).toInt()
                                    val gVal = ((currentTargetArgb shr 8) and 0xFF).toInt()
                                    val bVal = (currentTargetArgb and 0xFF).toInt()

                                    var hexInput by remember(activeTarget, currentTargetArgb) {
                                        mutableStateOf(String.format("#%02X%02X%02X", rVal, gVal, bVal))
                                    }

                                    fun applyColorToActiveTarget(newArgb: Long) {
                                        val updated = when (activeTarget) {
                                            0 -> appSettings.copy(appThemeMode = AppThemeMode.CUSTOM.name, customPrimaryColor = newArgb)
                                            1 -> appSettings.copy(appThemeMode = AppThemeMode.CUSTOM.name, customSecondaryColor = newArgb)
                                            2 -> appSettings.copy(
                                                appThemeMode = AppThemeMode.CUSTOM.name,
                                                customBackgroundColor = newArgb,
                                                darkTheme = Color(newArgb.toInt()).luminance() <= 0.5f
                                            )
                                            else -> appSettings.copy(appThemeMode = AppThemeMode.CUSTOM.name, customCardColor = newArgb)
                                        }
                                        onSettingsChanged(updated)
                                    }

                                    fun updateRgb(r: Int, g: Int, b: Int) {
                                        val argb = (0xFFL shl 24) or ((r.coerceIn(0, 255).toLong()) shl 16) or
                                                ((g.coerceIn(0, 255).toLong()) shl 8) or (b.coerceIn(0, 255).toLong())
                                        applyColorToActiveTarget(argb)
                                    }

                                    val quickPresets = listOf(
                                        "Sky Blue" to 0xFF82B1FF,
                                        "Crimson" to 0xFFFF5A5F,
                                        "Emerald" to 0xFF6BCB9A,
                                        "Sakura" to 0xFFFF80AB,
                                        "Violet" to 0xFFB388FF,
                                        "Amber" to 0xFFFFD54F,
                                        "Slate Dark" to 0xFF10141B,
                                        "Pure Black" to 0xFF000000,
                                        "Warm Paper" to 0xFFF6F2E9,
                                        "Clean White" to 0xFFFFFFFF
                                    )

                                    AlertDialog(
                                        onDismissRequest = { showCustomThemeDialog = false },
                                        title = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                Text("Custom Theme Studio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                            }
                                        },
                                        text = {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                // 1. Choose which part of the UI to edit
                                                Text("Select Color Slot to Edit", style = MaterialTheme.typography.labelLarge)
                                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                                    targetLabels.forEachIndexed { index, label ->
                                                        val slotColor = when (index) {
                                                            0 -> Color(appSettings.customPrimaryColor.toInt())
                                                            1 -> Color(appSettings.customSecondaryColor.toInt())
                                                            2 -> Color(appSettings.customBackgroundColor.toInt())
                                                            else -> Color(appSettings.customCardColor.toInt())
                                                        }
                                                        SegmentedButton(
                                                            selected = activeTarget == index,
                                                            onClick = { activeTarget = index },
                                                            shape = SegmentedButtonDefaults.itemShape(index = index, count = targetLabels.size),
                                                            icon = {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(12.dp)
                                                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                                                        .background(slotColor)
                                                                )
                                                            },
                                                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                                        )
                                                    }
                                                }

                                                // 2. Live Preview Swatch + #HEX Input
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(Color(currentTargetArgb.toInt()))
                                                    )
                                                    OutlinedTextField(
                                                        value = hexInput,
                                                        onValueChange = { raw ->
                                                            hexInput = raw
                                                            val cleaned = raw.trim().removePrefix("#")
                                                            if (cleaned.length == 6) {
                                                                cleaned.toLongOrNull(16)?.let { rgb ->
                                                                    applyColorToActiveTarget(0xFF000000L or rgb)
                                                                }
                                                            }
                                                        },
                                                        label = { Text("Hex Color (#RRGGBB)") },
                                                        singleLine = true,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }

                                                // 3. Red, Green, Blue Sliders
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("Red (R)", style = MaterialTheme.typography.labelMedium, color = Color(0xFFFF6B6B))
                                                        Text("$rVal", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                                    }
                                                    Slider(
                                                        value = rVal.toFloat(),
                                                        onValueChange = { updateRgb(it.toInt(), gVal, bVal) },
                                                        valueRange = 0f..255f,
                                                        colors = SliderDefaults.colors(
                                                            thumbColor = Color(0xFFFF5252),
                                                            activeTrackColor = Color(0xFFFF5252)
                                                        )
                                                    )

                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("Green (G)", style = MaterialTheme.typography.labelMedium, color = Color(0xFF6BCB9A))
                                                        Text("$gVal", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                                    }
                                                    Slider(
                                                        value = gVal.toFloat(),
                                                        onValueChange = { updateRgb(rVal, it.toInt(), bVal) },
                                                        valueRange = 0f..255f,
                                                        colors = SliderDefaults.colors(
                                                            thumbColor = Color(0xFF4CAF50),
                                                            activeTrackColor = Color(0xFF4CAF50)
                                                        )
                                                    )

                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("Blue (B)", style = MaterialTheme.typography.labelMedium, color = Color(0xFF82B1FF))
                                                        Text("$bVal", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                                    }
                                                    Slider(
                                                        value = bVal.toFloat(),
                                                        onValueChange = { updateRgb(rVal, gVal, it.toInt()) },
                                                        valueRange = 0f..255f,
                                                        colors = SliderDefaults.colors(
                                                            thumbColor = Color(0xFF448AFF),
                                                            activeTrackColor = Color(0xFF448AFF)
                                                        )
                                                    )
                                                }

                                                // 4. Quick One-Tap Swatches for the active slot
                                                Text("Quick Swatches", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    quickPresets.forEach { (name, argb) ->
                                                        FilterChip(
                                                            selected = currentTargetArgb == argb,
                                                            onClick = { applyColorToActiveTarget(argb) },
                                                            leadingIcon = {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(12.dp)
                                                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                                                        .background(Color(argb.toInt()))
                                                                )
                                                            },
                                                            label = { Text(name) }
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        confirmButton = {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = {
                                                        onSettingsChanged(
                                                            appSettings.copy(
                                                                appThemeMode = AppThemeMode.CUSTOM.name,
                                                                customPrimaryColor = 0xFF82B1FF,
                                                                customSecondaryColor = 0xFF80CBC4,
                                                                customBackgroundColor = 0xFF10131A,
                                                                customCardColor = 0xFF1B202C,
                                                                darkTheme = true
                                                            )
                                                        )
                                                    }
                                                ) {
                                                    Text("Reset Default")
                                                }
                                                Button(onClick = { showCustomThemeDialog = false }) {
                                                    Text("Done")
                                                }
                                            }
                                        }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Falling Snow Overlay", style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "Show gentle falling snowflakes across library screens (fades out while reading)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Switch(
                                        checked = appSettings.christmasSnowEnabled,
                                        onCheckedChange = { onSettingsChanged(appSettings.copy(christmasSnowEnabled = it)) }
                                    )
                                }
                            }

                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Incognito Mode", style = MaterialTheme.typography.bodyLarge)
                                    Text("Pause reading history tracking while reading chapters", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                Switch(checked = appSettings.incognitoMode, onCheckedChange = { onSettingsChanged(appSettings.copy(incognitoMode = it)) })
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Hide NSFW / Adult Content", style = MaterialTheme.typography.bodyLarge)
                                    Text("Filter out adult sources and NSFW-tagged titles", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                Switch(checked = appSettings.hideNsfw, onCheckedChange = { onSettingsChanged(appSettings.copy(hideNsfw = it)) })
                            }
                            HorizontalDivider()
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Default Source Language", style = MaterialTheme.typography.bodyLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("en" to "English (EN)", "all" to "All Languages", "ja" to "Japanese (JA)", "ko" to "Korean (KO)").forEach { (code, label) ->
                                        FilterChip(
                                            selected = appSettings.defaultLanguage == code,
                                            onClick = { onSettingsChanged(appSettings.copy(defaultLanguage = code)) },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsSubScreen.READER -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("Default Reading Mode", style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ReaderMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = appSettings.defaultReaderModeName == mode.name,
                                        onClick = { onSettingsChanged(appSettings.copy(defaultReaderModeName = mode.name)) },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                            HorizontalDivider()
                            Text("Page Turn Animation", style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PageTransitionStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = appSettings.pageTransitionStyle == style.name,
                                        onClick = { onSettingsChanged(appSettings.copy(pageTransitionStyle = style.name)) },
                                        label = { Text(style.label) }
                                    )
                                }
                            }
                            HorizontalDivider()
                            Text("Panel-by-Panel Detection Models", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            val modelStatuses by panelModelManager.statuses.collectAsState()

                            PanelModelVariant.entries.forEach { variant ->
                                val status = modelStatuses[variant] ?: ModelDownloadStatus.NotInstalled
                                val isActive = appSettings.selectedPanelModel == variant.id

                                Surface(
                                    tonalElevation = 2.dp,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${variant.displayName} (${variant.sizeLabel})",
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = variant.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                            val latestSettings by rememberUpdatedState(appSettings)
                                            when (status) {
                                                is ModelDownloadStatus.NotInstalled, is ModelDownloadStatus.Error -> {
                                                    Button(onClick = {
                                                        settingsScope.launch {
                                                            panelModelManager.downloadModel(variant)
                                                            if (panelModelManager.isInstalled(variant)) {
                                                                onSettingsChanged(latestSettings.copy(selectedPanelModel = variant.id))
                                                            }
                                                        }
                                                    }) {
                                                        Text("Download")
                                                    }
                                                }
                                                is ModelDownloadStatus.Downloading -> {
                                                    Text("${(status.progress * 100).toInt()}%", fontWeight = FontWeight.Bold)
                                                }
                                                is ModelDownloadStatus.Installed -> {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        FilterChip(
                                                            selected = isActive,
                                                            onClick = { onSettingsChanged(appSettings.copy(selectedPanelModel = variant.id)) },
                                                            label = { Text(if (isActive) "Active" else "Use") }
                                                        )
                                                        OutlinedButton(onClick = {
                                                            settingsScope.launch {
                                                                panelModelManager.deleteModel(variant)
                                                                val remaining = panelModelManager.installedVariants().firstOrNull()
                                                                if (isActive && remaining != null) {
                                                                    onSettingsChanged(latestSettings.copy(selectedPanelModel = remaining.id))
                                                                }
                                                            }
                                                        }) {
                                                            Text("Delete", color = MaterialTheme.colorScheme.error)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (status is ModelDownloadStatus.Downloading) {
                                            LinearProgressIndicator(progress = { status.progress }, modifier = Modifier.fillMaxWidth())
                                        }
                                    }
                                }
                            }

                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Right-to-Left (RTL) Spread Direction", style = MaterialTheme.typography.bodyLarge)
                                    Text("Recommended for Japanese manga in Two-Page Spread mode", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                Switch(checked = appSettings.defaultRtl, onCheckedChange = { onSettingsChanged(appSettings.copy(defaultRtl = it)) })
                            }
                            HorizontalDivider()
                            Text("Reader Background Color", style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ReaderBackgroundOption.entries.forEach { bg ->
                                    FilterChip(
                                        selected = appSettings.readerBackgroundName == bg.name,
                                        onClick = { onSettingsChanged(appSettings.copy(readerBackgroundName = bg.name)) },
                                        label = { Text(bg.label) }
                                    )
                                }
                            }
                            HorizontalDivider()
                            Text("Default Page Fit Mode", style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ReaderFitMode.entries.forEach { fit ->
                                    FilterChip(
                                        selected = appSettings.readerFitModeName == fit.name,
                                        onClick = { onSettingsChanged(appSettings.copy(readerFitModeName = fit.name)) },
                                        label = { Text(fit.label) }
                                    )
                                }
                            }
                            HorizontalDivider()
                            Text("Webtoon Panel Spacing", style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0 to "Seamless (0dp)", 8 to "Small Gap (8dp)", 16 to "Large Gap (16dp)").forEach { (gap, label) ->
                                    FilterChip(
                                        selected = appSettings.webtoonPageGapDp == gap,
                                        onClick = { onSettingsChanged(appSettings.copy(webtoonPageGapDp = gap)) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            HorizontalDivider()
                            Text("HUD Auto-Hide Timer", style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1500L to "1.5s", 2500L to "2.5s", 5000L to "5.0s", 0L to "Never").forEach { (ms, label) ->
                                    FilterChip(
                                        selected = appSettings.hudAutoHideMillis == ms,
                                        onClick = { onSettingsChanged(appSettings.copy(hudAutoHideMillis = ms)) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Subtle Corner Page Counter", style = MaterialTheme.typography.bodyLarge)
                                Switch(
                                    checked = appSettings.showCornerPageCounter,
                                    onCheckedChange = { onSettingsChanged(appSettings.copy(showCornerPageCounter = it)) }
                                )
                            }
                        }
                    }
                }

                SettingsSubScreen.TRACKERS -> {
                    var syncServerInput by remember(appSettings.kotatsuSyncServerUrl) {
                        mutableStateOf(appSettings.kotatsuSyncServerUrl)
                    }
                    var syncEmailInput by remember(appSettings.kotatsuSyncEmail) {
                        mutableStateOf(appSettings.kotatsuSyncEmail)
                    }
                    var syncPasswordInput by remember { mutableStateOf("") }
                    var isSyncBusy by remember { mutableStateOf(false) }
                    val isKotatsuSignedIn = appSettings.kotatsuSyncToken.isNotBlank()

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Kotatsu Synchronization",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isKotatsuSignedIn) {
                                            "Signed in as ${appSettings.kotatsuSyncEmail.ifBlank { "Account" }}"
                                        } else {
                                            "Sync Favorites, Categories & Reading History with Kotatsu-Redo on Android"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isKotatsuSignedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                    )
                                }
                                if (isKotatsuSignedIn) {
                                    Switch(
                                        checked = appSettings.kotatsuSyncEnabled,
                                        onCheckedChange = { enabled ->
                                            onSettingsChanged(appSettings.copy(kotatsuSyncEnabled = enabled))
                                        }
                                    )
                                }
                            }

                            HorizontalDivider()

                            Text(
                                text = "Sync Server Preset",
                                style = MaterialTheme.typography.labelLarge
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "https://sync.kotatsuredo.app" to "Kotatsu-Redo (Default)",
                                    "https://kotatsu.cringe-studios.com" to "Kotatsu-Redo(cringe-studio)",
                                    "https://shirizu.org" to "shirizu.org"
                                ).forEach { (presetUrl, label) ->
                                    FilterChip(
                                        selected = syncServerInput.trim().trimEnd('/').equals(presetUrl, ignoreCase = true),
                                        onClick = { syncServerInput = presetUrl },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = syncServerInput,
                                onValueChange = { syncServerInput = it },
                                label = { Text("Server Address (or Self-Hosted URL)") },
                                placeholder = { Text("https://sync.kotatsuredo.app") },
                                singleLine = true,
                                enabled = !isKotatsuSignedIn,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (!isKotatsuSignedIn) {
                                OutlinedTextField(
                                    value = syncEmailInput,
                                    onValueChange = { syncEmailInput = it },
                                    label = { Text("Email") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = syncPasswordInput,
                                    onValueChange = { syncPasswordInput = it },
                                    label = { Text("Password") },
                                    singleLine = true,
                                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    enabled = syncEmailInput.isNotBlank() && syncPasswordInput.isNotBlank() && !isSyncBusy,
                                    onClick = {
                                        isSyncBusy = true
                                        statusMessage = "Signing in to Kotatsu Sync..."
                                        settingsScope.launch {
                                            val cleanUrl = syncServerInput.trim().ifBlank { "https://kotatsuredo.app" }
                                            KotatsuSyncClient.authenticate(
                                                serverUrl = cleanUrl,
                                                email = syncEmailInput.trim(),
                                                password = syncPasswordInput
                                            ).onSuccess { token ->
                                                val updated = appSettings.copy(
                                                    kotatsuSyncEnabled = true,
                                                    kotatsuSyncServerUrl = cleanUrl,
                                                    kotatsuSyncEmail = syncEmailInput.trim(),
                                                    kotatsuSyncToken = token
                                                )
                                                onSettingsChanged(updated)
                                                syncPasswordInput = ""

                                                KotatsuSyncClient.syncAll(
                                                    appSettings = updated,
                                                    userStore = userStore,
                                                    onSettingsUpdated = onSettingsChanged
                                                ).onSuccess { summary ->
                                                    onDataRestoredOrCleared()
                                                    statusMessage =
                                                        "Signed in & synced! (${summary.favoritesSynced} favorites, ${summary.historySynced} history)"
                                                }.onFailure { syncErr ->
                                                    statusMessage = "Signed in, but initial sync failed: ${syncErr.message}"
                                                }
                                            }.onFailure { err ->
                                                statusMessage = err.message ?: "Kotatsu Sync login failed"
                                            }
                                            isSyncBusy = false
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isSyncBusy) "Connecting..." else "Sign In & Sync")
                                }
                            } else {
                                val lastSyncedText = remember(appSettings.lastKotatsuSyncMillis) {
                                    if (appSettings.lastKotatsuSyncMillis <= 0L) "Never"
                                    else {
                                        val instant = java.time.Instant.ofEpochMilli(appSettings.lastKotatsuSyncMillis)
                                        java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm")
                                            .withZone(java.time.ZoneId.systemDefault())
                                            .format(instant)
                                    }
                                }
                                Text(
                                    text = "Last synced: $lastSyncedText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                statusMessage?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Auto-Sync Interval", style = MaterialTheme.typography.bodyMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(1 to "Every 1h", 3 to "Every 3h", 6 to "Every 6h", 12 to "Every 12h", 24 to "Daily").forEach { (hrs, label) ->
                                            FilterChip(
                                                selected = appSettings.kotatsuSyncIntervalHours == hrs,
                                                onClick = {
                                                    onSettingsChanged(appSettings.copy(kotatsuSyncIntervalHours = hrs))
                                                },
                                                label = { Text(label) }
                                            )
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        enabled = !isSyncBusy,
                                        onClick = {
                                            isSyncBusy = true
                                            statusMessage = "Syncing with ${appSettings.kotatsuSyncServerUrl}..."
                                            settingsScope.launch {
                                                KotatsuSyncClient.syncAll(
                                                    appSettings = appSettings,
                                                    userStore = userStore,
                                                    onSettingsUpdated = onSettingsChanged
                                                ).onSuccess { summary ->
                                                    onDataRestoredOrCleared()
                                                    statusMessage =
                                                        "Sync complete! ${summary.favoritesSynced} favorites, ${summary.categoriesSynced} categories, ${summary.historySynced} history."
                                                }.onFailure { err ->
                                                    statusMessage = err.message ?: "Sync failed"
                                                }
                                                isSyncBusy = false
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isSyncBusy) "Syncing..." else "Sync Now")
                                    }
                                    OutlinedButton(
                                        enabled = !isSyncBusy,
                                        onClick = {
                                            onSettingsChanged(
                                                appSettings.copy(
                                                    kotatsuSyncEnabled = false,
                                                    kotatsuSyncToken = ""
                                                )
                                            )
                                            statusMessage = "Signed out of Kotatsu Sync."
                                        }
                                    ) {
                                        Text("Sign Out", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    var anilistInput by remember(appSettings.anilistAccessToken) { mutableStateOf(appSettings.anilistAccessToken) }
                    var mangabakaInput by remember(appSettings.mangabakaAccessToken) { mutableStateOf(appSettings.mangabakaAccessToken) }
                    var isVerifying by remember { mutableStateOf(false) }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("AniList Tracker", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                OutlinedButton(onClick = {
                                    openUrlCrossPlatform("anilist.co/api/v2/oauth/authorize?client_id=58848&response_type=token")
                                }) {
                                    Text("Get AniList Token")
                                }
                            }
                            OutlinedTextField(
                                value = anilistInput,
                                onValueChange = { anilistInput = it },
                                label = { Text("AniList Access Token") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                enabled = anilistInput.isNotBlank() && !isVerifying,
                                onClick = {
                                    isVerifying = true
                                    settingsScope.launch {
                                        TrackerSyncService.verifyAniListToken(anilistInput)
                                            .onSuccess { username ->
                                                onSettingsChanged(appSettings.copy(anilistAccessToken = anilistInput.trim()))
                                                statusMessage = "Connected to AniList as $username!"
                                            }
                                            .onFailure { statusMessage = "AniList error: ${it.message}" }
                                        isVerifying = false
                                    }
                                }
                            ) {
                                Text("Save & Verify AniList")
                            }
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("MangaBaka Tracker", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                OutlinedButton(onClick = {
                                    openUrlCrossPlatform("https://mangabaka.org")
                                }) {
                                    Text("Get MangaBaka Token")
                                }
                            }
                            OutlinedTextField(
                                value = mangabakaInput,
                                onValueChange = { mangabakaInput = it },
                                label = { Text("MangaBaka Personal Access Token") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                enabled = mangabakaInput.isNotBlank() && !isVerifying,
                                onClick = {
                                    isVerifying = true
                                    settingsScope.launch {
                                        TrackerSyncService.verifyMangaBakaToken(mangabakaInput)
                                            .onSuccess { msg ->
                                                onSettingsChanged(appSettings.copy(mangabakaAccessToken = mangabakaInput.trim()))
                                                statusMessage = msg
                                            }
                                            .onFailure { statusMessage = "MangaBaka error: ${it.message}" }
                                        isVerifying = false
                                    }
                                }
                            ) {
                                Text("Save & Verify MangaBaka")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !isVerifying,
                                onClick = {
                                    isVerifying = true
                                    statusMessage = "Waiting for MangaBaka browser authorization..."
                                    settingsScope.launch {
                                        TrackerSyncService.loginMangaBakaOAuth { url ->
                                            openUrlCrossPlatform(url)
                                        }.onSuccess { bundle ->
                                            onSettingsChanged(
                                                appSettings.copy(
                                                    mangabakaAccessToken = bundle.accessToken,
                                                    mangabakaRefreshToken = bundle.refreshToken,
                                                    mangabakaExpiresAt = bundle.expiresAt
                                                )
                                            )
                                            statusMessage = "Connected to MangaBaka via OAuth!"
                                        }.onFailure {
                                            statusMessage = "MangaBaka OAuth error: ${it.message}"
                                        }
                                        isVerifying = false
                                    }
                                }
                            ) {
                                Text("Login with MangaBaka")
                            }


                            OutlinedButton(
                                enabled = mangabakaInput.isNotBlank() && !isVerifying,
                                onClick = {
                                    isVerifying = true
                                    settingsScope.launch {
                                        TrackerSyncService.verifyMangaBakaToken(mangabakaInput)
                                            .onSuccess { msg ->
                                                onSettingsChanged(appSettings.copy(mangabakaAccessToken = mangabakaInput.trim()))
                                                statusMessage = msg
                                            }
                                            .onFailure { statusMessage = "MangaBaka error: ${it.message}" }
                                        isVerifying = false
                                    }
                                }
                            ) {
                                Text("Verify Saved Token")
                            }
                        }

                    }
                }

                SettingsSubScreen.SOURCES -> {
                    var activeSourceSubPage by remember { mutableStateOf<Int?>(null) } // null = Overview, 1 = Manage Sources, 2 = Sources Catalog
                    var sourceSearchQuery by remember { mutableStateOf("") }
                    var catalogLangFilter by remember { mutableStateOf("all") }
                    var catalogTypeFilter by remember { mutableStateOf("ALL") } // ALL, MANGA, COMICS, MANHWA, MANHUA, NSFW
                    var isUpdatingParsers by remember { mutableStateOf(false) }

                    val allSources = remember {
                        MangaParserSource.entries.sortedBy { it.title }
                    }
                    val enabledSources = remember(appSettings.enableAllSources, appSettings.disabledSourceNames) {
                        if (appSettings.enableAllSources) allSources
                        else allSources.filter { it.name !in appSettings.disabledSourceNames }
                    }

                    if (activeSourceSubPage == null) {
                        // --- COMPACT OVERVIEW SCREEN ---
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Parser & Source Updates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            "Installed parser version: ${appSettings.installedParserVersion}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Button(
                                        enabled = !isUpdatingParsers,
                                        onClick = {
                                            isUpdatingParsers = true
                                            statusMessage = "Checking for new & repaired manga sources..."
                                            settingsScope.launch {
                                                ParserAutoUpdater.checkAndDownloadParserUpdate(appSettings.installedParserVersion)
                                                    .onSuccess { res ->
                                                        onSettingsChanged(
                                                            appSettings.copy(
                                                                lastParserCheckMillis = System.currentTimeMillis(),
                                                                installedParserVersion = res.latestVersion
                                                            )
                                                        )
                                                        statusMessage = res.message
                                                    }
                                                    .onFailure { err ->
                                                        statusMessage = "Parser update check failed: ${err.message}"
                                                    }
                                                isUpdatingParsers = false
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isUpdatingParsers) "Checking..." else "Update / Repair")
                                    }
                                }

                                HorizontalDivider()

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Enable All Manga Sources", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            if (appSettings.enableAllSources) "All ${allSources.size} sources are active in global search"
                                            else "${enabledSources.size} of ${allSources.size} sources enabled",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Switch(
                                        checked = appSettings.enableAllSources,
                                        onCheckedChange = { enableAll ->
                                            onSettingsChanged(appSettings.copy(enableAllSources = enableAll))
                                        }
                                    )
                                }
                            }
                        }

                        // Sub-screen Entry 1: Manage Sources
                        Card(
                            onClick = {
                                sourceSearchQuery = ""
                                catalogTypeFilter = "ALL"
                                activeSourceSubPage = 1
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Manage Sources", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${enabledSources.size} active sources • Enable or disable individual sites",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            }
                        }

                        // Sub-screen Entry 2: Sources Catalog
                        Card(
                            onClick = {
                                sourceSearchQuery = ""
                                catalogTypeFilter = "ALL"
                                catalogLangFilter = "all"
                                activeSourceSubPage = 2
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Explore, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Sources Catalog", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Browse all ${allSources.size} sources by Manga, Comics, Manhwa, Manhua & NSFW",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    } else {
// --- DEDICATED SUB-SCREEN: MANAGE SOURCES (1) OR SOURCES CATALOG (2) ---
                        val isCatalog = activeSourceSubPage == 2
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(onClick = { activeSourceSubPage = null }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sources & Parsers")
                            }
                            Text(
                                text = if (isCatalog) "Sources Catalog (${allSources.size})" else "Manage Sources (${enabledSources.size})",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedTextField(
                            value = sourceSearchQuery,
                            onValueChange = { sourceSearchQuery = it },
                            placeholder = { Text("Search sources by name or language...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
// Type Filter Chips: All, Manga, Comics, Manhwa, Manhua, NSFW
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                Text("Type:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                            }
                            val types = listOf(
                                "ALL" to "All",
                                "MANGA" to "Manga",
                                "COMICS" to "Comics",
                                "MANHWA" to "Manhwa",
                                "MANHUA" to "Manhua",
                                "NSFW" to "NSFW"
                            )
                            items(types) { (key, label) ->
                                FilterChip(
                                    selected = catalogTypeFilter == key,
                                    onClick = { catalogTypeFilter = key },
                                    label = { Text(label) }
                                )
                            }
                        }
                        if (isCatalog) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Lang:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                                listOf("all" to "All", "en" to "EN", "ja" to "JA", "ko" to "KO", "zh" to "ZH").forEach { (code, label) ->
                                    FilterChip(
                                        selected = catalogLangFilter == code,
                                        onClick = { catalogLangFilter = code },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                        val baseList = if (isCatalog) allSources else enabledSources
                        val filteredList = remember(baseList, sourceSearchQuery, catalogLangFilter, catalogTypeFilter, isCatalog, appSettings.hideNsfw) {
                            baseList.filter { src ->
                                val matchesSearch = sourceSearchQuery.isBlank() ||
                                        src.title.contains(sourceSearchQuery, ignoreCase = true) ||
                                        src.name.contains(sourceSearchQuery, ignoreCase = true) ||
                                        src.locale.contains(sourceSearchQuery, ignoreCase = true)
                                val matchesLang = !isCatalog || catalogLangFilter == "all" ||
                                        src.locale.equals(catalogLangFilter, ignoreCase = true)
                                val isNsfwSource = src.contentType.name == "HENTAI"
                                val matchesType = when (catalogTypeFilter) {
                                    "ALL" -> true
                                    "NSFW" -> isNsfwSource
                                    "MANGA" -> src.contentType.name == "MANGA"
                                    "COMICS" -> src.contentType.name == "COMICS"
                                    "MANHWA" -> src.locale.equals("ko", ignoreCase = true) ||
                                            src.title.contains("manhwa", ignoreCase = true) ||
                                            src.title.contains("webtoon", ignoreCase = true) ||
                                            src.title.contains("toon", ignoreCase = true)
                                    "MANHUA" -> src.locale.equals("zh", ignoreCase = true) ||
                                            src.title.contains("manhua", ignoreCase = true)
                                    else -> true
                                }
                                val respectsGlobalNsfw = (catalogTypeFilter == "NSFW") || !appSettings.hideNsfw || !isNsfwSource
                                matchesSearch && matchesLang && matchesType && respectsGlobalNsfw
                            }.take(100)
                        }
                        if (filteredList.isEmpty()) {
                            Text("No matching sources found.", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                filteredList.chunked(2).forEach { rowSources ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowSources.forEach { src ->
                                            val isEnabled = appSettings.enableAllSources || (src.name !in appSettings.disabledSourceNames)
                                            Surface(
                                                tonalElevation = 2.dp,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                        Text(
                                                            text = src.title,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        val tagLabel = when {
                                                            src.contentType.name == "HENTAI" -> "NSFW"
                                                            src.locale.equals("ko", ignoreCase = true) -> "MANHWA"
                                                            src.locale.equals("zh", ignoreCase = true) -> "MANHUA"
                                                            else -> src.contentType.name
                                                        }
                                                        Text(
                                                            text = "${src.locale.ifBlank { "MULTI" }.uppercase()} • $tagLabel",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.secondary
                                                        )
                                                    }
                                                    Switch(
                                                        checked = isEnabled,
                                                        onCheckedChange = { checked ->
                                                            val updatedDisabled = if (checked) {
                                                                appSettings.disabledSourceNames - src.name
                                                            } else {
                                                                appSettings.disabledSourceNames + src.name
                                                            }
                                                            onSettingsChanged(
                                                                appSettings.copy(
                                                                    enableAllSources = false,
                                                                    disabledSourceNames = updatedDisabled
                                                                )
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        if (rowSources.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                SettingsSubScreen.UPDATES -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Automatic Background Update Check", style = MaterialTheme.typography.bodyLarge)
                                    Text("Periodically scan your Favorites for newly released chapters", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                Switch(
                                    checked = appSettings.autoCheckUpdatesEnabled,
                                    onCheckedChange = { onSettingsChanged(appSettings.copy(autoCheckUpdatesEnabled = it)) }
                                )
                            }
                            HorizontalDivider()
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Check Interval", style = MaterialTheme.typography.bodyLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(1 to "Every 1h", 3 to "Every 3h", 6 to "Every 6h", 12 to "Every 12h", 24 to "Daily").forEach { (hrs, label) ->
                                        FilterChip(
                                            selected = appSettings.updateCheckIntervalHours == hrs,
                                            onClick = { onSettingsChanged(appSettings.copy(updateCheckIntervalHours = hrs)) },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Windows System Tray Notifications", style = MaterialTheme.typography.bodyLarge)
                                    Text("Show a Windows desktop notification when new chapters arrive", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                Switch(
                                    checked = appSettings.notifyOnNewChapters,
                                    onCheckedChange = { onSettingsChanged(appSettings.copy(notifyOnNewChapters = it)) }
                                )
                            }
                            HorizontalDivider()
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    enabled = !isCheckingUpdates,
                                    onClick = { onCheckUpdatesNow() }
                                ) {
                                    Text(if (isCheckingUpdates) "Checking..." else "Check for Updates Now")
                                }

                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Check All Titles (Favorites & History)", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        if (appSettings.notifyAllTitles) "Scans every manga in both Favorites and Reading History"
                                        else "Only scans titles with notifications enabled",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Switch(
                                    checked = appSettings.notifyAllTitles,
                                    onCheckedChange = { onSettingsChanged(appSettings.copy(notifyAllTitles = it)) }
                                )
                            }

                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Keep Running in System Tray on Close", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        "Minimizes to the tray when closed so chapter & app update checks continue in the background",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Switch(
                                    checked = appSettings.runInBackgroundTray,
                                    onCheckedChange = { onSettingsChanged(appSettings.copy(runInBackgroundTray = it)) }
                                )
                            }

                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Start Minimized in Tray on Boot", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        "Automatically starts Kotatsu Desktop silently in the background when you log in",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Switch(
                                    checked = appSettings.launchOnStartupMinimized,
                                    onCheckedChange = { enabled ->
                                        StartupManager.setAutoStartEnabled(enabled)
                                            .onSuccess { msg -> statusMessage = msg }
                                            .onFailure { err -> statusMessage = "Startup error: ${err.message}" }
                                        onSettingsChanged(
                                            appSettings.copy(
                                                launchOnStartupMinimized = enabled,
                                                runInBackgroundTray = if (enabled) true else appSettings.runInBackgroundTray
                                            )
                                        )
                                    }
                                )
                            }


                        }
                    }
                }
                SettingsSubScreen.PERFORMANCE -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("Smart Preload & Data Saver", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Data Saver Mode", style = MaterialTheme.typography.bodyLarge)
                                    Text("Caps resolution to 1080p, limits preloading to 2 pages, and reduces bandwidth", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                Switch(
                                    checked = appSettings.dataSaverEnabled,
                                    onCheckedChange = { onSettingsChanged(appSettings.copy(dataSaverEnabled = it)) }
                                )
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Reduce Off-Screen Pages Quality", style = MaterialTheme.typography.bodyLarge)
                                    Text("Preloads upcoming pages at lower resolution to cut RAM usage by ~65%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                Switch(
                                    checked = appSettings.reduceOffscreenQuality,
                                    onCheckedChange = { onSettingsChanged(appSettings.copy(reduceOffscreenQuality = it)) }
                                )
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("32-Bit True Color Mode (ARGB_8888)", style = MaterialTheme.typography.bodyLarge)
                                    Text("Disable to use 16-bit RGB_565 decoding for half the memory footprint", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                Switch(
                                    checked = appSettings.trueColor32Bit,
                                    onCheckedChange = { onSettingsChanged(appSettings.copy(trueColor32Bit = it)) }
                                )
                            }
                            HorizontalDivider()
                            Text("Background Page Preloading", style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0 to "Off", 3 to "3 Pages", 5 to "5 Pages", 10 to "10 Pages", -1 to "All Chapter Pages").forEach { (count, label) ->
                                    FilterChip(
                                        selected = appSettings.preloadPagesCount == count,
                                        onClick = { onSettingsChanged(appSettings.copy(preloadPagesCount = count)) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            HorizontalDivider()
                            Text("Global Search Scope (Max Sources Scanned)", style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(30, 60, 100, 150).forEach { count ->
                                    FilterChip(
                                        selected = appSettings.maxSearchSources == count,
                                        onClick = { onSettingsChanged(appSettings.copy(maxSearchSources = count)) },
                                        label = { Text("$count Sources") }
                                    )
                                }
                            }
                        }
                    }
                }
                SettingsSubScreen.NETWORK -> {
                    var proxyHostInput by remember(appSettings.proxyHost) { mutableStateOf(appSettings.proxyHost) }
                    var proxyPortInput by remember(appSettings.proxyPort) { mutableStateOf(appSettings.proxyPort.toString()) }
                    var cfCookieInput by remember(appSettings.mangadexClearanceCookie) { mutableStateOf(appSettings.mangadexClearanceCookie) }
                    var customImgProxyInput by remember(appSettings.customImageProxyUrl) { mutableStateOf(appSettings.customImageProxyUrl) }
                    var showAdvancedCookie by remember { mutableStateOf(appSettings.mangadexClearanceCookie.isNotBlank()) }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            // 1. DNS-over-HTTPS (DoH)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("DNS-over-HTTPS (DoH)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "Encrypts DNS queries to bypass ISP domain blocks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(
                                        "DISABLED" to "Disabled",
                                        "CLOUDFLARE" to "Cloudflare (1.1.1.1)",
                                        "GOOGLE" to "Google (8.8.8.8)",
                                        "AD GUARD" to "AdGuard",
                                        "ZEROMS" to "0ms"
                                    ).forEach { (id, label) ->
                                        FilterChip(
                                            selected = appSettings.dohProvider == id,
                                            onClick = { onSettingsChanged(appSettings.copy(dohProvider = id)) },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                            }

                            HorizontalDivider()

                            // 2. Image Optimization Proxy
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Image Optimization Proxy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "Compresses and caches chapter pages via a CDN proxy",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(
                                        "DISABLED" to "Disabled",
                                        "WSRV_NL" to "wsrv.nl (Cloudflare CDN)",
                                        "CUSTOM" to "Custom Proxy"
                                    ).forEach { (id, label) ->
                                        FilterChip(
                                            selected = appSettings.imageProxyMode == id,
                                            onClick = { onSettingsChanged(appSettings.copy(imageProxyMode = id)) },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                                if (appSettings.imageProxyMode == "CUSTOM") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = customImgProxyInput,
                                            onValueChange = { customImgProxyInput = it },
                                            label = { Text("Custom Image Proxy Base URL") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(onClick = {
                                            onSettingsChanged(appSettings.copy(customImageProxyUrl = customImgProxyInput.trim()))
                                            statusMessage = "Custom image proxy saved!"
                                        }) {
                                            Text("Save")
                                        }
                                    }
                                }
                            }

                            HorizontalDivider()

                            // 3. Custom HTTP / SOCKS Proxy (Compact Collapsible)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Custom HTTP / SOCKS Proxy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            if (appSettings.proxyEnabled) "${appSettings.proxyType}://${appSettings.proxyHost}:${appSettings.proxyPort}"
                                            else "Off • Direct connection",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Switch(
                                        checked = appSettings.proxyEnabled,
                                        onCheckedChange = { onSettingsChanged(appSettings.copy(proxyEnabled = it)) }
                                    )
                                }

                                if (appSettings.proxyEnabled) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf("SOCKS", "HTTP").forEach { type ->
                                            FilterChip(
                                                selected = appSettings.proxyType.equals(type, ignoreCase = true),
                                                onClick = { onSettingsChanged(appSettings.copy(proxyType = type)) },
                                                label = { Text(type) }
                                            )
                                        }
                                        OutlinedTextField(
                                            value = proxyHostInput,
                                            onValueChange = { proxyHostInput = it },
                                            label = { Text("Host") },
                                            singleLine = true,
                                            modifier = Modifier.weight(2f)
                                        )
                                        OutlinedTextField(
                                            value = proxyPortInput,
                                            onValueChange = { proxyPortInput = it },
                                            label = { Text("Port") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(onClick = {
                                            val parsedPort = proxyPortInput.trim().toIntOrNull() ?: appSettings.proxyPort
                                            onSettingsChanged(
                                                appSettings.copy(
                                                    proxyHost = proxyHostInput.trim(),
                                                    proxyPort = parsedPort
                                                )
                                            )
                                            statusMessage = "Proxy settings saved!"
                                        }) {
                                            Text("Save")
                                        }
                                    }
                                }
                            }

                            HorizontalDivider()

                            // 4. Optional Clearance Cookie (Collapsed by default)
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { showAdvancedCookie = !showAdvancedCookie },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Advanced Clearance Cookie", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Icon(
                                    if (showAdvancedCookie) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null
                                )
                            }
                            if (showAdvancedCookie) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = cfCookieInput,
                                        onValueChange = { cfCookieInput = it },
                                        label = { Text("cf_clearance Cookie (Optional)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(onClick = {
                                        onSettingsChanged(appSettings.copy(mangadexClearanceCookie = cfCookieInput.trim()))
                                        statusMessage = "Clearance cookie saved!"
                                    }) {
                                        Text("Save")
                                    }
                                }
                            }
                        }
                    }
                }
                SettingsSubScreen.BACKUP -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("Automatic Periodic Backups", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Enable Periodic Auto-Backup", style = MaterialTheme.typography.bodyLarge)
                                    Text("Saves rolling JSON backups to ${userStore.getPeriodicBackupDir().absolutePath}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                Switch(
                                    checked = appSettings.periodicBackupEnabled,
                                    onCheckedChange = { onSettingsChanged(appSettings.copy(periodicBackupEnabled = it)) }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(12 to "Every 12h", 24 to "Daily", 72 to "Every 3 Days", 168 to "Weekly").forEach { (hrs, label) ->
                                    FilterChip(
                                        selected = appSettings.periodicBackupIntervalHours == hrs,
                                        onClick = { onSettingsChanged(appSettings.copy(periodicBackupIntervalHours = hrs)) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = {
                                    val savedFile = userStore.createRollingBackup(appSettings.periodicBackupKeepCount)
                                    onSettingsChanged(appSettings.copy(lastPeriodicBackupMillis = System.currentTimeMillis()))
                                    statusMessage = "Periodic backup created: ${savedFile.name}"
                                }) {
                                    Text("Run Auto-Backup Now")
                                }
                                OutlinedButton(onClick = { openFolderCrossPlatform(userStore.getPeriodicBackupDir()) }) {
                                    Text("Open Backups Folder")
                                }
                            }
                            HorizontalDivider()
                            Text("Manual Export & Import", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = {
                                    val file = pickBackupFile(isSave = true)
                                    if (file != null) {
                                        runCatching { userStore.exportBackupTo(file) }
                                            .onSuccess { statusMessage = "Backup exported to ${file.absolutePath}" }
                                            .onFailure { statusMessage = "Export failed: ${it.message}" }
                                    }
                                }) {
                                    Text("Export Desktop Backup (.json)")
                                }
                                OutlinedButton(onClick = {
                                    val file = pickBackupFile(isSave = false, titleOverride = "Select Desktop (.json) or Android (.bk.zip) Backup")
                                    if (file != null) {
                                        val res = if (file.name.endsWith(".zip", ignoreCase = true)) {
                                            runCatching { userStore.importKotatsuAndroidZip(file) }
                                        } else {
                                            runCatching { userStore.importBackupFrom(file) }
                                        }
                                        res.onSuccess { (favCount, histCount) ->
                                            onDataRestoredOrCleared()
                                            statusMessage = "Imported $favCount favorites and $histCount history entries!"
                                        }.onFailure { statusMessage = "Import failed: ${it.message}" }
                                    }
                                }) {
                                    Text("Import Backup (.json / .bk.zip)")
                                }
                            }
                            HorizontalDivider()
                            OutlinedButton(onClick = {
                                userStore.clearHistory()
                                onDataRestoredOrCleared()
                                statusMessage = "Reading history cleared."
                            }) {
                                Text("Clear Reading History")
                            }
                        }
                    }
                }

                SettingsSubScreen.DOWNLOADS -> {
                    var cacheRefreshTick by remember { mutableStateOf(0) }
                    val appRootDir = remember { File(System.getProperty("user.home"), ".kotatsu-desktop") }
                    val downloadsDir = downloadManager.defaultDownloadsDir
                    val imageCacheDir = remember { File(appRootDir, "image_cache") }

                    fun folderSizeMb(dir: File): String {
                        if (!dir.exists()) return "0.0 MB"
                        val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                        return String.format("%.1f MB", bytes / (1024.0 * 1024.0))
                    }

                    val downloadsSize = remember(cacheRefreshTick) { folderSizeMb(downloadsDir) }
                    val cacheSize = remember(cacheRefreshTick) { folderSizeMb(imageCacheDir) }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("Offline Chapters Folder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = downloadsDir.absolutePath,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Downloaded Manga Size: $downloadsSize", style = MaterialTheme.typography.bodyLarge)
                                OutlinedButton(
                                    onClick = { openFolderCrossPlatform(downloadsDir) }
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Folder")
                                }


                            }

                            HorizontalDivider()

                            Text("Image & Page Disk Cache", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Caches recently viewed covers and manga pages (up to 512 MB) for fast loading.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Current Cache Usage: $cacheSize", style = MaterialTheme.typography.bodyLarge)
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            imageCacheDir.deleteRecursively()
                                            imageCacheDir.mkdirs()
                                        }
                                        cacheRefreshTick++
                                        statusMessage = "Image disk cache cleared!"
                                    }
                                ) {
                                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Clear Image Cache")
                                }
                            }
                        }
                    }
                }



                SettingsSubScreen.ABOUT -> {
                    var showAboutFeedback by remember { mutableStateOf(false) }
                    var isCheckingAppUpdate by remember { mutableStateOf(false) }
                    var appUpdateStatusMessage by remember { mutableStateOf<String?>(null) }
                    var manualUpdateRelease by remember { mutableStateOf<AppReleaseInfo?>(null) }
                    val aboutIcon = rememberIcoPainter("app_icon.ico")

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                if (aboutIcon != null) {
                                    Image(
                                        painter = aboutIcon,
                                        contentDescription = "Kotatsu Desktop",
                                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                                    )
                                }
                                Column {
                                    Text("Kotatsu Desktop", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Version ${AppUpdateChecker.CURRENT_VERSION} • Kotlin Multiplatform & Compose Desktop",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            HorizontalDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Check for App Updates on Startup", style = MaterialTheme.typography.bodyLarge)
                                Switch(
                                    checked = appSettings.checkAppUpdatesOnStartup,
                                    onCheckedChange = { onSettingsChanged(appSettings.copy(checkAppUpdatesOnStartup = it)) }
                                )
                            }

                            HorizontalDivider()

                            Text(
                                "A fast, native desktop manga reader powered by kotatsu-parsers-redo with multi-source search, offline downloads, Android .bk.zip migration, and customizable reading modes.",
                                style = MaterialTheme.typography.bodyMedium
                            )

                            Surface(
                                tonalElevation = 2.dp,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Environment Details", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text("OS: ${System.getProperty("os.name")} (${System.getProperty("os.arch")})", style = MaterialTheme.typography.bodySmall)
                                    Text("Java Runtime: ${System.getProperty("java.version")}", style = MaterialTheme.typography.bodySmall)
                                    Text("Data Directory: ${userStore.getStoragePath()}", style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = {
                                        openUrlCrossPlatform("https://github.com")
                                    }
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("GitHub Repository")
                                }

                                OutlinedButton(
                                    enabled = !isCheckingAppUpdate,
                                    onClick = {
                                        isCheckingAppUpdate = true
                                        appUpdateStatusMessage = null
                                        settingsScope.launch {
                                            AppUpdateChecker.checkForUpdate()
                                                .onSuccess { update ->
                                                    if (update != null) {
                                                        manualUpdateRelease = update
                                                        appUpdateStatusMessage = "Update ${update.versionTag} available!"
                                                    } else {
                                                        appUpdateStatusMessage = "You're on the latest version (v${AppUpdateChecker.CURRENT_VERSION})."
                                                    }
                                                }
                                                .onFailure { err ->
                                                    appUpdateStatusMessage = "Update check failed: ${err.message}"
                                                }
                                            isCheckingAppUpdate = false
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isCheckingAppUpdate) "Checking..." else "Check for Updates")
                                }

                                OutlinedButton(onClick = { showAboutFeedback = true }) {
                                    Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Report Bug / Feedback")
                                }
                            }

                            appUpdateStatusMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    manualUpdateRelease?.let { update ->
                        AlertDialog(
                            onDismissRequest = { manualUpdateRelease = null },
                            title = { Text("${update.title} (${update.versionTag})") },
                            text = {
                                Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                                    Text(update.changelog.ifBlank { "Bug fixes and improvements." }, style = MaterialTheme.typography.bodySmall)
                                }
                            },
                            confirmButton = {
                                Button(onClick = {
                                    val targetUrl = AppUpdateChecker.getBestDownloadUrl(update)
                                    openUrlCrossPlatform(targetUrl)
                                    manualUpdateRelease = null
                                }) {
                                    Text("Download")
                                }
                            },

                            dismissButton = {
                                TextButton(onClick = { manualUpdateRelease = null }) { Text("Close") }
                            }
                        )
                    }

                    if (showAboutFeedback) {
                        FeedbackReportDialog(
                            appSettings = appSettings,
                            onDismiss = { showAboutFeedback = false }
                        )
                    }
                }

            }
            statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
     (externalUpdateStatus ?: statusMessage)?.let { msg ->
         Text(
             text = msg,
             style = MaterialTheme.typography.bodyMedium,
             color = MaterialTheme.colorScheme.primary,
             fontWeight = FontWeight.SemiBold
         )
     }

 }

@OptIn(DirectParsersAccess::class)
@Composable
fun SourceSelectorDropdown(
    sources: List<MangaParserSource>, lockedSource: MangaParserSource?, onSourceSelected: (MangaParserSource?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var filterText by remember { mutableStateOf("") }
    val filteredSources = remember(sources, filterText) {
        if (filterText.isBlank()) {
            sources.take(50)
        } else {
            sources.filter {
                it.name.contains(filterText, ignoreCase = true) || it.title.contains(filterText, ignoreCase = true)
            }.take(50)
        }
    }
    Box {
        OutlinedButton(
            onClick = {
                filterText = ""
                expanded = true
            }, modifier = Modifier.height(44.dp)
        ) {
            val label = lockedSource?.title ?: "All Sources"
            Text(
                text = "Source: $label ▼", maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(280.dp).heightIn(max = 420.dp)
        ) {
            OutlinedTextField(
                value = filterText,
                onValueChange = { filterText = it },
                placeholder = { Text("Filter sources (${sources.size})...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            )
            DropdownMenuItem(text = {
                Column {
                    Text(
                        text = "All Sources (Global Search)",
                        fontWeight = if (lockedSource == null) FontWeight.Bold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Searches multiple sources in parallel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }, onClick = {
                onSourceSelected(null)
                expanded = false
            })
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            filteredSources.forEach { source ->
                DropdownMenuItem(text = {
                    Column {
                        Text(
                            text = source.title,
                            fontWeight = if (source == lockedSource) FontWeight.Bold else FontWeight.Normal
                        )
                        Text(
                            text = "${source.locale.ifBlank { "MULTI" }.uppercase()} • ${source.contentType.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }, onClick = {
                    onSourceSelected(source)
                    expanded = false
                })
            }
        }
    }
}

@Composable
fun MangaCoverImage(
    coverUrl: String?,
    refererUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val platformContext = LocalPlatformContext.current
    val rootReferer = remember(refererUrl, coverUrl) {
        val candidate = if (refererUrl.startsWith("http", ignoreCase = true)) refererUrl else coverUrl.orEmpty()
        runCatching {
            val uri = java.net.URI(candidate)
            if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
                "${uri.scheme}://${uri.host}/"
            } else null
        }.getOrNull() ?: refererUrl
    }
    val imageRequest = remember(coverUrl, rootReferer) {
        val builder = ImageRequest.Builder(platformContext).data(coverUrl)
        if (rootReferer.startsWith("http", ignoreCase = true)) {
            builder.httpHeaders(NetworkHeaders.Builder().set("Referer", rootReferer).build())
        }
        builder.build()
    }
    AsyncImage(
        model = imageRequest,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(8.dp))
    )
}

@OptIn(DirectParsersAccess::class)
@Composable
fun MangaSearchScreen(
    service: MangaService,
    appSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    searchQuery: String,
    searchTriggerTick: Int,
    lockedSource: MangaParserSource?,
    onLockedSourceChanged: (MangaParserSource?) -> Unit,
    onMangaClick: (Manga, MangaParserSource) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedLanguage by remember(appSettings.defaultLanguage) { mutableStateOf(appSettings.defaultLanguage) }
    val hideNsfw = appSettings.hideNsfw
    var selectedSort by remember { mutableStateOf(SortOrder.POPULARITY) }
    var selectedTags by remember { mutableStateOf<Set<MangaTag>>(emptySet()) }
    var selectedTypeFilter by remember { mutableStateOf("ALL") } // ALL, MANGA, COMICS, MANHWA, MANHUA, NSFW
    var selectedGenreName by remember { mutableStateOf<String?>(null) }
    var filterOptions by remember { mutableStateOf<MangaListFilterOptions?>(null) }
    val effectiveHideNsfw = if (selectedTypeFilter == "NSFW") {
        false
    } else hideNsfw
    val availableSources = remember(selectedLanguage, effectiveHideNsfw, selectedTypeFilter, appSettings.enableAllSources, appSettings.disabledSourceNames) {
        service.getFilteredSources(language = selectedLanguage, hideNsfw = effectiveHideNsfw)
            .filter { src ->
                val enabledOk = appSettings.enableAllSources || src.name !in appSettings.disabledSourceNames
                val isNsfwSrc = src.contentType.name == "HENTAI"
                val typeOk = when (selectedTypeFilter) {
                    "ALL" -> true
                    "NSFW" -> isNsfwSrc
                    "MANGA" -> src.contentType.name == "MANGA"
                    "COMICS" -> src.contentType.name == "COMICS"
                    "MANHWA" -> src.locale.equals("ko", ignoreCase = true) ||
                            src.title.contains("manhwa", ignoreCase = true) ||
                            src.title.contains("webtoon", ignoreCase = true) ||
                            src.title.contains("toon", ignoreCase = true)
                    "MANHUA" -> src.locale.equals("zh", ignoreCase = true) ||
                            src.title.contains("manhua", ignoreCase = true)
                    else -> true
                }
                enabledOk && typeOk
            }
    }
    var multiSourceResults by remember { mutableStateOf<Map<MangaParserSource, List<Manga>>>(emptyMap()) }
    var viewedSource by remember { mutableStateOf(lockedSource) }
    var statusText by remember { mutableStateOf("Ready to search") }
    var isLoading by remember { mutableStateOf(false) }
    var activeSearchJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(viewedSource) {
        selectedTags = emptySet()
        val target = viewedSource
        filterOptions = if (target != null) {
            try {
                service.getSourceFilterOptions(target)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
    }
    fun triggerGlobalSearch() {
        activeSearchJob?.cancel()
        activeSearchJob = scope.launch {
            isLoading = true
            multiSourceResults = emptyMap()
            viewedSource = null
            val targets = availableSources.take(appSettings.maxSearchSources)
            statusText = "Searching ${targets.size} sources for \"$searchQuery\"..."
            try {
                service.searchAcrossSources(
                    sourcesToSearch = targets, query = searchQuery, sortOrder = selectedSort, hideNsfw = effectiveHideNsfw
                ).collect { hit ->
                    val wasEmpty = multiSourceResults.isEmpty()
                    multiSourceResults = multiSourceResults + (hit.source to hit.results)
                    if (wasEmpty) {
                        viewedSource = hit.source
                    }
                    statusText = "Found matches in ${multiSourceResults.size} source(s)..."
                }
                statusText = if (multiSourceResults.isEmpty()) {
                    "No results found across ${targets.size} sources."
                } else {
                    "Done! Found results in ${multiSourceResults.size} source(s)."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                statusText = "Search error: ${e.message}"
            } finally {
                isLoading = false
            }
        }
    }

    fun triggerSingleSourceSearch(
        targetSource: MangaParserSource, tagsToUse: Set<MangaTag> = selectedTags, sortToUse: SortOrder = selectedSort
    ) {
        activeSearchJob?.cancel()
        activeSearchJob = scope.launch {
            isLoading = true
            statusText = "Searching ${targetSource.title}..."
            try {
                val results = service.searchManga(
                    source = targetSource,
                    query = searchQuery,
                    selectedTags = tagsToUse,
                    sortOrder = sortToUse,
                    hideNsfw = effectiveHideNsfw
                )
                multiSourceResults = mapOf(targetSource to results)
                viewedSource = targetSource
                statusText = "Found ${results.size} results on ${targetSource.title}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                multiSourceResults = emptyMap()
                statusText = "Error on ${targetSource.title}: ${e.message}"
            } finally {
                isLoading = false
            }
        }
    }

    fun executeSearch() {
        if (lockedSource == null) {
            triggerGlobalSearch()
        } else {
            triggerSingleSourceSearch(lockedSource)
        }
    }
// Trigger search automatically whenever the user submits the top search bar
    LaunchedEffect(searchTriggerTick) {
        if (searchTriggerTick > 0) {
            executeSearch()
        }
    }
    val currentSource = viewedSource
    val sourceTags = filterOptions?.availableTags?.toList().orEmpty()
    val rawManga = if (currentSource != null) multiSourceResults[currentSource].orEmpty() else emptyList()
    val displayedManga = remember(rawManga, selectedGenreName, sourceTags) {
        val activeGenre = selectedGenreName
        if (activeGenre.isNullOrBlank() || sourceTags.isNotEmpty()) {
            rawManga
        } else {
            rawManga.filter { manga ->
                manga.tags.any { it.title.equals(activeGenre, ignoreCase = true) }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
// Filter & Source Bar (Search input lives in the top header!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SourceSelectorDropdown(
                sources = availableSources, lockedSource = lockedSource, onSourceSelected = { newSelection ->
                    onLockedSourceChanged(newSelection)
                    if (newSelection == null) {
                        if (searchQuery.isNotBlank()) triggerGlobalSearch()
                    } else {
                        triggerSingleSourceSearch(targetSource = newSelection, tagsToUse = emptySet())
                    }
                })
            Text("Lang:", style = MaterialTheme.typography.labelLarge)
            listOf("en" to "EN", "all" to "ALL", "ja" to "JA", "ko" to "KO").forEach { (code, label) ->
                FilterChip(selected = selectedLanguage == code, onClick = {
                    selectedLanguage = code
                    onSettingsChanged(appSettings.copy(defaultLanguage = code))
                }, label = { Text(label) })
            }
            Spacer(modifier = Modifier.weight(1f))
            listOf(SortOrder.POPULARITY to "Popular", SortOrder.UPDATED to "Latest").forEach { (order, label) ->
                FilterChip(selected = selectedSort == order, onClick = {
                    selectedSort = order
                    executeSearch()
                }, label = { Text(label) })
            }
        }
        // Content Type Filter Bar: All, Manga, Comics, Manhwa, Manhua, NSFW
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                Text("Type:", style = MaterialTheme.typography.labelLarge)
            }
            val typeChips = listOf(
                "ALL" to "All",
                "MANGA" to "Manga",
                "COMICS" to "Comics",
                "MANHWA" to "Manhwa",
                "MANHUA" to "Manhua",
                "NSFW" to "NSFW"
            )
            items(typeChips) { (key, label) ->
                FilterChip(
                    selected = selectedTypeFilter == key,
                    onClick = {
                        selectedTypeFilter = key
                        if (searchQuery.isNotBlank() || lockedSource != null) {
                            executeSearch()
                        }
                    },
                    label = { Text(label) }
                )
            }
        }
        if (multiSourceResults.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            val sourcesListState = rememberLazyListState()
            val entries = remember(multiSourceResults) { multiSourceResults.entries.toList() }
            Column(modifier = Modifier.fillMaxWidth()) {
                LazyRow(
                    state = sourcesListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalMouseWheelScroll(sourcesListState),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        Text(
                            text = "Matched Sources (${multiSourceResults.size}):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(entries) { (source, list) ->
                        FilterChip(
                            selected = source == viewedSource,
                            onClick = { viewedSource = source },
                            label = { Text("${source.title} (${list.size})") })
                    }
                }
                HorizontalScrollbar(
                    adapter = rememberScrollbarAdapter(sourcesListState),
                    style = rememberVisibleScrollbarStyle(),
                    interactionSource = remember { MutableInteractionSource() },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            }
        }
        val globalGenreNames = remember(multiSourceResults) {
            val discovered = multiSourceResults.values.flatten()
                .flatMap { it.tags }
                .map { it.title.trim() }
                .filter { it.isNotBlank() }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key }
            if (discovered.isNotEmpty()) discovered.take(25)
            else listOf("Action", "Adventure", "Comedy", "Drama", "Fantasy", "Isekai", "Martial Arts", "Romance", "Sci-Fi", "Slice of Life")
        }

        Spacer(modifier = Modifier.height(6.dp))
        val genresListState = rememberLazyListState()
        Column(modifier = Modifier.fillMaxWidth()) {
            LazyRow(
                state = genresListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalMouseWheelScroll(genresListState),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Text(
                        text = if (sourceTags.isNotEmpty() && currentSource != null) "Genres (${currentSource.title}):" else "Genres:",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (sourceTags.isNotEmpty() && currentSource != null) {
                    items(sourceTags.take(30)) { tag ->
                        val isSelected = tag in selectedTags
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val updatedTags = if (isSelected) selectedTags - tag else selectedTags + tag
                                selectedTags = updatedTags
                                triggerSingleSourceSearch(targetSource = currentSource, tagsToUse = updatedTags)
                            },
                            label = { Text(tag.title) }
                        )
                    }
                } else {
                    items(globalGenreNames) { genre ->
                        val isSelected = selectedGenreName.equals(genre, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedGenreName = if (isSelected) null else genre
                            },
                            label = { Text(genre) }
                        )
                    }
                }
            }
            HorizontalScrollbar(
                adapter = rememberScrollbarAdapter(genresListState),
                style = rememberVisibleScrollbarStyle(),
                interactionSource = remember { MutableInteractionSource() },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = statusText, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(displayedManga) { manga ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (currentSource != null) {
                            onMangaClick(manga, currentSource)
                        }
                    }) {
                    Row(
                        modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MangaCoverImage(
                            coverUrl = manga.coverUrl,
                            refererUrl = manga.publicUrl,
                            contentDescription = manga.title,
                            modifier = Modifier.width(70.dp).height(100.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = manga.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val authorText = if (manga.authors.isEmpty()) "Unknown" else manga.authors.joinToString()
                            Text(
                                text = "Author: $authorText", style = MaterialTheme.typography.bodySmall
                            )
                            if (manga.tags.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = manga.tags.take(4).joinToString(" • ") { it.title },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(DirectParsersAccess::class, ExperimentalComposeUiApi::class)
@Composable
fun SavedLibraryScreen(
    title: String,
    emptyMessage: String,
    items: List<SavedManga>,
    isCompactGrid: Boolean = false,
    service: MangaService,
    userStore: UserDataStore,
    downloadManager: ChapterDownloadManager,
    isCheckingUpdates: Boolean = false,
    updateStatusText: String? = null,
    onCheckUpdates: () -> Unit = {},
    onDataChanged: () -> Unit,
    onOpenManga: (SavedManga) -> Unit,
    showSnowCap: Boolean = false
) {
    var cacheRefreshTick by remember { mutableStateOf(0) }
    val downloadTasks by downloadManager.tasks.collectAsState()
    val scope = rememberCoroutineScope()


    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            if (items.isNotEmpty()) {
                Button(
                    enabled = !isCheckingUpdates,
                    onClick = { onCheckUpdates() }
                ) {
                    Text(if (isCheckingUpdates) "Checking..." else "Check for Updates")
                }
            }
        }

        var selectedCategoryId by remember { mutableStateOf<String?>(null) } // null = All, "__UNCATEGORIZED__" = Uncategorized
        var showNewCategoryDialog by remember { mutableStateOf(false) }
        var assignCategoriesTarget by remember { mutableStateOf<SavedManga?>(null) }
        val categories = remember(cacheRefreshTick) { userStore.getCategories() }
        val categoryNameMap = remember(categories) { categories.associate { it.id to it.name } }
        val uncategorizedCount = remember(items, categoryNameMap) {
            items.count { saved -> saved.categoryIds.none { it in categoryNameMap } }
        }
        val filteredItems = remember(items, selectedCategoryId, categoryNameMap) {
            when (selectedCategoryId) {
                null -> items
                "__UNCATEGORIZED__" -> items.filter { saved -> saved.categoryIds.none { it in categoryNameMap } }
                else -> items.filter { selectedCategoryId in it.categoryIds }
            }
        }

        updateStatusText?.let { msg ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedCategoryId == null,
                    onClick = { selectedCategoryId = null },
                    label = { Text("All (${items.size})") }
                )
            }
            if (categories.isNotEmpty()) {
                item {
                    FilterChip(
                        selected = selectedCategoryId == "__UNCATEGORIZED__",
                        onClick = { selectedCategoryId = "__UNCATEGORIZED__" },
                        label = { Text("Uncategorized ($uncategorizedCount)") }
                    )
                }
            }

            items(categories, key = { it.id }) { cat ->
                val count = items.count { cat.id in it.categoryIds }
                FilterChip(
                    selected = selectedCategoryId == cat.id,
                    onClick = { selectedCategoryId = cat.id },
                    label = { Text("${cat.name} ($count)") }
                )
            }
            item {
                AssistChip(
                    onClick = { showNewCategoryDialog = true },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("New Category") }
                )
            }
        }


        if (items.isEmpty()) {
            Text(emptyMessage, style = MaterialTheme.typography.bodyMedium)
        } else if (isCompactGrid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredItems, key = { it.id }) { saved ->
                    val cached = remember(saved.id, cacheRefreshTick) { userStore.getCachedDetails(saved.id) }
                    val newCount = maxOf(saved.newChaptersCount, cached?.newChaptersCount ?: 0)
                    val cachedChapters = cached?.chapters.orEmpty()
                    val historyEntry = remember(saved.id, cacheRefreshTick) {
                        userStore.getHistoryForManga(saved.id)
                    }
                    val (_, _, favProgress) = remember(cachedChapters, historyEntry) {
                        val pairs = cachedChapters.map { it.id to extractChapterNumber(it.number, it.title) }
                        computeSeriesProgress(
                            chaptersIdAndNum = pairs,
                            explicitReadIds = historyEntry?.readChapterIds ?: emptySet(),
                            lastChapterId = historyEntry?.lastChapterId
                        )
                    }

                    var showContextMenu by remember { mutableStateOf(false) }
                    val isDownloaded = remember(saved.id, downloadTasks) {
                        downloadManager.hasDownloadedChapters(saved.id)
                    }



                    Box {
                        Card(
                            modifier = Modifier.fillMaxWidth().onPointerEvent(PointerEventType.Press) { event ->
                                when {
                                    event.buttons.isSecondaryPressed -> showContextMenu = true
                                    event.buttons.isPrimaryPressed -> {
                                        userStore.clearFavoriteNewChapterBadge(saved.id)
                                        cacheRefreshTick++
                                        onDataChanged()
                                        onOpenManga(saved)
                                    }
                                }
                            }
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                MangaCoverWithBadge(
                                    coverUrl = saved.coverUrl,
                                    title = saved.title,
                                    newChaptersCount = newCount,
                                    isDownloaded = isDownloaded,
                                    refererUrl = saved.publicUrl,
                                    progressFraction = if (cachedChapters.isNotEmpty()) favProgress else null,
                                    showSnowCap = showSnowCap,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .clip(RoundedCornerShape(8.dp)),

                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = saved.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = saved.sourceName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                val assignedNames = remember(saved.categoryIds, categoryNameMap) {
                                    saved.categoryIds.mapNotNull { categoryNameMap[it] }
                                }
                                if (selectedCategoryId == null && assignedNames.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        assignedNames.take(2).forEach { catLabel ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = catLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (assignedNames.size > 2) {
                                            Text(
                                                text = "+${assignedNames.size - 2}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                }

                            }
                        }
                        FavoriteItemContextMenu(
                            expanded = showContextMenu,
                            saved = saved,
                            userStore = userStore,
                            onDismiss = { showContextMenu = false },
                            onOpen = {
                                userStore.clearNewChaptersBadge(saved.id)
                                cacheRefreshTick++
                                onOpenManga(saved)
                            },
                            onDataChanged = {
                                cacheRefreshTick++
                                onDataChanged()
                            },
                            onManageCategories = { assignCategoriesTarget = saved }
                        )

                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filteredItems, key = { it.id }) { saved ->
                    val cached = remember(saved.id, cacheRefreshTick) { userStore.getCachedDetails(saved.id) }
                    val newCount = maxOf(saved.newChaptersCount, cached?.newChaptersCount ?: 0)
                    val cachedChapters = cached?.chapters.orEmpty()
                    val historyEntry = remember(saved.id, cacheRefreshTick) {
                        userStore.getHistoryForManga(saved.id)
                    }
                    val (_, _, favProgress) = remember(cachedChapters, historyEntry) {
                        val pairs = cachedChapters.map { it.id to extractChapterNumber(it.number, it.title) }
                        computeSeriesProgress(
                            chaptersIdAndNum = pairs,
                            explicitReadIds = historyEntry?.readChapterIds ?: emptySet(),
                            lastChapterId = historyEntry?.lastChapterId
                        )
                    }
                    var showContextMenu by remember { mutableStateOf(false) }

                    Box {
                        Card(
                            modifier = Modifier.fillMaxWidth().onPointerEvent(PointerEventType.Press) { event ->
                                when {
                                    event.buttons.isSecondaryPressed -> showContextMenu = true
                                    event.buttons.isPrimaryPressed -> {
                                        userStore.clearNewChaptersBadge(saved.id)
                                        cacheRefreshTick++
                                        onOpenManga(saved)
                                    }
                                }
                            }) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MangaCoverWithBadge(
                                    coverUrl = saved.coverUrl,
                                    title = saved.title,
                                    newChaptersCount = newCount,
                                    refererUrl = saved.publicUrl,
                                    progressFraction = if (cachedChapters.isNotEmpty()) favProgress else null,
                                    showSnowCap = showSnowCap,
                                    modifier = Modifier
                                        .width(65.dp)
                                        .height(95.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        saved.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Source: ${saved.sourceName} • ${cached?.chapters?.size ?: 0} cached chapters",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    val assignedNames = remember(saved.categoryIds, categoryNameMap) {
                                        saved.categoryIds.mapNotNull { categoryNameMap[it] }
                                    }
                                    if (selectedCategoryId == null && assignedNames.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            assignedNames.take(2).forEach { catLabel ->
                                                Surface(
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = catLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (assignedNames.size > 2) {
                                                Text(
                                                    text = "+${assignedNames.size - 2}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                        }
                                    }

                                }
                                if (newCount > 0) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = "+$newCount NEW",
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                        FavoriteItemContextMenu(
                            expanded = showContextMenu,
                            saved = saved,
                            userStore = userStore,
                            onDismiss = { showContextMenu = false },
                            onOpen = {
                                userStore.clearNewChaptersBadge(saved.id)
                                cacheRefreshTick++
                                onOpenManga(saved)
                            },
                            onDataChanged = {
                                cacheRefreshTick++
                                onDataChanged()
                            },
                            onManageCategories = { assignCategoriesTarget = saved }
                        )
                    }
                }
            }
        }

        if (showNewCategoryDialog) {
            var catName by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showNewCategoryDialog = false },
                title = { Text("Create Favorites Category", fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = catName,
                        onValueChange = { catName = it },
                        label = { Text("Category Name (e.g. Reading, Completed)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        enabled = catName.isNotBlank(),
                        onClick = {
                            userStore.createCategory(catName)
                            cacheRefreshTick++
                            showNewCategoryDialog = false
                        }
                    ) { Text("Create") }
                },
                dismissButton = {
                    TextButton(onClick = { showNewCategoryDialog = false }) { Text("Cancel") }
                }
            )
        }

        assignCategoriesTarget?.let { targetManga ->
            var chosenIds by remember(targetManga.id) { mutableStateOf(targetManga.categoryIds) }
            AlertDialog(
                onDismissRequest = { assignCategoriesTarget = null },
                title = { Text("Categories for ${targetManga.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (categories.isEmpty()) {
                            Text("No categories created yet. Click '+ New Category' at the top of Favorites first.")
                        } else {
                            categories.forEach { cat ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        chosenIds = if (cat.id in chosenIds) chosenIds - cat.id else chosenIds + cat.id
                                    },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = cat.id in chosenIds,
                                        onCheckedChange = { checked ->
                                            chosenIds = if (checked) chosenIds + cat.id else chosenIds - cat.id
                                        }
                                    )
                                    Text(cat.name, modifier = Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        userStore.setFavoriteCategories(targetManga.id, chosenIds)
                        cacheRefreshTick++
                        onDataChanged()
                        assignCategoriesTarget = null
                    }) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { assignCategoriesTarget = null }) { Text("Cancel") }
                }
            )
        }
    }
}

@OptIn(DirectParsersAccess::class)
@Composable
fun UpdatesFeedScreen(
    userStore: UserDataStore,
    service: MangaService,
    appSettings: AppSettings,
    isCheckingFeeds: Boolean = false,
    feedStatusText: String? = null,
    onCheckFeeds: () -> Unit = {},
    onSettingsChanged: (AppSettings) -> Unit,
    onDataChanged: () -> Unit,
    onOpenMangaById: (Long) -> Unit
) {
    var feedTick by remember { mutableStateOf(0) }
    var feedMenuExpanded by remember { mutableStateOf(false) }
    var localFeedMessage by remember { mutableStateOf<String?>(null) }

    val feedItems = remember(feedTick, isCheckingFeeds) { userStore.getUpdateFeed() }

    fun runFeedScanNow() {
        localFeedMessage = null
        onCheckFeeds()
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Chapter Updates", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = "${feedItems.size} updated series in feed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !isCheckingFeeds,
                    onClick = { runFeedScanNow() }
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isCheckingFeeds) "Checking..." else "Check for Feeds")
                }

                // Dropdown Menu for Feed Actions (Check for Feeds & Clear Updates)
                Box {
                    IconButton(onClick = { feedMenuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Feed options")
                    }
                    DropdownMenu(
                        expanded = feedMenuExpanded,
                        onDismissRequest = { feedMenuExpanded = false },
                        modifier = Modifier.width(220.dp)
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                            text = { Text("Check for Feeds") },
                            enabled = !isCheckingFeeds,
                            onClick = {
                                feedMenuExpanded = false
                                runFeedScanNow()
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteSweep,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            text = { Text("Clear All Updates", color = MaterialTheme.colorScheme.error) },
                            enabled = feedItems.isNotEmpty(),
                            onClick = {
                                userStore.clearAllUpdateFeed()
                                feedTick++
                                onDataChanged()
                                localFeedMessage = "Cleared all chapter updates."
                                feedMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        feedStatusText?.let { msg ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (feedItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        Icons.Rounded.NotificationsNone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text("No new chapter updates yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Click 'Check for Feeds' above or enable background checks in Settings → Updates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(feedItems, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            onOpenMangaById(item.mangaId)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MangaCoverWithBadge(
                                coverUrl = item.coverUrl,
                                title = item.mangaTitle,

                                newChaptersCount = item.newChaptersCount,
                                modifier = Modifier.width(60.dp).height(88.dp).clip(RoundedCornerShape(8.dp))
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = item.mangaTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.latestChapterTitle.isNotBlank()) {
                                    Text(
                                        text = "Latest: ${item.latestChapterTitle}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${item.sourceName} • ${formatHistoryDateHeader(item.foundAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(
                                onClick = {
                                    userStore.clearFavoriteNewChapterBadge(item.mangaId)
                                    userStore.removeUpdateFeedItem(item.mangaId)
                                    feedTick++
                                    onDataChanged()
                                }
                            ) {
                                Icon(Icons.Rounded.Done, contentDescription = "Mark as read")
                            }
                        }
                    }
                }
            }
        }
    }
    (feedStatusText ?: localFeedMessage)?.let { msg ->
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }

}

@Composable
private fun FavoriteItemContextMenu(
    expanded: Boolean,
    saved: SavedManga,
    userStore: UserDataStore,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onDataChanged: () -> Unit,
    onManageCategories: () -> Unit
) {
    DropdownMenu(
        expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.width(230.dp)
    ) {
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
            text = { Text("Open Manga") },
            onClick = {
                onDismiss()
                onOpen()
            })
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.Rounded.DoneAll, contentDescription = null) },
            text = { Text("Clear NEW Badge") },
            onClick = {
                userStore.clearNewChaptersBadge(saved.id)
                onDataChanged()
                onDismiss()
            })
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    if (saved.notifyOnUpdates) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                    contentDescription = null
                )
            },
            text = {
                Text(
                    if (saved.notifyOnUpdates) "New chapter alerts: ON" else "Check for new chapters & notify"
                )
            },
            onClick = {
                userStore.toggleFavoriteNotify(saved.id)
                onDataChanged()
                onDismiss()
            }
        )
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null) },
            text = { Text("Assign Categories") },
            onClick = {
                onDismiss()
                onManageCategories()
            }
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        DropdownMenuItem(leadingIcon = {
            Icon(
                Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error
            )
        }, text = { Text("Remove from Favorites", color = MaterialTheme.colorScheme.error) }, onClick = {
            userStore.removeFavorite(saved.id)
            onDataChanged()
            onDismiss()
        })
    }


}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ReadingHistoryScreen(
    history: List<ReadingHistoryEntry>,
    isCompactGrid: Boolean = false,
    userStore: UserDataStore,
    service: MangaService,
    downloadManager: ChapterDownloadManager,
    onDataChanged: () -> Unit,
    onOpenEntry: (ReadingHistoryEntry) -> Unit,
    showSnowCap: Boolean = false,
) {
    val groupedHistory = remember(history) {
        history.groupBy { formatHistoryDateHeader(it.updatedAt) }
    }
    val downloadTasks by downloadManager.tasks.collectAsState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        val gridColumns = (maxWidth / 175.dp).toInt().coerceAtLeast(2)

        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text("Reading History", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))

            if (history.isEmpty()) {
                Text(
                    text = "No reading history yet. Use the search bar above to find and read any manga!",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    groupedHistory.forEach { (dateHeader, entriesForDate) ->
                        item(key = "header_$dateHeader") {
                            Text(
                                text = dateHeader,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                            )
                        }

                        if (isCompactGrid) {
                            item(key = "grid_$dateHeader") {
                                val rows = entriesForDate.chunked(gridColumns)
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    rows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            rowItems.forEach { entry ->
                                                val cachedChapters = userStore.getCachedDetails(entry.manga.id)?.chapters.orEmpty()
                                                val (_, effectiveRead, progress) = remember(cachedChapters, entry) {
                                                    val pairs = cachedChapters.map { it.id to extractChapterNumber(it.number, it.title) }
                                                    computeSeriesProgress(
                                                        chaptersIdAndNum = pairs,
                                                        explicitReadIds = entry.readChapterIds,
                                                        lastChapterId = entry.lastChapterId
                                                    )
                                                }

                                                var showContextMenu by remember { mutableStateOf(false) }
                                                val isDownloaded = remember(entry.manga.id, downloadTasks) {
                                                    downloadManager.hasDownloadedChapters(entry.manga.id)
                                                }

                                                Box(modifier = Modifier.weight(1f)) {
                                                    Card(
                                                        modifier = Modifier.fillMaxWidth()
                                                            .onPointerEvent(PointerEventType.Press) { event ->
                                                                when {
                                                                    event.buttons.isSecondaryPressed -> showContextMenu =
                                                                        true

                                                                    event.buttons.isPrimaryPressed -> onOpenEntry(entry)
                                                                }
                                                            }) {
                                                        Column(modifier = Modifier.padding(8.dp)) {
                                                            Box {
                                                                val newCount = userStore.getNewChaptersCount(entry.manga.id)
                                                                MangaCoverWithBadge(
                                                                    coverUrl = entry.manga.coverUrl,
                                                                    title = entry.manga.title,
                                                                    newChaptersCount = newCount,
                                                                    refererUrl = entry.manga.publicUrl,
                                                                    isDownloaded = isDownloaded,
                                                                    progressFraction = if (cachedChapters.isNotEmpty()) progress else null,
                                                                    showSnowCap = showSnowCap,
                                                                    modifier = Modifier.fillMaxWidth().aspectRatio(0.68f).clip(RoundedCornerShape(8.dp))
                                                                )

                                                            }
                                                            Spacer(modifier = Modifier.height(6.dp))
                                                            Text(
                                                                text = entry.manga.title,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = entry.lastChapterTitle,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }

                                                    HistoryItemContextMenu(
                                                        expanded = showContextMenu,
                                                        entry = entry,
                                                        userStore = userStore,
                                                        service = service,
                                                        onDismiss = { showContextMenu = false },
                                                        onOpen = { onOpenEntry(entry) },
                                                        onDataChanged = onDataChanged
                                                    )
                                                }
                                            }
                                            repeat(gridColumns - rowItems.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            items(entriesForDate, key = { it.manga.id }) { entry ->
                                val cachedChapters = userStore.getCachedDetails(entry.manga.id)?.chapters.orEmpty()
                                val (_, effectiveRead, progress) = remember(cachedChapters, entry) {
                                    val pairs = cachedChapters.map { it.id to extractChapterNumber(it.number, it.title) }
                                    computeSeriesProgress(
                                        chaptersIdAndNum = pairs,
                                        explicitReadIds = entry.readChapterIds,
                                        lastChapterId = entry.lastChapterId
                                    )
                                }


                                var showContextMenu by remember { mutableStateOf(false) }
                                val isDownloaded = remember(entry.manga.id, downloadTasks) {
                                    downloadManager.hasDownloadedChapters(entry.manga.id)
                                }

                                Box {
                                    Card(
                                        modifier = Modifier.fillMaxWidth()
                                            .onPointerEvent(PointerEventType.Press) { event ->
                                                when {
                                                    event.buttons.isSecondaryPressed -> showContextMenu = true
                                                    event.buttons.isPrimaryPressed -> onOpenEntry(entry)
                                                }
                                            }) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box {
                                                val newCount = userStore.getNewChaptersCount(entry.manga.id)
                                                MangaCoverWithBadge(
                                                    coverUrl = entry.manga.coverUrl,
                                                    title = entry.manga.title,
                                                    newChaptersCount = newCount,
                                                    refererUrl = entry.manga.publicUrl,
                                                    isDownloaded = isDownloaded,
                                                    progressFraction = if (cachedChapters.isNotEmpty()) progress else null,
                                                    showSnowCap = showSnowCap,
                                                    modifier = Modifier.width(65.dp).height(95.dp).clip(RoundedCornerShape(8.dp))
                                                )
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    entry.manga.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "Last Read: ${entry.lastChapterTitle} (Page ${entry.lastPageIndex + 1})",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                if (cachedChapters.isNotEmpty()) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        LinearProgressIndicator(
                                                            progress = { progress },
                                                            modifier = Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp))
                                                        )
                                                        // --- PASTE THE SECOND TEXT BLOCK RIGHT HERE ---
                                                        Text(
                                                            text = "$effectiveRead/${cachedChapters.size} (${(progress * 100).toInt()}%)",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.secondary
                                                        )
                                                        // ----------------------------------------------
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    HistoryItemContextMenu(
                                        expanded = showContextMenu,
                                        entry = entry,
                                        userStore = userStore,
                                        service = service,
                                        onDismiss = { showContextMenu = false },
                                        onOpen = { onOpenEntry(entry) },
                                        onDataChanged = onDataChanged
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

    @Composable
    fun SaveMangaDownloadDialog(
        mangaTitle: String,
        totalChapters: Int,
        defaultDir: File,
        onDismiss: () -> Unit,
        onConfirmSave: (selectionMode: Int, customCount: Int, format: DownloadFormat) -> Unit
    ) {
        // 0 = Whole manga, 1 = First N chapters, 2 = Next unread N chapters
        var selectedMode by remember { mutableStateOf(0) }
        var firstNCount by remember { mutableStateOf(5) }
        var nextUnreadCount by remember { mutableStateOf(1) }
        var showMoreOptions by remember { mutableStateOf(false) }
        var selectedFormat by remember { mutableStateOf(DownloadFormat.IMAGES) }

        AlertDialog(onDismissRequest = onDismiss, title = {
            Column {
                Text("Save manga", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = mangaTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Option 1: The whole manga
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { selectedMode = 0 },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selectedMode == 0, onClick = { selectedMode = 0 })
                    Column(modifier = Modifier.padding(start = 8.dp)) {
                        Text("The whole manga", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "$totalChapters chapters",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                // Option 2: First N chapters
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { selectedMode = 1 },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selectedMode == 1, onClick = { selectedMode = 1 })
                    Text(
                        text = "First $firstNCount chapters",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(5, 10, 25).forEach { count ->
                            FilterChip(selected = firstNCount == count, onClick = {
                                selectedMode = 1
                                firstNCount = count
                            }, label = { Text("$count") })
                        }
                    }
                }

                // Option 3: Next unread N chapters
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { selectedMode = 2 },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selectedMode == 2, onClick = { selectedMode = 2 })
                    Text(
                        text = "Next unread $nextUnreadCount chapter(s)",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(1, 5, 10).forEach { count ->
                            FilterChip(selected = nextUnreadCount == count, onClick = {
                                selectedMode = 2
                                nextUnreadCount = count
                            }, label = { Text("$count") })
                        }
                    }
                }

                HorizontalDivider()

                // Expandable "More options" (just like Image 2!)
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { showMoreOptions = !showMoreOptions },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "More options",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        if (showMoreOptions) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null
                    )
                }

                if (showMoreOptions) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Destination directory",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Surface(
                            tonalElevation = 2.dp,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = defaultDir.absolutePath,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        Text(
                            "Preferred download format",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DownloadFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = selectedFormat == fmt,
                                    onClick = { selectedFormat = fmt },
                                    label = { Text(fmt.label) })
                            }
                        }
                    }
                }
            }
        }, confirmButton = {
            Button(
                onClick = {
                    val count = when (selectedMode) {
                        1 -> firstNCount
                        2 -> nextUnreadCount
                        else -> totalChapters
                    }
                    onConfirmSave(selectedMode, count, selectedFormat)
                }) {
                Text("Save")
            }
        }, dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        })
    }

@Composable
fun FeedbackReportDialog(
    appSettings: AppSettings,
    initialCategory: FeedbackCategory = FeedbackCategory.BUG,
    initialSummary: String = "",
    sourceName: String? = null,
    mangaTitle: String? = null,
    errorDetails: String? = null,
    onDismiss: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf(initialCategory) }
    var summaryText by remember { mutableStateOf(initialSummary) }
    var descriptionText by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val diagnosticPreview = remember(appSettings, sourceName, mangaTitle, errorDetails) {
        FeedbackHelper.buildDiagnosticBlock(
            appSettings = appSettings,
            sourceName = sourceName,
            mangaTitle = mangaTitle,
            errorDetails = errorDetails
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Send Feedback & Report Issue",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FeedbackCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = summaryText,
                    onValueChange = { summaryText = it },
                    label = { Text("Short Summary") },
                    placeholder = { Text("e.g., MangaDex search returns timeout") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = descriptionText,
                    onValueChange = { descriptionText = it },
                    label = { Text("Steps to Reproduce / Details") },
                    placeholder = { Text("Describe what happened or what feature you want...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Attached System Diagnostics",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                Surface(
                    tonalElevation = 2.dp,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp)
                ) {
                    Text(
                        text = diagnosticPreview,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState())
                    )
                }

                statusBanner?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    FeedbackHelper.openGitHubIssue(
                        category = selectedCategory,
                        summary = summaryText,
                        description = descriptionText,
                        appSettings = appSettings,
                        sourceName = sourceName,
                        mangaTitle = mangaTitle,
                        errorDetails = errorDetails
                    ).onSuccess {
                        onDismiss()
                    }.onFailure { err ->
                        statusBanner = "Could not open browser (${err.message}). Use Copy Report instead."
                    }
                }
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Submit on GitHub")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val (title, body) = FeedbackHelper.formatFullReport(
                            category = selectedCategory,
                            summary = summaryText,
                            description = descriptionText,
                            appSettings = appSettings,
                            sourceName = sourceName,
                            mangaTitle = mangaTitle,
                            errorDetails = errorDetails
                        )
                        FeedbackHelper.copyToClipboard("# $title\n\n$body")
                        statusBanner = "Full diagnostic report copied to clipboard!"
                    }
                ) {
                    Text("Copy Report")
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}


@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DownloadsScreen(
    downloadManager: ChapterDownloadManager,
    userStore: UserDataStore,
    onOpenMangaById: (Long) -> Unit
) {
    val tasksMap by downloadManager.tasks.collectAsState()
    var refreshTick by remember { mutableStateOf(0) }

    val activeAndErroredTasks = remember(tasksMap) {
        tasksMap.values
            .filter { it.status != DownloadTaskStatus.COMPLETED }
            .sortedByDescending { it.updatedAt }
    }

    val completedDownloads = remember(tasksMap, refreshTick) {
        downloadManager.getAllDownloadedManga(userStore)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Downloads", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        // 1. In Progress & Recent Errors Section
        if (activeAndErroredTasks.isNotEmpty()) {
            Text(
                text = "In progress & Queue",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary
            )

            activeAndErroredTasks.forEach { task ->
                val isError = task.status == DownloadTaskStatus.ERROR
                val isPaused = task.status == DownloadTaskStatus.PAUSED
                var showMenu by remember { mutableStateOf(false) }

                Box {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPointerEvent(PointerEventType.Press) { event ->
                                if (event.buttons.isSecondaryPressed) {
                                    showMenu = true
                                }
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MangaCoverImage(
                                    coverUrl = task.coverUrl,
                                    refererUrl = task.publicUrl,
                                    contentDescription = task.mangaTitle,
                                    modifier = Modifier.width(60.dp).height(85.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.mangaTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    when {
                                        isError -> {
                                            Text(
                                                text = "An error occurred",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                            Text(
                                                text = task.errorMessage ?: "Unknown error",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        isPaused -> {
                                            Text(
                                                text = "Paused • ${task.completedChapters}/${task.totalChaptersToDownload} chapters",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                        else -> {
                                            Text(
                                                text = "Downloading ${task.currentChapterTitle} (${task.completedChapters}/${task.totalChaptersToDownload} ch)...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.secondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                if (!isError) {
                                    Text(
                                        text = "${(task.overallProgress * 100).toInt()}%",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (!isError) {
                                LinearProgressIndicator(
                                    progress = { task.overallProgress },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { downloadManager.togglePause(task.mangaId) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (isPaused) "Resume" else "Pause")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            downloadManager.cancelDownload(task.mangaId)
                                            refreshTick++
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Cancel")
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                                ) {
                                    Button(onClick = { downloadManager.retryDownload(task.mangaId) }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            downloadManager.cancelDownload(task.mangaId)
                                            refreshTick++
                                        }
                                    ) {
                                        Text("Dismiss")
                                    }
                                }
                            }
                        }
                    }

                    // Right-Click Context Menu for Active / Errored Tasks
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.width(220.dp)
                    ) {
                        if (isError) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                text = { Text("Retry Download") },
                                onClick = {
                                    downloadManager.retryDownload(task.mangaId)
                                    showMenu = false
                                }
                            )
                        } else {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = null
                                    )
                                },
                                text = { Text(if (isPaused) "Resume Download" else "Pause Download") },
                                onClick = {
                                    downloadManager.togglePause(task.mangaId)
                                    showMenu = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                            text = { Text("Open Manga") },
                            onClick = {
                                showMenu = false
                                onOpenMangaById(task.mangaId)
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            text = { Text("Cancel & Delete Files", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                downloadManager.deleteAllDownloadsForManga(task.mangaId)
                                refreshTick++
                                showMenu = false
                            }
                        )
                    }
                }
            }
        }
// 2. Completed Offline Library Section
        Text(
            text = "Downloaded Library",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.secondary
        )
        if (completedDownloads.isEmpty() && activeAndErroredTasks.isEmpty()) {
            Text(
                text = "No downloads yet. Open any manga and click the Download button to save chapters for offline reading!",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            completedDownloads.forEach { summary ->
                var showMenu by remember { mutableStateOf(false) }
                Box {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPointerEvent(PointerEventType.Press) { event ->
                                when {
                                    event.buttons.isSecondaryPressed -> showMenu = true
                                    event.buttons.isPrimaryPressed -> onOpenMangaById(summary.mangaId)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MangaCoverImage(
                                coverUrl = summary.coverUrl,
                                refererUrl = summary.publicUrl,
                                contentDescription = summary.mangaTitle,
                                modifier = Modifier.width(60.dp).height(85.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = summary.mangaTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Downloaded",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${summary.downloadedChapterCount} chapter(s)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(
                                onClick = {
                                    downloadManager.deleteAllDownloadsForManga(summary.mangaId)
                                    refreshTick++
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete downloaded manga",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
// Right-Click Context Menu for Completed Downloads
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.width(230.dp)
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                            text = { Text("Open Manga") },
                            onClick = {
                                showMenu = false
                                onOpenMangaById(summary.mangaId)
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                            text = { Text("Open Folder") },
                            onClick = {
                                val folder = File(downloadManager.defaultDownloadsDir, summary.mangaId.toString())
                                if (folder.exists()) {
                                    openFolderCrossPlatform(folder)
                                }
                                showMenu = false
                            }
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            text = { Text("Delete Downloaded Manga", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                downloadManager.deleteAllDownloadsForManga(summary.mangaId)
                                refreshTick++
                                showMenu = false
                            }
                        )
                    }
                }
            }
        }
    }
}


@OptIn(DirectParsersAccess::class)
@Composable
private fun HistoryItemContextMenu(
    expanded: Boolean,
    entry: ReadingHistoryEntry,
    userStore: UserDataStore,
    service: MangaService,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onDataChanged: () -> Unit
) {
    val isFav = remember(expanded, entry.manga.id) { userStore.isFavorite(entry.manga.id) }
    val isNotifyOn = remember(expanded, entry.manga.id) { userStore.isNotifyEnabled(entry.manga.id) }
    val scope = rememberCoroutineScope()

    DropdownMenu(
        expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.width(240.dp)
    ) {
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
            text = { Text("Open Manga") },
            onClick = {
                onDismiss()
                onOpen()
            })
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.Rounded.DoneAll, contentDescription = null) },
            text = { Text("Clear NEW Badge") },
            onClick = {
                userStore.clearFavoriteNewChapterBadge(entry.manga.id)
                onDataChanged()
                onDismiss()
            }
        )
        DropdownMenuItem(leadingIcon = {
            Icon(
                if (isFav) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder, contentDescription = null
            )
        }, text = { Text(if (isFav) "Remove from Favorites" else "Add to Favorites") }, onClick = {
            val manga = entry.manga.toKotatsuManga()
            val src = runCatching { MangaParserSource.valueOf(entry.manga.sourceName) }.getOrNull()
            if (manga != null && src != null) {
                userStore.toggleFavorite(manga, src)
                onDataChanged()
            }
            onDismiss()
        })
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    if (isNotifyOn) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                    contentDescription = null
                )
            },
            text = {
                Text(
                    if (isNotifyOn) "New chapter alerts: ON" else "Check for new chapters & notify"
                )
            },
            onClick = {
                userStore.toggleHistoryNotify(entry)
                onDataChanged()
                onDismiss()
            }
        )
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null) },
            text = { Text("Reset Read Chapters") },
            onClick = {
                userStore.resetReadChapters(entry.manga.id)
                onDataChanged()
                onDismiss()
            })
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        DropdownMenuItem(leadingIcon = {
            Icon(
                Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error
            )
        }, text = { Text("Remove from History", color = MaterialTheme.colorScheme.error) }, onClick = {
            userStore.removeFromHistory(entry.manga.id)
            onDataChanged()
            onDismiss()
        })
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
            text = { Text("Check for Updates") },
            onClick = {
                onDismiss()
                scope.launch {
                    val source = runCatching { MangaParserSource.valueOf(entry.manga.sourceName) }.getOrNull()
                        ?: return@launch
                    runCatching {
                        val stub = Manga(
                            id = entry.manga.id,
                            title = entry.manga.title,
                            altTitles = emptySet(),
                            url = entry.manga.url,
                            publicUrl = entry.manga.publicUrl,
                            rating = -1f,
                            contentRating = ContentRating.SAFE,
                            coverUrl = entry.manga.coverUrl,
                            tags = emptySet(),
                            state = null,
                            authors = emptySet(),
                            largeCoverUrl = null,
                            description = null,
                            chapters = null,
                            source = source
                        )
                        val details = service.getMangaDetails(source, stub)
                        val freshChapters = details.chapters.orEmpty()
                        if (freshChapters.isNotEmpty()) {
                            userStore.updateCachedDetails(
                                manga = details,
                                source = source,
                                freshChapters = freshChapters,
                                isBackgroundUpdateCheck = true
                            )
                            onDataChanged()
                        }
                    }.onFailure {
                        if (it is kotlinx.coroutines.CancellationException) {
                            ensureActive()
                        }
                    }
                }
            }
        )

    }
}

@OptIn(DirectParsersAccess::class)
@Composable
fun MangaDetailsScreen(
    initialManga: Manga,
    source: MangaParserSource,
    service: MangaService,
    userStore: UserDataStore,
    appSettings: AppSettings,
    downloadManager: ChapterDownloadManager,
    onFavoriteToggled: () -> Unit,
    onReplaceManga: (Manga, MangaParserSource) -> Unit = { _, _ -> },
    onChapterClick: (Manga, List<MangaChapter>, Int, Int) -> Unit,
    onBack: () -> Unit,
    onSettingsChanged: (AppSettings) -> Unit = {}
) {

    val initialCache = remember(initialManga.id) { userStore.getCachedDetails(initialManga.id) }
    val previousChapterIds = remember(initialManga.id) {
        initialCache?.chapters?.map { it.id }?.toSet().orEmpty()
    }
    val openedNewChapterIds = remember(initialManga.id) {
        mutableStateListOf<Long>()
    }
    var cachedChapters by remember(initialManga.id) {
        mutableStateOf(initialCache?.chapters?.mapNotNull { it.toKotatsuChapter() }.orEmpty())
    }
    var detailedManga by remember { mutableStateOf(initialManga) }
    var isRefreshing by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isFavorite by remember(initialManga.id) { mutableStateOf(userStore.isFavorite(initialManga.id)) }
    var showTrackDialog by remember { mutableStateOf(false) }
    var boundTrackers by remember(detailedManga.id) {
        mutableStateOf(userStore.getTrackedBindings(detailedManga.id))
    }
    var historyRefreshTick by remember { mutableStateOf(0) }
    val historyEntry = remember(initialManga.id, historyRefreshTick) {
        userStore.getHistoryForManga(initialManga.id)
    }
    val scope = rememberCoroutineScope()
    val downloadTasks by downloadManager.tasks.collectAsState()
    val activeMangaTask = downloadTasks[detailedManga.id]?.takeIf {
        it.status == DownloadTaskStatus.DOWNLOADING || it.status == DownloadTaskStatus.PAUSED
    }
    var downloadRefreshTick by remember { mutableStateOf(0) }

    var chapterFilterQuery by remember { mutableStateOf("") }
    var sortChaptersAscending by remember { mutableStateOf(true) }
    var showUnreadOnly by remember { mutableStateOf(false) }
    var selectedBranch by remember(initialManga.id) { mutableStateOf<String?>(null) }
    var branchMenuExpanded by remember { mutableStateOf(false) }
    var showBatchSaveDialog by remember { mutableStateOf(false) }
    var detailsMenuExpanded by remember { mutableStateOf(false) }
    var showAlternativesDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialManga.id, source) {
        isRefreshing = true
        errorMessage = null
        userStore.clearNewChaptersBadge(initialManga.id)
        try {
            val fresh = service.getMangaDetails(source, initialManga)
            detailedManga = fresh
            val freshList = fresh.chapters.orEmpty()
            if (freshList.isNotEmpty()) {
                cachedChapters = freshList
                userStore.updateCachedDetails(
                    manga = fresh, source = source, freshChapters = freshList, isBackgroundUpdateCheck = false
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (cachedChapters.isEmpty()) {
                errorMessage = "Failed to load details: ${e.message}"
            }
        } finally {
            isRefreshing = false
        }
    }

    // Declare chapters & readIds BEFORE computing displayedChapters!
    val chapters: List<MangaChapter> = detailedManga.chapters?.takeIf { it.isNotEmpty() } ?: cachedChapters
    val availableBranches: List<String> = remember(chapters) {
        chapters.mapNotNull { it.branch?.trim()?.takeIf { b -> b.isNotEmpty() } }
            .distinct()
            .sorted()
    }
    // Normalize chapter order from Chapter 1 -> Latest even if the source lists newest first!
    val oldestToNewestPairs = remember(chapters) {
        val withNums = chapters.map { it.id to extractChapterNumber(it.number, it.title) }
        if (withNums.size >= 2 && withNums.first().second > withNums.last().second) {
            withNums.asReversed()
        } else {
            withNums
        }
    }

    val readIds: Set<Long> = remember(oldestToNewestPairs, historyEntry) {
        getEffectiveReadChapterIds(
            orderedFromFirstToLast = oldestToNewestPairs,
            explicitReadIds = historyEntry?.readChapterIds ?: emptySet(),
            lastChapterId = historyEntry?.lastChapterId
        )
    }


    val displayedChapters: List<Pair<Int, MangaChapter>> = remember(
        chapters, chapterFilterQuery, sortChaptersAscending, showUnreadOnly, selectedBranch, readIds
    ) {
        val indexed = chapters.mapIndexed { idx, ch -> idx to ch }
        val filtered = indexed.filter { (_, ch) ->
            val matchesQuery = chapterFilterQuery.isBlank() || (ch.title?.contains(
                chapterFilterQuery,
                ignoreCase = true
            ) == true) || ch.number.toString().contains(chapterFilterQuery)
            val matchesUnread = !showUnreadOnly || (ch.id !in readIds)
            val matchesBranch = selectedBranch == null || ch.branch?.trim() == selectedBranch
            matchesQuery && matchesUnread && matchesBranch
        }
        if (sortChaptersAscending) filtered else filtered.asReversed()
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(onClick = onBack) {
                Text("← Back")
            }
            Text(
                text = detailedManga.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Box {
                IconButton(onClick = { detailsMenuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                }

                DropdownMenu(
                    expanded = detailsMenuExpanded,
                    onDismissRequest = { detailsMenuExpanded = false },
                    modifier = Modifier.width(230.dp)
                ) {
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = null
                            )
                        },
                        text = { Text(if (isFavorite) "Remove from Favorites" else "Add to Favorites") },
                        onClick = {
                            isFavorite = userStore.toggleFavorite(detailedManga, source)
                            onFavoriteToggled()
                            detailsMenuExpanded = false
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                        text = { Text("Download Chapters") },
                        enabled = chapters.isNotEmpty(),
                        onClick = {
                            detailsMenuExpanded = false
                            showBatchSaveDialog = true
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                imageVector = if (boundTrackers.isNotEmpty()) Icons.Rounded.Sync else Icons.Rounded.AddLink,
                                contentDescription = null
                            )
                        },
                        text = { Text(if (boundTrackers.isEmpty()) "Track Series" else "Tracked (${boundTrackers.size})") },
                        onClick = {
                            detailsMenuExpanded = false
                            showTrackDialog = true
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.FindReplace, contentDescription = null) },
                        text = { Text("Find Alternatives") },
                        onClick = {
                            detailsMenuExpanded = false
                            showAlternativesDialog = true
                        }
                    )
                }
            }

        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            MangaCoverImage(
                coverUrl = detailedManga.largeCoverUrl ?: detailedManga.coverUrl,
                refererUrl = detailedManga.publicUrl,
                contentDescription = detailedManga.title,
                modifier = Modifier.width(140.dp).height(200.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                detailedManga.altTitles.firstOrNull()?.let { alt ->
                    Text(
                        text = alt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val authorText =
                    if (detailedManga.authors.isEmpty()) "Unknown" else detailedManga.authors.joinToString()
                Text(
                    "Author: $authorText", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    SuggestionChip(onClick = {}, label = { Text("Source: ${source.title}") })
                    SuggestionChip(onClick = {}, label = { Text("Status: ${detailedManga.state?.name ?: "Unknown"}") })
                    if (detailedManga.rating > 0f) {
                        val score10 = String.format("%.1f", detailedManga.rating * 10f)
                        SuggestionChip(onClick = {}, label = { Text("★ $score10 / 10") })
                    }
                }

                if (chapters.isNotEmpty()) {
                    val readCount = chapters.count { it.id in readIds }
                    val progressFraction = (readCount.toFloat() / chapters.size.toFloat()).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Progress ($readCount/${chapters.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = "${(progressFraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (detailedManga.tags.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(detailedManga.tags.toList()) { tag ->
                            AssistChip(
                                onClick = {},
                                label = { Text(tag.title, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                val cleanDesc = remember(detailedManga.description) {
                    cleanHtmlDescription(detailedManga.description)
                }
                Text(
                    text = cleanDesc.ifBlank { if (isRefreshing) "Loading synopsis..." else "No description available." },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )

                if (historyEntry != null && chapters.isNotEmpty()) {
                    val resumeIndex = chapters.indexOfFirst { it.id == historyEntry.lastChapterId }
                    if (resumeIndex >= 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = {
                                onChapterClick(detailedManga, chapters, resumeIndex, historyEntry.lastPageIndex)
                            }) {
                            Text("▶ Resume ${historyEntry.lastChapterTitle} (Page ${historyEntry.lastPageIndex + 1})")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(8.dp))

        // Chapter Filter, Unread Toggle & Ascending/Descending Sort Toolbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val newChaptersFound = remember(chapters, previousChapterIds, openedNewChapterIds.size) {
                if (previousChapterIds.isEmpty()) 0
                else chapters.count { it.id !in previousChapterIds && it.id !in openedNewChapterIds }
            }
            Text(
                text = when {
                    isRefreshing && chapters.isEmpty() -> "Loading chapters..."
                    isRefreshing -> "Chapters (${displayedChapters.size}/${chapters.size}) • Checking..."
                    newChaptersFound > 0 -> "Chapters (${displayedChapters.size}/${chapters.size}) • +$newChaptersFound NEW"
                    else -> "Chapters (${displayedChapters.size}/${chapters.size})"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.weight(1f))

            OutlinedTextField(
                value = chapterFilterQuery,
                onValueChange = { chapterFilterQuery = it },
                placeholder = { Text("Filter chapter...") },
                singleLine = true,
                modifier = Modifier.width(180.dp)
            )

            FilterChip(
                selected = showUnreadOnly,
                onClick = { showUnreadOnly = !showUnreadOnly },
                label = { Text("Unread") })
            if (availableBranches.size > 1) {
                Box {
                    OutlinedButton(onClick = { branchMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = selectedBranch ?: "All Branches (${availableBranches.size})",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    DropdownMenu(
                        expanded = branchMenuExpanded,
                        onDismissRequest = { branchMenuExpanded = false },
                        modifier = Modifier.width(220.dp).heightIn(max = 320.dp)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "All Branches (${chapters.size})",
                                    fontWeight = if (selectedBranch == null) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedBranch == null) MaterialTheme.colorScheme.primary else Color.Unspecified
                                )
                            },
                            onClick = {
                                selectedBranch = null
                                branchMenuExpanded = false
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        availableBranches.forEach { branchName ->
                            val count = chapters.count { it.branch?.trim() == branchName }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "$branchName ($count)",
                                        fontWeight = if (selectedBranch == branchName) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selectedBranch == branchName) MaterialTheme.colorScheme.primary else Color.Unspecified
                                    )
                                },
                                onClick = {
                                    selectedBranch = branchName
                                    branchMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedButton(onClick = { sortChaptersAscending = !sortChaptersAscending }) {
                Text(if (sortChaptersAscending) "Sort: Oldest ↑" else "Sort: Newest ↓")
            }
        }

        errorMessage?.let {
            Text(text = it, color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.height(8.dp))

        val listState = rememberLazyListState()
        // Auto-scroll chapter list to the last-read chapter when opening a previously read manga
        LaunchedEffect(historyEntry?.lastChapterId, displayedChapters.size) {
            val lastId = historyEntry?.lastChapterId ?: return@LaunchedEffect
            if (displayedChapters.isEmpty()) return@LaunchedEffect
            val targetListIndex = displayedChapters.indexOfFirst { (_, ch) -> ch.id == lastId }
            if (targetListIndex >= 0) {
                listState.scrollToItem((targetListIndex - 1).coerceAtLeast(0))
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize().padding(end = 12.dp)
            ) {
                items(displayedChapters, key = { it.second.id }) { (originalIndex, chapter) ->
                    val isRead = chapter.id in readIds
                    val isNewChapter = previousChapterIds.isNotEmpty() &&
                            chapter.id !in previousChapterIds &&
                            chapter.id !in openedNewChapterIds
                    val isDownloaded = remember(detailedManga.id, chapter.id, downloadRefreshTick, downloadTasks) {
                        downloadManager.isChapterDownloaded(detailedManga.id, chapter.id)
                    }
                    val isThisChapterDownloading =
                        activeMangaTask != null && activeMangaTask.currentChapterTitle == (chapter.title
                            ?: "Chapter ${chapter.number}")

                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            if (chapter.id !in openedNewChapterIds) {
                                openedNewChapterIds.add(chapter.id)
                            }
                            onChapterClick(detailedManga, chapters, originalIndex, 0)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isNewChapter) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                            Text(
                                text = chapter.title ?: "Chapter ${chapter.number}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isRead) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (isRead) {
                                Text(
                                    text = "✓ Read",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            chapter.scanlator?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            when {
                                isThisChapterDownloading -> {
                                    val totalP = activeMangaTask.currentChapterTotalPages
                                    val pageText =
                                        if (totalP > 0) "${activeMangaTask.currentChapterPage}/$totalP" else "..."
                                    Text(
                                        text = "Downloading ($pageText)...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                isDownloaded -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Downloaded",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(
                                            onClick = {
                                                downloadManager.deleteDownloadedChapter(detailedManga.id, chapter.id)
                                                downloadRefreshTick++
                                            }, modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete download",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                else -> {
                                    IconButton(
                                        onClick = {
                                            downloadManager.enqueueChaptersDownload(
                                                manga = detailedManga,
                                                chaptersToDownload = listOf(chapter),
                                                source = source,
                                                onChapterCompleted = { downloadRefreshTick++ })
                                        }, modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = "Download chapter",
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(listState),
                style = androidx.compose.foundation.ScrollbarStyle(
                    minimalHeight = 24.dp,
                    thickness = 10.dp,
                    shape = RoundedCornerShape(5.dp),
                    hoverDurationMillis = 300,
                    unhoverColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    hoverColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
                ),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 2.dp)
            )

        }
    }

    if (showBatchSaveDialog) {
        SaveMangaDownloadDialog(
            mangaTitle = detailedManga.title,
            totalChapters = chapters.size,
            defaultDir = downloadManager.defaultDownloadsDir,
            onDismiss = { showBatchSaveDialog = false },
            onConfirmSave = { mode, count, format ->
                showBatchSaveDialog = false
                val selectedChapters = when (mode) {
                    1 -> chapters.take(count)
                    2 -> chapters.filter { it.id !in readIds }.take(count)
                    else -> chapters
                }
                downloadManager.enqueueChaptersDownload(
                    manga = detailedManga,
                    chaptersToDownload = selectedChapters,
                    source = source,
                    format = format,
                    onChapterCompleted = { downloadRefreshTick++ })
            })
    }

    if (showTrackDialog) {
        var selectedTracker by remember { mutableStateOf("ANILIST") }
        var searchQuery by remember { mutableStateOf(detailedManga.title) }
        var searchHits by remember { mutableStateOf<List<TrackerSearchHit>>(emptyList()) }
        var isSearching by remember { mutableStateOf(false) }
        var statusMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showTrackDialog = false },
            title = { Text("Track Series", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ANILIST" to "AniList", "MANGABAKA" to "MangaBaka").forEach { (id, label) ->
                            FilterChip(
                                selected = selectedTracker == id,
                                onClick = {
                                    selectedTracker = id
                                    searchHits = emptyList()
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    boundTrackers.forEach { bound ->
                        Surface(tonalElevation = 2.dp, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${bound.trackerId}: ${bound.remoteTitle} (Ch. ${bound.lastSyncedChapter})",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    userStore.removeTrackedBinding(detailedManga.id, bound.trackerId)
                                    boundTrackers = userStore.getTrackedBindings(detailedManga.id)
                                }) {
                                    Text("Unbind", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    if (boundTrackers.isNotEmpty()) {
                        var isPulling by remember { mutableStateOf(false) }
                        OutlinedButton(
                            enabled = !isPulling && chapters.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                isPulling = true
                                statusMsg = null
                                scope.launch {
                                    var maxPulledChapter = 0
                                    val errors = mutableListOf<String>()
                                    for (bound in boundTrackers) {
                                        TrackerSyncService.fetchRemoteProgress(
                                            binding = bound,
                                            appSettings = appSettings,
                                            onSaveSettings = onSettingsChanged
                                        ).onSuccess { remoteCh ->
                                            if (remoteCh > maxPulledChapter) {
                                                maxPulledChapter = remoteCh
                                            }
                                            if (remoteCh > bound.lastSyncedChapter) {
                                                userStore.saveTrackedBinding(
                                                    detailedManga.id,
                                                    bound.copy(lastSyncedChapter = remoteCh)
                                                )
                                            }
                                        }.onFailure { err ->
                                            errors.add("${bound.trackerId}: ${err.message}")
                                        }
                                    }

                                    boundTrackers = userStore.getTrackedBindings(detailedManga.id)

                                    if (maxPulledChapter > 0) {
                                        val markedCount = userStore.applyRemoteProgress(
                                            manga = detailedManga,
                                            source = source,
                                            chapters = chapters,
                                            remoteChapterNumber = maxPulledChapter
                                        )
                                        historyRefreshTick++
                                        onFavoriteToggled()
                                        statusMsg = "Pulled Ch. $maxPulledChapter ($markedCount chapters marked read locally)!"
                                    } else if (errors.isNotEmpty()) {
                                        statusMsg = errors.joinToString(" | ")
                                    } else {
                                        statusMsg = "Remote progress is at Ch. 0 — nothing to pull."
                                    }
                                    isPulling = false
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isPulling) "Pulling Progress..." else "Pull Progress from Trackers")
                        }
                    }


                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Search Title") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = searchQuery.isNotBlank() && !isSearching,
                            onClick = {
                                isSearching = true
                                statusMsg = null
                                scope.launch {
                                    val token = if (selectedTracker == "ANILIST") appSettings.anilistAccessToken else appSettings.mangabakaAccessToken
                                    TrackerSyncService.searchSeries(selectedTracker, searchQuery, token)
                                        .onSuccess { searchHits = it }
                                        .onFailure { statusMsg = it.message }
                                    isSearching = false
                                }
                            }
                        ) {
                            Text(if (isSearching) "..." else "Search")
                        }
                    }

                    statusMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(searchHits) { hit ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val newBinding = TrackedMangaBinding(
                                        trackerId = hit.trackerId,
                                        remoteSeriesId = hit.remoteSeriesId,
                                        remoteTitle = hit.title,
                                        remoteUrl = hit.siteUrl,
                                        totalRemoteChapters = hit.totalChapters
                                    )
                                    userStore.saveTrackedBinding(detailedManga.id, newBinding)
                                    boundTrackers = userStore.getTrackedBindings(detailedManga.id)
                                    statusMsg = "Bound to ${hit.title}!"
                                }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(hit.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${hit.totalChapters ?: "?"} chapters",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTrackDialog = false }) { Text("Done") }
            }
        )
    }

    if (showAlternativesDialog) {
        var altQuery by remember { mutableStateOf(detailedManga.title) }
        var altHits by remember { mutableStateOf<List<Pair<MangaParserSource, Manga>>>(emptyList()) }
        var isSearchingAlt by remember { mutableStateOf(false) }
        var altStatus by remember { mutableStateOf("Searching other sources for \"${detailedManga.title}\"...") }
        var altSearchJob by remember { mutableStateOf<Job?>(null) }

        fun runAlternativeSearch(queryText: String) {
            altSearchJob?.cancel()
            altSearchJob = scope.launch {
                isSearchingAlt = true
                altHits = emptyList()
                val candidates = service.getFilteredSources(
                    language = appSettings.defaultLanguage,
                    hideNsfw = appSettings.hideNsfw
                ).filter {
                    it != source && (appSettings.enableAllSources || it.name !in appSettings.disabledSourceNames)
                }.take(appSettings.maxSearchSources)

                altStatus = "Scanning ${candidates.size} sources for \"$queryText\"..."
                try {
                    service.searchAcrossSources(
                        sourcesToSearch = candidates,
                        query = queryText,
                        sortOrder = SortOrder.POPULARITY,
                        hideNsfw = appSettings.hideNsfw,
                    ).collect { hit ->
                        val newPairs = hit.results.take(3).map { hit.source to it }
                        altHits = altHits + newPairs
                        altStatus = "Found ${altHits.size} match(es) so far..."
                    }
                    altStatus = if (altHits.isEmpty()) {
                        "No alternatives found. Try editing the search title above."
                    } else {
                        "Found ${altHits.size} alternative(s). Click one to replace this title:"
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    altStatus = "Search error: ${e.message}"
                } finally {
                    isSearchingAlt = false
                }
            }
        }

        LaunchedEffect(Unit) {
            runAlternativeSearch(altQuery)
        }

        AlertDialog(
            onDismissRequest = {
                altSearchJob?.cancel()
                showAlternativesDialog = false
            },
            title = {
                Column {
                    Text("Find Alternatives", fontWeight = FontWeight.Bold)
                    Text(
                        text = "Current source: ${source.title}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = altQuery,
                            onValueChange = { altQuery = it },
                            label = { Text("Alternative Title") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = altQuery.isNotBlank() && !isSearchingAlt,
                            onClick = { runAlternativeSearch(altQuery.trim()) }
                        ) {
                            Text(if (isSearchingAlt) "..." else "Search")
                        }
                    }

                    Text(
                        text = altStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(altHits, key = { "${it.first.name}_${it.second.id}" }) { (altSource, altManga) ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    altSearchJob?.cancel()
                                    showAlternativesDialog = false
                                    onReplaceManga(altManga, altSource)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MangaCoverImage(
                                        coverUrl = altManga.coverUrl,
                                        refererUrl = altManga.publicUrl,
                                        contentDescription = altManga.title,
                                        modifier = Modifier.width(48.dp).height(68.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = altManga.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Source: ${altSource.title} (${altSource.locale.uppercase()})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Icon(
                                        Icons.Rounded.SwapHoriz,
                                        contentDescription = "Replace with this source",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        altSearchJob?.cancel()
                        showAlternativesDialog = false
                    }
                ) {
                    Text("Close")
                }
            }
        )
    }

}

private fun buildReaderColorFilter(
    invert: Boolean,
    grayscale: Boolean,
    brightness: Float,
    contrast: Float,
    blueFilter: Boolean
): ColorFilter? {
    if (!invert && !grayscale && brightness == 0f && contrast == 1f && !blueFilter) {
        return null
    }
    val matrix = ColorMatrix()

    if (grayscale) {
        val sat = ColorMatrix().apply { setToSaturation(0f) }
        matrix.timesAssign(sat)
    }

    if (invert) {
        val inv = ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.timesAssign(inv)
    }

    if (contrast != 1f || brightness != 0f) {
        val t = (1f - contrast) / 2f * 255f + (brightness * 255f)
        val bc = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, t,
                0f, contrast, 0f, 0f, t,
                0f, 0f, contrast, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.timesAssign(bc)
    }

    if (blueFilter) {
        val warm = ColorMatrix(
            floatArrayOf(
                1.05f, 0f, 0f, 0f, 12f,
                0f, 0.98f, 0f, 0f, 6f,
                0f, 0f, 0.78f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.timesAssign(warm)
    }

    return ColorFilter.colorMatrix(matrix)
}


@OptIn(DirectParsersAccess::class)
@Composable
fun MangaPageImage(
    page: MangaPage,
    source: MangaParserSource,
    refererUrl: String,
    service: MangaService,
    contentScale: ContentScale,
    appSettings: AppSettings,
    alignment: Alignment = Alignment.Center,
    colorFilter: ColorFilter? = null,
    modifier: Modifier = Modifier
) {
    var resolvedUrl by remember(page) { mutableStateOf<String?>(null) }
    var resolveError by remember(page) { mutableStateOf<String?>(null) }
    LaunchedEffect(page) {
        resolvedUrl = null
        resolveError = null
        if (page.url.startsWith("file:", ignoreCase = true)) {
            resolvedUrl = page.url
            return@LaunchedEffect
        }
        try {
            resolvedUrl = withTimeoutOrNull(15_000L.milliseconds) {
                service.resolvePageImageUrl(source, page)
            } ?: throw IllegalStateException("Timed out resolving page URL")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            resolveError = e.message ?: "Failed to resolve page URL"
        }
    }

    val platformContext = LocalPlatformContext.current
    val finalUrl = resolvedUrl
    when {
        resolveError != null -> {
            Box(modifier = modifier.height(200.dp), contentAlignment = Alignment.Center) {
                Text("Page error: $resolveError", color = MaterialTheme.colorScheme.error)
            }
        }

        finalUrl == null -> {
            Box(modifier = modifier.height(300.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        else -> {
            var imageLoadError by remember(finalUrl) { mutableStateOf<String?>(null) }
            var isImageLoading by remember(finalUrl) { mutableStateOf(true) }
            var retryAttempt by remember(finalUrl) { mutableStateOf(0) }
            var slicedTiles by remember(finalUrl) { mutableStateOf<List<androidx.compose.ui.graphics.ImageBitmap>?>(null) }

            val baseReferer = remember(source, refererUrl) {
                runCatching { service.getSourceBaseUrl(source) }.getOrDefault(refererUrl)
            }
            val isLocalFile = finalUrl.startsWith("file:", ignoreCase = true)
            val effectiveUrl = remember(finalUrl, appSettings.imageProxyMode, appSettings.customImageProxyUrl, appSettings.dataSaverEnabled) {
                if (isLocalFile) finalUrl else service.applyImageProxy(finalUrl, appSettings)
            }
            val use32BitColor = appSettings.trueColor32Bit && !appSettings.dataSaverEnabled
            val targetSize = if (appSettings.dataSaverEnabled) {
                Size(coil3.size.Dimension.Pixels(1080), coil3.size.Dimension.Undefined)
            } else {
                Size.ORIGINAL
            }

            val request = remember(effectiveUrl, baseReferer, retryAttempt, appSettings.dataSaverEnabled) {
                val builder = if (isLocalFile) {
                    ImageRequest.Builder(platformContext).data(File(java.net.URI(effectiveUrl)))
                } else {
                    ImageRequest.Builder(platformContext)
                        .data(effectiveUrl)
                        .httpHeaders(NetworkHeaders.Builder().set("Referer", baseReferer).build())
                }
                builder
                    .size(targetSize)
                    .maxBitmapSize(Size.ORIGINAL)
                    .build()
            }

            LaunchedEffect(imageLoadError) {
                if (imageLoadError != null && retryAttempt < 2) {
                    delay(600L.milliseconds)
                    imageLoadError = null
                    isImageLoading = true
                    retryAttempt++
                }
            }

            val tiles = slicedTiles
            if (tiles != null) {
                // Render each <=2048px vertical slice at full horizontal resolution (bypasses 4096px GPU texture cap)
                Column(modifier = modifier) {
                    tiles.forEach { tileBitmap ->
                        Image(
                            bitmap = tileBitmap,
                            contentDescription = "Manga Page Slice",
                            contentScale = ContentScale.FillWidth,
                            colorFilter = colorFilter,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                Box(modifier = modifier, contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = request,
                        contentDescription = "Manga Page",
                        contentScale = contentScale,
                        alignment = alignment,
                        colorFilter = colorFilter,
                        filterQuality = if (use32BitColor || contentScale == ContentScale.Fit) FilterQuality.High else FilterQuality.Low,
                        onLoading = {
                            isImageLoading = true
                            imageLoadError = null
                        },
                        onSuccess = { state ->
                            isImageLoading = false
                            imageLoadError = null
                            // Slice tall webtoon strips (> 4096px) into crisp 2048px vertical chunks
                            val bmpImage = state.result.image as? coil3.BitmapImage
                            val skiaBitmap = bmpImage?.bitmap
                            if (skiaBitmap != null && skiaBitmap.height > 4096 && contentScale == ContentScale.FillWidth) {
                                val chunkHeight = 2048
                                val chunks = mutableListOf<androidx.compose.ui.graphics.ImageBitmap>()
                                var y = 0
                                while (y < skiaBitmap.height) {
                                    val h = minOf(chunkHeight, skiaBitmap.height - y)
                                    val sub = org.jetbrains.skia.Bitmap()
                                    if (skiaBitmap.extractSubset(sub, org.jetbrains.skia.IRect.makeXYWH(0, y, skiaBitmap.width, h))) {
                                        sub.setImmutable()
                                        chunks.add(sub.asComposeImageBitmap())
                                    }
                                    y += h
                                }
                                if (chunks.isNotEmpty()) {
                                    slicedTiles = chunks
                                }
                            }
                        },
                        onError = { state ->
                            isImageLoading = false
                            imageLoadError = state.result.throwable.message ?: "Unknown image error"
                        },
                        modifier = if (contentScale == ContentScale.FillWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
                    )

                    if (isImageLoading) {
                        CircularProgressIndicator(color = Color.White)
                    } else if (imageLoadError != null && retryAttempt >= 2) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Failed to load page: $imageLoadError",
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = {
                                imageLoadError = null
                                isImageLoading = true
                                retryAttempt++
                            }) {
                                Text("Retry Page", color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(DirectParsersAccess::class)
@Composable
private fun ChapterDetailsDialog(
    manga: Manga,
    chapter: MangaChapter,
    source: MangaParserSource,
    chapterIndex: Int,
    totalChapters: Int,
    currentPage: Int,
    totalPages: Int,
    isOffline: Boolean,
    onDismiss: () -> Unit
) {
    val formattedDate = remember(chapter.uploadDate) {
        if (chapter.uploadDate > 0L) {
            java.time.Instant.ofEpochMilli(chapter.uploadDate)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
                .format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy"))
        } else {
            "Unknown"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Chapter Details", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = manga.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    tonalElevation = 2.dp,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChapterDetailRow("Chapter Title", chapter.title ?: "Chapter ${chapter.number}")
                        ChapterDetailRow(
                            "Chapter Number",
                            if (chapter.number > 0f) chapter.number.toString().removeSuffix(".0") else "N/A"
                        )
                        if (chapter.volume > 0) {
                            ChapterDetailRow("Volume", "Vol. ${chapter.volume}")
                        }
                        ChapterDetailRow("Position in List", "${chapterIndex + 1} of $totalChapters")
                        ChapterDetailRow("Reading Progress", "Page $currentPage of $totalPages")
                        ChapterDetailRow("Source", source.title)
                        ChapterDetailRow("Scanlator / Group", chapter.scanlator?.takeIf { it.isNotBlank() } ?: "Unknown")
                        if (!chapter.branch.isNullOrBlank()) {
                            ChapterDetailRow("Branch / Language", chapter.branch!!)
                        }
                        ChapterDetailRow("Upload Date", formattedDate)
                        ChapterDetailRow(
                            "Playback Mode",
                            if (isOffline) "Offline (Downloaded on Disk)" else "Online Streaming"
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun ChapterDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}


@Composable
private fun ReaderOptionsSheetDialog(
    readerMode: ReaderMode,
    isRightToLeft: Boolean,
    webtoonWidthPercent: Float,
    autoScrollEnabled: Boolean,
    autoScrollSpeed: Float,
    onSelectMode: (ReaderMode, Boolean) -> Unit,
    onWebtoonWidthChange: (Float) -> Unit,
    onToggleAutoScroll: () -> Unit,
    onAutoScrollSpeedChange: (Float) -> Unit,
    onSaveCurrentPage: () -> Unit,
    onOpenChapterDetails: () -> Unit,
    onOpenColorCorrection: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismiss: () -> Unit
)
 {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Reader Options", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Read mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)

                // Segmented 4-button selector matching Screenshot 1!
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val options = listOf(
                        Triple("Standard", ReaderMode.SINGLE, false),
                        Triple("Right-to-left", ReaderMode.SINGLE, true),
                        Triple("Spread", ReaderMode.DOUBLE, isRightToLeft),
                        Triple("Webtoon", ReaderMode.WEBTOON, false)
                    )
                    options.forEachIndexed { index, (label, mode, rtl) ->
                        val isSelected = when (index) {
                            0 -> readerMode == ReaderMode.SINGLE && !isRightToLeft
                            1 -> readerMode == ReaderMode.SINGLE && isRightToLeft
                            2 -> readerMode == ReaderMode.DOUBLE
                            else -> readerMode == ReaderMode.WEBTOON
                        }
                        SegmentedButton(
                            selected = isSelected,
                            onClick = { onSelectMode(mode, rtl) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                // Minimize / Resize Webtoon Reading Pages width slider
                if (readerMode == ReaderMode.WEBTOON) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Webtoon Page Size (Minimize / Zoom)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${(webtoonWidthPercent * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = webtoonWidthPercent,
                            onValueChange = onWebtoonWidthChange,
                            valueRange = 0.35f..1.0f
                        )
                    }
                }

                HorizontalDivider()

                // Action rows matching Screenshot 1
                Surface(
                    onClick = {
                        onSaveCurrentPage()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.SaveAlt, contentDescription = null)
                        Text("Save page", style = MaterialTheme.typography.bodyLarge)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleAutoScroll() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SlowMotionVideo, contentDescription = null)
                        Text("Automatic scroll (Webtoon)", style = MaterialTheme.typography.bodyLarge)
                    }
                    Switch(checked = autoScrollEnabled, onCheckedChange = { onToggleAutoScroll() })
                }

                if (readerMode == ReaderMode.WEBTOON) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto-scroll speed", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = String.format("%.1fx", autoScrollSpeed / 3.5f),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = autoScrollSpeed,
                            onValueChange = onAutoScrollSpeedChange,
                            valueRange = 1.0f..14.0f
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                1.75f to "0.5x (Slow)",
                                3.5f to "1.0x",
                                5.25f to "1.5x",
                                7.0f to "2.0x (Fast)"
                            ).forEach { (speedVal, label) ->
                                FilterChip(
                                    selected = kotlin.math.abs(autoScrollSpeed - speedVal) < 0.25f,
                                    onClick = { onAutoScrollSpeedChange(speedVal) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }

                Surface(
                    onClick = {
                        onDismiss()
                        onOpenColorCorrection()
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null)
                        Text("Color correction", style = MaterialTheme.typography.bodyLarge)
                    }
                }

                Surface(
                    onClick = {
                        onDismiss()
                        onOpenChapterDetails()
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null)
                        Text("Chapter details", style = MaterialTheme.typography.bodyLarge)
                    }
                }


                Surface(
                    onClick = {
                        onDismiss()
                        onOpenAppSettings()
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null)
                        Text("Settings", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun ColorCorrectionDialog(
    appSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Color correction", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Button(onClick = onDismiss) { Text("Done") }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Invert colors", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = appSettings.readerInvertColors,
                        onCheckedChange = { onSettingsChanged(appSettings.copy(readerInvertColors = it)) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Grayscale", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = appSettings.readerGrayscale,
                        onCheckedChange = { onSettingsChanged(appSettings.copy(readerGrayscale = it)) }
                    )
                }

                Column {
                    Text("Brightness (${(appSettings.readerBrightness * 100).toInt()}%)", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = appSettings.readerBrightness,
                        onValueChange = { onSettingsChanged(appSettings.copy(readerBrightness = it)) },
                        valueRange = -0.5f..0.5f
                    )
                }

                Column {
                    Text("Contrast (${(appSettings.readerContrast * 100).toInt()}%)", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = appSettings.readerContrast,
                        onValueChange = { onSettingsChanged(appSettings.copy(readerContrast = it)) },
                        valueRange = 0.5f..2.0f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Yellowish background (blue filter)", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = appSettings.readerBlueFilter,
                        onCheckedChange = { onSettingsChanged(appSettings.copy(readerBlueFilter = it)) }
                    )
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = {
                    onSettingsChanged(
                        appSettings.copy(
                            readerInvertColors = false,
                            readerGrayscale = false,
                            readerBrightness = 0f,
                            readerContrast = 1f,
                            readerBlueFilter = false
                        )
                    )
                }
            ) {
                Text("Reset")
            }
        }
    )
}

@OptIn(ExperimentalComposeUiApi::class, DirectParsersAccess::class)
@Composable
fun MangaReaderScreen(
    manga: Manga,
    chapters: List<MangaChapter>,
    currentChapterIndex: Int,
    initialPageIndex: Int = 0,
    appSettings: AppSettings,
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    source: MangaParserSource,
    service: MangaService,
    downloadManager: ChapterDownloadManager,
    panelModelManager: PanelModelManager, // <-- ADD THIS LINE
    onProgressUpdated: (MangaChapter, Int) -> Unit,
    userStore: UserDataStore,
    onSelectChapterIndex: (Int) -> Unit,
    onBack: () -> Unit,
    onSettingsChanged: (AppSettings) -> Unit,
    onOpenSettings: () -> Unit
)
 {
    val currentChapter = chapters.getOrNull(currentChapterIndex) ?: return
    // Detect whether this source's chapter list is ordered newest-first (Ch 100 -> Ch 1) or oldest-first (Ch 1 -> Ch 100)
    val isNewestFirst = remember(chapters) {
        if (chapters.size < 2) false
        else {
            val firstNum = extractChapterNumber(chapters.first().number, chapters.first().title)
            val lastNum = extractChapterNumber(chapters.last().number, chapters.last().title)
            firstNum > lastNum
        }
    }
    val nextChapterIndex = if (isNewestFirst) currentChapterIndex - 1 else currentChapterIndex + 1
    val prevChapterIndex = if (isNewestFirst) currentChapterIndex + 1 else currentChapterIndex - 1

    var pages by remember(currentChapter.id) { mutableStateOf<List<MangaPage>>(emptyList()) }
    var isLoading by remember(currentChapter.id) { mutableStateOf(true) }
    var errorMessage by remember(currentChapter.id) { mutableStateOf<String?>(null) }
    val savedMangaReaderPrefs = remember(manga.id) { userStore.getPerMangaReaderSettings(manga.id) }

    var readerMode by remember(manga.id) {
        val modeName = savedMangaReaderPrefs?.readerModeName ?: appSettings.defaultReaderModeName
        mutableStateOf(runCatching { ReaderMode.valueOf(modeName) }.getOrDefault(ReaderMode.SINGLE))
    }
    var isRightToLeft by remember(manga.id) {
        mutableStateOf(savedMangaReaderPrefs?.isRightToLeft ?: appSettings.defaultRtl)
    }

    var currentPageIndex by remember(currentChapter.id) { mutableStateOf(initialPageIndex) }
    val scope = rememberCoroutineScope()
    var showControls by remember { mutableStateOf(true) }
    var hudInteractionTick by remember { mutableStateOf(0) }
    var zoomScale by remember { mutableStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    fun updateZoom(newScale: Float) {
        val clamped = newScale.coerceIn(1f, 4f)
        zoomScale = clamped
        if (clamped == 1f) {
            panOffset = Offset.Zero
        }
    }


    val bgOption = remember(appSettings.readerBackgroundName) {
        runCatching { ReaderBackgroundOption.valueOf(appSettings.readerBackgroundName) }
            .getOrDefault(ReaderBackgroundOption.DARK_GRAY)
    }
     var fitMode by remember(appSettings.readerFitModeName) {
         mutableStateOf(
             runCatching { ReaderFitMode.valueOf(appSettings.readerFitModeName) }
                 .getOrDefault(ReaderFitMode.FIT_SCREEN)
         )
     }
     val focusRequester = remember { FocusRequester() }
    val platformContext = LocalPlatformContext.current
    val webtoonScrollState = rememberLazyListState()
    val webtoonCurrentIndex by remember {
        derivedStateOf { webtoonScrollState.firstVisibleItemIndex }
    }
    val horizontalStripState = rememberLazyListState()
    val horizontalCurrentIndex by remember {
        derivedStateOf { horizontalStripState.firstVisibleItemIndex }
    }

    val modelStatuses by panelModelManager.statuses.collectAsState()
    var isPanelModeActive by remember { mutableStateOf(false) }
    var showPanelModelDownloadDialog by remember { mutableStateOf(false) }

     val panelCache = remember(currentChapter.id, appSettings.selectedPanelModel) {
         mutableStateMapOf<Int, Pair<Float, List<NormalizedPanelRect>>>()
     }
     var activePanelIndex by remember(currentChapter.id) { mutableStateOf(0) }

     val panelLoading = remember(currentChapter.id, appSettings.selectedPanelModel) { mutableStateMapOf<Int, Boolean>() }
     val panelFailed = remember(currentChapter.id, appSettings.selectedPanelModel) { mutableStateMapOf<Int, String>() }
     var panelRetryTick by remember { mutableStateOf(0) }
     val panelResultCache = remember {
         PanelResultCache(File(System.getProperty("user.home"), ".kotatsu-desktop"))
     }



     val pageStep = if (readerMode == ReaderMode.DOUBLE) 2 else 1

     fun goNextPage() {
         if (pages.isEmpty()) return

         // 1. Panel-by-Panel forward step (Single Page mode)
         if (isPanelModeActive && readerMode == ReaderMode.SINGLE) {
             val currentPanels = panelCache[currentPageIndex]?.second.orEmpty()
             if (activePanelIndex < currentPanels.lastIndex) {
                 activePanelIndex++
                 return
             }
             // Reached the final panel on this page -> reset to first panel of next page
             activePanelIndex = 0
         }

         // 2. Standard page / chapter navigation
         if (readerMode == ReaderMode.HORIZONTAL_STRIP) {
             if (horizontalCurrentIndex < pages.lastIndex) {
                 scope.launch { horizontalStripState.animateScrollToItem(horizontalCurrentIndex + 1) }
             } else if (nextChapterIndex in chapters.indices) {
                 onSelectChapterIndex(nextChapterIndex)
             }
             return
         }

         val next = currentPageIndex + pageStep
         if (next <= pages.lastIndex) {
             currentPageIndex = next
         } else if (nextChapterIndex in chapters.indices) {
             onSelectChapterIndex(nextChapterIndex)
         }
     }

     fun goPrevPage() {
         if (pages.isEmpty()) return

         // 1. Panel-by-Panel backward step (Single Page mode)
         if (isPanelModeActive && readerMode == ReaderMode.SINGLE) {
             if (activePanelIndex > 0) {
                 activePanelIndex--
                 return
             }
             // At panel 0 -> jump to the last panel of the previous page (if cached)
             val prevPageIdx = currentPageIndex - 1
             if (prevPageIdx >= 0) {
                 val prevPanels = panelCache[prevPageIdx]?.second.orEmpty()
                 activePanelIndex = if (prevPanels.isNotEmpty()) prevPanels.lastIndex else 0
                 currentPageIndex = prevPageIdx
                 return
             }
         }

         // 2. Standard page / chapter navigation
         if (readerMode == ReaderMode.HORIZONTAL_STRIP) {
             if (horizontalCurrentIndex > 0) {
                 scope.launch { horizontalStripState.animateScrollToItem(horizontalCurrentIndex - 1) }
             } else if (prevChapterIndex in chapters.indices) {
                 onSelectChapterIndex(prevChapterIndex)
             }
             return
         }

         val prev = currentPageIndex - pageStep
         if (prev >= 0) {
             currentPageIndex = prev
         } else if (currentPageIndex > 0) {
             currentPageIndex = 0
         } else if (prevChapterIndex in chapters.indices) {
             onSelectChapterIndex(prevChapterIndex)
         }
     }


     val activeAnchorIndex = when (readerMode) {
        ReaderMode.WEBTOON -> webtoonCurrentIndex
        ReaderMode.HORIZONTAL_STRIP -> horizontalCurrentIndex
        else -> currentPageIndex
    }

    var showChapterDetailsDialog by remember { mutableStateOf(false) }
    var showReaderOptionsSheet by remember { mutableStateOf(false) }
    var showColorCorrectionDialog by remember { mutableStateOf(false) }
    var autoScrollEnabled by remember { mutableStateOf(false) }
    var autoScrollSpeed by remember { mutableStateOf(3.5f) } // px per 16ms frame (~1.0x)

    var webtoonWidthPercent by remember(manga.id) {
        mutableStateOf((savedMangaReaderPrefs?.webtoonWidthPercent ?: appSettings.webtoonWidthPercent).coerceIn(0.35f, 1.0f))
    }
    var pendingReaderScopePrompt by remember { mutableStateOf<PerMangaReaderSettings?>(null) }

    val activeColorFilter = remember(
        appSettings.readerInvertColors,
        appSettings.readerGrayscale,
        appSettings.readerBrightness,
        appSettings.readerContrast,
        appSettings.readerBlueFilter
    ) {
        buildReaderColorFilter(
            invert = appSettings.readerInvertColors,
            grayscale = appSettings.readerGrayscale,
            brightness = appSettings.readerBrightness,
            contrast = appSettings.readerContrast,
            blueFilter = appSettings.readerBlueFilter
        )
    }
    // Smooth Auto-Scroll loop when enabled in Webtoon mode
    LaunchedEffect(autoScrollEnabled, readerMode) {
        if (autoScrollEnabled && readerMode == ReaderMode.WEBTOON) {
            while (autoScrollEnabled && webtoonScrollState.canScrollForward) {
                webtoonScrollState.scrollBy(autoScrollSpeed)
                delay(16L.milliseconds)
            }
            autoScrollEnabled = false
        }
    }



    LaunchedEffect(
        showControls,
        hudInteractionTick,
        isLoading,
        appSettings.hudAutoHideMillis,
        showReaderOptionsSheet,
        showColorCorrectionDialog,
        showChapterDetailsDialog
    ) {
        if (
            showControls &&
            !isLoading &&
            pages.isNotEmpty() &&
            appSettings.hudAutoHideMillis > 0L &&
            !showReaderOptionsSheet &&
            !showColorCorrectionDialog &&
            !showChapterDetailsDialog
        ) {
            delay(appSettings.hudAutoHideMillis.milliseconds)
            showControls = false
        }
    }


    LaunchedEffect(showControls, readerMode) {
        runCatching { focusRequester.requestFocus() }
    }
    // Chapter-scoped parallel preloader: never cancels mid-download when flipping pages rapidly!
    // Chapter-scoped preloader: yields to active visible page first, then gently buffers ahead
    LaunchedEffect(
        pages,
        currentChapter.id,
        appSettings.preloadPagesCount,
        appSettings.dataSaverEnabled,
        appSettings.reduceOffscreenQuality,
        appSettings.trueColor32Bit
    ) {
        val preloadCount = when {
            appSettings.dataSaverEnabled -> appSettings.preloadPagesCount.coerceAtMost(2).coerceAtLeast(0)
            else -> appSettings.preloadPagesCount
        }
        if (pages.isEmpty() || preloadCount == 0) return@LaunchedEffect

        delay((if (appSettings.dataSaverEnabled) 2500L else 1200L).milliseconds)

        val startIndex = (currentPageIndex + 1).coerceIn(0, pages.lastIndex)
        val endIndex = if (preloadCount < 0) {
            pages.lastIndex
        } else {
            (startIndex + preloadCount - 1).coerceAtMost(pages.lastIndex)
        }
        if (startIndex > endIndex) return@LaunchedEffect

        val imageLoader = SingletonImageLoader.get(platformContext)
        val baseReferer = runCatching { service.getSourceBaseUrl(source) }.getOrDefault(manga.publicUrl)
        val offscreenSize = if (appSettings.dataSaverEnabled) {
            Size(1080, 1920)
        } else {
            Size.ORIGINAL
        }
        val semaphore = Semaphore(permits = if (appSettings.dataSaverEnabled) 1 else 2)

        coroutineScope {
            (startIndex..endIndex).map { idx ->
                async {
                    semaphore.withPermit {
                        val upcomingPage = pages[idx]
                        if (upcomingPage.url.startsWith("file:", ignoreCase = true)) return@withPermit
                        try {
                            val resolvedUrl = service.resolvePageImageUrl(source, upcomingPage)
                            val prefetchRequest = ImageRequest.Builder(platformContext)
                                .data(resolvedUrl)
                                .size(offscreenSize)
                                .httpHeaders(NetworkHeaders.Builder().set("Referer", baseReferer).build())
                                .build()
                            imageLoader.execute(prefetchRequest)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                        }
                    }
                }
            }.awaitAll()
        }
    }

    LaunchedEffect(currentPageIndex, currentChapter.id) {
        zoomScale = 1f
        panOffset = Offset.Zero
        onProgressUpdated(currentChapter, currentPageIndex)
    }
    // Auto-sync chapter progress to AniList / MangaBaka on chapter completion
    LaunchedEffect(currentChapter.id, activeAnchorIndex, pages.size) {
        if (pages.isEmpty() || appSettings.incognitoMode) return@LaunchedEffect
        val isChapterCompleted = activeAnchorIndex >= (pages.lastIndex - 1).coerceAtLeast(0)
        if (!isChapterCompleted) return@LaunchedEffect

        val chapterNum = extractChapterNumber(currentChapter.number, currentChapter.title).toInt()
        if (chapterNum <= 0) return@LaunchedEffect

        val bindings = userStore.getTrackedBindings(manga.id)
        bindings.forEach { binding ->
            if (chapterNum > binding.lastSyncedChapter) {
                TrackerSyncService.updateProgress(
                    binding = binding,
                    chapterNumber = chapterNum,
                    appSettings = appSettings,
                    onSaveSettings = onSettingsChanged
                )


                    .onSuccess { updatedBinding ->
                        userStore.saveTrackedBinding(manga.id, updatedBinding)
                    }
            }
        }
    }
    LaunchedEffect(currentChapter.id) {
        isLoading = true
        errorMessage = null
        pages = emptyList()
        showControls = true
        try {
            val localPages = downloadManager.getLocalChapterPages(manga.id, currentChapter.id, source)
            pages = if (!localPages.isNullOrEmpty()) {
                localPages
            } else {
                withTimeoutOrNull(15_000L.milliseconds) {
                    service.getChapterPages(source, currentChapter)
                } ?: throw IllegalStateException("Timed out loading chapter pages from ${source.title}")
            }

            if (currentPageIndex > pages.lastIndex && pages.isNotEmpty()) {
                currentPageIndex = 0
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMessage = "Failed to load pages: ${e.message}"
        } finally {
            isLoading = false
        }
        runCatching { focusRequester.requestFocus() }
    }

     LaunchedEffect(isPanelModeActive, readerMode, currentPageIndex, pages, appSettings.selectedPanelModel, appSettings.panelDirection, panelRetryTick)
     {
         if (!isPanelModeActive || readerMode != ReaderMode.SINGLE || pages.isEmpty()) return@LaunchedEffect

         val variant = PanelModelVariant.entries.firstOrNull {
             it.id == appSettings.selectedPanelModel && panelModelManager.isInstalled(it)
         } ?: panelModelManager.installedVariants().firstOrNull() ?: return@LaunchedEffect
         val panelsRightToLeft = when (appSettings.panelDirection) {
             "RTL" -> true
             "LTR" -> false
             else -> isRightToLeft
         }
         for (targetIdx in currentPageIndex..currentPageIndex + 2) {
             val targetPage = pages.getOrNull(targetIdx) ?: break
             if (targetIdx in panelCache || panelFailed.containsKey(targetIdx)) continue

             // Saved result from an earlier session? Use it, no model run needed.
             val cacheKey = PanelResultCache.keyFor(variant, panelsRightToLeft, currentChapter.id, targetIdx, targetPage.url)
             val saved = panelResultCache.get(cacheKey)
             if (saved != null) {
                 panelCache[targetIdx] = saved.first to saved.second.ifEmpty { listOf(OnnxPanelDetector.FULL_PAGE) }
                 continue
             }

             panelLoading[targetIdx] = true
             try {
                 kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                     val resolved = service.resolvePageImageUrl(source, targetPage)
                     val bytes: ByteArray = if (resolved.startsWith("file:", ignoreCase = true)) {
                         File(java.net.URI(resolved)).readBytes()
                     } else {
                         val req = okhttp3.Request.Builder().url(resolved).header("Referer", manga.publicUrl).build()
                         service.httpClient.newCall(req).execute().use { resp ->
                             if (!resp.isSuccessful) error("HTTP ${resp.code}")
                             resp.body?.bytes() ?: error("Empty response")
                         }
                     }
                     val buffered = OnnxPanelDetector.decodeImage(bytes) ?: error("Could not decode page")
                     val detected = OnnxPanelDetector.detectPanels(
                         image = buffered, variant = variant,
                         modelManager = panelModelManager, isRightToLeft = panelsRightToLeft
                     )
                     val aspect = (buffered.width.toFloat() / buffered.height.toFloat()).coerceAtLeast(0.1f)
                     panelResultCache.put(cacheKey, aspect, detected)   // save for next time
                     panelCache[targetIdx] = aspect to detected.ifEmpty { listOf(OnnxPanelDetector.FULL_PAGE) }
                 }
             } catch (e: kotlinx.coroutines.CancellationException) {
                 throw e
             } catch (e: Throwable) {
                 System.err.println("[PanelDetector] page $targetIdx failed: $e")
                 panelFailed[targetIdx] = e.message ?: "Detection failed"
             } finally {
                 panelLoading.remove(targetIdx)
             }
         }
     }
     Box(
        modifier = Modifier.fillMaxSize().background(bgOption.color).focusRequester(focusRequester).focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when {
                        event.key == Key.Escape -> {
                            if (!isFullscreen) {
                                showControls = !showControls
                                if (showControls) hudInteractionTick++
                                true
                            } else {
                                false
                            }
                        }
                        event.key == Key.H -> {
                            showControls = !showControls
                            if (showControls) hudInteractionTick++
                            true
                        }

                        event.key == Key.Escape -> {
                            if (isFullscreen) {
                                onToggleFullscreen()
                            } else {
                                showControls = !showControls
                                if (showControls) hudInteractionTick++
                            }
                            true
                        }

                        event.isCtrlPressed && (event.key == Key.Equals || event.key == Key.NumPadAdd) -> {
                            updateZoom(zoomScale + 0.25f)
                            true
                        }

                        event.isCtrlPressed && (event.key == Key.Minus || event.key == Key.NumPadSubtract) -> {
                            updateZoom(zoomScale - 0.25f)
                            true
                        }

                        event.isCtrlPressed && event.key == Key.Zero -> {
                            updateZoom(1f)
                            true
                        }

                        readerMode != ReaderMode.WEBTOON && pages.isNotEmpty() && event.key == Key.Spacebar -> {
                            goNextPage()
                            true
                        }

                        readerMode != ReaderMode.WEBTOON && pages.isNotEmpty() && event.key == Key.DirectionRight -> {
                            if (isRightToLeft) goPrevPage() else goNextPage()
                            true
                        }

                        readerMode != ReaderMode.WEBTOON && pages.isNotEmpty() && event.key == Key.DirectionLeft -> {
                            if (isRightToLeft) goNextPage() else goPrevPage()
                            true
                        }
                        event.key == Key.N && nextChapterIndex in chapters.indices -> {
                            onSelectChapterIndex(nextChapterIndex)
                            true
                        }
                        event.key == Key.P && prevChapterIndex in chapters.indices -> {
                            onSelectChapterIndex(prevChapterIndex)
                            true
                        }



                        else -> false
                    }
                } else {
                    false
                }
            }.onPointerEvent(PointerEventType.Move) { event ->
                val y = event.changes.firstOrNull()?.position?.y ?: return@onPointerEvent
                if (y < 60f || y > size.height - 90f) {
                    showControls = true
                    hudInteractionTick++
                }
            }.onPointerEvent(PointerEventType.Scroll) { event ->
                val scrollDelta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                if (readerMode != ReaderMode.WEBTOON || event.keyboardModifiers.isCtrlPressed) {
                    if (scrollDelta < 0f) {
                        updateZoom(zoomScale + 0.2f)
                    } else if (scrollDelta > 0f) {
                        updateZoom(zoomScale - 0.2f)
                    }
                }
            }.pointerInput(zoomScale) {
                detectDragGestures { change, dragAmount ->
                    if (zoomScale > 1f) {
                        change.consume()
                        panOffset += dragAmount
                    }
                }
            }.pointerInput(readerMode, isRightToLeft, pages, currentChapterIndex) {
                detectTapGestures(onTap = { tapOffset ->
                    val width = size.width.toFloat()
                    if (readerMode != ReaderMode.WEBTOON && pages.isNotEmpty() && width > 0f) {
                        when {
                            tapOffset.x < width * 0.25f -> {
                                if (isRightToLeft) goNextPage() else goPrevPage()
                            }

                            tapOffset.x > width * 0.75f -> {
                                if (isRightToLeft) goPrevPage() else goNextPage()
                            }

                            else -> {
                                showControls = !showControls
                                if (showControls) hudInteractionTick++
                            }
                        }
                    } else {
                        showControls = !showControls
                        if (showControls) hudInteractionTick++
                    }
                }, onDoubleTap = {
                    if (zoomScale > 1f) updateZoom(1f) else updateZoom(2f)
                })
            }
        , contentAlignment = Alignment.Center
    ) {
        when {
            isLoading -> CircularProgressIndicator()
            errorMessage != null -> Text(errorMessage!!, color = MaterialTheme.colorScheme.error)
            pages.isEmpty() -> Text("No pages found for this chapter.", color = Color.White)
            readerMode == ReaderMode.WEBTOON -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = webtoonScrollState,
                        verticalArrangement = Arrangement.spacedBy(appSettings.webtoonPageGapDp.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panOffset.x
                            translationY = panOffset.y
                        }
                    ) {
                        items(pages) { page ->
                            MangaPageImage(
                                page = page,
                                source = source,
                                refererUrl = manga.publicUrl,
                                service = service,
                                appSettings = appSettings,
                                contentScale = ContentScale.FillWidth,
                                colorFilter = activeColorFilter,
                                modifier = Modifier.fillMaxWidth(webtoonWidthPercent)
                            )
                        }

                        item(key = "webtoon_chapter_footer") {
                            val nextChapter = chapters.getOrNull(nextChapterIndex)
                            val prevChapter = chapters.getOrNull(prevChapterIndex)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth(webtoonWidthPercent)
                                    .padding(vertical = 32.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                HorizontalDivider(color = Color.White.copy(alpha = 0.25f))
                                Text(
                                    text = "Finished: ${currentChapter.title ?: "Chapter ${currentChapter.number}"}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (prevChapter != null) {
                                        OutlinedButton(onClick = { onSelectChapterIndex(prevChapterIndex) }) {
                                            Text("← Prev Chapter", color = Color.White)
                                        }
                                    }
                                    if (nextChapter != null) {
                                        Button(
                                            onClick = { onSelectChapterIndex(nextChapterIndex) }
                                        ) {
                                            Text("Next: ${nextChapter.title ?: "Chapter ${nextChapter.number}"} →")
                                        }
                                    } else {
                                        OutlinedButton(onClick = onBack) {
                                            Text("Latest Chapter Reached • Back to List", color = Color.White)
                                        }
                                    }
                                }
                            }
                        }

                    }

                    if (showControls) {
                        VerticalScrollbar(
                            adapter = rememberScrollbarAdapter(webtoonScrollState),
                            interactionSource = remember { MutableInteractionSource() },
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                        )
                    }
                }
            }


            readerMode == ReaderMode.HORIZONTAL_STRIP -> {
                LazyRow(
                    state = horizontalStripState,
                    reverseLayout = isRightToLeft,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
                ) {
                    items(pages) { page ->
                        MangaPageImage(
                            page = page,
                            source = source,
                            refererUrl = manga.publicUrl,
                            service = service,
                            appSettings = appSettings,
                            contentScale = ContentScale.Fit,
                            colorFilter = activeColorFilter,
                            modifier = Modifier.fillParentMaxHeight().widthIn(min = 500.dp)
                        )
                    }
                }
            }



            readerMode == ReaderMode.SINGLE || readerMode == ReaderMode.DOUBLE -> {
                val currentPageEntry = panelCache[currentPageIndex]
                val currentPanels = currentPageEntry?.second.orEmpty()
                val pageAspectRatio = currentPageEntry?.first ?: 0.7f
                val activePanel = if (isPanelModeActive && readerMode == ReaderMode.SINGLE) {
                    currentPanels.getOrNull(activePanelIndex)
                } else null

                val targetPanelScale = if (activePanel != null) {
                    val fitByHeight = 0.90f / activePanel.height
                    val fitByWidth = (0.90f * (1.75f / pageAspectRatio)) / activePanel.width
                    minOf(fitByHeight, fitByWidth).coerceIn(1.2f, 4.5f)
                } else {
                    zoomScale
                }
                val animatedPanelScale by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = targetPanelScale,
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 280),
                    label = "PanelZoomScale"
                )
                val animatedPanelCenterX by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = activePanel?.centerX ?: 0.5f,
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 280),
                    label = "PanelCenterX"
                )
                val animatedPanelCenterY by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = activePanel?.centerY ?: 0.5f,
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 280),
                    label = "PanelCenterY"
                )

                val transitionStyle = remember(appSettings.pageTransitionStyle) {
                    runCatching { PageTransitionStyle.valueOf(appSettings.pageTransitionStyle) }
                        .getOrDefault(PageTransitionStyle.SLIDE)
                }

                androidx.compose.animation.AnimatedContent(
                    targetState = currentPageIndex,
                    transitionSpec = {
                        val goingForward = targetState > initialState
                        val dirSign = if (goingForward != isRightToLeft) 1 else -1
                        when (transitionStyle) {
                            PageTransitionStyle.NONE -> {
                                androidx.compose.animation.EnterTransition.None togetherWith
                                        androidx.compose.animation.ExitTransition.None
                            }
                            PageTransitionStyle.FADE -> {
                                fadeIn(androidx.compose.animation.core.tween(200)) togetherWith
                                        fadeOut(androidx.compose.animation.core.tween(200))
                            }
                            PageTransitionStyle.SLIDE -> {
                                (androidx.compose.animation.slideInHorizontally(
                                    animationSpec = androidx.compose.animation.core.tween(240),
                                    initialOffsetX = { fullWidth -> dirSign * fullWidth }
                                ) + fadeIn(androidx.compose.animation.core.tween(180))) togetherWith
                                        (androidx.compose.animation.slideOutHorizontally(
                                            animationSpec = androidx.compose.animation.core.tween(240),
                                            targetOffsetX = { fullWidth -> -dirSign * fullWidth }
                                        ) + fadeOut(androidx.compose.animation.core.tween(180)))
                            }
                            PageTransitionStyle.CURL_DEPTH -> {
                                (androidx.compose.animation.slideInHorizontally(
                                    animationSpec = androidx.compose.animation.core.tween(260),
                                    initialOffsetX = { fullWidth -> dirSign * (fullWidth / 3) }
                                ) + androidx.compose.animation.scaleIn(
                                    initialScale = 0.94f,
                                    animationSpec = androidx.compose.animation.core.tween(260)
                                ) + fadeIn(androidx.compose.animation.core.tween(220))) togetherWith
                                        (androidx.compose.animation.scaleOut(
                                            targetScale = 0.92f,
                                            animationSpec = androidx.compose.animation.core.tween(260)
                                        ) + fadeOut(androidx.compose.animation.core.tween(220)))
                            }
                        }
                    },
                    label = "ReaderPageTransition",
                    modifier = Modifier.fillMaxSize()
                ) { animatedPageIndex ->
                    if (readerMode == ReaderMode.SINGLE) {
                        val activePage = pages.getOrNull(animatedPageIndex)
                        if (activePage != null) {
                            MangaPageImage(
                                page = activePage,
                                source = source,
                                refererUrl = manga.publicUrl,
                                service = service,
                                appSettings = appSettings,
                                contentScale = ContentScale.Fit,
                                colorFilter = activeColorFilter,
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    if (isPanelModeActive && activePanel != null && size.width > 0f && size.height > 0f) {
                                        val boxAspect = size.width / size.height
                                        val renderedW: Float
                                        val renderedH: Float
                                        if (pageAspectRatio < boxAspect) {
                                            renderedH = size.height
                                            renderedW = size.height * pageAspectRatio
                                        } else {
                                            renderedW = size.width
                                            renderedH = size.width / pageAspectRatio
                                        }

                                        // Exact scale needed so the panel fills 90% of the limiting screen dimension
                                        val panelPxW = activePanel.width * renderedW
                                        val panelPxH = activePanel.height * renderedH
                                        val exactFillScale = minOf(
                                            (size.width * 0.90f) / panelPxW,
                                            (size.height * 0.90f) / panelPxH
                                        ).coerceIn(1.2f, 4.5f)

                                        // Blend smoothly with animatedPanelScale so page/panel transitions stay fluid
                                        val effectiveScale = if (targetPanelScale > 0f) {
                                            animatedPanelScale * (exactFillScale / targetPanelScale)
                                        } else {
                                            exactFillScale
                                        }

                                        scaleX = effectiveScale
                                        scaleY = effectiveScale
                                        translationX = (0.5f - animatedPanelCenterX) * renderedW * effectiveScale
                                        translationY = (0.5f - animatedPanelCenterY) * renderedH * effectiveScale
                                    } else {
                                        scaleX = zoomScale
                                        scaleY = zoomScale
                                        translationX = panOffset.x
                                        translationY = panOffset.y
                                    }
                                }
                            )
                        }
                    }
                    else {
                        val firstPage = pages.getOrNull(animatedPageIndex)
                        if (firstPage != null) {
                            val secondPage = pages.getOrNull(animatedPageIndex + 1)
                            val leftPage = if (isRightToLeft) secondPage else firstPage
                            val rightPage = if (isRightToLeft) firstPage else secondPage
                            Row(
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (leftPage != null) {
                                    MangaPageImage(
                                        page = leftPage,
                                        source = source,
                                        refererUrl = manga.publicUrl,
                                        service = service,
                                        appSettings = appSettings,
                                        contentScale = fitMode.contentScale,
                                        colorFilter = activeColorFilter,
                                        alignment = Alignment.CenterEnd,
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                                if (rightPage != null) {
                                    MangaPageImage(
                                        page = rightPage,
                                        source = source,
                                        refererUrl = manga.publicUrl,
                                        service = service,
                                        appSettings = appSettings,
                                        contentScale = fitMode.contentScale,
                                        colorFilter = activeColorFilter,
                                        alignment = Alignment.CenterStart,
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

        }
        AnimatedVisibility(
            visible = showControls,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                modifier = Modifier.fillMaxWidth().background(Color(0xD9161616))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onBack) {
                    Text("← Chapters", color = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = manga.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val chapterLabel = currentChapter.title ?: "Chapter ${currentChapter.number}"
                    val incognitoSuffix = if (appSettings.incognitoMode) " • 🕶 Incognito" else ""
                    Text(
                        text = "$chapterLabel$incognitoSuffix",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.LightGray,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = {
                        hudInteractionTick++
                        updateZoom(zoomScale - 0.25f)
                    }, enabled = zoomScale > 1f
                ) {
                    Text("-", color = Color.White)
                }
                TextButton(
                    onClick = {
                        hudInteractionTick++
                        updateZoom(1f)
                    }) {
                    Text("${(zoomScale * 100).toInt()}%", color = Color.White)
                }
                OutlinedButton(
                    onClick = {
                        hudInteractionTick++
                        updateZoom(zoomScale + 0.25f)
                    }, enabled = zoomScale < 4f
                ) {
                    Text("+", color = Color.White)
                }
                FilterChip(selected = true, onClick = {
                    hudInteractionTick++
                    val modes = ReaderMode.entries
                    readerMode = modes[(readerMode.ordinal + 1) % modes.size]
                    updateZoom(1f)
                }, label = { Text("Mode: ${readerMode.label}") })
                if (readerMode == ReaderMode.DOUBLE) {
                    FilterChip(selected = isRightToLeft, onClick = {
                        hudInteractionTick++
                        isRightToLeft = !isRightToLeft
                    }, label = { Text(if (isRightToLeft) "RTL" else "LTR") })
                    OutlinedButton(
                        onClick = {
                            hudInteractionTick++
                            currentPageIndex = if (currentPageIndex == 0 && pages.size > 1) 1
                            else (currentPageIndex - 1).coerceAtLeast(0)
                        }) {
                        Text("Shift Spread", color = Color.White)
                    }
                }
                FilterChip(
                    selected = isPanelModeActive,
                    onClick = {
                        hudInteractionTick++
                        if (isPanelModeActive) {
                            isPanelModeActive = false
                        } else if (panelModelManager.installedVariants().isNotEmpty()) {
                            panelFailed.clear()
                            isPanelModeActive = true
                        } else {
                            showPanelModelDownloadDialog = true
                        }
                    },
                    label = { Text(if (isPanelModeActive) "Panel View: ON" else "Panel View") }
                )

                OutlinedButton(
                    onClick = {
                        hudInteractionTick++
                        onToggleFullscreen()
                    }) {
                    Text(if (isFullscreen) "Exit Fullscreen (F11)" else "Fullscreen (F11)", color = Color.White)
                }
                OutlinedButton(
                    onClick = { onSelectChapterIndex(prevChapterIndex) },
                    enabled = prevChapterIndex in chapters.indices
                ) {
                    Text("Prev Ch", color = Color.White)
                }
                OutlinedButton(
                    onClick = { onSelectChapterIndex(nextChapterIndex) },
                    enabled = nextChapterIndex in chapters.indices
                ) {
                    Text("Next Ch", color = Color.White)
                }

            }
        }
        AnimatedVisibility(
            visible = showControls && pages.isNotEmpty(),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xDD121212))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "${activeAnchorIndex + 1} / ${pages.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge
                )
                val currentPagePanels = panelCache[currentPageIndex]?.second.orEmpty()
                if (isPanelModeActive && readerMode == ReaderMode.SINGLE && currentPagePanels.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Panel ${(activePanelIndex + 1).coerceIn(1, currentPagePanels.size)} / ${currentPagePanels.size}",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Slider(
                    value = activeAnchorIndex.toFloat(),
                    onValueChange = { newVal ->
                        hudInteractionTick++
                        val target = newVal.toInt().coerceIn(0, pages.lastIndex)
                        when (readerMode) {
                            ReaderMode.WEBTOON -> {
                                scope.launch { webtoonScrollState.scrollToItem(target) }
                            }
                            ReaderMode.HORIZONTAL_STRIP -> {
                                scope.launch { horizontalStripState.scrollToItem(target) }
                            }
                            else -> {
                                currentPageIndex = target
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            }
                        }
                    },
                    valueRange = 0f..pages.lastIndex.coerceAtLeast(1).toFloat(),
                    modifier = Modifier.weight(1f)
                )

                // 3-Dot Menu Button on the bottom right of the progress bar!
                IconButton(
                    onClick = {
                        hudInteractionTick++
                        showReaderOptionsSheet = true
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Reader Options",
                        tint = Color.White
                    )
                }
            }
        }
         AnimatedVisibility(
             visible = isPanelModeActive && readerMode == ReaderMode.SINGLE &&
                     pages.isNotEmpty() && panelCache[currentPageIndex] == null,
             enter = fadeIn() + slideInVertically { -it },
             exit = fadeOut() + slideOutVertically { -it },
             modifier = Modifier.align(Alignment.TopCenter).padding(top = 72.dp)
         ) {
             Surface(color = Color(0xE6121212), shape = RoundedCornerShape(24.dp)) {
                 Row(
                     modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                     verticalAlignment = Alignment.CenterVertically,
                     horizontalArrangement = Arrangement.spacedBy(10.dp)
                 ) {
                     val failure = panelFailed[currentPageIndex]
                     if (failure == null) {
                         CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                         Text("Detecting panels… you can keep reading", color = Color.White,
                             style = MaterialTheme.typography.labelLarge)
                     } else {
                         Text("Couldn't detect panels on this page", color = Color.White,
                             style = MaterialTheme.typography.labelLarge)
                         TextButton(onClick = { panelFailed.remove(currentPageIndex); panelRetryTick++ }) {
                             Text("Retry")
                         }
                     }
                 }
             }
         }
         if (!showControls && appSettings.showCornerPageCounter && pages.isNotEmpty()) {
             val currentPagePanels = panelCache[currentPageIndex]?.second.orEmpty()
             val panelSuffix = if (isPanelModeActive && readerMode == ReaderMode.SINGLE && currentPagePanels.isNotEmpty()) {
                 " • Panel ${(activePanelIndex + 1).coerceIn(1, currentPagePanels.size)}/${currentPagePanels.size}"
             } else ""

             Surface(
                 color = Color(0x99161616),
                 shape = RoundedCornerShape(12.dp),
                 modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
             ) {
                 Text(
                     text = "${activeAnchorIndex + 1} / ${pages.size}$panelSuffix",
                     style = MaterialTheme.typography.labelMedium,
                     color = Color.White,
                     modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                 )
             }
         }

        if (autoScrollEnabled && readerMode == ReaderMode.WEBTOON) {
            Surface(
                color = Color(0xCC161616),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = if (showControls) 72.dp else 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { autoScrollSpeed = (autoScrollSpeed - 0.875f).coerceAtLeast(1.0f) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Slower", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = String.format("%.1fx", autoScrollSpeed / 3.5f),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    IconButton(
                        onClick = { autoScrollSpeed = (autoScrollSpeed + 0.875f).coerceAtMost(14.0f) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Faster", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { autoScrollEnabled = false },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = "Stop auto-scroll", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        if (showReaderOptionsSheet) {

            ReaderOptionsSheetDialog(
                readerMode = readerMode,
                isRightToLeft = isRightToLeft,
                webtoonWidthPercent = webtoonWidthPercent,
                autoScrollEnabled = autoScrollEnabled,
                autoScrollSpeed = autoScrollSpeed,
                onSelectMode = { newMode, rtl ->
                    readerMode = newMode
                    isRightToLeft = rtl
                    updateZoom(1f)
                    pendingReaderScopePrompt = PerMangaReaderSettings(
                        readerModeName = newMode.name,
                        isRightToLeft = rtl,
                        webtoonWidthPercent = webtoonWidthPercent
                    )
                },
                onWebtoonWidthChange = { newPercent ->
                    webtoonWidthPercent = newPercent
                    pendingReaderScopePrompt = PerMangaReaderSettings(
                        readerModeName = readerMode.name,
                        isRightToLeft = isRightToLeft,
                        webtoonWidthPercent = newPercent
                    )
                },
                onToggleAutoScroll = {
                    autoScrollEnabled = !autoScrollEnabled
                },
                onAutoScrollSpeedChange = { autoScrollSpeed = it },
                onOpenChapterDetails = {
                    showChapterDetailsDialog = true
                },
                onSaveCurrentPage = {
                    val activePage = pages.getOrNull(activeAnchorIndex)
                    if (activePage != null) {
                        scope.launch {
                            runCatching {
                                val resolved = service.resolvePageImageUrl(source, activePage)
                                val outDir = File(downloadManager.defaultDownloadsDir, "saved_pages").apply { mkdirs() }
                                val outFile = File(outDir, "${manga.title.replace(Regex("[^a-zA-Z0-9._-]"), "_")}_p${activeAnchorIndex + 1}.jpg")
                                val req = okhttp3.Request.Builder()
                                    .url(resolved)
                                    .header("Referer", manga.publicUrl)
                                    .build()
                                service.httpClient.newCall(req).execute().use { resp ->
                                    resp.body?.bytes()?.let { outFile.writeBytes(it) }
                                }

                            }.onFailure {
                                if (it is kotlinx.coroutines.CancellationException) {
                                    ensureActive()
                                }
                            }
                        }
                    }
                },
                onOpenColorCorrection = {
                    showColorCorrectionDialog = true
                },
                onOpenAppSettings = {
                    onOpenSettings()
                },
                onDismiss = {
                    showReaderOptionsSheet = false
                    hudInteractionTick++
                }

            )


        }

        if (showPanelModelDownloadDialog) {
            var chosenVariant by remember {
                mutableStateOf(
                    runCatching { PanelModelVariant.valueOf(appSettings.selectedPanelModel) }
                        .getOrDefault(PanelModelVariant.FAST_10MB)
                )
            }
            val activeStatus = modelStatuses[chosenVariant] ?: ModelDownloadStatus.NotInstalled
            val isDownloading = activeStatus is ModelDownloadStatus.Downloading

            AlertDialog(
                onDismissRequest = { if (!isDownloading) showPanelModelDownloadDialog = false },
                title = { Text("Download Panel Detection AI", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Choose an AI model to detect manga panels on your device. You can switch or delete models anytime in Settings → Reader.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        PanelModelVariant.entries.forEach { variant ->
                            val status = modelStatuses[variant]
                            val isSelected = chosenVariant == variant
                            Card(
                                onClick = { if (!isDownloading) chosenVariant = variant },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { if (!isDownloading) chosenVariant = variant }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${variant.displayName} (${variant.sizeLabel})",
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = variant.description,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        if (status is ModelDownloadStatus.Installed) {
                                            Text(
                                                text = "Already downloaded",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (activeStatus is ModelDownloadStatus.Downloading) {
                            LinearProgressIndicator(
                                progress = { activeStatus.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Downloading ${chosenVariant.displayName}: ${(activeStatus.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall
                            )
                        } else if (activeStatus is ModelDownloadStatus.Error) {
                            Text(
                                text = activeStatus.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isDownloading,
                        onClick = {
                            onSettingsChanged(appSettings.copy(selectedPanelModel = chosenVariant.id))
                            if (panelModelManager.isInstalled(chosenVariant)) {
                                isPanelModeActive = true
                                showPanelModelDownloadDialog = false
                            } else {
                                scope.launch {
                                    panelModelManager.downloadModel(chosenVariant)
                                    if (panelModelManager.isInstalled(chosenVariant)) {
                                        isPanelModeActive = true
                                        showPanelModelDownloadDialog = false
                                    }
                                }
                            }
                        }
                    ) {
                        Text(
                            if (panelModelManager.isInstalled(chosenVariant)) "Enable"
                            else "Download (${chosenVariant.sizeLabel})"
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isDownloading,
                        onClick = { showPanelModelDownloadDialog = false }
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }


        if (showColorCorrectionDialog) {
            ColorCorrectionDialog(
                appSettings = appSettings,
                onSettingsChanged = onSettingsChanged,
                onDismiss = {
                    showColorCorrectionDialog = false
                    hudInteractionTick++
                }
            )
        }

        if (showChapterDetailsDialog) {
            ChapterDetailsDialog(
                manga = manga,
                chapter = currentChapter,
                source = source,
                chapterIndex = currentChapterIndex,
                totalChapters = chapters.size,
                currentPage = (activeAnchorIndex + 1).coerceAtLeast(1),
                totalPages = pages.size,
                isOffline = pages.firstOrNull()?.url?.startsWith("file:", ignoreCase = true) == true,
                onDismiss = {
                    showChapterDetailsDialog = false
                    hudInteractionTick++
                }
            )
        }

        pendingReaderScopePrompt?.let { pendingPrefs ->
            AlertDialog(
                onDismissRequest = {
                    userStore.savePerMangaReaderSettings(manga.id, pendingPrefs)
                    pendingReaderScopePrompt = null
                    hudInteractionTick++
                },
                title = {
                    Text("Apply Reader Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(
                        "Would you like to remember these reader options only for \"${manga.title}\" or apply them globally as your default for all manga?"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            userStore.savePerMangaReaderSettings(manga.id, pendingPrefs)
                            onSettingsChanged(
                                appSettings.copy(
                                    defaultReaderModeName = pendingPrefs.readerModeName,
                                    defaultRtl = pendingPrefs.isRightToLeft,
                                    webtoonWidthPercent = pendingPrefs.webtoonWidthPercent
                                )
                            )
                            pendingReaderScopePrompt = null
                            hudInteractionTick++
                        }
                    ) {
                        Text("Globally (All Manga)")
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = {
                            userStore.savePerMangaReaderSettings(manga.id, pendingPrefs)
                            pendingReaderScopePrompt = null
                            hudInteractionTick++
                        }
                    ) {
                        Text("This Manga Only")
                    }
                }
            )
        }


    }


}