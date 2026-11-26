package com.example.data.repository

import com.example.core.engine.CoreOsintEngine
import com.example.core.model.ConfidenceLevel
import com.example.core.model.DuplicateFinding
import com.example.core.model.FindingStatus
import com.example.core.model.ModuleExecutionSummary
import com.example.core.model.ModuleHealthStatus
import com.example.core.model.ModuleId
import com.example.core.model.NormalizedFinding
import com.example.core.model.ScanReportData
import com.example.core.model.ScanStatus
import com.example.core.model.ScanTaskSummary
import com.example.core.model.TargetType
import com.example.data.local.SchsintDao
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class ScanRepository(
    private val dao: SchsintDao,
    private val engine: CoreOsintEngine
) {
    val scanHistoryFlow: Flow<List<ScanTaskSummary>> = dao.observeAllScanTasks().map { list ->
        list.map { t ->
            ScanTaskSummary(
                scanId = t.scanId,
                target = t.target,
                targetType = TargetType.valueOf(t.targetType),
                status = ScanStatus.valueOf(t.status),
                startedAtEpochMs = t.startedAtEpochMs,
                completedAtEpochMs = t.completedAtEpochMs,
                durationMs = t.durationMs,
                totalSourcesChecked = t.totalSourcesChecked,
                matchesFound = t.matchesFound,
                duplicateCount = t.duplicateCount,
                failedModulesCount = t.failedModulesCount,
                reportVersion = t.reportVersion,
                cacheUsed = t.cacheUsed
            )
        }
    }

    val cacheCountFlow: Flow<Int> = dao.observeCacheCount()

    fun observeReport(scanId: String): Flow<ScanReportData?> {
        return combine(
            dao.observeScanTask(scanId),
            dao.observeFindingsForScan(scanId),
            dao.observeDuplicatesForScan(scanId),
            dao.observeModuleExecutionsForScan(scanId)
        ) { task, findings, duplicates, execs ->
            if (task == null) return@combine null
            ScanReportData(
                summary = ScanTaskSummary(
                    scanId = task.scanId,
                    target = task.target,
                    targetType = TargetType.valueOf(task.targetType),
                    status = ScanStatus.valueOf(task.status),
                    startedAtEpochMs = task.startedAtEpochMs,
                    completedAtEpochMs = task.completedAtEpochMs,
                    durationMs = task.durationMs,
                    totalSourcesChecked = task.totalSourcesChecked,
                    matchesFound = task.matchesFound,
                    duplicateCount = task.duplicateCount,
                    failedModulesCount = task.failedModulesCount,
                    reportVersion = task.reportVersion,
                    cacheUsed = task.cacheUsed
                ),
                findings = findings.map { e ->
                    NormalizedFinding(
                        id = e.findingId,
                        sourceName = e.sourceName,
                        category = e.category,
                        url = e.url,
                        moduleId = ModuleId.fromId(e.moduleId) ?: ModuleId.WHATSMYNAME,
                        moduleName = e.moduleName,
                        status = FindingStatus.valueOf(e.status),
                        retrievedAtEpochMs = e.retrievedAtEpochMs,
                        latencyMs = e.latencyMs,
                        confidenceLevel = ConfidenceLevel.valueOf(e.confidenceLevel),
                        confidenceNote = e.confidenceNote,
                        summary = e.summary,
                        httpStatus = e.httpStatus
                    )
                },
                duplicates = duplicates.map { d ->
                    DuplicateFinding(
                        canonicalUrl = d.canonicalUrl,
                        sourceName = d.sourceName,
                        primaryModuleName = d.primaryModuleName,
                        duplicateModuleName = d.duplicateModuleName,
                        originalUrl = d.originalUrl,
                        detectedAtEpochMs = d.detectedAtEpochMs
                    )
                },
                moduleExecutions = execs.map { m ->
                    ModuleExecutionSummary(
                        moduleId = ModuleId.fromId(m.moduleId) ?: ModuleId.WHATSMYNAME,
                        moduleName = m.moduleName,
                        status = FindingStatus.valueOf(m.status),
                        sourcesChecked = m.sourcesChecked,
                        matchesFound = m.matchesFound,
                        errorsCount = m.errorsCount,
                        durationMs = m.durationMs,
                        errorMessage = m.errorMessage,
                        licenseName = m.licenseName,
                        sourceRepoUrl = m.sourceRepoUrl
                    )
                }
            )
        }
    }

    suspend fun bumpReportVersion(scanId: String, currentVersion: String): String {
        val minor = currentVersion.removePrefix("v").substringAfter(".", "0").toIntOrNull() ?: 0
        val major = currentVersion.removePrefix("v").substringBefore(".", "1").toIntOrNull() ?: 1
        val next = "v$major.${minor + 1}"
        dao.updateReportVersion(scanId, next)
        return next
    }

    suspend fun deleteScan(scanId: String) {
        dao.deleteCacheByScanId(scanId)
        dao.deleteScanById(scanId)
    }

    suspend fun clearAllHistory() {
        dao.clearAllCache()
        dao.deleteAllScans()
    }

    suspend fun clearCache() {
        dao.clearAllCache()
    }

    suspend fun checkAllModulesHealth(): List<ModuleHealthStatus> = coroutineScope {
        engine.getAllModules().map { module ->
            async { module.checkHealth() }
        }.awaitAll()
    }
}
