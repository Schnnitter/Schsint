package com.example.reports

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.core.model.ExportFormat
import com.example.core.model.ScanProgress
import com.example.core.model.ScanReportData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object ReportExportHelper {

    fun suggestedFileName(report: ScanReportData, format: ExportFormat): String {
        val safeTarget = report.summary.target
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "report" }
            .take(32)
        return "schsint_${safeTarget}_${report.summary.reportVersion}.${format.extension}"
    }

    fun suggestedPdfFileName(target: String, version: String = "v1.0"): String {
        val safeTarget = target
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "results" }
            .take(32)
        return "schsint_${safeTarget}_${version}.pdf"
    }

    suspend fun writeToUri(
        context: Context,
        uri: Uri,
        report: ScanReportData,
        format: ExportFormat
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                when (format) {
                    ExportFormat.HTML -> {
                        val html = HtmlReportGenerator.generate(report)
                        out.write(html.toByteArray(Charsets.UTF_8))
                    }
                    ExportFormat.JSON -> {
                        val json = JsonReportGenerator.generate(report)
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                    ExportFormat.PDF -> {
                        PdfReportExporter.formatSearchResultsToPdf(report, out)
                    }
                }
                out.flush()
            } ?: error("Unable to open output stream for selected destination.")
        }
    }

    suspend fun shareReport(
        context: Context,
        report: ScanReportData,
        format: ExportFormat
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "reports").apply { mkdirs() }
            val file = File(dir, suggestedFileName(report, format))
            file.outputStream().use { out ->
                when (format) {
                    ExportFormat.HTML -> out.write(HtmlReportGenerator.generate(report).toByteArray(Charsets.UTF_8))
                    ExportFormat.JSON -> out.write(JsonReportGenerator.generate(report).toByteArray(Charsets.UTF_8))
                    ExportFormat.PDF -> PdfReportExporter.formatSearchResultsToPdf(report, out)
                }
                out.flush()
            }
            buildShareChooser(context, file, format.mimeType, report.summary.target, format.label)
        }
    }

    suspend fun shareCurrentResultsPdf(
        context: Context,
        progress: ScanProgress,
        persistedReport: ScanReportData? = null
    ): Result<Intent> = withContext(Dispatchers.IO) {
        if (persistedReport != null) {
            return@withContext shareReport(context, persistedReport, ExportFormat.PDF)
        }
        runCatching {
            val dir = File(context.cacheDir, "reports").apply { mkdirs() }
            val file = File(dir, suggestedPdfFileName(progress.target))
            file.outputStream().use { out ->
                PdfReportExporter.formatCurrentResultsToPdf(progress, out)
                out.flush()
            }
            buildShareChooser(
                context = context,
                file = file,
                mimeType = ExportFormat.PDF.mimeType,
                target = progress.target.ifBlank { "Current Results" },
                label = ExportFormat.PDF.label
            )
        }
    }

    private fun buildShareChooser(
        context: Context,
        file: File,
        mimeType: String,
        target: String,
        label: String
    ): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Schsint OSINT Report: $target")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Share Schsint $label")
    }
}
