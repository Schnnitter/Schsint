package com.example.reports

import com.example.core.model.FindingStatus
import com.example.core.model.ScanReportData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Generates a 100% standalone, offline-ready HTML5/CSS3 intelligence report with
 * dark graphite UI, restrained cobalt blue accents, inline SVG charts, and all 9 required sections.
 */
object HtmlReportGenerator {

    private fun fmtTime(epochMs: Long?): String {
        if (epochMs == null) return "N/A"
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(epochMs))
    }

    fun esc(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    fun generate(report: ScanReportData): String {
        val s = report.summary
        val found = report.findings.filter { it.status == FindingStatus.FOUND }
        val notFoundCount = report.findings.count { it.status == FindingStatus.NOT_FOUND }
        val failedModules = report.moduleExecutions.filter {
            it.status == FindingStatus.ERROR ||
                it.status == FindingStatus.TIMEOUT ||
                it.status == FindingStatus.UNAVAILABLE
        }
        val categories = found.groupingBy { it.category }.eachCount()
            .entries.sortedByDescending { it.value }

        val svgCategoryBars = buildCategoryBarSvg(categories.map { it.key to it.value })
        val svgStatusDonut = buildStatusDonutSvg(
            found = found.size,
            notFound = notFoundCount,
            duplicates = report.duplicates.size,
            errors = report.moduleExecutions.sumOf { it.errorsCount }
        )

        return buildString {
            append("""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Schsint OSINT Report — ${esc(s.target)}</title>
<style>
  :root {
    --bg: #0D1117;
    --surface: #161B22;
    --surface-2: #1F2630;
    --border: #30363D;
    --blue: #3B82F6;
    --blue-light: #60A5FA;
    --emerald: #10B981;
    --amber: #F59E0B;
    --rose: #EF4444;
    --text: #F0F6FC;
    --muted: #8B949E;
  }
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body {
    background: var(--bg);
    color: var(--text);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    line-height: 1.55;
    padding: 24px 16px 48px;
  }
  .container { max-width: 1080px; margin: 0 auto; }
  @keyframes fadeSlide {
    from { opacity: 0; transform: translateY(8px); }
    to { opacity: 1; transform: translateY(0); }
  }
  .header {
    background: linear-gradient(135deg, #161B22 0%, #0F172A 100%);
    border: 1px solid var(--border);
    border-left: 4px solid var(--blue);
    border-radius: 14px;
    padding: 24px;
    margin-bottom: 20px;
    animation: fadeSlide 0.35s ease-out;
  }
  .brand { font-size: 12px; letter-spacing: 0.14em; text-transform: uppercase; color: var(--blue-light); font-weight: 700; }
  h1 { font-size: 26px; margin: 6px 0 4px; font-weight: 700; }
  .subtitle { color: var(--muted); font-size: 13px; }
  .badge {
    display: inline-block; padding: 3px 10px; border-radius: 999px;
    font-size: 11px; font-weight: 600; border: 1px solid var(--border);
    background: var(--surface-2); color: var(--blue-light); margin-right: 6px; margin-top: 8px;
  }
  .badge.ok { color: var(--emerald); border-color: rgba(16,185,129,0.4); }
  .badge.warn { color: var(--amber); border-color: rgba(245,158,11,0.4); }
  .badge.err { color: var(--rose); border-color: rgba(239,68,68,0.4); }
  .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: 12px; margin-bottom: 20px; }
  .kpi {
    background: var(--surface); border: 1px solid var(--border); border-radius: 12px;
    padding: 16px; animation: fadeSlide 0.4s ease-out;
  }
  .kpi-label { font-size: 12px; color: var(--muted); text-transform: uppercase; letter-spacing: 0.06em; }
  .kpi-val { font-size: 28px; font-weight: 700; margin-top: 4px; color: var(--text); }
  .section {
    background: var(--surface); border: 1px solid var(--border); border-radius: 14px;
    padding: 20px; margin-bottom: 18px; animation: fadeSlide 0.45s ease-out;
  }
  .section h2 {
    font-size: 17px; margin-bottom: 12px; padding-bottom: 8px;
    border-bottom: 1px solid var(--border); color: var(--blue-light);
    display: flex; align-items: center; justify-content: space-between;
  }
  .charts-row { display: grid; grid-template-columns: repeat(auto-fit, minmax(290px, 1fr)); gap: 16px; }
  .chart-box { background: var(--surface-2); border: 1px solid var(--border); border-radius: 10px; padding: 14px; }
  .chart-title { font-size: 13px; color: var(--muted); margin-bottom: 8px; font-weight: 600; }
  table { width: 100%; border-collapse: collapse; font-size: 13px; }
  th, td { text-align: left; padding: 10px 8px; border-bottom: 1px solid var(--border); vertical-align: top; }
  th { color: var(--muted); font-size: 11px; text-transform: uppercase; letter-spacing: 0.05em; }
  tr:hover td { background: rgba(59,130,246,0.06); }
  a { color: var(--blue-light); text-decoration: none; word-break: break-all; }
  a:hover { text-decoration: underline; }
  .mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; }
  .callout {
    background: rgba(59,130,246,0.08); border: 1px solid rgba(59,130,246,0.35);
    border-radius: 10px; padding: 14px; font-size: 13px; color: var(--text);
  }
  .table-wrap { overflow-x: auto; }
  footer { text-align: center; color: var(--muted); font-size: 12px; margin-top: 24px; }
</style>
</head>
<body>
<div class="container">
  <div class="header">
    <div class="brand">SCHSINT // MODULAR OSINT INTELLIGENCE REPORT</div>
    <h1>Target: ${esc(s.target)}</h1>
    <div class="subtitle">Authorized Public-Source Verification • Offline Standalone Report (${esc(s.reportVersion)})</div>
    <div>
      <span class="badge">${esc(s.targetType.displayName)}</span>
      <span class="badge ${if (s.failedModulesCount == 0) "ok" else "warn"}">${esc(s.status.label)}</span>
      <span class="badge">${esc(report.schemaVersion)}</span>
      ${if (s.cacheUsed) "<span class=\"badge warn\">Served from Local Cache</span>" else ""}
    </div>
  </div>

  <!-- 1. Overview -->
  <div class="section">
    <h2><span>1. Overview</span><span class="mono">${s.durationMs} ms</span></h2>
    <div class="grid">
      <div class="kpi"><div class="kpi-label">Unique Matches</div><div class="kpi-val" style="color:var(--emerald)">${found.size}</div></div>
      <div class="kpi"><div class="kpi-label">Sources Checked</div><div class="kpi-val">${s.totalSourcesChecked}</div></div>
      <div class="kpi"><div class="kpi-label">Corroborated Duplicates</div><div class="kpi-val" style="color:var(--amber)">${report.duplicates.size}</div></div>
      <div class="kpi"><div class="kpi-label">Failed / Unavailable</div><div class="kpi-val" style="color:var(--rose)">${failedModules.size}</div></div>
    </div>
    <div class="charts-row">
      <div class="chart-box">
        <div class="chart-title">Findings Distribution</div>
        $svgStatusDonut
      </div>
      <div class="chart-box">
        <div class="chart-title">Matches by Category</div>
        $svgCategoryBars
      </div>
    </div>
  </div>

  <!-- 2. Scan Information -->
  <div class="section">
    <h2><span>2. Scan Information</span></h2>
    <div class="table-wrap"><table>
      <tr><th>Scan ID</th><td class="mono">${esc(s.scanId)}</td><th>Target Type</th><td>${esc(s.targetType.displayName)}</td></tr>
      <tr><th>Started At</th><td class="mono">${fmtTime(s.startedAtEpochMs)}</td><th>Completed At</th><td class="mono">${fmtTime(s.completedAtEpochMs)}</td></tr>
      <tr><th>Engine</th><td>${esc(report.engineVersion)}</td><th>Report Version</th><td class="mono">${esc(s.reportVersion)}</td></tr>
    </table></div>
  </div>

  <!-- 3. Sources Checked -->
  <div class="section">
    <h2><span>3. Sources Checked</span><span>${report.moduleExecutions.size} Modules</span></h2>
    <div class="table-wrap"><table>
      <thead><tr><th>Module</th><th>Status</th><th>Sources</th><th>Matches</th><th>Errors</th><th>Duration</th><th>License</th></tr></thead>
      <tbody>
""")
            for (m in report.moduleExecutions) {
                val badgeCls = when (m.status) {
                    FindingStatus.FOUND -> "ok"
                    FindingStatus.UNAVAILABLE -> "warn"
                    else -> "err"
                }
                append("<tr><td><strong>${esc(m.moduleName)}</strong></td>")
                append("<td><span class=\"badge $badgeCls\">${esc(m.status.label)}</span></td>")
                append("<td class=\"mono\">${m.sourcesChecked}</td>")
                append("<td class=\"mono\">${m.matchesFound}</td>")
                append("<td class=\"mono\">${m.errorsCount}</td>")
                append("<td class=\"mono\">${m.durationMs} ms</td>")
                append("<td>${esc(m.licenseName)}</td></tr>\n")
            }
            append("""      </tbody>
    </table></div>
  </div>

  <!-- 4. Public Profile Matches -->
  <div class="section">
    <h2><span>4. Public Profile Matches &amp; Technical Findings</span><span>${found.size} Found</span></h2>
""")
            if (found.isEmpty()) {
                append("<p class=\"subtitle\">No public matches were observed for this target across active modules.</p>")
            } else {
                append("""    <div class="table-wrap"><table>
      <thead><tr><th>Source</th><th>Category</th><th>Module</th><th>Status</th><th>Retrieved</th><th>Confidence &amp; Notes</th></tr></thead>
      <tbody>
""")
                for (f in found) {
                    append("<tr>")
                    append("<td><strong>${esc(f.sourceName)}</strong><br><span class=\"mono\">${esc(f.url)}</span></td>")
                    append("<td>${esc(f.category)}</td>")
                    append("<td>${esc(f.moduleName)}</td>")
                    append("<td><span class=\"badge ok\">${esc(f.status.label)}</span></td>")
                    append("<td class=\"mono\">${fmtTime(f.retrievedAtEpochMs)}<br>${f.latencyMs} ms</td>")
                    append("<td><strong>${esc(f.confidenceLevel.label)}</strong><br>${esc(f.confidenceNote)}${if (f.summary.isNotBlank()) "<br><em>${esc(f.summary)}</em>" else ""}</td>")
                    append("</tr>\n")
                }
                append("      </tbody></table></div>\n")
            }
            append("""  </div>

  <!-- 5. Source Links -->
  <div class="section">
    <h2><span>5. Source Links</span><span>${found.size} URLs</span></h2>
""")
            if (found.isEmpty()) {
                append("<p class=\"subtitle\">No verified public source links recorded.</p>")
            } else {
                append("<ul style=\"padding-left:18px; line-height:1.8\">")
                for (f in found) {
                    val safeHref = if (f.url.startsWith("https://") || f.url.startsWith("http://")) f.url else "#"
                    append("<li><strong>${esc(f.sourceName)}</strong> (${esc(f.moduleName)}): <a href=\"${esc(safeHref)}\" target=\"_blank\" rel=\"noopener noreferrer\">${esc(f.url)}</a></li>\n")
                }
                append("</ul>")
            }
            append("""  </div>

  <!-- 6. Duplicate Results -->
  <div class="section">
    <h2><span>6. Duplicate Results (Cross-Module Corroboration)</span><span>${report.duplicates.size} Deduplicated</span></h2>
""")
            if (report.duplicates.isEmpty()) {
                append("<p class=\"subtitle\">No cross-module duplicate URLs were encountered.</p>")
            } else {
                append("""    <div class="table-wrap"><table>
      <thead><tr><th>Source</th><th>Canonical URL</th><th>Retained Module</th><th>Corroborating Module</th></tr></thead>
      <tbody>
""")
                for (d in report.duplicates) {
                    append("<tr><td>${esc(d.sourceName)}</td><td class=\"mono\">${esc(d.canonicalUrl)}</td><td>${esc(d.primaryModuleName)}</td><td>${esc(d.duplicateModuleName)}</td></tr>\n")
                }
                append("      </tbody></table></div>\n")
            }
            append("""  </div>

  <!-- 7. Failed Modules -->
  <div class="section">
    <h2><span>7. Failed &amp; Unavailable Modules</span><span>${failedModules.size}</span></h2>
""")
            if (failedModules.isEmpty()) {
                append("<p class=\"subtitle\">All executed modules completed without fatal errors.</p>")
            } else {
                append("""    <div class="table-wrap"><table>
      <thead><tr><th>Module</th><th>Status</th><th>Errors</th><th>Details</th></tr></thead>
      <tbody>
""")
                for (fm in failedModules) {
                    append("<tr><td><strong>${esc(fm.moduleName)}</strong></td><td><span class=\"badge err\">${esc(fm.status.label)}</span></td><td class=\"mono\">${fm.errorsCount}</td><td>${esc(fm.errorMessage ?: "See technical logs")}</td></tr>\n")
                }
                append("      </tbody></table></div>\n")
            }
            append("""  </div>

  <!-- 8. Confidence and Limitations -->
  <div class="section">
    <h2><span>8. Confidence and Limitations</span></h2>
    <div class="callout">
      <strong>Methodological Notice:</strong> Schsint queries only publicly accessible, unauthenticated endpoints and public registries.
      A matching username across platforms does <strong>not</strong> constitute proof that accounts belong to the same individual.
      Third-party websites may return rate-limit responses (HTTP 403/429), dynamic placeholders, or recycled handles.
      No private accounts, hidden contacts, or non-public records were accessed.
    </div>
  </div>

  <!-- 9. Technical Summary -->
  <div class="section">
    <h2><span>9. Technical Summary</span></h2>
    <div class="table-wrap"><table>
      <tr><th>Schema Version</th><td class="mono">${esc(report.schemaVersion)}</td><th>Normalized Records</th><td class="mono">${report.findings.size}</td></tr>
      <tr><th>Deduplicated Entries</th><td class="mono">${report.duplicates.size}</td><th>Cache Hit</th><td class="mono">${s.cacheUsed}</td></tr>
      <tr><th>Total Latency</th><td class="mono">${s.durationMs} ms</td><th>Report Revision</th><td class="mono">${esc(s.reportVersion)}</td></tr>
    </table></div>
  </div>

  <footer>Generated locally by Schsint Android • Offline HTML5/CSS3 Report • No external assets required</footer>
</div>
</body>
</html>""")
        }
    }

    private fun buildStatusDonutSvg(found: Int, notFound: Int, duplicates: Int, errors: Int): String {
        val total = (found + notFound + duplicates + errors).coerceAtLeast(1)
        val circ = 2 * Math.PI * 44.0
        val fLen = circ * found / total
        val dLen = circ * duplicates / total
        val eLen = circ * errors / total
        return """
        <svg viewBox="0 0 260 120" width="100%" height="120" role="img" aria-label="Findings Donut Chart">
          <circle cx="62" cy="60" r="44" fill="none" stroke="#30363D" stroke-width="14"/>
          <circle cx="62" cy="60" r="44" fill="none" stroke="#10B981" stroke-width="14"
            stroke-dasharray="$fLen $circ" transform="rotate(-90 62 60)"/>
          <circle cx="62" cy="60" r="44" fill="none" stroke="#F59E0B" stroke-width="14"
            stroke-dasharray="$dLen $circ" stroke-dashoffset="${-fLen}" transform="rotate(-90 62 60)"/>
          <circle cx="62" cy="60" r="44" fill="none" stroke="#EF4444" stroke-width="14"
            stroke-dasharray="$eLen $circ" stroke-dashoffset="${-(fLen + dLen)}" transform="rotate(-90 62 60)"/>
          <text x="62" y="64" text-anchor="middle" fill="#F0F6FC" font-size="16" font-weight="700">$found</text>
          <text x="128" y="34" fill="#10B981" font-size="12" font-weight="600">● Found: $found</text>
          <text x="128" y="54" fill="#8B949E" font-size="12">● Not Found: $notFound</text>
          <text x="128" y="74" fill="#F59E0B" font-size="12">● Duplicates: $duplicates</text>
          <text x="128" y="94" fill="#EF4444" font-size="12">● Errors: $errors</text>
        </svg>""".trimIndent()
    }

    private fun buildCategoryBarSvg(categories: List<Pair<String, Int>>): String {
        val top = categories.take(5)
        if (top.isEmpty()) {
            return "<svg viewBox=\"0 0 260 120\" width=\"100%\" height=\"120\"><text x=\"12\" y=\"64\" fill=\"#8B949E\" font-size=\"12\">No category matches to chart</text></svg>"
        }
        val maxVal = top.maxOf { it.second }.coerceAtLeast(1)
        val bars = top.mapIndexed { idx, (label, count) ->
            val y = 14 + idx * 21
            val w = (130.0 * count / maxVal).toInt().coerceAtLeast(6)
            "<text x=\"6\" y=\"${y + 11}\" fill=\"#8B949E\" font-size=\"11\">${esc(label.take(14))}</text>" +
                "<rect x=\"102\" y=\"$y\" width=\"$w\" height=\"13\" rx=\"4\" fill=\"#3B82F6\"/>" +
                "<text x=\"${108 + w}\" y=\"${y + 11}\" fill=\"#F0F6FC\" font-size=\"11\" font-weight=\"600\">$count</text>"
        }.joinToString("\n")
        return "<svg viewBox=\"0 0 270 120\" width=\"100%\" height=\"120\" role=\"img\" aria-label=\"Category Bar Chart\">$bars</svg>"
    }
}
