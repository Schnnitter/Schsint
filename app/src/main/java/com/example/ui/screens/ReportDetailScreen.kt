package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Html
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.ExportFormat
import com.example.core.model.FindingStatus
import com.example.core.model.ScanReportData
import com.example.reports.HtmlReportGenerator
import com.example.reports.ReportExportHelper
import com.example.ui.components.FindingsDonutChart
import com.example.ui.components.MetricTile
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltLight
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.EmeraldFound
import com.example.ui.theme.GraphiteBg
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.RoseError
import com.example.ui.theme.SchsintMonoStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.ReportViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportDetailScreen(
    viewModel: ReportViewModel,
    onBack: () -> Unit,
    onOpenDorks: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val report by viewModel.reportState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Native Sections, 1 = Offline HTML Preview
    var pendingFormat by remember { mutableStateOf(ExportFormat.HTML) }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val currentReport = report ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val res = ReportExportHelper.writeToUri(context, uri, currentReport, pendingFormat)
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) "Saved ${pendingFormat.label} successfully"
                    else "Export failed: ${res.exceptionOrNull()?.message}"
                )
            }
        }
    }

    val safeCutoutAndSystem = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = GraphiteBg,
        contentWindowInsets = safeCutoutAndSystem,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = safeCutoutAndSystem.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                ),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = GraphiteSurface,
                    titleContentColor = TextPrimary
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("report_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = report?.summary?.target ?: "Loading Report…",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        report?.let {
                            Text(
                                text = "Report ${it.summary.reportVersion} • ${it.summary.targetType.displayName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (report != null) {
                        IconButton(
                            onClick = {
                                viewModel.bumpReportVersion()
                                scope.launch {
                                    snackbarHostState.showSnackbar("Report revision incremented")
                                }
                            },
                            modifier = Modifier.testTag("bump_report_version_button")
                        ) {
                            Icon(
                                Icons.Default.Update,
                                contentDescription = "Increment report version",
                                tint = CobaltLight
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val currentReport = report
        if (currentReport == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = CobaltPrimary)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Export & View Mode Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GraphiteSurface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        label = { Text("9-Section Analysis", maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("tab_native_report"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CobaltContainer,
                            selectedLabelColor = CobaltLight
                        )
                    )
                    FilterChip(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        label = { Text("HTML Preview", maxLines = 1, softWrap = false) },
                        leadingIcon = {
                            Icon(Icons.Default.Html, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier.testTag("tab_html_preview"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CobaltContainer,
                            selectedLabelColor = CobaltLight
                        )
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportActionButton("Google Dorks", Icons.Default.TravelExplore, "report_open_dorks") {
                        onOpenDorks(currentReport.summary.target)
                    }
                    ExportActionButton("Save HTML", Icons.Default.Download, "export_html_button") {
                        pendingFormat = ExportFormat.HTML
                        createDocumentLauncher.launch(
                            ReportExportHelper.suggestedFileName(currentReport, ExportFormat.HTML)
                        )
                    }
                    ExportActionButton("Save JSON", Icons.Default.Code, "export_json_button") {
                        pendingFormat = ExportFormat.JSON
                        createDocumentLauncher.launch(
                            ReportExportHelper.suggestedFileName(currentReport, ExportFormat.JSON)
                        )
                    }
                    ExportActionButton("Save PDF", Icons.Default.PictureAsPdf, "export_pdf_button") {
                        pendingFormat = ExportFormat.PDF
                        createDocumentLauncher.launch(
                            ReportExportHelper.suggestedFileName(currentReport, ExportFormat.PDF)
                        )
                    }
                    ExportActionButton("Share PDF", Icons.Default.Share, "share_pdf_button") {
                        scope.launch {
                            ReportExportHelper.shareReport(context, currentReport, ExportFormat.PDF)
                                .onSuccess { intent -> context.startActivity(intent) }
                                .onFailure { err ->
                                    snackbarHostState.showSnackbar("PDF share failed: ${err.message}")
                                }
                        }
                    }
                    ExportActionButton("Share HTML", Icons.Default.Share, "share_html_button") {
                        scope.launch {
                            ReportExportHelper.shareReport(context, currentReport, ExportFormat.HTML)
                                .onSuccess { intent -> context.startActivity(intent) }
                                .onFailure { err ->
                                    snackbarHostState.showSnackbar("Share failed: ${err.message}")
                                }
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "report_tab_transition"
            ) { tab ->
                if (tab == 1) {
                    val htmlContent = remember(currentReport) {
                        HtmlReportGenerator.generate(currentReport)
                    }
                    var previewCrashDetected by remember { mutableStateOf(false) }
                    var previewEpoch by remember { mutableIntStateOf(0) }

                    if (previewCrashDetected) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = GraphiteSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.6f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "HTML Preview Renderer Stopped",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "You can reload the offline preview or use the native 9-Section view and export buttons above.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                previewCrashDetected = false
                                                previewEpoch++
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Reload Preview", color = CobaltLight, maxLines = 1, softWrap = false)
                                        }
                                        OutlinedButton(
                                            onClick = { activeTab = 0 },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Native View", color = TextPrimary, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        key(previewEpoch) {
                            AndroidView(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("html_webview_preview"),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                                        settings.javaScriptEnabled = false
                                        settings.allowFileAccess = false
                                        settings.allowContentAccess = false
                                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                        setBackgroundColor(android.graphics.Color.parseColor("#09090B"))
                                        webViewClient = object : WebViewClient() {
                                            override fun onRenderProcessGone(
                                                view: WebView?,
                                                detail: RenderProcessGoneDetail?
                                            ): Boolean {
                                                Log.w("ReportDetailScreen", "Report preview WebView renderer gone")
                                                runCatching { view?.stopLoading() }
                                                runCatching { (view?.parent as? ViewGroup)?.removeView(view) }
                                                runCatching { view?.removeAllViews() }
                                                runCatching { view?.destroy() }
                                                previewCrashDetected = true
                                                return true
                                            }
                                        }
                                    }
                                },
                                update = { webView ->
                                    val hash = htmlContent.hashCode()
                                    if (webView.tag != hash) {
                                        webView.tag = hash
                                        webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
                                    }
                                },
                                onRelease = { view ->
                                    runCatching { view.stopLoading() }
                                    runCatching { (view.parent as? ViewGroup)?.removeView(view) }
                                    runCatching { view.removeAllViews() }
                                    runCatching { view.destroy() }
                                }
                            )
                        }
                    }
                } else {
                    ReportSectionsList(
                        report = currentReport,
                        onOpenUrl = { url ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(tag),
        border = BorderStroke(1.dp, GraphiteOutline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = CobaltLight),
        shape = RoundedCornerShape(10.dp)
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun ReportSectionsList(
    report: ScanReportData,
    onOpenUrl: (String) -> Unit
) {
    val s = report.summary
    val found = report.findings.filter { it.status == FindingStatus.FOUND }
    val notFoundCount = report.findings.count { it.status == FindingStatus.NOT_FOUND }
    val failedModules = report.moduleExecutions.filter {
        it.status == FindingStatus.ERROR ||
            it.status == FindingStatus.TIMEOUT ||
            it.status == FindingStatus.UNAVAILABLE
    }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Overview
        item {
            SectionCard(title = "1. Overview") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile("Unique Matches", found.size.toString(), EmeraldFound, Modifier.weight(1f))
                    MetricTile("Sources Checked", s.totalSourcesChecked.toString(), CobaltLight, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile("Duplicates", report.duplicates.size.toString(), AmberWarn, Modifier.weight(1f))
                    MetricTile("Unavailable", failedModules.size.toString(), RoseError, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(10.dp))
                FindingsDonutChart(
                    foundCount = found.size,
                    notFoundCount = notFoundCount,
                    duplicateCount = report.duplicates.size,
                    errorCount = report.moduleExecutions.sumOf { it.errorsCount }
                )
            }
        }

        // 2. Scan Information
        item {
            SectionCard(title = "2. Scan Information") {
                KeyValueLine("Scan ID", s.scanId)
                KeyValueLine("Target", "${s.target} (${s.targetType.displayName})")
                KeyValueLine("Status", s.status.label)
                KeyValueLine("Started", fmt.format(Date(s.startedAtEpochMs)))
                KeyValueLine("Duration", "${s.durationMs} ms")
                KeyValueLine("Report Version", "${s.reportVersion} (${report.schemaVersion})")
                KeyValueLine("Cache Served", if (s.cacheUsed) "Yes" else "No (Fresh Live Scan)")
            }
        }

        // 3. Sources Checked
        item {
            SectionCard(title = "3. Sources Checked (${s.totalSourcesChecked} Sources)") {
                report.moduleExecutions.forEachIndexed { idx, m ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Source Group ${idx + 1}",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${m.sourcesChecked} checked • ${m.matchesFound} found • ${m.durationMs}ms",
                                style = SchsintMonoStyle,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusPill(
                            text = m.status.label,
                            accentColor = when (m.status) {
                                FindingStatus.FOUND -> EmeraldFound
                                FindingStatus.UNAVAILABLE -> AmberWarn
                                else -> RoseError
                            }
                        )
                    }
                }
            }
        }

        // 4. Public Profile Matches
        item {
            SectionCard(title = "4. Public Profile Matches (${found.size})") {
                if (found.isEmpty()) {
                    Text(
                        text = "No public profile or technical matches were observed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }
        items(found, key = { it.id }) { f ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(fadeInSpec = tween(200))
                    .clickable { onOpenUrl(f.url) }
                    .testTag("report_finding_${f.sourceName}"),
                color = GraphiteSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, GraphiteOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = f.sourceName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusPill(text = f.category, accentColor = CobaltLight)
                    }
                    Text(
                        text = f.url,
                        style = SchsintMonoStyle,
                        color = CobaltLight,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${f.latencyMs}ms • ${f.confidenceLevel.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldFound
                    )
                    Text(f.confidenceNote, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    if (f.summary.isNotBlank()) {
                        Text(f.summary, style = SchsintMonoStyle, color = TextPrimary)
                    }
                }
            }
        }

        // 5. Source Links
        item {
            SectionCard(title = "5. Source Links (${found.size})") {
                if (found.isEmpty()) {
                    Text("No source links available.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    found.forEach { f ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenUrl(f.url) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open link",
                                tint = CobaltLight,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${f.sourceName}: ${f.url}",
                                style = SchsintMonoStyle,
                                color = CobaltLight,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 6. Duplicate Results
        item {
            SectionCard(title = "6. Duplicate Results (${report.duplicates.size})") {
                if (report.duplicates.isEmpty()) {
                    Text(
                        "No duplicate URLs across checks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    report.duplicates.forEach { d ->
                        Text(
                            text = "• ${d.sourceName}: corroborated across multiple public checks (${d.canonicalUrl})",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberWarn,
                            modifier = Modifier.padding(vertical = 3.dp)
                        )
                    }
                }
            }
        }

        // 7. Unavailable Checks
        item {
            SectionCard(title = "7. Unavailable Checks (${failedModules.size})") {
                if (failedModules.isEmpty()) {
                    Text(
                        "All public checks finished without fatal errors.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldFound
                    )
                } else {
                    failedModules.forEachIndexed { idx, fm ->
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Text(
                                text = "Check Group ${idx + 1} (${fm.status.label})",
                                style = MaterialTheme.typography.titleSmall,
                                color = RoseError
                            )
                            Text(
                                text = fm.errorMessage ?: "Source group unavailable",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // 8. Confidence and Limitations
        item {
            SectionCard(title = "8. Confidence and Limitations") {
                Text(
                    text = "Schsint queries only public, unauthenticated endpoints and public registries. A username match across platforms does NOT prove accounts belong to the same person. No private data, contacts, or hidden accounts are inspected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // 9. Technical Summary
        item {
            SectionCard(title = "9. Technical Summary") {
                KeyValueLine("Engine", report.engineVersion)
                KeyValueLine("Normalized Records", report.findings.size.toString())
                KeyValueLine("Deduplicated Count", report.duplicates.size.toString())
                KeyValueLine("Total Latency", "${s.durationMs} ms")
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GraphiteSurface)
            .border(1.dp, GraphiteOutline, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = CobaltLight
        )
        content()
    }
}

@Composable
private fun KeyValueLine(key: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = key,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.42f)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = value,
            style = SchsintMonoStyle,
            color = TextPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.58f)
        )
    }
}
