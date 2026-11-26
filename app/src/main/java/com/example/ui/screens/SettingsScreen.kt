package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.ExportFormat
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.GraphiteSurfaceVariant
import com.example.ui.theme.RoseError
import com.example.ui.theme.SchsintMonoStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.SettingsViewModel
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val cacheCount by viewModel.cacheCount.collectAsStateWithLifecycle()
    var endpointDraft by remember(settings.osintScanEndpointUrl) {
        mutableStateOf(settings.osintScanEndpointUrl)
    }
    var tokenDraft by remember(settings.osintScanApiToken) {
        mutableStateOf(settings.osintScanApiToken)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Performance & Rate Limiting
        item {
            SettingsCard(title = "Scan Performance & Limits") {
                SliderSettingRow(
                    label = "Max Concurrent Requests",
                    valueText = "${settings.maxConcurrency}",
                    value = settings.maxConcurrency.toFloat(),
                    range = 1f..20f,
                    onValueChange = { viewModel.updateConcurrency(it.roundToInt()) },
                    tag = "slider_concurrency"
                )
                SliderSettingRow(
                    label = "Request Timeout",
                    valueText = "${settings.requestTimeoutSeconds}s",
                    value = settings.requestTimeoutSeconds.toFloat(),
                    range = 3f..30f,
                    onValueChange = { viewModel.updateTimeout(it.roundToInt()) },
                    tag = "slider_timeout"
                )
                SliderSettingRow(
                    label = "Rate-Limit Spacing",
                    valueText = "${settings.rateLimitDelayMs}ms",
                    value = settings.rateLimitDelayMs.toFloat(),
                    range = 0f..500f,
                    onValueChange = { viewModel.updateRateLimit((it / 25f).roundToInt() * 25L) },
                    tag = "slider_rate_limit"
                )
                SliderSettingRow(
                    label = "Max Sources Budget / Scan",
                    valueText = "${settings.maxSourcesPerScan}",
                    value = settings.maxSourcesPerScan.toFloat(),
                    range = 20f..400f,
                    onValueChange = { viewModel.updateMaxSources(((it / 10f).roundToInt() * 10)) },
                    tag = "slider_max_sources"
                )
            }
        }

        // Remote Lookup API Config
        item {
            SettingsCard(title = "Remote Lookup API") {
                Text(
                    text = "All public verification checks run automatically in the background. Optionally configure a compatible JSON/SSE lookup endpoint and bearer token below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = endpointDraft,
                    onValueChange = {
                        endpointDraft = it
                        viewModel.updateOsintScanEndpoint(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("osintscan_endpoint_input"),
                    singleLine = true,
                    label = { Text("API Base URL") },
                    textStyle = SchsintMonoStyle,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CobaltPrimary,
                        unfocusedBorderColor = GraphiteOutline,
                        focusedContainerColor = GraphiteSurfaceVariant,
                        unfocusedContainerColor = GraphiteSurfaceVariant
                    )
                )
                OutlinedTextField(
                    value = tokenDraft,
                    onValueChange = {
                        tokenDraft = it
                        viewModel.updateOsintScanToken(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("osintscan_token_input"),
                    singleLine = true,
                    label = { Text("Optional API Bearer Token (Local Only)") },
                    textStyle = SchsintMonoStyle,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CobaltPrimary,
                        unfocusedBorderColor = GraphiteOutline,
                        focusedContainerColor = GraphiteSurfaceVariant,
                        unfocusedContainerColor = GraphiteSurfaceVariant
                    )
                )
            }
        }

        // Cache & Export Settings
        item {
            SettingsCard(title = "Local Cache & Export Defaults") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Result Caching", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            "Caches identical scan targets for ${settings.cacheTtlMinutes} minutes",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = settings.cacheEnabled,
                        onCheckedChange = viewModel::updateCacheEnabled,
                        modifier = Modifier.testTag("cache_enabled_switch")
                    )
                }

                SliderSettingRow(
                    label = "Cache TTL",
                    valueText = "${settings.cacheTtlMinutes} min",
                    value = settings.cacheTtlMinutes.toFloat(),
                    range = 5f..240f,
                    onValueChange = { viewModel.updateCacheTtl(((it / 5f).roundToInt() * 5)) },
                    tag = "slider_cache_ttl"
                )

                OutlinedButton(
                    onClick = viewModel::clearCache,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("clear_cache_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RoseError.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Default.CleaningServices, contentDescription = "Clear cache", tint = RoseError)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Clear Local Cache ($cacheCount entries)",
                        color = RoseError,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "Preferred Export Format",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportFormat.entries.forEach { format ->
                        FilterChip(
                            selected = settings.defaultExportFormat == format,
                            onClick = { viewModel.updateDefaultExportFormat(format) },
                            label = { Text(format.extension.uppercase(), maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("default_export_${format.extension}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CobaltContainer,
                                selectedLabelColor = CobaltLight
                            )
                        )
                    }
                }
            }
        }

        // Ethical Scope & Privacy
        item {
            SettingsCard(title = "Privacy & Ethical Policy") {
                Text(
                    text = "Schsint queries only public, unauthenticated records and open registries. Scan history and reports stay locally on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Text(
                    text = "Schsint never bypasses privacy controls and treats identifier matches solely as public existence indicators, not proof of identity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GraphiteSurface)
            .border(1.dp, GraphiteOutline, RoundedCornerShape(12.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = CobaltLight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        content()
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    tag: String
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = valueText,
                style = SchsintMonoStyle,
                color = CobaltLight,
                maxLines = 1,
                softWrap = false
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.testTag(tag),
            colors = SliderDefaults.colors(
                thumbColor = CobaltPrimary,
                activeTrackColor = CobaltPrimary,
                inactiveTrackColor = GraphiteOutline
            )
        )
    }
}
