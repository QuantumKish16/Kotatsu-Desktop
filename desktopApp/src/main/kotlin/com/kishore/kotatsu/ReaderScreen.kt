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
     val savedMangaReaderPrefs = remember(manga.id) { userStore.getPerMangaReaderSettings(manga.id) }
     val savedBranch = savedMangaReaderPrefs?.selectedBranch

     val effectiveChapters = remember(chapters, savedBranch) {
         if (savedBranch == null) {
             chapters
         } else {
             chapters.filter { it.branch?.trim() == savedBranch }.ifEmpty { chapters }
         }
     }

     val effectiveChapterIndex = remember(effectiveChapters, chapters, currentChapterIndex) {
         val targetId = chapters.getOrNull(currentChapterIndex)?.id
         effectiveChapters.indexOfFirst { it.id == targetId }.coerceAtLeast(0)
     }

     val currentChapter = effectiveChapters.getOrNull(effectiveChapterIndex) ?: return
    // Detect whether this source's chapter list is ordered newest-first (Ch 100 -> Ch 1) or oldest-first (Ch 1 -> Ch 100)
     val isNewestFirst = remember(effectiveChapters) {
         if (effectiveChapters.size < 2) false
         else {
             val firstNum = extractChapterNumber(effectiveChapters.first().number, effectiveChapters.first().title)
             val lastNum = extractChapterNumber(effectiveChapters.last().number, effectiveChapters.last().title)
             firstNum > lastNum
         }
     }
     val nextChapterIndex = if (isNewestFirst) effectiveChapterIndex - 1 else effectiveChapterIndex + 1
     val prevChapterIndex = if (isNewestFirst) effectiveChapterIndex + 1 else effectiveChapterIndex - 1
     fun selectEffectiveChapter(effIdx: Int) {
         val targetChapter = effectiveChapters.getOrNull(effIdx) ?: return
         val originalIdx = chapters.indexOfFirst { it.id == targetChapter.id }
         if (originalIdx >= 0) {
             onSelectChapterIndex(originalIdx)
         }
     }

     var pages by remember(currentChapter.id) { mutableStateOf<List<MangaPage>>(emptyList()) }
    var isLoading by remember(currentChapter.id) { mutableStateOf(true) }
    var errorMessage by remember(currentChapter.id) { mutableStateOf<String?>(null) }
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
     var rotationDegrees by remember(appSettings.readerRotationDegrees) {
         mutableStateOf(appSettings.readerRotationDegrees)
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
     val runtimeStatus by OnnxRuntimeLoader.runtimeStatus.collectAsState()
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
             } else if (nextChapterIndex in effectiveChapters.indices) {
                 selectEffectiveChapter(nextChapterIndex)
             }
             return
         }

         val next = currentPageIndex + pageStep
         if (next <= pages.lastIndex) {
             currentPageIndex = next
         } else if (nextChapterIndex in effectiveChapters.indices) {
             selectEffectiveChapter(nextChapterIndex)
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
             } else if (prevChapterIndex in effectiveChapters.indices) {
                 selectEffectiveChapter(prevChapterIndex)
             }
             return
         }

         val prev = currentPageIndex - pageStep
         if (prev >= 0) {
             currentPageIndex = prev
         } else if (currentPageIndex > 0) {
             currentPageIndex = 0
         } else if (prevChapterIndex in effectiveChapters.indices) {
             selectEffectiveChapter(prevChapterIndex)
         }
     }


     val activeAnchorIndex = when (readerMode) {
        ReaderMode.WEBTOON -> webtoonCurrentIndex
        ReaderMode.HORIZONTAL_STRIP -> horizontalCurrentIndex
        else -> currentPageIndex
    }

    var showChapterDetailsDialog by remember { mutableStateOf(false) }
     var showChapterListDialog by remember { mutableStateOf(false) }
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
         showChapterDetailsDialog,
         showChapterListDialog
     ) {
         if (
             showControls &&
             !isLoading &&
             pages.isNotEmpty() &&
             appSettings.hudAutoHideMillis > 0L &&
             !showReaderOptionsSheet &&
             !showColorCorrectionDialog &&
             !showChapterDetailsDialog &&
             !showChapterListDialog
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

         val spec = panelModelManager.resolveActiveSpec(
             selectedId = appSettings.selectedPanelModel,
             customModels = appSettings.customPanelModels
         ) ?: return@LaunchedEffect

         val panelsRightToLeft = when (appSettings.panelDirection) {
             "RTL" -> true
             "LTR" -> false
             else -> isRightToLeft
         }
         for (targetIdx in currentPageIndex..currentPageIndex + 2) {
             val targetPage = pages.getOrNull(targetIdx) ?: break
             if (targetIdx in panelCache || panelFailed.containsKey(targetIdx)) continue

             // Saved result from an earlier session? Use it, no model run needed.
             val cacheKey = PanelResultCache.keyFor(spec.id, panelsRightToLeft, currentChapter.id, targetIdx, targetPage.url)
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
                         image = buffered, spec = spec,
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
                    val altFsKey = if (appSettings.shortcutAltFullscreen.equals("F", ignoreCase = true)) Key.F else Key.Unknown
                    when {
                        event.key == Key.Escape -> {
                            if (isFullscreen) {
                                onToggleFullscreen()
                            } else {
                                showControls = !showControls
                                if (showControls) hudInteractionTick++
                            }
                            true
                        }
                        event.key == Key.F11 || (altFsKey != Key.Unknown && event.key == altFsKey && !event.isCtrlPressed) -> {
                            onToggleFullscreen()
                            true
                        }
                        event.key == Key.H -> {
                            showControls = !showControls
                            if (showControls) hudInteractionTick++
                            true
                        }
                        event.key == Key.MoveHome && pages.isNotEmpty() -> {
                            if (readerMode == ReaderMode.WEBTOON) {
                                scope.launch { webtoonScrollState.scrollToItem(0) }
                            } else {
                                currentPageIndex = 0
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            }
                            true
                        }
                        event.key == Key.MoveEnd && pages.isNotEmpty() -> {
                            if (readerMode == ReaderMode.WEBTOON) {
                                scope.launch { webtoonScrollState.scrollToItem(pages.lastIndex) }
                            } else {
                                currentPageIndex = pages.lastIndex
                                zoomScale = 1f
                                panOffset = Offset.Zero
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
                        appSettings.shortcutSpaceNext && pages.isNotEmpty() && event.key == Key.Spacebar -> {
                            if (readerMode == ReaderMode.WEBTOON) {
                                scope.launch { webtoonScrollState.scrollBy(420f) }
                            } else {
                                goNextPage()
                            }
                            true
                        }
                        readerMode != ReaderMode.WEBTOON && pages.isNotEmpty() && (event.key == Key.DirectionRight || event.key == Key.PageDown) -> {
                            if (event.key == Key.PageDown) goNextPage()
                            else if (isRightToLeft) goPrevPage() else goNextPage()
                            true
                        }
                        readerMode != ReaderMode.WEBTOON && pages.isNotEmpty() && (event.key == Key.DirectionLeft || event.key == Key.PageUp) -> {
                            if (event.key == Key.PageUp) goPrevPage()
                            else if (isRightToLeft) goNextPage() else goPrevPage()
                            true
                        }
                        event.key == Key.N && nextChapterIndex in effectiveChapters.indices -> {
                            selectEffectiveChapter(nextChapterIndex)
                            true
                        }
                        event.key == Key.P && prevChapterIndex in effectiveChapters.indices -> {
                            selectEffectiveChapter(prevChapterIndex)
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
                            val nextChapter = effectiveChapters.getOrNull(nextChapterIndex)
                            val prevChapter = effectiveChapters.getOrNull(prevChapterIndex)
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
                                        OutlinedButton(onClick = { selectEffectiveChapter(prevChapterIndex) }) {
                                            Text("← Prev Chapter", color = Color.White)
                                        }
                                    }
                                    if (nextChapter != null) {
                                        Button(
                                            onClick = { selectEffectiveChapter(nextChapterIndex) }
                                        ) {
                                            Text("Next: ${nextChapter.title ?: "Chapter ${nextChapter.number}"} →")
                                        }
                                    }
                                    else {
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
                                        rotationZ = rotationDegrees.toFloat()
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
                                    rotationZ = rotationDegrees.toFloat()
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
                        } else if (panelModelManager.resolveActiveSpec(appSettings.selectedPanelModel, appSettings.customPanelModels) != null) {
                            panelFailed.clear()
                            isPanelModeActive = true
                        } else {
                            showPanelModelDownloadDialog = true
                        }
                    },
                    label = { Text(if (isPanelModeActive) "Panel View: ON" else "Panel View") }
                )

                val activePageForBm = when (readerMode) {
                    ReaderMode.WEBTOON -> webtoonCurrentIndex
                    ReaderMode.HORIZONTAL_STRIP -> horizontalCurrentIndex
                    else -> currentPageIndex
                }
                var isBookmarked by remember(manga.id, currentChapter.id, activePageForBm) {
                    mutableStateOf(userStore.isPageBookmarked(manga.id, currentChapter.id, activePageForBm))
                }
                IconButton(
                    onClick = {
                        hudInteractionTick++
                        isBookmarked = userStore.toggleBookmark(manga, source, currentChapter, activePageForBm)
                    }
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isBookmarked) "Remove Page Bookmark" else "Bookmark This Page",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else Color.White
                    )
                }
                IconButton(
                    onClick = {
                        hudInteractionTick++
                        rotationDegrees = (rotationDegrees + 90) % 360
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RotateRight,
                        contentDescription = "Rotate 90°",
                        tint = Color.White
                    )
                }
                OutlinedButton(
                    onClick = {
                        hudInteractionTick++
                        onToggleFullscreen()
                    }) {
                    Text(if (isFullscreen) "Exit Fullscreen (F11)" else "Fullscreen (F11)", color = Color.White)
                }
                OutlinedButton(
                    onClick = { selectEffectiveChapter(prevChapterIndex) },
                    enabled = prevChapterIndex in effectiveChapters.indices
                ) {
                    Text("Prev Ch", color = Color.White)
                }
                OutlinedButton(
                    onClick = { selectEffectiveChapter(nextChapterIndex) },
                    enabled = nextChapterIndex in effectiveChapters.indices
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

                // Chapter List Button right before the 3-Dot Menu Button
                IconButton(
                    onClick = {
                        hudInteractionTick++
                        showChapterListDialog = true
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ViewList,
                        contentDescription = "Chapter List",
                        tint = Color.White
                    )
                }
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
         val isRuntimeDownloading = runtimeStatus is RuntimeDownloadStatus.Downloading
         AnimatedVisibility(
             visible = isPanelModeActive && readerMode == ReaderMode.SINGLE &&
                     pages.isNotEmpty() && (panelCache[currentPageIndex] == null || isRuntimeDownloading),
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
                     val rt = runtimeStatus
                     val failure = panelFailed[currentPageIndex]
                     when {
                         rt is RuntimeDownloadStatus.Downloading -> {
                             CircularProgressIndicator(
                                 progress = { rt.progress.coerceAtLeast(0.05f) },
                                 modifier = Modifier.size(16.dp),
                                 strokeWidth = 2.dp,
                                 color = Color.White
                             )
                             Text(
                                 text = rt.stage,
                                 color = Color.White,
                                 style = MaterialTheme.typography.labelLarge
                             )
                         }
                         rt is RuntimeDownloadStatus.Error -> {
                             Text(
                                 text = "Runtime error: ${rt.message}",
                                 color = MaterialTheme.colorScheme.error,
                                 style = MaterialTheme.typography.labelLarge
                             )
                         }
                         failure == null -> {
                             CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                             Text(
                                 "Detecting panels… you can keep reading",
                                 color = Color.White,
                                 style = MaterialTheme.typography.labelLarge
                             )
                         }
                         else -> {
                             Text(
                                 "Couldn't detect panels on this page",
                                 color = Color.White,
                                 style = MaterialTheme.typography.labelLarge
                             )
                             TextButton(onClick = { panelFailed.remove(currentPageIndex); panelRetryTick++ }) {
                                 Text("Retry")
                             }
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
                chapterIndex = effectiveChapterIndex,
                totalChapters = effectiveChapters.size,
                currentPage = (activeAnchorIndex + 1).coerceAtLeast(1),
                totalPages = pages.size,
                isOffline = pages.firstOrNull()?.url?.startsWith("file:", ignoreCase = true) == true,
                onDismiss = {
                    showChapterDetailsDialog = false
                    hudInteractionTick++
                }
            )
        }
         if (showChapterListDialog) {
             val chapterDialogListState = rememberLazyListState(
                 initialFirstVisibleItemIndex = (effectiveChapterIndex - 2).coerceAtLeast(0)
             )
             AlertDialog(
                 onDismissRequest = {
                     showChapterListDialog = false
                     hudInteractionTick++
                 },
                 title = {
                     Column {
                         Text("Chapters", fontWeight = FontWeight.Bold)
                         Text(
                             text = "${effectiveChapters.size} chapters" + (savedBranch?.let { " • $it" } ?: ""),
                             style = MaterialTheme.typography.labelMedium,
                             color = MaterialTheme.colorScheme.secondary
                         )
                     }
                 },
                 text = {
                     Box(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                         LazyColumn(
                             state = chapterDialogListState,
                             verticalArrangement = Arrangement.spacedBy(6.dp),
                             modifier = Modifier.fillMaxWidth().padding(end = 12.dp)
                         ) {
                             items(effectiveChapters.size) { idx ->
                                 val ch = effectiveChapters[idx]
                                 val isCurrent = ch.id == currentChapter.id
                                 Card(
                                     colors = CardDefaults.cardColors(
                                         containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                                         else MaterialTheme.colorScheme.surfaceContainerHigh
                                     ),
                                     modifier = Modifier.fillMaxWidth().clickable {
                                         showChapterListDialog = false
                                         hudInteractionTick++
                                         if (!isCurrent) {
                                             selectEffectiveChapter(idx)
                                         }
                                     }
                                 ) {
                                     Row(
                                         modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                         verticalAlignment = Alignment.CenterVertically,
                                         horizontalArrangement = Arrangement.spacedBy(8.dp)
                                     ) {
                                         Text(
                                             text = ch.title ?: "Chapter ${ch.number}",
                                             style = MaterialTheme.typography.bodyMedium,
                                             fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                             color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer
                                             else MaterialTheme.colorScheme.onSurface,
                                             maxLines = 1,
                                             overflow = TextOverflow.Ellipsis,
                                             modifier = Modifier.weight(1f)
                                         )
                                         if (isCurrent) {
                                             Text(
                                                 text = "Reading",
                                                 style = MaterialTheme.typography.labelSmall,
                                                 fontWeight = FontWeight.Bold,
                                                 color = MaterialTheme.colorScheme.primary
                                             )
                                         }
                                     }
                                 }
                             }
                         }
                         VerticalScrollbar(
                             adapter = rememberScrollbarAdapter(chapterDialogListState),
                             modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                         )
                     }
                 },
                 confirmButton = {
                     TextButton(
                         onClick = {
                             showChapterListDialog = false
                             hudInteractionTick++
                         }
                     ) {
                         Text("Close")
                     }
                 }
             )
         }


         pendingReaderScopePrompt?.let { pendingPrefs ->
             val currentBranch = userStore.getPerMangaReaderSettings(manga.id)?.selectedBranch
             val prefsWithBranch = pendingPrefs.copy(selectedBranch = currentBranch)

             AlertDialog(
                 onDismissRequest = {
                     userStore.savePerMangaReaderSettings(manga.id, prefsWithBranch)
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
                             userStore.savePerMangaReaderSettings(manga.id, prefsWithBranch)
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
                             userStore.savePerMangaReaderSettings(manga.id, prefsWithBranch)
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
