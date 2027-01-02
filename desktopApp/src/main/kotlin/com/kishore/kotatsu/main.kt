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
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.pow
import kotlin.time.Duration.Companion.milliseconds


@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    if (!SingleInstanceManager.acquireOrNotifyExisting()) {
        return
    }
    application {
        val startMinimized = remember { args.any { it.equals("--minimized", ignoreCase = true) } }
        val splashAnimThread = remember { if (startMinimized) null else startNativeSplashAnimation() }

//
//    val startMinimized = remember { args.any { it.equals("--minimized", ignoreCase = true) } }
//    val splashAnimThread = remember { if (startMinimized) null else startNativeSplashAnimation() }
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
            // Also called from the single-instance thread, so hop to the UI thread first.
            java.awt.EventQueue.invokeLater {
                windowState.isMinimized = false
                isWindowVisible = true
                val win = awtWindowRef ?: return@invokeLater
                win.isVisible = true
                if (win is java.awt.Frame) {
                    win.extendedState = win.extendedState and java.awt.Frame.ICONIFIED.inv()
                }
                // Windows often ignores toFront() from a background app; this forces it.
                win.isAlwaysOnTop = true
                win.toFront()
                win.requestFocus()
                win.isAlwaysOnTop = false
            }
        }


        var isReadingChapter by remember { mutableStateOf(false) }

        // The window content (and its update checks) is not created until the window is first shown
        var windowWasShown by remember { mutableStateOf(!startMinimized) }
        LaunchedEffect(isWindowVisible) { if (isWindowVisible) windowWasShown = true }
        LaunchedEffect(userStore, preloadedService) {
            val store = userStore ?: return@LaunchedEffect
            val service = preloadedService ?: return@LaunchedEffect
            if (windowWasShown) return@LaunchedEffect
            delay(30_000L.milliseconds) // Give the network time to connect after boot
            if (!windowWasShown && store.getSettings().checkAppUpdatesOnStartup) {
                val update = AppUpdateChecker.checkForUpdate().getOrNull()
                if (update != null && update.versionTag != store.getSettings().skippedAppVersion) {
                    DesktopNotifier.notifyNewChapters(
                        title = "Kotatsu Desktop Update Available",
                        message = "${update.title} (${update.versionTag}) is ready to download!"
                    )
                }
            }
            var syncedSinceStart = false
            while (!windowWasShown) {
                // Sync first, so the chapter check sees what was read on the phone
                KotatsuSyncClient.mutex.withLock {
                    val s = store.getSettings()
                    val interval = s.kotatsuSyncIntervalHours.coerceAtLeast(1) * 3_600_000L
                    // Once right after boot, then at the interval chosen in Settings
                    if (s.kotatsuSyncEnabled && s.kotatsuSyncToken.isNotBlank() &&
                        (!syncedSinceStart || System.currentTimeMillis() - s.lastKotatsuSyncMillis >= interval)
                    ) {
                        KotatsuSyncClient.syncAll(s, store) { store.updateSettings(it) }
                            .onSuccess { syncedSinceStart = true }
                            .onFailure { println("BACKGROUND SYNC FAILED: ${it.message}") }
                    }
                }
                runCatching { BackgroundUpdateChecker.runIfDue(store, service) }
                    .onFailure { println("BACKGROUND CHECK FAILED: ${it.message}") }
                appSettings = store.getSettings()
                delay((15 * 60_000L).milliseconds)
            }
        }

        LaunchedEffect(Unit) {
            SingleInstanceManager.startListening {
                restoreMainWindow()
            }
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
                // The sidebar always starts folded, whatever it was last session.
                val startupSettings = normalizedSettings.copy(sidebarCollapsed = true)
                if (startupSettings != loadedSettings) {
                    loadedStore.updateSettings(startupSettings)
                }
                appSettings = startupSettings
                // Restore saved window geometry
                val w = normalizedSettings.windowWidth.coerceIn(800, 3840)
                val h = normalizedSettings.windowHeight.coerceIn(600, 2160)
                windowState.size = androidx.compose.ui.unit.DpSize(w.dp, h.dp)
                if (normalizedSettings.windowX >= 0 && normalizedSettings.windowY >= 0) {
                    windowState.position = androidx.compose.ui.window.WindowPosition(
                        normalizedSettings.windowX.dp,
                        normalizedSettings.windowY.dp
                    )
                }

                startupStatus = "Initializing manga sources..."
                val loadedService = MangaService().apply {
                    applyNetworkSettings(loadedSettings)
                }
                preloadedService = loadedService
                // Initialize Coil ImageLoader ONCE at startup instead of on every recomposition
                SingletonImageLoader.setSafe { context ->
                    val cacheDir =
                        File(System.getProperty("user.home"), ".kotatsu-desktop/image_cache").apply { mkdirs() }
                    val cacheBytes = normalizedSettings.imageCacheSizeMb.coerceIn(128, 4096).toLong() * 1024L * 1024L
                    ImageLoader.Builder(context)
                        .maxBitmapSize(Size.ORIGINAL)
                        .components {
                            add(OkHttpNetworkFetcherFactory(callFactory = { loadedService.httpClient }))
                        }
                        .memoryCache {
                            MemoryCache.Builder()
                                .maxSizePercent(context, 0.25)
                                .build()
                        }
                        .diskCache {
                            DiskCache.Builder()
                                .directory(cacheDir.toOkioPath())
                                .maxSizeBytes(cacheBytes)
                                .build()
                        }
                        .build()
                }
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
            DesktopNotifier.composeTrayState =
                if (appSettings.runInBackgroundTray || startMinimized) trayState else null
        }

        if (appSettings.runInBackgroundTray || startMinimized) {
            val fallbackTrayIcon =
                androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.AutoMirrored.Rounded.MenuBook)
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
            DisposableEffect(window) {
                awtWindowRef = window
                onDispose {
                    if (awtWindowRef === window) awtWindowRef = null
                }
            }
            var availableAppUpdate by remember { mutableStateOf<AppReleaseInfo?>(null) }
            var showAppUpdateDialog by remember { mutableStateOf(false) }
            var isInstallingUpdate by remember { mutableStateOf(false) }
            var updateInstallStatus by remember { mutableStateOf("") }
            val appUpdateScope = rememberCoroutineScope()

            var whatsNewNotes by remember { mutableStateOf<String?>(null) }
            fun markWhatsNewSeen() {
                val store = userStore ?: return
                val updated = store.getSettings().copy(lastWhatsNewVersion = AppUpdateChecker.CURRENT_VERSION)
                store.updateSettings(updated)
                appSettings = updated
                whatsNewNotes = null
            }
            LaunchedEffect(userStore) {
                val store = userStore ?: return@LaunchedEffect
                val seen = store.getSettings().lastWhatsNewVersion
                if (seen == AppUpdateChecker.CURRENT_VERSION) return@LaunchedEffect
                // A fresh install has nothing "new" to show
                if (seen.isEmpty() && store.getHistory().isEmpty() && store.getFavorites().isEmpty()) {
                    markWhatsNewSeen()
                } else {
                    // If offline, it stays unseen and is tried again next start
                    AppUpdateChecker.fetchCurrentReleaseNotes().onSuccess {
                        if (it.isBlank()) markWhatsNewSeen() else whatsNewNotes = it
                    }
                }
            }

            LaunchedEffect(windowState.size, windowState.position, isBorderlessFullscreen) {
                if (!isBorderlessFullscreen && userStore != null) {
                    delay(600L)
                    val w = windowState.size.width.value.toInt().coerceIn(800, 3840)
                    val h = windowState.size.height.value.toInt().coerceIn(600, 2160)
                    val x = windowState.position.x.value.toInt()
                    val y = windowState.position.y.value.toInt()
                    if (w != appSettings.windowWidth || h != appSettings.windowHeight || x != appSettings.windowX || y != appSettings.windowY) {
                        val updated = appSettings.copy(windowWidth = w, windowHeight = h, windowX = x, windowY = y)
                        appSettings = updated
                        userStore?.updateSettings(updated)
                    }
                }
            }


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
                        // A hidden start has already sent this popup
                        if (!startMinimized) DesktopNotifier.notifyNewChapters(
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
            val uiLanguage = runCatching { AppLanguage.valueOf(appSettings.uiLanguageName) }
                .getOrDefault(AppLanguage.ENGLISH)
            SideEffect { currentLanguage = uiLanguage }
            CompositionLocalProvider(LocalAppLanguage provides uiLanguage) {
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
                                                    contentDescription = "Kotatsu Desktop Logo",
                                                    modifier = Modifier.size(18.dp).clip(RoundedCornerShape(4.dp))
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                                    contentDescription = "Kotatsu Desktop Logo",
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
                                            Icon(
                                                Icons.Rounded.Remove,
                                                contentDescription = "Minimize",
                                                modifier = Modifier.size(16.dp)
                                            )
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
                                                if (appSettings.runInBackgroundTray) isWindowVisible =
                                                    false else exitApplication()
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Close",
                                                modifier = Modifier.size(16.dp)
                                            )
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
                                                            openUrlCrossPlatform(
                                                                AppUpdateChecker.getBestDownloadUrl(
                                                                    update
                                                                )
                                                            )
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
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Dismiss",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                val readyPair = if (userStore != null && preloadedService != null) {
                                    userStore!! to preloadedService!!
                                } else null
                                androidx.compose.animation.Crossfade(
                                    targetState = readyPair,
                                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
                                    label = "StartupCrossfade"
                                ) { pair ->
                                    if (pair == null) {
                                        AppSplashScreen(
                                            appIcon = appIcon,
                                            statusText = startupStatus
                                        )
                                    } else {
                                        androidx.compose.runtime.CompositionLocalProvider(LocalAnimations provides appSettings) {
                                        KotatsuApp(
                                            userStore = pair.first,
                                            preloadedService = pair.second,
                                            appSettings = appSettings,
                                            isFullscreen = isBorderlessFullscreen,
                                            onToggleFullscreen = { toggleTrueFullscreen() },
                                            onReadingStateChanged = { isReadingChapter = it },
                                            onSettingsChanged = { updated ->
                                                pair.first.updateSettings(updated)
                                                appSettings = updated
                                            }
                                        )
                                        }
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
                                            val newW =
                                                (windowState.size.width + dragAmount.x.toDp()).coerceAtLeast(minW)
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
                                            val newH =
                                                (windowState.size.height + dragAmount.y.toDp()).coerceAtLeast(minH)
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
                                            val newW =
                                                (windowState.size.width + dragAmount.x.toDp()).coerceAtLeast(minW)
                                            val newH =
                                                (windowState.size.height + dragAmount.y.toDp()).coerceAtLeast(minH)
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
                        visible = appSettings.christmasSnowEnabled && isChristmasSeason() && !isReadingChapter &&
                            isWindowVisible && !windowState.isMinimized &&
                            androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused,
                        enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(durationMillis = 500)),
                        exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(durationMillis = 450))
                    ) {
                        ChristmasSnowOverlay()
                    }
                }
                whatsNewNotes?.let { notes ->
                    WhatsNewDialog(notes, onDismiss = { markWhatsNewSeen() })
                }
                availableAppUpdate?.takeIf { showAppUpdateDialog }?.let { update ->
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
                                ReleaseNotes(update.changelog.ifBlank { "Bug fixes and performance improvements." })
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

    }
}
