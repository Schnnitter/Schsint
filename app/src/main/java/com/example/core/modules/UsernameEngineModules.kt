package com.example.core.modules

import com.example.core.model.ModuleHealthStatus
import com.example.core.model.ModuleId
import com.example.core.model.TargetType
import com.example.data.repository.RulesetRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

abstract class BaseRulesetModule(
    override val id: ModuleId,
    override val description: String,
    private val upstreamProbeUrl: String,
    private val rulesetRepository: RulesetRepository,
    private val runner: SignatureUsernameRunner,
    private val httpClient: OkHttpClient
) : OsintModule {

    override val supportedTargets: Set<TargetType> = setOf(TargetType.USERNAME)

    override suspend fun estimateSourceCount(context: ScanContext): Int {
        return rulesetRepository.getRulesForModule(id, context.maxSourcesBudget).size
    }

    override suspend fun checkHealth(): ModuleHealthStatus = withContext(Dispatchers.IO) {
        val meta = rulesetRepository.getMetadata(id)
        val rulesCount = meta?.rulesCount ?: rulesetRepository.getRulesForModule(id, 500).size
        val start = System.currentTimeMillis()
        var upstreamOk = false
        var msg = "Local ruleset ready ($rulesCount sites)"
        try {
            val req = Request.Builder()
                .url(upstreamProbeUrl)
                .head()
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                upstreamOk = resp.isSuccessful
                msg = if (resp.isSuccessful) {
                    "Local ruleset ($rulesCount sites) + GitHub upstream reachable (HTTP ${resp.code})"
                } else {
                    "Local ruleset ready ($rulesCount sites); upstream HTTP ${resp.code}"
                }
            }
        } catch (e: Exception) {
            msg = "Offline/local ruleset ready ($rulesCount sites); upstream unreachable: ${e.message}"
        }

        ModuleHealthStatus(
            moduleId = id,
            displayName = displayName,
            category = id.category,
            licenseName = id.licenseName,
            sourceRepoUrl = id.sourceRepoUrl,
            isAvailable = rulesCount > 0,
            latencyMs = System.currentTimeMillis() - start,
            rulesCount = rulesCount,
            lastUpdatedEpochMs = meta?.updatedAtEpochMs,
            statusMessage = if (upstreamOk) msg else msg,
            rulesetSha256 = meta?.sha256
        )
    }

    override suspend fun execute(
        context: ScanContext,
        onItemProcessed: suspend (com.example.core.model.NormalizedFinding?, String) -> Unit
    ): ModuleExecutionResult {
        val rules = rulesetRepository.getRulesForModule(id, context.maxSourcesBudget)
        return runner.runRuleset(id, rules, context, onItemProcessed)
    }
}

class WhatsMyNameModule(
    rulesetRepository: RulesetRepository,
    runner: SignatureUsernameRunner,
    httpClient: OkHttpClient
) : BaseRulesetModule(
    id = ModuleId.WHATSMYNAME,
    description = "WebBreacher/WhatsMyName wmn-data.json detection engine with status & body signature matching.",
    upstreamProbeUrl = RulesetRepository.WHATSMYNAME_RAW_URL,
    rulesetRepository = rulesetRepository,
    runner = runner,
    httpClient = httpClient
)

class SherlockModule(
    rulesetRepository: RulesetRepository,
    runner: SignatureUsernameRunner,
    httpClient: OkHttpClient
) : BaseRulesetModule(
    id = ModuleId.SHERLOCK,
    description = "Sherlock Project data.json engine supporting status_code, message, and response_url checks.",
    upstreamProbeUrl = RulesetRepository.SHERLOCK_RAW_URL,
    rulesetRepository = rulesetRepository,
    runner = runner,
    httpClient = httpClient
)

class MaigretModule(
    rulesetRepository: RulesetRepository,
    runner: SignatureUsernameRunner,
    httpClient: OkHttpClient
) : BaseRulesetModule(
    id = ModuleId.MAIGRET,
    description = "Maigret data.json engine supporting urlProbe, presenseStrs, absenceStrs, and tags.",
    upstreamProbeUrl = RulesetRepository.MAIGRET_RAW_URL,
    rulesetRepository = rulesetRepository,
    runner = runner,
    httpClient = httpClient
)
