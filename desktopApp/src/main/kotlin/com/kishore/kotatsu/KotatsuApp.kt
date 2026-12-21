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
