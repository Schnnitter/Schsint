package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.model.TargetType
import com.example.reports.ReportExportHelper
import com.example.ui.components.StatusPill
import kotlinx.coroutines.launch
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.GraphiteBg
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.GraphiteSurfaceVariant
import com.example.ui.theme.RoseError
import com.example.ui.theme.SchsintMonoStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.ScanViewModel
import com.example.ui.viewmodel.ToolSection

@Composable
fun ScanHubScreen(
    viewModel: ScanViewModel,
    onOpenReport: (String) -> Unit,
    onOpenToolsForTarget: (String, ToolSection) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val progress by viewModel.scanProgress.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val recentScans by viewModel.recentScans.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var selectedLiveCategory by remember(progress.scanId) { mutableStateOf("All") }

    val effectiveType = uiState.detectedTargetType ?: uiState.selectedTargetType

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GraphiteBg)
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Clean Utilitarian App Header (no AI branding or glow)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Schsint",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Public Identifier & Breach Verification",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusPill(
                    text = if (progress.isRunning) "Scanning" else "Ready",
                    accentColor = if (progress.isRunning) TextPrimary else TextSecondary,
                    pulsing = progress.isRunning
                )
            }
        }

        // 2. Precision Target Console Card
        item {
            val panelBorder by animateColorAsState(
                targetValue = when {
                    progress.isRunning -> TextPrimary.copy(alpha = 0.55f)
                    uiState.targetInput.isNotBlank() -> TextSecondary.copy(alpha = 0.5f)
                    else -> GraphiteOutline
                },
                animationSpec = tween(220),
                label = "panel_border"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(GraphiteSurface)
                    .border(1.dp, panelBorder, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = uiState.targetInput,
                    onValueChange = viewModel::onTargetChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("target_input"),
                    singleLine = true,
                    enabled = !progress.isRunning,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                    placeholder = {
                        Text(
                            text = "Username, domain.tld, email, or +phone",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        AnimatedContent(
                            targetState = effectiveType,
                            transitionSpec = {
                                (fadeIn(tween(150)) + scaleIn(initialScale = 0.88f)) togetherWith
                                    (fadeOut(tween(110)) + scaleOut(targetScale = 0.88f))
                            },
                            label = "target_icon"
                        ) { type ->
                            Icon(
                                imageVector = when (type) {
                                    TargetType.DOMAIN -> Icons.Default.Dns
                                    TargetType.EMAIL -> Icons.Outlined.AlternateEmail
                                    TargetType.PHONE -> Icons.Default.Phone
                                    TargetType.USERNAME -> Icons.Default.PersonSearch
                                    else -> Icons.Default.Search
                                },
                                contentDescription = "Target type",
                                tint = TextSecondary
                            )
                        }
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AnimatedVisibility(
                                visible = uiState.detectedTargetType != null,
                                enter = fadeIn(tween(150)),
                                exit = fadeOut(tween(120))
                            ) {
                                uiState.detectedTargetType?.let { detected ->
                                    Surface(
                                        color = GraphiteSurfaceVariant,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, GraphiteOutline),
                                        modifier = Modifier.padding(end = 4.dp)
                                    ) {
                                        Text(
                                            text = detected.displayName.substringBefore(" "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            if (uiState.targetInput.isNotEmpty() && !progress.isRunning) {
                                IconButton(
                                    onClick = { viewModel.onTargetChanged("") },
                                    modifier = Modifier.testTag("clear_target_button")
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Clear target",
                                        tint = TextMuted
                                    )
                                }
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        focusManager.clearFocus()
                        viewModel.startScan()
                    }),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TextPrimary,
                        unfocusedBorderColor = GraphiteOutline,
                        disabledBorderColor = GraphiteOutline,
                        focusedContainerColor = GraphiteBg,
                        unfocusedContainerColor = GraphiteBg,
                        disabledContainerColor = GraphiteBg.copy(alpha = 0.6f)
                    )
                )

                // Target Mode Selector (single-line, horizontally scrollable)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TargetType.entries.forEach { type ->
                        val selected = uiState.selectedTargetType == type
                        val chipBg by animateColorAsState(
                            targetValue = if (selected) TextPrimary else GraphiteSurfaceVariant,
                            animationSpec = tween(160),
                            label = "chip_bg_${type.name}"
                        )
                        val chipText by animateColorAsState(
                            targetValue = if (selected) GraphiteBg else TextSecondary,
                            animationSpec = tween(160),
                            label = "chip_text_${type.name}"
                        )
                        Surface(
                            onClick = { if (!progress.isRunning) viewModel.onTargetTypeSelected(type) },
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("target_type_${type.name.lowercase()}"),
                            shape = RoundedCornerShape(8.dp),
                            color = chipBg,
                            border = BorderStroke(
                                1.dp,
                                if (selected) TextPrimary else GraphiteOutline
                            )
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = type.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = chipText,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Authorization Toggle Row
                Surface(
                    onClick = { if (!progress.isRunning) viewModel.onAuthorizationToggled(!uiState.authorizedConfirmed) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("authorization_checkbox_row"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (uiState.authorizedConfirmed) GraphiteSurfaceVariant else GraphiteBg,
                    border = BorderStroke(
                        1.dp,
                        if (uiState.authorizedConfirmed) TextSecondary.copy(alpha = 0.7f) else GraphiteOutline
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (uiState.authorizedConfirmed) TextPrimary else Color.Transparent)
                                .border(
                                    1.5.dp,
                                    if (uiState.authorizedConfirmed) TextPrimary else TextMuted,
                                    RoundedCornerShape(5.dp)
                                )
                                .testTag("authorization_checkbox"),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = uiState.authorizedConfirmed,
                                enter = scaleIn(spring(stiffness = Spring.StiffnessMedium)) + fadeIn(),
                                exit = scaleOut() + fadeOut()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Authorized",
                                    tint = GraphiteBg,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.auth_confirmation_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (uiState.authorizedConfirmed) TextPrimary else TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Primary Action Row + Cache Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val actionInteraction = remember { MutableInteractionSource() }
                    val isPressed by actionInteraction.collectIsPressedAsState()
                    val buttonScale by animateFloatAsState(
                        targetValue = if (isPressed) 0.97f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "action_btn_scale"
                    )

                    if (progress.isRunning) {
                        Button(
                            onClick = viewModel::cancelScan,
                            interactionSource = actionInteraction,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .scale(buttonScale)
                                .testTag("cancel_scan_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoseError,
                                contentColor = GraphiteBg
                            )
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stop Check", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                viewModel.startScan()
                            },
                            interactionSource = actionInteraction,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .scale(buttonScale)
                                .testTag("start_scan_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CobaltPrimary,
                                contentColor = GraphiteBg
                            )
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Run Verification", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (settings.cacheEnabled) {
                        OutlinedButton(
                            onClick = {
                                if (!progress.isRunning) viewModel.onBypassCacheToggled(!uiState.bypassCache)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("bypass_cache_switch"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (uiState.bypassCache) TextPrimary else GraphiteOutline
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (uiState.bypassCache) GraphiteSurfaceVariant else Color.Transparent,
                                contentColor = if (uiState.bypassCache) TextPrimary else TextSecondary
                            )
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Toggle fresh check", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.bypassCache) "Fresh" else "Cache",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = uiState.validationError != null,
                    enter = fadeIn(tween(160)) + expandVertically(),
                    exit = fadeOut(tween(120))
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = GraphiteBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RoseError.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = uiState.validationError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = RoseError,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // 3. Live Execution & Results Stream
        if (progress.isRunning || progress.scanId != null) {
            item {
                val targetRatio = if (progress.totalEstimatedSources > 0) {
                    (progress.processedSources.toFloat() / progress.totalEstimatedSources.toFloat())
                        .coerceIn(0f, 1f)
                } else 0f
                val animatedRatio by animateFloatAsState(
                    targetValue = if (progress.isRunning) targetRatio else 1f,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    label = "progress_ratio"
                )
                val animatedMatches by animateIntAsState(
                    targetValue = progress.matchesFound,
                    animationSpec = tween(200),
                    label = "matches_count"
                )
                val animatedProcessed by animateIntAsState(
                    targetValue = progress.processedSources,
                    animationSpec = tween(160),
                    label = "processed_count"
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(GraphiteSurface)
                        .border(1.dp, GraphiteOutline, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (progress.isRunning) "Verification Running" else "Verification Complete",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusPill(
                            text = "$animatedMatches found",
                            accentColor = TextPrimary,
                            pulsing = progress.isRunning
                        )
                    }

                    LinearProgressIndicator(
                        progress = { animatedRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = TextPrimary,
                        trackColor = GraphiteSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TelemetryStatTile("Checked", "$animatedProcessed/${progress.totalEstimatedSources}", Modifier.weight(1f))
                        TelemetryStatTile("Matches", animatedMatches.toString(), Modifier.weight(1f))
                        TelemetryStatTile("Errors", progress.errorCount.toString(), Modifier.weight(1f))
                    }

                    AnimatedContent(
                        targetState = progress.activeModuleName,
                        transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(110)) },
                        label = "active_status_text"
                    ) { label ->
                        Text(
                            text = label,
                            style = SchsintMonoStyle,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val readyScanId = uiState.completedScanId ?: progress.scanId
                    AnimatedVisibility(
                        visible = (!progress.isRunning && readyScanId != null) || progress.liveFindings.isNotEmpty(),
                        enter = fadeIn(tween(220)) + expandVertically()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!progress.isRunning && readyScanId != null) {
                                    Button(
                                        onClick = {
                                            viewModel.consumeCompletedScanId()
                                            onOpenReport(readyScanId)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("open_completed_report_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = TextPrimary,
                                            contentColor = GraphiteBg
                                        )
                                    ) {
                                        Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Full Report", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val persisted = viewModel.getPersistedReport(readyScanId)
                                            ReportExportHelper.shareCurrentResultsPdf(context, progress, persisted)
                                                .onSuccess { intent -> context.startActivity(intent) }
                                                .onFailure { err ->
                                                    snackbarHostState.showSnackbar("PDF share failed: ${err.message}")
                                                }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("share_current_pdf_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, GraphiteOutline),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share PDF", maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = { onOpenToolsForTarget(progress.target, ToolSection.DORKS) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("open_dorks_from_scan"),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, GraphiteOutline)
                                ) {
                                    Icon(Icons.Default.TravelExplore, contentDescription = null, modifier = Modifier.size(17.dp), tint = TextPrimary)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Dorks", color = TextPrimary, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }

            if (progress.liveFindings.isNotEmpty()) {
                val categories = listOf("All") + progress.liveFindings
                    .map { it.category }
                    .filter { it.isNotBlank() }
                    .distinct()
                val activeCat = if (selectedLiveCategory in categories) selectedLiveCategory else "All"
                val filteredFindings = if (activeCat == "All") {
                    progress.liveFindings
                } else {
                    progress.liveFindings.filter { it.category.equals(activeCat, ignoreCase = true) }
                }

                if (categories.size > 2) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            categories.forEach { cat ->
                                val selected = activeCat == cat
                                Surface(
                                    onClick = { selectedLiveCategory = cat },
                                    modifier = Modifier.heightIn(min = 36.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) TextPrimary else GraphiteSurface,
                                    border = BorderStroke(1.dp, if (selected) TextPrimary else GraphiteOutline)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = cat,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) GraphiteBg else TextSecondary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                items(filteredFindings.reversed().take(25), key = { it.id }) { finding ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = tween(200),
                                placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            )
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(finding.url)))
                                }
                            }
                            .testTag("live_finding_${finding.sourceName}"),
                        color = GraphiteSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteOutline)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(GraphiteSurfaceVariant)
                                    .border(1.dp, GraphiteOutline, RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = finding.sourceName.take(2).uppercase(),
                                    style = SchsintMonoStyle.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = finding.sourceName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${finding.latencyMs}ms",
                                        style = SchsintMonoStyle,
                                        color = TextMuted,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = finding.url,
                                    style = SchsintMonoStyle,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (finding.summary.isNotBlank()) "${finding.category} • ${finding.summary}" else finding.category,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText(finding.sourceName, finding.url))
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Copied ${finding.sourceName} URL")
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy URL",
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open match URL",
                                tint = TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // 4. Utilitarian Quick-Launch Tools Row (Dorks, Breaches, Net / IP)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onOpenToolsForTarget(uiState.targetInput, ToolSection.DORKS) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("shortcut_google_dorks"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        border = BorderStroke(1.dp, GraphiteOutline),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                    ) {
                        Icon(Icons.Default.TravelExplore, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Dorks", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onOpenToolsForTarget(uiState.targetInput, ToolSection.BREACHES) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("shortcut_breach_db"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        border = BorderStroke(1.dp, GraphiteOutline),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Breaches", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onOpenToolsForTarget(uiState.targetInput, ToolSection.NET_RECON) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("shortcut_net_recon"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        border = BorderStroke(1.dp, GraphiteOutline),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                    ) {
                        Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Net / IP", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // 5. Recent Checks (if available) + Ethical Scope Footer
            if (recentScans.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Recent Checks",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextSecondary
                        )
                        recentScans.forEach { task ->
                            Surface(
                                onClick = { onOpenReport(task.scanId) },
                                modifier = Modifier.fillMaxWidth(),
                                color = GraphiteSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, GraphiteOutline)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.History,
                                        contentDescription = null,
                                        tint = TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = task.target,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${task.matchesFound} hits",
                                        style = SchsintMonoStyle,
                                        color = TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.ethics_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }
    }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        )
    }
}

@Composable
private fun TelemetryStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(GraphiteBg)
            .border(1.dp, GraphiteOutline, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
