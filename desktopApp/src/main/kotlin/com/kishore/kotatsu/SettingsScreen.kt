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
