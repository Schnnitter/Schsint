package com.example.reports

import com.example.core.model.ScanReportData
import org.json.JSONArray
import org.json.JSONObject

object JsonReportGenerator {

    fun generate(report: ScanReportData): String {
        val s = report.summary
        val root = JSONObject().apply {
            put("product", "Schsint")
            put("schemaVersion", report.schemaVersion)
            put("engineVersion", report.engineVersion)
            put("reportVersion", s.reportVersion)
            put("scan", JSONObject().apply {
                put("scanId", s.scanId)
                put("target", s.target)
                put("targetType", s.targetType.name)
                put("status", s.status.name)
                put("startedAtEpochMs", s.startedAtEpochMs)
                put("completedAtEpochMs", s.completedAtEpochMs)
                put("durationMs", s.durationMs)
                put("totalSourcesChecked", s.totalSourcesChecked)
                put("matchesFound", s.matchesFound)
                put("duplicateCount", s.duplicateCount)
                put("failedModulesCount", s.failedModulesCount)
                put("cacheUsed", s.cacheUsed)
            })
            put("moduleExecutions", JSONArray().apply {
                report.moduleExecutions.forEach { m ->
                    put(JSONObject().apply {
                        put("moduleId", m.moduleId.id)
                        put("moduleName", m.moduleName)
                        put("status", m.status.name)
                        put("sourcesChecked", m.sourcesChecked)
                        put("matchesFound", m.matchesFound)
                        put("errorsCount", m.errorsCount)
                        put("durationMs", m.durationMs)
                        put("errorMessage", m.errorMessage ?: JSONObject.NULL)
                        put("license", m.licenseName)
                        put("sourceRepo", m.sourceRepoUrl)
                    })
                }
            })
            put("findings", JSONArray().apply {
                report.findings.forEach { f ->
                    put(JSONObject().apply {
                        put("id", f.id)
                        put("sourceName", f.sourceName)
                        put("category", f.category)
                        put("url", f.url)
                        put("moduleId", f.moduleId.id)
                        put("moduleName", f.moduleName)
                        put("status", f.status.name)
                        put("retrievedAtEpochMs", f.retrievedAtEpochMs)
                        put("latencyMs", f.latencyMs)
                        put("confidenceLevel", f.confidenceLevel.name)
                        put("confidenceNote", f.confidenceNote)
                        put("summary", f.summary)
                        put("httpStatus", f.httpStatus ?: JSONObject.NULL)
                    })
                }
            })
            put("duplicates", JSONArray().apply {
                report.duplicates.forEach { d ->
                    put(JSONObject().apply {
                        put("canonicalUrl", d.canonicalUrl)
                        put("sourceName", d.sourceName)
                        put("primaryModuleName", d.primaryModuleName)
                        put("duplicateModuleName", d.duplicateModuleName)
                        put("originalUrl", d.originalUrl)
                        put("detectedAtEpochMs", d.detectedAtEpochMs)
                    })
                }
            })
            put(
                "disclaimer",
                "Authorized public-source OSINT check only. Username matches do not prove shared identity."
            )
        }
        return root.toString(2)
    }
}
