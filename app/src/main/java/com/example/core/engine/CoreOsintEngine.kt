package com.example.core.engine

import com.example.core.model.AppSettings
import com.example.core.model.FindingStatus
import com.example.core.model.ModuleExecutionSummary
import com.example.core.model.ModuleId
import com.example.core.model.NormalizedFinding
import com.example.core.model.ScanLogEntry
import com.example.core.model.ScanProgress
import com.example.core.model.ScanReportData
import com.example.core.model.ScanStatus
import com.example.core.model.ScanTaskSummary
import com.example.core.model.TargetType
import com.example.core.modules.ModuleExecutionResult
import com.example.core.modules.OsintModule
import com.example.core.modules.ScanContext
import com.example.data.local.DuplicateResultEntity
import com.example.data.local.ModuleExecutionEntity
import com.example.data.local.ScanCacheEntity
import com.example.data.local.ScanFindingEntity
import com.example.data.local.ScanTaskEntity
import com.example.data.local.SchsintDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.supervisorScope
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class CoreOsintEngine(
    private val modules: List<OsintModule>,
    private val dao: SchsintDao
) {
    private val _progress = MutableStateFlow(ScanProgress())
    val progress: StateFlow<ScanProgress> = _progress.asStateFlow()

    fun getAllModules(): List<OsintModule> = modules

    suspend fun runScan(
        rawTarget: String,
        requestedType: TargetType,
        selectedModuleIds: Set<ModuleId>,
        settings: AppSettings,
        bypassCache: Boolean = false
    ): Result<ScanReportData> {
        val validation = InputValidator.validateAndResolve(rawTarget, requestedType)
        if (validation is ValidationResult.Invalid) {
            return Result.failure(IllegalArgumentException(validation.reason))
        }
        val valid = validation as ValidationResult.Valid
        val target = valid.sanitizedTarget
        val targetType = valid.resolvedType

        val activeModules = modules.filter { it.id in selectedModuleIds && it.supports(targetType) }
        if (activeModules.isEmpty()) {
            return Result.failure(
                IllegalStateException("No selected modules support ${targetType.displayName} targets.")
            )
        }

        val sortedIds = activeModules.map { it.id.id }.sorted().joinToString(",")
        val cacheKey = "${targetType.name}|${target.lowercase()}|$sortedIds"

        if (settings.cacheEnabled && !bypassCache) {
            val cached = dao.getCacheEntry(cacheKey)
            if (cached != null) {
                val ageMs = System.currentTimeMillis() - cached.cachedAtEpochMs
                val ttlMs = settings.cacheTtlMinutes * 60_000L
                if (ageMs <= ttlMs) {
                    val existingTask = dao.getScanTask(cached.scanId)
                    if (existingTask != null) {
                        val cachedReport = loadReportFromDb(existingTask, cacheUsed = true)
                        _progress.value = ScanProgress(
                            isRunning = false,
                            scanId = cached.scanId,
                            target = target,
                            resolvedTargetType = targetType,
                            activeModuleName = "Loaded from Local Cache",
                            processedSources = existingTask.totalSourcesChecked,
                            totalEstimatedSources = existingTask.totalSourcesChecked,
                            matchesFound = existingTask.matchesFound,
                            errorCount = existingTask.failedModulesCount,
                            recentLogs = listOf(
                                ScanLogEntry(
                                    System.currentTimeMillis(),
                                    "Cache",
                                    "Served fresh cached results (${ageMs / 1000}s old)"
                                )
                            ),
                            liveFindings = cachedReport.findings.filter { it.status == FindingStatus.FOUND }
                        )
                        return Result.success(cachedReport)
                    }
                }
            }
        }

        val scanId = UUID.randomUUID().toString()
        val startedAt = System.currentTimeMillis()
        val perModuleBudget = (settings.maxSourcesPerScan / activeModules.size.coerceAtLeast(1))
            .coerceAtLeast(15)

        val scanContext = ScanContext(
            target = target,
            targetType = targetType,
            settings = settings,
            maxSourcesBudget = perModuleBudget
        )

        val estimatedTotal = activeModules.sumOf { it.estimateSourceCount(scanContext) }.coerceAtLeast(1)
        val processedCounter = AtomicInteger(0)
        val matchCounter = AtomicInteger(0)
        val errorCounter = AtomicInteger(0)

        _progress.value = ScanProgress(
            isRunning = true,
            scanId = scanId,
            target = target,
            resolvedTargetType = targetType,
            activeModuleName = "Preparing public source checks…",
            processedSources = 0,
            totalEstimatedSources = estimatedTotal,
            recentLogs = listOf(
                ScanLogEntry(
                    startedAt,
                    "Scan",
                    "Starting ${targetType.displayName} verification for '$target'"
                )
            )
        )

        val moduleResults = mutableListOf<ModuleExecutionResult>()

        try {
            supervisorScope {
                val jobs = activeModules.map { module ->
                    async {
                        _progress.update { cur ->
                            cur.copy(
                                activeModuleName = "Checking ${module.id.category.lowercase()} sources…",
                                recentLogs = (cur.recentLogs + ScanLogEntry(
                                    System.currentTimeMillis(),
                                    module.id.category,
                                    "Inspecting public ${module.id.category.lowercase()} records"
                                )).takeLast(40)
                            )
                        }

                        try {
                            module.execute(scanContext) { finding, _ ->
                                val done = processedCounter.incrementAndGet()
                                val foundInc = if (finding?.status == FindingStatus.FOUND) {
                                    matchCounter.incrementAndGet()
                                } else {
                                    matchCounter.get()
                                }
                                _progress.update { cur ->
                                    val updatedLive = if (finding?.status == FindingStatus.FOUND) {
                                        (cur.liveFindings + finding).takeLast(50)
                                    } else {
                                        cur.liveFindings
                                    }
                                    val updatedLogs = if (finding?.status == FindingStatus.FOUND) {
                                        (cur.recentLogs + ScanLogEntry(
                                            System.currentTimeMillis(),
                                            finding.category,
                                            "Match found: ${finding.sourceName}"
                                        )).takeLast(40)
                                    } else {
                                        cur.recentLogs
                                    }
                                    cur.copy(
                                        activeModuleName = "Checking ${module.id.category.lowercase()} sources…",
                                        processedSources = done,
                                        matchesFound = foundInc,
                                        liveFindings = updatedLive,
                                        recentLogs = updatedLogs
                                    )
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            errorCounter.incrementAndGet()
                            ModuleExecutionResult(
                                summary = ModuleExecutionSummary(
                                    moduleId = module.id,
                                    moduleName = module.displayName,
                                    status = FindingStatus.ERROR,
                                    sourcesChecked = 0,
                                    matchesFound = 0,
                                    errorsCount = 1,
                                    durationMs = 0L,
                                    errorMessage = e.message ?: "Unhandled module exception"
                                ),
                                findings = emptyList()
                            )
                        }
                    }
                }
                moduleResults.addAll(jobs.awaitAll())
            }
        } catch (ce: CancellationException) {
            _progress.update { it.copy(isRunning = false, activeModuleName = "Cancelled") }
            throw ce
        }

        val completedAt = System.currentTimeMillis()
        val durationMs = (completedAt - startedAt).coerceAtLeast(1L)

        val allRawFindings = moduleResults.flatMap { it.findings }
        val dedup = NormalizerAndDeduplicator.normalizeAndDeduplicate(allRawFindings)
        val summaries = moduleResults.map { it.summary }

        val foundFindings = dedup.uniqueFindings.filter { it.status == FindingStatus.FOUND }
        val failedModulesCount = summaries.count {
            it.status == FindingStatus.ERROR ||
                it.status == FindingStatus.TIMEOUT ||
                it.status == FindingStatus.UNAVAILABLE
        }
        val totalChecked = summaries.sumOf { it.sourcesChecked }

        val scanStatus = when {
            failedModulesCount == summaries.size && foundFindings.isEmpty() -> ScanStatus.FAILED
            failedModulesCount > 0 -> ScanStatus.PARTIAL
            else -> ScanStatus.COMPLETED
        }

        val taskSummary = ScanTaskSummary(
            scanId = scanId,
            target = target,
            targetType = targetType,
            status = scanStatus,
            startedAtEpochMs = startedAt,
            completedAtEpochMs = completedAt,
            durationMs = durationMs,
            totalSourcesChecked = totalChecked,
            matchesFound = foundFindings.size,
            duplicateCount = dedup.duplicates.size,
            failedModulesCount = failedModulesCount,
            reportVersion = "v1.0",
            cacheUsed = false
        )

        val reportData = ScanReportData(
            summary = taskSummary,
            findings = dedup.uniqueFindings,
            duplicates = dedup.duplicates,
            moduleExecutions = summaries
        )

        persistReportToDb(reportData)

        if (settings.cacheEnabled && scanStatus != ScanStatus.FAILED) {
            dao.upsertCacheEntry(
                ScanCacheEntity(
                    cacheKey = cacheKey,
                    target = target,
                    targetType = targetType.name,
                    scanId = scanId,
                    cachedAtEpochMs = completedAt
                )
            )
        }

        _progress.update {
            it.copy(
                isRunning = false,
                scanId = scanId,
                activeModuleName = "Completed",
                processedSources = totalChecked,
                totalEstimatedSources = totalChecked.coerceAtLeast(1),
                matchesFound = foundFindings.size,
                errorCount = failedModulesCount,
                recentLogs = (it.recentLogs + ScanLogEntry(
                    completedAt,
                    "Schsint Core",
                    "Finished in ${durationMs}ms: ${foundFindings.size} unique matches, ${dedup.duplicates.size} corroborated duplicates"
                )).takeLast(40)
            )
        }

        return Result.success(reportData)
    }

    private suspend fun persistReportToDb(report: ScanReportData) {
        val s = report.summary
        val taskEntity = ScanTaskEntity(
            scanId = s.scanId,
            target = s.target,
            targetType = s.targetType.name,
            status = s.status.name,
            startedAtEpochMs = s.startedAtEpochMs,
            completedAtEpochMs = s.completedAtEpochMs,
            durationMs = s.durationMs,
            totalSourcesChecked = s.totalSourcesChecked,
            matchesFound = s.matchesFound,
            duplicateCount = s.duplicateCount,
            failedModulesCount = s.failedModulesCount,
            reportVersion = s.reportVersion,
            cacheUsed = s.cacheUsed
        )

        val findingEntities = report.findings.map { f ->
            ScanFindingEntity(
                scanId = s.scanId,
                findingId = f.id,
                sourceName = f.sourceName,
                category = f.category,
                url = f.url,
                moduleId = f.moduleId.id,
                moduleName = f.moduleName,
                status = f.status.name,
                retrievedAtEpochMs = f.retrievedAtEpochMs,
                latencyMs = f.latencyMs,
                confidenceLevel = f.confidenceLevel.name,
                confidenceNote = f.confidenceNote,
                summary = f.summary,
                httpStatus = f.httpStatus
            )
        }

        val duplicateEntities = report.duplicates.map { d ->
            DuplicateResultEntity(
                scanId = s.scanId,
                canonicalUrl = d.canonicalUrl,
                sourceName = d.sourceName,
                primaryModuleName = d.primaryModuleName,
                duplicateModuleName = d.duplicateModuleName,
                originalUrl = d.originalUrl,
                detectedAtEpochMs = d.detectedAtEpochMs
            )
        }

        val execEntities = report.moduleExecutions.map { m ->
            ModuleExecutionEntity(
                scanId = s.scanId,
                moduleId = m.moduleId.id,
                moduleName = m.moduleName,
                status = m.status.name,
                sourcesChecked = m.sourcesChecked,
                matchesFound = m.matchesFound,
                errorsCount = m.errorsCount,
                durationMs = m.durationMs,
                errorMessage = m.errorMessage,
                licenseName = m.licenseName,
                sourceRepoUrl = m.sourceRepoUrl
            )
        }

        dao.saveFullScanReport(taskEntity, findingEntities, duplicateEntities, execEntities)
    }

    private suspend fun loadReportFromDb(task: ScanTaskEntity, cacheUsed: Boolean): ScanReportData {
        val findings = dao.getFindingsForScan(task.scanId).map { e ->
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
                confidenceLevel = com.example.core.model.ConfidenceLevel.valueOf(e.confidenceLevel),
                confidenceNote = e.confidenceNote,
                summary = e.summary,
                httpStatus = e.httpStatus
            )
        }
        val duplicates = dao.getDuplicatesForScan(task.scanId).map { d ->
            com.example.core.model.DuplicateFinding(
                canonicalUrl = d.canonicalUrl,
                sourceName = d.sourceName,
                primaryModuleName = d.primaryModuleName,
                duplicateModuleName = d.duplicateModuleName,
                originalUrl = d.originalUrl,
                detectedAtEpochMs = d.detectedAtEpochMs
            )
        }
        val execs = dao.getModuleExecutionsForScan(task.scanId).map { m ->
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
        return ScanReportData(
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
                cacheUsed = cacheUsed
            ),
            findings = findings,
            duplicates = duplicates,
            moduleExecutions = execs
        )
    }
}
