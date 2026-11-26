package com.example.core.modules

import com.example.core.engine.OsintScanBridgeStore
import com.example.core.model.ConfidenceLevel
import com.example.core.model.FindingStatus
import com.example.core.model.ModuleExecutionSummary
import com.example.core.model.ModuleHealthStatus
import com.example.core.model.ModuleId
import com.example.core.model.NormalizedFinding
import com.example.core.model.TargetType
import com.example.data.repository.OsintScanApiRepository
import com.example.data.repository.OsintScanApiResult
import java.util.UUID

/**
 * OSINTScan.app Retrofit API Connector backed by OsintScanApiService & OsintScanApiRepository.
 */
class OsintScanAppModule(
    private val apiRepository: OsintScanApiRepository,
    private val bridgeStore: OsintScanBridgeStore,
    private val endpointProvider: suspend () -> String
) : OsintModule {

    override val id: ModuleId = ModuleId.OSINTSCAN_APP
    override val description: String =
        "Primary osintscan.app REST/SSE API connector powered by Retrofit & Moshi."
    override val supportedTargets: Set<TargetType> =
        setOf(TargetType.USERNAME, TargetType.EMAIL, TargetType.PHONE, TargetType.DOMAIN)

    override suspend fun estimateSourceCount(context: ScanContext): Int {
        val captured = bridgeStore.session.value.capturedFindings
        return captured.size.coerceAtLeast(1)
    }

    override suspend fun checkHealth(): ModuleHealthStatus {
        val baseUrl = endpointProvider().trimEnd('/')
        return when (val result = apiRepository.checkEndpointHealth(baseUrl)) {
            is OsintScanApiResult.Success -> ModuleHealthStatus(
                moduleId = id,
                displayName = displayName,
                category = id.category,
                licenseName = id.licenseName,
                sourceRepoUrl = baseUrl,
                isAvailable = result.data.isReachable,
                latencyMs = result.data.latencyMs,
                rulesCount = result.data.capturedSessionCount.coerceAtLeast(1),
                lastUpdatedEpochMs = System.currentTimeMillis(),
                statusMessage = result.data.message
            )
            is OsintScanApiResult.HtmlFrontendOnly -> ModuleHealthStatus(
                moduleId = id,
                displayName = displayName,
                category = id.category,
                licenseName = id.licenseName,
                sourceRepoUrl = baseUrl,
                isAvailable = true,
                latencyMs = 0L,
                rulesCount = 1,
                lastUpdatedEpochMs = System.currentTimeMillis(),
                statusMessage = result.message
            )
            is OsintScanApiResult.HttpFailure -> unavailableHealth(baseUrl, result.message)
            is OsintScanApiResult.TimeoutFailure -> unavailableHealth(baseUrl, result.message)
            is OsintScanApiResult.NetworkFailure -> unavailableHealth(baseUrl, result.message)
            is OsintScanApiResult.ParseFailure -> unavailableHealth(baseUrl, result.message)
        }
    }

    override suspend fun execute(
        context: ScanContext,
        onItemProcessed: suspend (NormalizedFinding?, String) -> Unit
    ): ModuleExecutionResult {
        val start = System.currentTimeMillis()
        val baseUrl = context.settings.osintScanEndpointUrl.ifBlank { endpointProvider() }.trimEnd('/')

        onItemProcessed(null, "osintscan.app: querying Retrofit API")

        return when (val result = apiRepository.executeScan(baseUrl, context.target, context.targetType)) {
            is OsintScanApiResult.Success -> {
                val findings = result.data
                findings.forEach { finding ->
                    onItemProcessed(finding, "osintscan.app: ${finding.sourceName}")
                }
                ModuleExecutionResult(
                    summary = ModuleExecutionSummary(
                        moduleId = id,
                        moduleName = displayName,
                        status = FindingStatus.FOUND,
                        sourcesChecked = findings.size.coerceAtLeast(1),
                        matchesFound = findings.count { it.status == FindingStatus.FOUND },
                        errorsCount = 0,
                        durationMs = System.currentTimeMillis() - start
                    ),
                    findings = findings
                )
            }

            is OsintScanApiResult.HtmlFrontendOnly -> {
                buildUnavailableResult(baseUrl, result.message, result.httpCode, FindingStatus.UNAVAILABLE, start, onItemProcessed)
            }

            is OsintScanApiResult.HttpFailure -> {
                val status = if (result.isRateLimited || result.isAuthError) FindingStatus.ERROR else FindingStatus.UNAVAILABLE
                buildUnavailableResult(baseUrl, result.message, result.httpCode, status, start, onItemProcessed)
            }

            is OsintScanApiResult.TimeoutFailure -> {
                buildUnavailableResult(baseUrl, result.message, null, FindingStatus.TIMEOUT, start, onItemProcessed)
            }

            is OsintScanApiResult.NetworkFailure -> {
                buildUnavailableResult(baseUrl, result.message, null, FindingStatus.ERROR, start, onItemProcessed)
            }

            is OsintScanApiResult.ParseFailure -> {
                buildUnavailableResult(baseUrl, result.message, null, FindingStatus.ERROR, start, onItemProcessed)
            }
        }
    }

    private suspend fun buildUnavailableResult(
        baseUrl: String,
        detail: String,
        httpCode: Int?,
        status: FindingStatus,
        startMs: Long,
        onItemProcessed: suspend (NormalizedFinding?, String) -> Unit
    ): ModuleExecutionResult {
        val duration = System.currentTimeMillis() - startMs
        val infoFinding = NormalizedFinding(
            id = UUID.randomUUID().toString(),
            sourceName = "osintscan.app API",
            category = "Primary OSINT Platform",
            url = baseUrl,
            moduleId = id,
            moduleName = displayName,
            status = status,
            retrievedAtEpochMs = System.currentTimeMillis(),
            latencyMs = duration,
            confidenceLevel = ConfidenceLevel.INFO,
            confidenceNote = detail,
            summary = detail,
            httpStatus = httpCode
        )
        onItemProcessed(null, "osintscan.app: ${status.label}")
        return ModuleExecutionResult(
            summary = ModuleExecutionSummary(
                moduleId = id,
                moduleName = displayName,
                status = status,
                sourcesChecked = 1,
                matchesFound = 0,
                errorsCount = 1,
                durationMs = duration,
                errorMessage = detail
            ),
            findings = listOf(infoFinding)
        )
    }

    private fun unavailableHealth(baseUrl: String, msg: String): ModuleHealthStatus = ModuleHealthStatus(
        moduleId = id,
        displayName = displayName,
        category = id.category,
        licenseName = id.licenseName,
        sourceRepoUrl = baseUrl,
        isAvailable = false,
        latencyMs = 0L,
        rulesCount = 0,
        lastUpdatedEpochMs = System.currentTimeMillis(),
        statusMessage = msg
    )
}
