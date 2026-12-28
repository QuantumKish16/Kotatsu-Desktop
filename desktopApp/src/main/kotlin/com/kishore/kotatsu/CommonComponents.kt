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
import coil3.request.crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.draw.clipToBounds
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


@Composable
fun MangaCoverWithBadge(
    coverUrl: String?,
    title: String,
    refererUrl: String = "",
    newChaptersCount: Int = 0,
    isDownloaded: Boolean = false,
    progressFraction: Float? = null,
    showSnowCap: Boolean = false,
    modifier: Modifier = Modifier,
    flightKey: String? = null
) {
    val platformContext = LocalPlatformContext.current
    val fadeMillis = if (LocalAnimations.current.animCoverFade) 200 else 0
    val effectiveCoverUrl = remember(coverUrl) { displayableCoverUrl(coverUrl) }
    val coverRequest = remember(effectiveCoverUrl, refererUrl, fadeMillis) {
        val candidate = if (refererUrl.startsWith("http", ignoreCase = true)) refererUrl else effectiveCoverUrl.orEmpty()
        val origin = runCatching {
            val uri = java.net.URI(candidate)
            if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) "${uri.scheme}://${uri.host}/" else null
        }.getOrNull()
        val builder = ImageRequest.Builder(platformContext).data(effectiveCoverUrl).crossfade(fadeMillis)
        if (origin != null) {
            builder.httpHeaders(NetworkHeaders.Builder().set("Referer", origin).build())
        }
        if (flightKey != null) builder.memoryCacheKey("cover:$flightKey")
        builder.build()
    }

    val hover = remember { MutableInteractionSource() }
    val zoom = rememberHoverZoom(hover)

    Box(modifier = modifier.coverFlight(flightKey).hoverable(hover)) {
        AsyncImage(
            model = coverRequest,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clipToBounds().graphicsLayer {
                scaleX = zoom.value
                scaleY = zoom.value
            }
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
internal fun CoverProgressBadge(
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
    modifier: Modifier = Modifier,
    fallbackUrl: String? = null,
    flightKey: String? = null,
    isFlightTarget: Boolean = false
) {
    val platformContext = LocalPlatformContext.current
    val fadeMillis = if (LocalAnimations.current.animCoverFade) 200 else 0
    val rootReferer = remember(refererUrl, coverUrl) {
        val candidate = if (refererUrl.startsWith("http", ignoreCase = true)) refererUrl else coverUrl.orEmpty()
        runCatching {
            val uri = java.net.URI(candidate)
            if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
                "${uri.scheme}://${uri.host}/"
            } else null
        }.getOrNull() ?: refererUrl
    }
    var primaryFailed by remember(coverUrl) { mutableStateOf(false) }
    val shownUrl = displayableCoverUrl(if (primaryFailed) fallbackUrl else coverUrl)
    val imageRequest = remember(shownUrl, rootReferer, fadeMillis, flightKey) {
        val builder = ImageRequest.Builder(platformContext).data(shownUrl).crossfade(fadeMillis)
        if (rootReferer.startsWith("http", ignoreCase = true)) {
            builder.httpHeaders(NetworkHeaders.Builder().set("Referer", rootReferer).build())
        }
        // Show the already-loaded grid cover while the full one arrives.
        if (flightKey != null) {
            if (isFlightTarget) builder.placeholderMemoryCacheKey("cover:$flightKey")
            else builder.memoryCacheKey("cover:$flightKey")
        }
        builder.build()
    }
    val hover = remember { MutableInteractionSource() }
    val zoom = rememberHoverZoom(hover)
    AsyncImage(
        model = imageRequest,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        onError = { if (!fallbackUrl.isNullOrBlank() && fallbackUrl != coverUrl) primaryFailed = true },
        modifier = modifier
            .coverFlight(flightKey)
            .hoverable(hover)
            .clip(RoundedCornerShape(8.dp))
            .graphicsLayer {
                scaleX = zoom.value
                scaleY = zoom.value
            }
    )
}

/** Scale for a cover image: eases up slightly while the pointer is over it. */
@Composable
private fun rememberHoverZoom(source: MutableInteractionSource): State<Float> {
    val hovered by source.collectIsHoveredAsState()
    return animateFloatAsState(
        targetValue = if (hovered && LocalAnimations.current.animCoverZoom) 1.05f else 1f,
        animationSpec = tween(durationMillis = 180)
    )
}

/** Skia can't decode AVIF, so those covers are converted through wsrv.nl. */
private fun displayableCoverUrl(url: String?): String? {
    val raw = url?.trim().orEmpty()
    val isRemoteAvif = raw.startsWith("http", ignoreCase = true) &&
        raw.substringBefore('?').endsWith(".avif", ignoreCase = true)
    if (!isRemoteAvif) return url
    val encoded = java.net.URLEncoder.encode(raw, "UTF-8")
    return "https://wsrv.nl/?url=$encoded&output=webp"
}
