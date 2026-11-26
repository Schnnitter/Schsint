package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.ModuleId
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.EmeraldFound
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.GraphiteSurfaceVariant
import com.example.ui.theme.RoseError
import com.example.ui.theme.SchsintMonoStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.ModulesViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ModulesScreen(
    viewModel: ModulesViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(GraphiteSurface)
                    .border(1.dp, GraphiteOutline, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Analytical Modules & Databases",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Verify live endpoint health or pull updated open-source signature JSON databases directly from GitHub with license & SHA-256 verification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = viewModel::runHealthChecks,
                        enabled = !state.isCheckingHealth,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("check_all_health_button"),
                        border = BorderStroke(1.dp, CobaltPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (state.isCheckingHealth) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.HealthAndSafety, contentDescription = "Health Check", tint = CobaltLight)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Check Health", color = CobaltLight)
                    }

                    Button(
                        onClick = viewModel::syncAllSignatureDatabases,
                        enabled = state.syncingModuleId == null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("sync_all_databases_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CobaltPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = "Sync All DBs")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync GitHub DBs")
                    }
                }

                state.statusBanner?.let { banner ->
                    Text(
                        text = banner,
                        style = SchsintMonoStyle,
                        color = CobaltLight,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GraphiteSurfaceVariant)
                            .padding(10.dp)
                    )
                }
            }
        }

        items(ModuleId.entries, key = { it.id }) { moduleId ->
            val health = state.healthResults[moduleId]
            val ruleset = state.rulesets[moduleId.id]
            val isRulesetModule = moduleId in setOf(
                ModuleId.WHATSMYNAME,
                ModuleId.SHERLOCK,
                ModuleId.MAIGRET
            )
            val isSyncing = state.syncingModuleId == moduleId

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("module_card_${moduleId.id}"),
                color = GraphiteSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GraphiteOutline)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = moduleId.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "${moduleId.category} • ${moduleId.licenseName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }

                        val pillColor = when {
                            health == null -> TextMuted
                            health.isAvailable -> EmeraldFound
                            else -> RoseError
                        }
                        val pillText = when {
                            health == null -> "Pending"
                            health.isAvailable -> "Ready (${health.latencyMs}ms)"
                            else -> "Unavailable"
                        }
                        StatusPill(text = pillText, accentColor = pillColor)
                    }

                    if (health != null) {
                        Text(
                            text = health.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (health.isAvailable) TextSecondary else AmberWarn
                        )
                    }

                    if (ruleset != null) {
                        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                        Text(
                            text = "Rules: ${ruleset.rulesCount} sites • SHA-256: ${ruleset.sha256.take(12)}… • Updated: ${fmt.format(Date(ruleset.updatedAtEpochMs))}",
                            style = SchsintMonoStyle,
                            color = CobaltLight
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isRulesetModule) {
                            OutlinedButton(
                                onClick = { viewModel.syncRuleset(moduleId) },
                                enabled = !isSyncing,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("sync_module_${moduleId.id}"),
                                border = BorderStroke(1.dp, CobaltPrimary.copy(alpha = 0.6f))
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = "Update database",
                                        tint = CobaltLight,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Update DB", color = CobaltLight)
                            }
                        }

                        if (moduleId.sourceRepoUrl.startsWith("https://")) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(moduleId.sourceRepoUrl))
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("open_source_${moduleId.id}"),
                                border = BorderStroke(1.dp, GraphiteOutline)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open source",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Source", color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
