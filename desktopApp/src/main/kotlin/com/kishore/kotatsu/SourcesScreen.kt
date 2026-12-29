package com.kishore.kotatsu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koitharu.kotatsu.parsers.DirectParsersAccess
import org.koitharu.kotatsu.parsers.model.MangaParserSource

@OptIn(DirectParsersAccess::class)
@Composable
internal fun SourcesScreen(
    service: MangaService,
    appSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    onOpenSource: (MangaParserSource) -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var languageFilter by remember { mutableStateOf(appSettings.defaultLanguage) }
    var showDisabledOnly by remember { mutableStateOf(false) }
    var healthMap by remember { mutableStateOf(service.getSourceHealthSnapshot()) }
    var checkingSourceName by remember { mutableStateOf<String?>(null) }
    var isBatchChecking by remember { mutableStateOf(false) }

    val allSources = remember(languageFilter, appSettings.hideNsfw) {
        service.getFilteredSources(language = languageFilter, hideNsfw = appSettings.hideNsfw)
    }

    val filteredSources = remember(allSources, query, showDisabledOnly, appSettings.enableAllSources, appSettings.disabledSourceNames) {
        val q = query.trim().lowercase()
        allSources.filter { src ->
            val matchesQuery = q.isBlank() ||
                src.title.lowercase().contains(q) ||
                src.name.lowercase().contains(q) ||
                src.locale.lowercase().contains(q)
            val isEnabled = appSettings.enableAllSources || src.name !in appSettings.disabledSourceNames
            val matchesStatus = !showDisabledOnly || !isEnabled
            matchesQuery && matchesStatus
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Sources & Health Monitor", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "${filteredSources.size} sources shown • Enable, disable, browse, or test source availability",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !isBatchChecking && filteredSources.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            isBatchChecking = true
                            filteredSources.take(10).forEach { src ->
                                checkingSourceName = src.name
                                service.probeSourceHealth(src)
                                healthMap = service.getSourceHealthSnapshot()
                            }
                            checkingSourceName = null
                            isBatchChecking = false
                        }
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    if (isBatchChecking) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Checking...")
                    } else {
                        Icon(Icons.Rounded.HealthAndSafety, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check Top 10 Health")
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filter sources by name or locale...") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = languageFilter == "all",
                onClick = { languageFilter = if (languageFilter == "all") appSettings.defaultLanguage else "all" },
                label = { Text(if (languageFilter == "all") "All Languages" else "Lang: $languageFilter") }
            )
            FilterChip(
                selected = showDisabledOnly,
                onClick = { showDisabledOnly = !showDisabledOnly },
                label = { Text("Disabled Only") }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = appSettings.enableAllSources,
                    onCheckedChange = { onSettingsChanged(appSettings.copy(enableAllSources = it)) }
                )
                Text("Enable All", style = MaterialTheme.typography.bodySmall)
            }
        }

        Spacer(Modifier.height(12.dp))

        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().smoothScroll(listState, appSettings),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredSources, key = { it.name }) { source ->
                val isEnabled = appSettings.enableAllSources || source.name !in appSettings.disabledSourceNames
                val health = healthMap[source.name]
                val isChecking = checkingSourceName == source.name

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(source.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = source.locale.ifBlank { "multi" }.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (source.contentType.name == "HENTAI") {
                                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(4.dp)) {
                                        Text("NSFW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                            }
                            if (health != null) {
                                val statusText = if (health.isHealthy) {
                                    "Healthy • ${health.lastLatencyMs}ms"
                                } else {
                                    "Error (${health.consecutiveFailures}x): ${health.lastErrorMessage ?: "Unknown"}"
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (health.isHealthy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = "Not tested this session • ${source.contentType.name.lowercase()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        IconButton(
                            enabled = !isChecking,
                            onClick = {
                                scope.launch {
                                    checkingSourceName = source.name
                                    service.probeSourceHealth(source)
                                    healthMap = service.getSourceHealthSnapshot()
                                    checkingSourceName = null
                                }
                            }
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.NetworkCheck, "Test source health")
                            }
                        }

                        FilledTonalButton(
                            onClick = { onOpenSource(source) },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(t("Browse"))
                        }

                        OvershootSwitch(
                            checked = isEnabled,
                            onCheckedChange = { checked ->
                                val updatedDisabled = if (checked) {
                                    appSettings.disabledSourceNames - source.name
                                } else {
                                    appSettings.disabledSourceNames + source.name
                                }
                                onSettingsChanged(
                                    appSettings.copy(
                                        enableAllSources = if (!checked) false else appSettings.enableAllSources,
                                        disabledSourceNames = updatedDisabled
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}
