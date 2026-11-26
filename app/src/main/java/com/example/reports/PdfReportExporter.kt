package com.example.reports

import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.core.model.FindingStatus
import com.example.core.model.NormalizedFinding
import com.example.core.model.ScanProgress
import com.example.core.model.ScanReportData
import com.example.core.model.ScanStatus
import com.example.core.model.ScanTaskSummary
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object PdfReportExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2
    private const val FOOTER_Y = PAGE_HEIGHT - 24f
    private const val MAX_CONTENT_Y = PAGE_HEIGHT - 44f

    fun writePdf(report: ScanReportData, outputStream: OutputStream) {
        formatSearchResultsToPdf(report, outputStream)
    }

    /**
     * Formats a live or in-memory [ScanProgress] snapshot into a clean multi-page PDF document.
     */
    fun formatCurrentResultsToPdf(progress: ScanProgress, outputStream: OutputStream) {
        val now = System.currentTimeMillis()
        val found = progress.liveFindings.filter { it.status == FindingStatus.FOUND }
        val snapshot = ScanReportData(
            summary = ScanTaskSummary(
                scanId = progress.scanId ?: "live-snapshot",
                target = progress.target.ifBlank { "unknown" },
                targetType = progress.resolvedTargetType,
                status = if (progress.isRunning) ScanStatus.RUNNING else ScanStatus.COMPLETED,
                startedAtEpochMs = now,
                completedAtEpochMs = if (progress.isRunning) null else now,
                durationMs = 0L,
                totalSourcesChecked = progress.processedSources.coerceAtLeast(found.size),
                matchesFound = found.size,
                duplicateCount = 0,
                failedModulesCount = progress.errorCount,
                reportVersion = "v1.0",
                cacheUsed = false
            ),
            findings = progress.liveFindings,
            duplicates = emptyList(),
            moduleExecutions = emptyList()
        )
        formatSearchResultsToPdf(snapshot, outputStream)
    }

    /**
     * Formats the complete [ScanReportData] search results into a clean, print-ready A4 PDF document.
     * Uses Android's native [PdfDocument] when backed by native graphics, and seamlessly falls back
     * to a pure-Kotlin PDF 1.4 writer in headless JVM environments (such as Robolectric tests).
     */
    fun formatSearchResultsToPdf(report: ScanReportData, outputStream: OutputStream) {
        val buffer = ByteArrayOutputStream()
        val renderedNatively = try {
            writeNativeAndroidPdf(report, buffer)
            buffer.size() > 0
        } catch (_: IllegalStateException) {
            false
        } catch (_: UnsatisfiedLinkError) {
            false
        } catch (_: UnsupportedOperationException) {
            false
        } catch (_: RuntimeException) {
            false
        }

        if (renderedNatively) {
            outputStream.write(buffer.toByteArray())
            outputStream.flush()
        } else {
            writePureKotlinPdf(report, outputStream)
        }
    }

    private fun writeNativeAndroidPdf(report: ScanReportData, outputStream: OutputStream) {
        val doc = PdfDocument()
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val s = report.summary
            val found = report.findings.filter { it.status == FindingStatus.FOUND }
            val generatedUtc = sdf.format(Date(s.startedAtEpochMs))

            // Monochrome editorial typography & palette
            val darkBannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 15, 18)
                style = Paint.Style.FILL
            }
            val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(248, 248, 250)
                style = Paint.Style.FILL
            }
            val kpiFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(244, 244, 246)
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(218, 218, 224)
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val accentBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(24, 24, 27)
                style = Paint.Style.FILL
            }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(228, 228, 232)
                strokeWidth = 0.8f
            }
            val bannerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 17f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bannerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(185, 185, 195)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val bannerBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(39, 39, 46)
                style = Paint.Style.FILL
            }
            val bannerBadgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(244, 244, 245)
                textSize = 8.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(18, 18, 22)
                textSize = 12f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val cardTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(18, 18, 22)
                textSize = 10.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(42, 42, 48)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(113, 113, 122)
                textSize = 8.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(55, 55, 62)
                textSize = 8.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }
            val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 15, 18)
                textSize = 16f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(113, 113, 122)
                textSize = 7.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(232, 232, 236)
                style = Paint.Style.FILL
            }
            val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(39, 39, 42)
                textSize = 7.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }

            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var y = MARGIN

            fun drawFooter() {
                canvas.drawLine(MARGIN, FOOTER_Y - 12f, PAGE_WIDTH - MARGIN, FOOTER_Y - 12f, dividerPaint)
                canvas.drawText(
                    "Schsint Public OSINT Report • Target: ${s.target.take(36)}",
                    MARGIN,
                    FOOTER_Y,
                    mutedPaint
                )
                val pageLabel = "Page $pageNumber • $generatedUtc"
                val labelWidth = mutedPaint.measureText(pageLabel)
                canvas.drawText(pageLabel, PAGE_WIDTH - MARGIN - labelWidth, FOOTER_Y, mutedPaint)
            }

            fun startNewPage() {
                drawFooter()
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                canvas.drawText("SCHSINT // ${s.target.take(40)} (${s.reportVersion})", MARGIN, MARGIN, kpiLabelPaint)
                canvas.drawLine(MARGIN, MARGIN + 6f, PAGE_WIDTH - MARGIN, MARGIN + 6f, dividerPaint)
                y = MARGIN + 22f
            }

            fun ensureSpace(needed: Float) {
                if (y + needed > MAX_CONTENT_Y) {
                    startNewPage()
                }
            }

            fun drawSectionHeader(title: String) {
                ensureSpace(28f)
                y += 6f
                canvas.drawText(title, MARGIN, y, sectionTitlePaint)
                y += 5f
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
                y += 12f
            }

            fun drawWrappedLines(
                lines: List<String>,
                x: Float,
                paint: Paint,
                lineHeight: Float
            ) {
                for (line in lines) {
                    ensureSpace(lineHeight)
                    canvas.drawText(line, x, y, paint)
                    y += lineHeight
                }
            }

            // 1. Dark Executive Header Banner
            val bannerRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 76f)
            canvas.drawRoundRect(bannerRect, 6f, 6f, darkBannerPaint)

            canvas.drawText("SCHSINT OSINT REPORT", MARGIN + 16f, y + 25f, bannerTitlePaint)

            val versionText = s.reportVersion.uppercase()
            val badgeW = bannerBadgeTextPaint.measureText(versionText) + 16f
            val badgeRect = RectF(PAGE_WIDTH - MARGIN - 16f - badgeW, y + 12f, PAGE_WIDTH - MARGIN - 16f, y + 29f)
            canvas.drawRoundRect(badgeRect, 4f, 4f, bannerBadgePaint)
            canvas.drawText(versionText, badgeRect.left + 8f, badgeRect.bottom - 5f, bannerBadgeTextPaint)

            val targetLine = wrapText("Target: ${s.target}  •  Type: ${s.targetType.displayName}", bannerSubPaint, CONTENT_WIDTH - 32f).firstOrNull().orEmpty()
            canvas.drawText(targetLine, MARGIN + 16f, y + 45f, bannerSubPaint)
            canvas.drawText("Status: ${s.status.label}  •  Generated: $generatedUtc", MARGIN + 16f, y + 61f, bannerSubPaint)
            y += 90f

            // 2. 4-Tile KPI Summary Grid
            val tileGap = 8f
            val tileW = (CONTENT_WIDTH - tileGap * 3) / 4f
            val tileH = 48f
            val kpis = listOf(
                "UNIQUE MATCHES" to found.size.toString(),
                "SOURCES CHECKED" to s.totalSourcesChecked.toString(),
                "CORROBORATED" to report.duplicates.size.toString(),
                "DURATION" to "${s.durationMs}ms"
            )
            kpis.forEachIndexed { index, (label, value) ->
                val left = MARGIN + index * (tileW + tileGap)
                val rect = RectF(left, y, left + tileW, y + tileH)
                canvas.drawRoundRect(rect, 5f, 5f, kpiFillPaint)
                canvas.drawRoundRect(rect, 5f, 5f, borderPaint)
                canvas.drawText(label, left + 10f, y + 16f, kpiLabelPaint)
                canvas.drawText(value, left + 10f, y + 37f, kpiValuePaint)
            }
            y += tileH + 14f

            // 3. Investigation Metadata
            drawSectionHeader("1. Investigation Information")
            val metaRows = listOf(
                "Scan ID" to s.scanId,
                "Target" to "${s.target} (${s.targetType.displayName})",
                "Status" to s.status.label,
                "Timestamp" to generatedUtc,
                "Data Source" to if (s.cacheUsed) "Local Cache" else "Fresh Network Verification"
            )
            metaRows.forEach { (k, v) ->
                val valLines = wrapText(v, monoPaint, CONTENT_WIDTH - 120f)
                val rowH = (valLines.size * 12f).coerceAtLeast(14f)
                ensureSpace(rowH)
                canvas.drawText(k, MARGIN, y, mutedPaint)
                valLines.forEachIndexed { idx, line ->
                    canvas.drawText(line, MARGIN + 115f, y + idx * 12f, monoPaint)
                }
                y += rowH + 2f
            }
            y += 4f

            // 4. Verified Public Findings
            drawSectionHeader("2. Public Findings (${found.size})")
            if (found.isEmpty()) {
                drawWrappedLines(
                    wrapText("No public profile, domain, or breach disclosures matched this target.", bodyPaint, CONTENT_WIDTH),
                    MARGIN,
                    bodyPaint,
                    13f
                )
                y += 4f
            } else {
                found.forEachIndexed { idx, finding ->
                    drawFindingCard(
                        index = idx + 1,
                        finding = finding,
                        contentWidth = CONTENT_WIDTH,
                        cardFillPaint = cardFillPaint,
                        borderPaint = borderPaint,
                        accentBarPaint = accentBarPaint,
                        cardTitlePaint = cardTitlePaint,
                        monoPaint = monoPaint,
                        mutedPaint = mutedPaint,
                        bodyPaint = bodyPaint,
                        pillBgPaint = pillBgPaint,
                        pillTextPaint = pillTextPaint,
                        getY = { y },
                        setY = { y = it },
                        ensureSpace = ::ensureSpace,
                        getCanvas = { canvas }
                    )
                }
            }

            // 5. Coverage Summary (without exposing internal engine names)
            if (report.moduleExecutions.isNotEmpty()) {
                drawSectionHeader("3. Source Coverage Summary (${s.totalSourcesChecked} Checked)")
                report.moduleExecutions.forEachIndexed { idx, exec ->
                    val line = "Source Group ${idx + 1}  •  ${exec.sourcesChecked} checked  •  ${exec.matchesFound} matched  •  ${exec.durationMs}ms  [${exec.status.label}]"
                    drawWrappedLines(
                        wrapText(line, bodyPaint, CONTENT_WIDTH),
                        MARGIN,
                        bodyPaint,
                        13f
                    )
                }
                y += 4f
            }

            // 6. Corroborated Duplicates
            drawSectionHeader("4. Corroborated Duplicates (${report.duplicates.size})")
            if (report.duplicates.isEmpty()) {
                drawWrappedLines(
                    listOf("No duplicate URLs observed across source groups."),
                    MARGIN,
                    mutedPaint,
                    12.5f
                )
            } else {
                report.duplicates.forEach { d ->
                    drawWrappedLines(
                        wrapText("• ${d.sourceName}: ${d.canonicalUrl}", bodyPaint, CONTENT_WIDTH),
                        MARGIN,
                        bodyPaint,
                        12.5f
                    )
                }
            }
            y += 8f

            // 7. Confidence & Ethical Scope Callout
            val disclaimer = "Methodology & Scope: Schsint inspects only public, unauthenticated records and open registries. Identifier matches indicate public existence only and do not establish personal identity. No private accounts or restricted contacts were accessed."
            val disclaimerLines = wrapText(disclaimer, mutedPaint, CONTENT_WIDTH - 24f)
            val boxHeight = disclaimerLines.size * 11.5f + 24f
            ensureSpace(boxHeight + 8f)
            val boxRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxHeight)
            canvas.drawRoundRect(boxRect, 5f, 5f, kpiFillPaint)
            canvas.drawRoundRect(boxRect, 5f, 5f, borderPaint)
            var boxY = y + 16f
            disclaimerLines.forEach { line ->
                canvas.drawText(line, MARGIN + 12f, boxY, mutedPaint)
                boxY += 11.5f
            }

            drawFooter()
            doc.finishPage(page)
            doc.writeTo(outputStream)
        } finally {
            doc.close()
        }
    }

    private fun drawFindingCard(
        index: Int,
        finding: NormalizedFinding,
        contentWidth: Float,
        cardFillPaint: Paint,
        borderPaint: Paint,
        accentBarPaint: Paint,
        cardTitlePaint: Paint,
        monoPaint: Paint,
        mutedPaint: Paint,
        bodyPaint: Paint,
        pillBgPaint: Paint,
        pillTextPaint: Paint,
        getY: () -> Float,
        setY: (Float) -> Unit,
        ensureSpace: (Float) -> Unit,
        getCanvas: () -> android.graphics.Canvas
    ) {
        val innerPad = 12f
        val textMaxW = contentWidth - innerPad * 2 - 4f

        val catLabel = finding.category.uppercase().take(24)
        val pillW = pillTextPaint.measureText(catLabel) + 12f
        val titleMaxW = (textMaxW - pillW - 10f).coerceAtLeast(100f)
        val titleLine = wrapText("$index. ${finding.sourceName}", cardTitlePaint, titleMaxW).firstOrNull().orEmpty()
        val urlLines = wrapText(finding.url, monoPaint, textMaxW).take(3)
        val metaLine = buildString {
            append(finding.confidenceLevel.label)
            append(" • ${finding.latencyMs}ms")
            if (finding.httpStatus != null) append(" • HTTP ${finding.httpStatus}")
        }
        val metaLines = wrapText(metaLine, mutedPaint, textMaxW)
        val summaryLines = if (finding.summary.isNotBlank()) {
            wrapText(finding.summary, bodyPaint, textMaxW).take(4)
        } else {
            emptyList()
        }

        val cardHeight = 14f +
            14f +
            (urlLines.size * 11.5f) +
            (metaLines.size * 11f) +
            (if (summaryLines.isNotEmpty()) summaryLines.size * 12f + 4f else 0f) +
            10f

        ensureSpace(cardHeight + 6f)
        val startY = getY()
        val canvas = getCanvas()

        val cardRect = RectF(MARGIN, startY, MARGIN + contentWidth, startY + cardHeight)
        canvas.drawRoundRect(cardRect, 5f, 5f, cardFillPaint)
        canvas.drawRoundRect(cardRect, 5f, 5f, borderPaint)

        val accentRect = RectF(MARGIN, startY + 1f, MARGIN + 3.2f, startY + cardHeight - 1f)
        canvas.drawRoundRect(accentRect, 2f, 2f, accentBarPaint)

        val textX = MARGIN + innerPad + 2f
        var curY = startY + 16f

        canvas.drawText(titleLine, textX, curY, cardTitlePaint)

        val pillRect = RectF(
            MARGIN + contentWidth - innerPad - pillW,
            curY - 10f,
            MARGIN + contentWidth - innerPad,
            curY + 3f
        )
        canvas.drawRoundRect(pillRect, 3f, 3f, pillBgPaint)
        canvas.drawText(catLabel, pillRect.left + 6f, pillRect.bottom - 3.5f, pillTextPaint)

        curY += 13f
        urlLines.forEach { line ->
            canvas.drawText(line, textX, curY, monoPaint)
            curY += 11.5f
        }
        metaLines.forEach { line ->
            canvas.drawText(line, textX, curY, mutedPaint)
            curY += 11f
        }
        if (summaryLines.isNotEmpty()) {
            curY += 2f
            summaryLines.forEach { line ->
                canvas.drawText(line, textX, curY, bodyPaint)
                curY += 12f
            }
        }

        setY(startY + cardHeight + 7f)
    }

    /**
     * Pure-Kotlin PDF 1.4 generator used when Android's native [PdfDocument] is unavailable
     * (e.g., headless JVM / Robolectric). Produces valid A4 monochrome vector + text pages.
     * Note: PDF coordinate origin (0, 0) is bottom-left; helper converts top-down `topY` via `PAGE_HEIGHT - topY`.
     */
    private fun writePureKotlinPdf(report: ScanReportData, outputStream: OutputStream) {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val s = report.summary
        val found = report.findings.filter { it.status == FindingStatus.FOUND }
        val generatedUtc = sdf.format(Date(s.startedAtEpochMs))

        val pages = mutableListOf<StringBuilder>()
        var stream = StringBuilder()
        var topY = MARGIN

        fun pdfY(yFromTop: Float): String = String.format(Locale.US, "%.2f", PAGE_HEIGHT - yFromTop)
        fun f(v: Float): String = String.format(Locale.US, "%.2f", v)

        fun drawRect(x: Float, yTop: Float, w: Float, h: Float, fillRgb: String?, strokeRgb: String? = null, lineWidth: Float = 0.8f) {
            val yBottom = PAGE_HEIGHT - (yTop + h)
            stream.append("q\n")
            if (fillRgb != null) stream.append("$fillRgb rg\n")
            if (strokeRgb != null) {
                stream.append("$strokeRgb RG\n${f(lineWidth)} w\n")
            }
            stream.append("${f(x)} ${f(yBottom)} ${f(w)} ${f(h)} re ")
            stream.append(
                when {
                    fillRgb != null && strokeRgb != null -> "B\n"
                    fillRgb != null -> "f\n"
                    else -> "S\n"
                }
            )
            stream.append("Q\n")
        }

        fun drawLine(x1: Float, yTop1: Float, x2: Float, yTop2: Float, rgb: String, width: Float = 0.8f) {
            stream.append("q $rgb RG ${f(width)} w ${f(x1)} ${pdfY(yTop1)} m ${f(x2)} ${pdfY(yTop2)} l S Q\n")
        }

        fun drawText(fontRef: String, sizePt: Float, x: Float, yTopBaseline: Float, rgb: String, text: String) {
            val escaped = escapePdfText(text)
            stream.append("BT /$fontRef ${f(sizePt)} Tf $rgb rg ${f(x)} ${pdfY(yTopBaseline)} Td ($escaped) Tj ET\n")
        }

        fun drawFooter(pageNum: Int) {
            drawLine(MARGIN, FOOTER_Y - 12f, PAGE_WIDTH - MARGIN, FOOTER_Y - 12f, "0.89 0.89 0.91")
            drawText("F1", 8.5f, MARGIN, FOOTER_Y, "0.44 0.44 0.48", "Schsint Public OSINT Report | Target: ${s.target.take(36)}")
            val pageLabel = "Page $pageNum | $generatedUtc"
            val approxW = pageLabel.length * 4.6f
            drawText("F1", 8.5f, (PAGE_WIDTH - MARGIN - approxW).coerceAtLeast(MARGIN + 200f), FOOTER_Y, "0.44 0.44 0.48", pageLabel)
        }

        fun startPage(isFirst: Boolean) {
            if (!isFirst) {
                drawFooter(pages.size + 1)
                pages.add(stream)
                stream = StringBuilder()
                drawText("F4", 7.5f, MARGIN, MARGIN, "0.44 0.44 0.48", "SCHSINT // ${s.target.take(40)} (${s.reportVersion})")
                drawLine(MARGIN, MARGIN + 6f, PAGE_WIDTH - MARGIN, MARGIN + 6f, "0.89 0.89 0.91")
                topY = MARGIN + 22f
            } else {
                topY = MARGIN
            }
        }

        fun ensureSpace(needed: Float) {
            if (topY + needed > MAX_CONTENT_Y) {
                startPage(isFirst = false)
            }
        }

        fun drawSectionHeader(title: String) {
            ensureSpace(28f)
            topY += 6f
            drawText("F2", 12f, MARGIN, topY, "0.07 0.07 0.09", title)
            topY += 5f
            drawLine(MARGIN, topY, PAGE_WIDTH - MARGIN, topY, "0.89 0.89 0.91")
            topY += 12f
        }

        fun drawWrappedLines(lines: List<String>, x: Float, fontRef: String, sizePt: Float, rgb: String, lineHeight: Float) {
            for (line in lines) {
                ensureSpace(lineHeight)
                drawText(fontRef, sizePt, x, topY, rgb, line)
                topY += lineHeight
            }
        }

        startPage(isFirst = true)

        // 1. Dark executive banner
        drawRect(MARGIN, topY, CONTENT_WIDTH, 76f, "0.06 0.06 0.07", null)
        drawText("F2", 17f, MARGIN + 16f, topY + 25f, "1 1 1", "SCHSINT OSINT REPORT")
        val versionText = s.reportVersion.uppercase()
        val badgeW = versionText.length * 5.6f + 16f
        drawRect(PAGE_WIDTH - MARGIN - 16f - badgeW, topY + 12f, badgeW, 17f, "0.15 0.15 0.18", null)
        drawText("F4", 8.5f, PAGE_WIDTH - MARGIN - 16f - badgeW + 8f, topY + 24f, "0.96 0.96 0.96", versionText)
        val bannerSub = wrapByApproxWidth("Target: ${s.target}  |  Type: ${s.targetType.displayName}", CONTENT_WIDTH - 32f, 5.2f).firstOrNull().orEmpty()
        drawText("F1", 9.5f, MARGIN + 16f, topY + 45f, "0.73 0.73 0.76", bannerSub)
        drawText("F1", 9.5f, MARGIN + 16f, topY + 61f, "0.73 0.73 0.76", "Status: ${s.status.label}  |  Generated: $generatedUtc")
        topY += 90f

        // 2. 4-Tile KPI Grid
        val tileGap = 8f
        val tileW = (CONTENT_WIDTH - tileGap * 3) / 4f
        val tileH = 48f
        val kpis = listOf(
            "UNIQUE MATCHES" to found.size.toString(),
            "SOURCES CHECKED" to s.totalSourcesChecked.toString(),
            "CORROBORATED" to report.duplicates.size.toString(),
            "DURATION" to "${s.durationMs}ms"
        )
        kpis.forEachIndexed { idx, (label, value) ->
            val left = MARGIN + idx * (tileW + tileGap)
            drawRect(left, topY, tileW, tileH, "0.96 0.96 0.97", "0.85 0.85 0.88")
            drawText("F4", 7.5f, left + 10f, topY + 16f, "0.44 0.44 0.48", label)
            drawText("F2", 16f, left + 10f, topY + 37f, "0.06 0.06 0.07", value)
        }
        topY += tileH + 14f

        // 3. Investigation Metadata
        drawSectionHeader("1. Investigation Information")
        val metaRows = listOf(
            "Scan ID" to s.scanId,
            "Target" to "${s.target} (${s.targetType.displayName})",
            "Status" to s.status.label,
            "Timestamp" to generatedUtc,
            "Data Source" to if (s.cacheUsed) "Local Cache" else "Fresh Network Verification"
        )
        metaRows.forEach { (k, v) ->
            val valLines = wrapByApproxWidth(v, CONTENT_WIDTH - 120f, 5.1f)
            val rowH = (valLines.size * 12f).coerceAtLeast(14f)
            ensureSpace(rowH)
            drawText("F1", 8.5f, MARGIN, topY, "0.44 0.44 0.48", k)
            valLines.forEachIndexed { idx, line ->
                drawText("F3", 8.5f, MARGIN + 115f, topY + idx * 12f, "0.22 0.22 0.24", line)
            }
            topY += rowH + 2f
        }
        topY += 4f

        // 4. Verified Public Findings
        drawSectionHeader("2. Public Findings (${found.size})")
        if (found.isEmpty()) {
            drawWrappedLines(
                wrapByApproxWidth("No public profile, domain, or breach disclosures matched this target.", CONTENT_WIDTH, 5.0f),
                MARGIN,
                "F1",
                9.5f,
                "0.16 0.16 0.19",
                13f
            )
            topY += 4f
        } else {
            val innerPad = 12f
            val textMaxW = CONTENT_WIDTH - innerPad * 2 - 4f
            found.forEachIndexed { idx, finding ->
                val catLabel = finding.category.uppercase().take(24)
                val pillW = catLabel.length * 4.8f + 12f
                val titleMaxW = (textMaxW - pillW - 10f).coerceAtLeast(100f)
                val titleLine = wrapByApproxWidth("${idx + 1}. ${finding.sourceName}", titleMaxW, 5.7f).firstOrNull().orEmpty()
                val urlLines = wrapByApproxWidth(finding.url, textMaxW, 5.1f).take(3)
                val metaLine = buildString {
                    append(finding.confidenceLevel.label)
                    append(" | ${finding.latencyMs}ms")
                    if (finding.httpStatus != null) append(" | HTTP ${finding.httpStatus}")
                }
                val metaLines = wrapByApproxWidth(metaLine, textMaxW, 4.6f)
                val summaryLines = if (finding.summary.isNotBlank()) {
                    wrapByApproxWidth(finding.summary, textMaxW, 5.0f).take(4)
                } else {
                    emptyList()
                }
                val cardH = 14f + 14f + (urlLines.size * 11.5f) + (metaLines.size * 11f) +
                    (if (summaryLines.isNotEmpty()) summaryLines.size * 12f + 4f else 0f) + 10f

                ensureSpace(cardH + 6f)
                val startY = topY
                drawRect(MARGIN, startY, CONTENT_WIDTH, cardH, "0.97 0.97 0.98", "0.85 0.85 0.88")
                drawRect(MARGIN, startY + 1f, 3.2f, cardH - 2f, "0.09 0.09 0.11", null)

                val textX = MARGIN + innerPad + 2f
                var curY = startY + 16f
                drawText("F2", 10.5f, textX, curY, "0.07 0.07 0.09", titleLine)
                drawRect(MARGIN + CONTENT_WIDTH - innerPad - pillW, curY - 10f, pillW, 13f, "0.91 0.91 0.93", null)
                drawText("F4", 7.5f, MARGIN + CONTENT_WIDTH - innerPad - pillW + 6f, curY - 0.5f, "0.15 0.15 0.16", catLabel)

                curY += 13f
                urlLines.forEach { line ->
                    drawText("F3", 8.5f, textX, curY, "0.22 0.22 0.24", line)
                    curY += 11.5f
                }
                metaLines.forEach { line ->
                    drawText("F1", 8.5f, textX, curY, "0.44 0.44 0.48", line)
                    curY += 11f
                }
                if (summaryLines.isNotEmpty()) {
                    curY += 2f
                    summaryLines.forEach { line ->
                        drawText("F1", 9.5f, textX, curY, "0.16 0.16 0.19", line)
                        curY += 12f
                    }
                }
                topY = startY + cardH + 7f
            }
        }

        // 5. Coverage Summary
        if (report.moduleExecutions.isNotEmpty()) {
            drawSectionHeader("3. Source Coverage Summary (${s.totalSourcesChecked} Checked)")
            report.moduleExecutions.forEachIndexed { idx, exec ->
                val line = "Source Group ${idx + 1}  |  ${exec.sourcesChecked} checked  |  ${exec.matchesFound} matched  |  ${exec.durationMs}ms  [${exec.status.label}]"
                drawWrappedLines(
                    wrapByApproxWidth(line, CONTENT_WIDTH, 5.0f),
                    MARGIN,
                    "F1",
                    9.5f,
                    "0.16 0.16 0.19",
                    13f
                )
            }
            topY += 4f
        }

        // 6. Corroborated Duplicates
        drawSectionHeader("4. Corroborated Duplicates (${report.duplicates.size})")
        if (report.duplicates.isEmpty()) {
            drawWrappedLines(
                listOf("No duplicate URLs observed across source groups."),
                MARGIN,
                "F1",
                8.5f,
                "0.44 0.44 0.48",
                12.5f
            )
        } else {
            report.duplicates.forEach { d ->
                drawWrappedLines(
                    wrapByApproxWidth("- ${d.sourceName}: ${d.canonicalUrl}", CONTENT_WIDTH, 5.0f),
                    MARGIN,
                    "F1",
                    9.5f,
                    "0.16 0.16 0.19",
                    12.5f
                )
            }
        }
        topY += 8f

        // 7. Ethical Scope Callout
        val disclaimer = "Methodology & Scope: Schsint inspects only public, unauthenticated records and open registries. Identifier matches indicate public existence only and do not establish personal identity. No private accounts or restricted contacts were accessed."
        val disclaimerLines = wrapByApproxWidth(disclaimer, CONTENT_WIDTH - 24f, 4.6f)
        val boxHeight = disclaimerLines.size * 11.5f + 24f
        ensureSpace(boxHeight + 8f)
        drawRect(MARGIN, topY, CONTENT_WIDTH, boxHeight, "0.96 0.96 0.97", "0.85 0.85 0.88")
        var boxY = topY + 16f
        disclaimerLines.forEach { line ->
            drawText("F1", 8.5f, MARGIN + 12f, boxY, "0.44 0.44 0.48", line)
            boxY += 11.5f
        }

        drawFooter(pages.size + 1)
        pages.add(stream)

        // Assemble valid PDF 1.4 object graph + byte-accurate xref table
        val pdfOut = ByteArrayOutputStream()
        val offsets = mutableListOf<Int>()

        fun writeAscii(text: String) {
            pdfOut.write(text.toByteArray(StandardCharsets.ISO_8859_1))
        }

        fun addObject(id: Int, body: String) {
            offsets.add(pdfOut.size())
            writeAscii("$id 0 obj\n$body\nendobj\n")
        }

        writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")

        // Fixed objects:
        // 1: Catalog, 2: Pages, 3..6: Fonts (F1=Helvetica, F2=Helvetica-Bold, F3=Courier, F4=Courier-Bold)
        val pageCount = pages.size
        val firstPageObjId = 7
        val kidsRefs = (0 until pageCount).joinToString(" ") { "${firstPageObjId + it * 2} 0 R" }

        addObject(1, "<< /Type /Catalog /Pages 2 0 R >>")
        addObject(2, "<< /Type /Pages /Kids [ $kidsRefs ] /Count $pageCount >>")
        addObject(3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        addObject(4, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")
        addObject(5, "<< /Type /Font /Subtype /Type1 /BaseFont /Courier /Encoding /WinAnsiEncoding >>")
        addObject(6, "<< /Type /Font /Subtype /Type1 /BaseFont /Courier-Bold /Encoding /WinAnsiEncoding >>")

        pages.forEachIndexed { idx, contentBuilder ->
            val pageObjId = firstPageObjId + idx * 2
            val contentObjId = pageObjId + 1
            val contentBytes = contentBuilder.toString().toByteArray(StandardCharsets.ISO_8859_1)
            addObject(
                pageObjId,
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $PAGE_WIDTH $PAGE_HEIGHT] " +
                    "/Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R /F4 6 0 R >> >> " +
                    "/Contents $contentObjId 0 R >>"
            )
            offsets.add(pdfOut.size())
            writeAscii("$contentObjId 0 obj\n<< /Length ${contentBytes.size} >>\nstream\n")
            pdfOut.write(contentBytes)
            writeAscii("\nendstream\nendobj\n")
        }

        val totalObjects = offsets.size + 1
        val xrefStart = pdfOut.size()
        writeAscii("xref\n0 $totalObjects\n")
        writeAscii("0000000000 65535 f \n")
        offsets.forEach { off ->
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        writeAscii("trailer\n<< /Size $totalObjects /Root 1 0 R >>\nstartxref\n$xrefStart\n%%EOF\n")

        outputStream.write(pdfOut.toByteArray())
        outputStream.flush()
    }

    private fun escapePdfText(input: String): String {
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '(' -> sb.append("\\(")
                ')' -> sb.append("\\)")
                '\r', '\n', '\t' -> sb.append(' ')
                '•' -> sb.append('|')
                else -> if (ch.code in 32..126) sb.append(ch) else sb.append('?')
            }
        }
        return sb.toString()
    }

    private fun wrapByApproxWidth(text: String, maxWidth: Float, avgCharWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val maxChars = (maxWidth / avgCharWidth).toInt().coerceAtLeast(12)
        val result = mutableListOf<String>()
        val paragraphs = text.replace("\r\n", "\n").split("\n")
        for (para in paragraphs) {
            if (para.isBlank()) continue
            val words = para.split(" ")
            val current = StringBuilder()
            for (word in words) {
                if (word.isEmpty()) continue
                val candidateLen = if (current.isEmpty()) word.length else current.length + 1 + word.length
                if (candidateLen <= maxChars) {
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(word)
                } else {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                    if (word.length <= maxChars) {
                        current.append(word)
                    } else {
                        var start = 0
                        while (start < word.length) {
                            val end = (start + maxChars).coerceAtMost(word.length)
                            val chunk = word.substring(start, end)
                            if (end < word.length) result.add(chunk) else current.append(chunk)
                            start = end
                        }
                    }
                }
            }
            if (current.isNotEmpty()) result.add(current.toString())
        }
        return result
    }

    /**
     * Wraps [text] cleanly on word boundaries and breaks long unbreakable tokens (e.g. URLs)
     * by glyph width so text never clips past [maxWidth].
     */
    internal fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        // Safeguard when Paint has uninitialized or Robolectric 1px/char ShadowPaint metrics
        val sampleWidth = paint.measureText("MMMM")
        if (sampleWidth <= paint.textSize * 0.8f) {
            val approxCharW = (paint.textSize * 0.56f).coerceAtLeast(4f)
            return wrapByApproxWidth(text, maxWidth, approxCharW)
        }

        val result = mutableListOf<String>()
        val paragraphs = text.replace("\r\n", "\n").split("\n")

        for (para in paragraphs) {
            if (para.isBlank()) {
                continue
            }
            val words = para.split(" ")
            val current = StringBuilder()

            for (word in words) {
                if (word.isEmpty()) continue
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current.clear()
                    current.append(candidate)
                } else {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                    if (paint.measureText(word) <= maxWidth) {
                        current.append(word)
                    } else {
                        // Break long URL/token character-by-character using paint.breakText
                        var start = 0
                        while (start < word.length) {
                            val count = paint.breakText(word, start, word.length, true, maxWidth, null)
                                .coerceAtLeast(1)
                            val chunk = word.substring(start, start + count)
                            if (start + count < word.length) {
                                result.add(chunk)
                            } else {
                                current.append(chunk)
                            }
                            start += count
                        }
                    }
                }
            }
            if (current.isNotEmpty()) {
                result.add(current.toString())
            }
        }
        return result
    }
}
