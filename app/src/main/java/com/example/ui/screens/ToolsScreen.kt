package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.tools.DorkCategory
import com.example.core.tools.GoogleDorkQuery
import com.example.core.tools.OsintToolkit
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.GraphiteBg
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.GraphiteSurfaceVariant
import com.example.ui.theme.RoseError
import com.example.ui.theme.SchsintMonoStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.ToolSection
import com.example.ui.viewmodel.ToolsViewModel
import kotlinx.coroutines.launch

@Composable
fun ToolsScreen(
    viewModel: ToolsViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val copyToClipboard: (String, String) -> Unit = { label, text ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        scope.launch {
            snackbarHostState.showSnackbar("Copied $label")
        }
    }

    val openGoogleSearch: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GraphiteBg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Header + Section Switcher
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OSINT Toolkit",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Google Dorks, public breach catalogs, and local formatters",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Segmented Tool Section Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(GraphiteSurface)
                        .border(1.dp, GraphiteOutline, RoundedCornerShape(10.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ToolSection.entries.forEach { section ->
                        val selected = uiState.activeSection == section
                        val bg by animateColorAsState(
                            targetValue = if (selected) TextPrimary else Color.Transparent,
                            animationSpec = tween(180),
                            label = "tool_sec_bg_${section.name}"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) GraphiteBg else TextSecondary,
                            animationSpec = tween(180),
                            label = "tool_sec_fg_${section.name}"
                        )
                        Surface(
                            onClick = { viewModel.selectSection(section) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .testTag("tool_section_${section.name.lowercase()}"),
                            shape = RoundedCornerShape(7.dp),
                            color = bg
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = fg,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = uiState.activeSection,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "tools_section_content",
                modifier = Modifier.weight(1f)
            ) { section ->
                when (section) {
                    ToolSection.DORKS -> GoogleDorksPane(
                        viewModel = viewModel,
                        onCopy = copyToClipboard,
                        onOpenGoogle = openGoogleSearch
                    )
                    ToolSection.BREACHES -> BreachDatabasePane(
                        viewModel = viewModel,
                        onOpenUrl = openGoogleSearch
                    )
                    ToolSection.NET_RECON -> NetworkReconPane(
                        viewModel = viewModel,
                        onCopy = copyToClipboard
                    )
                    ToolSection.UTILITIES -> UtilitiesPane(
                        viewModel = viewModel,
                        onCopy = copyToClipboard,
                        onOpenGoogle = openGoogleSearch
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
private fun GoogleDorksPane(
    viewModel: ToolsViewModel,
    onCopy: (String, String) -> Unit,
    onOpenGoogle: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(GraphiteSurface)
                    .border(1.dp, GraphiteOutline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Google Dork Builder",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Build standard public Google search queries to audit username, phone/contact mentions, pastes, or indexed domain files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                OutlinedTextField(
                    value = uiState.dorkTarget,
                    onValueChange = viewModel::onDorkTargetChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dork_target_input"),
                    singleLine = true,
                    placeholder = { Text("Username, +phone, email, or domain…", color = TextMuted) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary)
                    },
                    trailingIcon = {
                        if (uiState.dorkTarget.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onDorkTargetChanged("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = TextMuted)
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TextPrimary,
                        unfocusedBorderColor = GraphiteOutline,
                        focusedContainerColor = GraphiteBg,
                        unfocusedContainerColor = GraphiteBg
                    )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DorkCategory.entries.forEach { cat ->
                        val selected = uiState.selectedCategory == cat
                        Surface(
                            onClick = { viewModel.onDorkCategorySelected(cat) },
                            modifier = Modifier.heightIn(min = 38.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) TextPrimary else GraphiteSurfaceVariant,
                            border = BorderStroke(1.dp, if (selected) TextPrimary else GraphiteOutline)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = cat.label,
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

        // Custom editable dork query box
        item {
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
                        text = "Custom Query",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "site: inurl: intitle: filetype:",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedTextField(
                    value = uiState.customDorkQuery,
                    onValueChange = viewModel::onCustomDorkChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_dork_input"),
                    maxLines = 3,
                    textStyle = SchsintMonoStyle.copy(color = TextPrimary),
                    placeholder = {
                        Text("\"username\" (\"phone\" OR \"telegram\" OR \"+1\")", color = TextMuted)
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TextPrimary,
                        unfocusedBorderColor = GraphiteOutline,
                        focusedContainerColor = GraphiteBg,
                        unfocusedContainerColor = GraphiteBg
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (uiState.customDorkQuery.isNotBlank()) {
                                onCopy("dork query", uiState.customDorkQuery)
                            }
                        },
                        enabled = uiState.customDorkQuery.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteOutline)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = TextPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy", color = TextPrimary, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            if (uiState.customDorkQuery.isNotBlank()) {
                                val url = "https://www.google.com/search?q=${com.example.core.engine.InputValidator.urlEncode(uiState.customDorkQuery)}"
                                onOpenGoogle(url)
                            }
                        },
                        enabled = uiState.customDorkQuery.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TextPrimary,
                            contentColor = GraphiteBg
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Google", maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        if (uiState.dorkQueries.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Default.Search,
                    title = "Enter a Target Above",
                    subtitle = "Type a username, domain, email, or phone number to generate categorized Google Dork queries."
                )
            }
        } else {
            items(uiState.dorkQueries, key = { it.id }) { dork ->
                DorkQueryCard(
                    dork = dork,
                    onCopy = { onCopy(dork.title, dork.query) },
                    onEditCustom = { viewModel.onCustomDorkChanged(dork.query) },
                    onOpenGoogle = { onOpenGoogle(dork.googleSearchUrl) },
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(200),
                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                    )
                )
            }
        }
    }
}

@Composable
private fun DorkQueryCard(
    dork: GoogleDorkQuery,
    onCopy: () -> Unit,
    onEditCustom: () -> Unit,
    onOpenGoogle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GraphiteSurface)
            .border(1.dp, GraphiteOutline, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = dork.title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(text = dork.category.label, accentColor = TextSecondary)
        }

        Text(
            text = dork.description,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(GraphiteBg)
                .border(1.dp, GraphiteOutline, RoundedCornerShape(8.dp))
                .padding(10.dp)
        ) {
            Text(
                text = dork.query,
                style = SchsintMonoStyle,
                color = TextPrimary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCopy,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, GraphiteOutline)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp), tint = TextPrimary)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy", color = TextPrimary, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = onEditCustom,
                modifier = Modifier
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, GraphiteOutline)
            ) {
                Text("Edit", color = TextSecondary, maxLines = 1, softWrap = false)
            }
            Button(
                onClick = onOpenGoogle,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TextPrimary,
                    contentColor = GraphiteBg
                )
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Search", maxLines = 1, softWrap = false)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BreachDatabasePane(
    viewModel: ToolsViewModel,
    onOpenUrl: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Public Breach Exposure Audit",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Queries public breach notification metadata (XposedOrNot & HIBP Breach Catalog) for email or domain exposure history. Only incident metadata and exposed data types are shown.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                OutlinedTextField(
                    value = uiState.breachInput,
                    onValueChange = viewModel::onBreachInputChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("breach_target_input"),
                    singleLine = true,
                    enabled = !uiState.isCheckingBreaches,
                    placeholder = { Text("name@example.org or example.org", color = TextMuted) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        focusManager.clearFocus()
                        viewModel.runBreachLookup()
                    }),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TextPrimary,
                        unfocusedBorderColor = GraphiteOutline,
                        focusedContainerColor = GraphiteBg,
                        unfocusedContainerColor = GraphiteBg
                    )
                )

                Surface(
                    onClick = {
                        if (!uiState.isCheckingBreaches) {
                            viewModel.onBreachAuthorizedToggled(!uiState.breachAuthorized)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("breach_auth_row"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (uiState.breachAuthorized) GraphiteSurfaceVariant else GraphiteBg,
                    border = BorderStroke(1.dp, if (uiState.breachAuthorized) TextSecondary else GraphiteOutline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (uiState.breachAuthorized) TextPrimary else Color.Transparent)
                                .border(
                                    1.5.dp,
                                    if (uiState.breachAuthorized) TextPrimary else TextMuted,
                                    RoundedCornerShape(5.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.breachAuthorized) {
                                Icon(Icons.Default.Check, contentDescription = "Confirmed", tint = GraphiteBg, modifier = Modifier.size(14.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "I confirm authorization to check public breach disclosures for this email or domain.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (uiState.breachAuthorized) TextPrimary else TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = uiState.breachError != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut()
                ) {
                    Text(
                        text = uiState.breachError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = RoseError
                    )
                }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        viewModel.runBreachLookup()
                    },
                    enabled = !uiState.isCheckingBreaches,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("run_breach_check_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TextPrimary,
                        contentColor = GraphiteBg
                    )
                ) {
                    if (uiState.isCheckingBreaches) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = GraphiteBg,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Querying Catalogs…")
                    } else {
                        Text("Check Public Breach Catalogs", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        val res = uiState.breachResult
        if (res != null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(GraphiteSurface)
                        .border(1.dp, GraphiteOutline, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = res.queryTarget,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusPill(
                            text = "${res.records.size} disclosed",
                            accentColor = if (res.records.isNotEmpty()) RoseError else TextPrimary
                        )
                    }
                    Text(
                        text = "${res.statusNote} • ${res.latencyMs}ms",
                        style = SchsintMonoStyle,
                        color = TextSecondary
                    )
                }
            }

            if (res.records.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Default.Security,
                        title = "No Public Breach Disclosures",
                        subtitle = "No matching public breach incidents were returned for ${res.queryTarget}."
                    )
                }
            } else {
                items(res.records, key = { "${it.sourceCatalog}_${it.name}" }) { record ->
                    Surface(
                        onClick = { onOpenUrl(record.referenceUrl) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(fadeInSpec = tween(200)),
                        color = GraphiteSurface,
                        shape = RoundedCornerShape(12.dp),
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
                                Text(
                                    text = record.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                StatusPill(text = record.sourceCatalog, accentColor = TextSecondary)
                            }

                            val meta = buildString {
                                if (record.breachDate.isNotBlank()) append("Date: ${record.breachDate}")
                                if (record.domain.isNotBlank()) append(" • ${record.domain}")
                                if (record.pwnCount > 0) append(" • ${record.pwnCount} records")
                            }
                            if (meta.isNotBlank()) {
                                Text(text = meta, style = SchsintMonoStyle, color = TextSecondary)
                            }

                            if (record.description.isNotBlank()) {
                                Text(
                                    text = record.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (record.dataClasses.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    record.dataClasses.take(8).forEach { cls ->
                                        Surface(
                                            color = GraphiteSurfaceVariant,
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, GraphiteOutline)
                                        ) {
                                            Text(
                                                text = cls,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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

        item {
            PasswordExposureAuditCard(viewModel = viewModel)
        }
    }
}

@Composable
private fun UtilitiesPane(
    viewModel: ToolsViewModel,
    onCopy: (String, String) -> Unit,
    onOpenGoogle: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hash & Gravatar Fingerprinter
        item {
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Email / Identifier Hash & Gravatar",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                Text(
                    text = "Compute MD5, SHA-1, and SHA-256 digests locally for Gravatar lookups or public threat-intel matching.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                OutlinedTextField(
                    value = uiState.hashInput,
                    onValueChange = viewModel::onHashInputChanged,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Enter email or string…", color = TextMuted) },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TextPrimary,
                        unfocusedBorderColor = GraphiteOutline,
                        focusedContainerColor = GraphiteBg,
                        unfocusedContainerColor = GraphiteBg
                    )
                )

                uiState.hashResult?.let { h ->
                    HashRow("MD5", h.md5) { onCopy("MD5", h.md5) }
                    HashRow("SHA-1", h.sha1) { onCopy("SHA-1", h.sha1) }
                    HashRow("SHA-256", h.sha256) { onCopy("SHA-256", h.sha256) }
                    OutlinedButton(
                        onClick = { onOpenGoogle(h.gravatarJsonUrl) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, GraphiteOutline)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp), tint = TextPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Gravatar Profile JSON", color = TextPrimary)
                    }
                }
            }
        }

        // E.164 Phone Format Analyzer
        item {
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Phone, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "E.164 Phone Normalizer & Search Variants",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                Text(
                    text = "Offline ITU-T E.164 numbering-plan parser and public search formatting generator.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                OutlinedTextField(
                    value = uiState.phoneInput,
                    onValueChange = viewModel::onPhoneInputChanged,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("e.g. +14155552671", color = TextMuted) },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TextPrimary,
                        unfocusedBorderColor = GraphiteOutline,
                        focusedContainerColor = GraphiteBg,
                        unfocusedContainerColor = GraphiteBg
                    )
                )

                uiState.phoneResult?.let { p ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GraphiteBg)
                            .border(1.dp, GraphiteOutline, RoundedCornerShape(8.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("E.164: ${p.normalizedE164}", style = SchsintMonoStyle, color = TextPrimary)
                        Text("Region: ${p.regionLabel} (${p.countryCode})", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("National digits: ${p.nationalDigits.length}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val query = p.searchVariants.joinToString(" OR ") { "\"$it\"" }
                        OutlinedButton(
                            onClick = { onCopy("phone dork", query) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, GraphiteOutline)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp), tint = TextPrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Dork", color = TextPrimary, maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                onOpenGoogle("https://www.google.com/search?q=${com.example.core.engine.InputValidator.urlEncode(query)}")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TextPrimary,
                                contentColor = GraphiteBg
                            )
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Search", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HashRow(label: String, value: String, onCopy: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(GraphiteBg)
            .border(1.dp, GraphiteOutline, RoundedCornerShape(8.dp))
            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(
                text = value,
                style = SchsintMonoStyle,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onCopy) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Copy $label", tint = TextSecondary, modifier = Modifier.size(16.dp))
        }
    }
}
