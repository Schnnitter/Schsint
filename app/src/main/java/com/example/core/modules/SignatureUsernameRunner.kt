package com.example.core.modules

import com.example.core.engine.InputValidator
import com.example.core.model.ConfidenceLevel
import com.example.core.model.FindingStatus
import com.example.core.model.ModuleExecutionSummary
import com.example.core.model.ModuleId
import com.example.core.model.NormalizedFinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class SignatureUsernameRunner(
    private val baseHttpClient: OkHttpClient
) {
    suspend fun runRuleset(
        moduleId: ModuleId,
        rules: List<UsernameSiteRule>,
        context: ScanContext,
        onItemProcessed: suspend (NormalizedFinding?, String) -> Unit
    ): ModuleExecutionResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val budget = context.maxSourcesBudget.coerceAtLeast(1)
        val selectedRules = rules.take(budget)
        val encodedAccount = InputValidator.urlEncode(context.target)

        val client = baseHttpClient.newBuilder()
            .connectTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        val semaphore = Semaphore(context.settings.maxConcurrency.coerceIn(1, 20))
        val checkedCount = AtomicInteger(0)
        val errorCount = AtomicInteger(0)

        val findings = coroutineScope {
            selectedRules.map { rule ->
                async {
                    semaphore.withPermit {
                        if (context.settings.rateLimitDelayMs > 0) {
                            delay(context.settings.rateLimitDelayMs)
                        }
                        val itemStart = System.currentTimeMillis()
                        val checkUrl = rule.uriCheck.replace("{account}", encodedAccount)
                        val displayUrl = (rule.uriPretty ?: rule.uriCheck)
                            .replace("{account}", encodedAccount)

                        val outcome = evaluateRule(client, rule, checkUrl, displayUrl, moduleId, itemStart)
                        checkedCount.incrementAndGet()
                        if (outcome.status == FindingStatus.ERROR || outcome.status == FindingStatus.TIMEOUT) {
                            errorCount.incrementAndGet()
                        }
                        onItemProcessed(
                            if (outcome.status == FindingStatus.FOUND) outcome else null,
                            "${moduleId.displayName}: ${rule.name}"
                        )
                        outcome
                    }
                }
            }.awaitAll()
        }

        val foundOnly = findings.filter { it.status == FindingStatus.FOUND }
        val duration = System.currentTimeMillis() - startMs
        val errTotal = errorCount.get()
        val overallStatus = when {
            selectedRules.isEmpty() -> FindingStatus.UNAVAILABLE
            errTotal == selectedRules.size -> FindingStatus.ERROR
            else -> FindingStatus.FOUND
        }

        ModuleExecutionResult(
            summary = ModuleExecutionSummary(
                moduleId = moduleId,
                moduleName = moduleId.displayName,
                status = overallStatus,
                sourcesChecked = checkedCount.get(),
                matchesFound = foundOnly.size,
                errorsCount = errTotal,
                durationMs = duration,
                errorMessage = if (errTotal > 0) "$errTotal source checks returned timeout or HTTP error" else null
            ),
            findings = findings
        )
    }

    private fun evaluateRule(
        client: OkHttpClient,
        rule: UsernameSiteRule,
        checkUrl: String,
        displayUrl: String,
        moduleId: ModuleId,
        startMs: Long
    ): NormalizedFinding {
        return try {
            val request = Request.Builder()
                .url(checkUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) Schsint-OSINT/2.0"
                )
                .header("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
                .build()

            client.newCall(request).execute().use { response ->
                val code = response.code
                val finalUrl = response.request.url.toString()
                val body = if (rule.checkMode != RuleCheckMode.STATUS_CODE) {
                    response.body?.string()?.take(64_000).orEmpty()
                } else {
                    ""
                }
                val latency = System.currentTimeMillis() - startMs

                val (status, confidence, note) = when (rule.checkMode) {
                    RuleCheckMode.WMN_HYBRID -> evaluateWmn(rule, code, body)
                    RuleCheckMode.STATUS_CODE -> evaluateStatusCode(rule, code)
                    RuleCheckMode.MESSAGE -> evaluateMessage(rule, code, body)
                    RuleCheckMode.RESPONSE_URL -> evaluateResponseUrl(rule, code, checkUrl, finalUrl)
                }

                NormalizedFinding(
                    id = UUID.randomUUID().toString(),
                    sourceName = rule.name,
                    category = rule.category,
                    url = displayUrl,
                    moduleId = moduleId,
                    moduleName = moduleId.displayName,
                    status = status,
                    retrievedAtEpochMs = System.currentTimeMillis(),
                    latencyMs = latency,
                    confidenceLevel = confidence,
                    confidenceNote = "$note (Username match does not prove identity)",
                    summary = if (status == FindingStatus.FOUND) "Public profile endpoint responded HTTP $code" else "",
                    httpStatus = code
                )
            }
        } catch (e: SocketTimeoutException) {
            errorFinding(rule, displayUrl, moduleId, startMs, FindingStatus.TIMEOUT, "Request timed out")
        } catch (e: InterruptedIOException) {
            errorFinding(rule, displayUrl, moduleId, startMs, FindingStatus.TIMEOUT, "Request interrupted/timed out")
        } catch (e: Exception) {
            errorFinding(
                rule,
                displayUrl,
                moduleId,
                startMs,
                FindingStatus.ERROR,
                e.message ?: "Network error"
            )
        }
    }

    private fun evaluateWmn(
        rule: UsernameSiteRule,
        code: Int,
        body: String
    ): Triple<FindingStatus, ConfidenceLevel, String> {
        val hasAbsence = rule.absenceStrings.any { it.isNotBlank() && body.contains(it, ignoreCase = true) }
        val hasPresence = rule.presenceStrings.isEmpty() ||
            rule.presenceStrings.any { it.isNotBlank() && body.contains(it, ignoreCase = true) }

        return when {
            code == rule.missingCode && (rule.missingCode != rule.expectedCode || hasAbsence) ->
                Triple(FindingStatus.NOT_FOUND, ConfidenceLevel.MEDIUM, "Missing signature matched HTTP $code")
            code == rule.expectedCode && hasPresence && !hasAbsence ->
                Triple(
                    FindingStatus.FOUND,
                    if (rule.presenceStrings.isNotEmpty()) ConfidenceLevel.MEDIUM else ConfidenceLevel.LOW,
                    "Matched HTTP $code & response signature"
                )
            code == 403 || code == 429 ->
                Triple(FindingStatus.ERROR, ConfidenceLevel.LOW, "Rate limited or blocked (HTTP $code)")
            else ->
                Triple(FindingStatus.NOT_FOUND, ConfidenceLevel.LOW, "Did not match expected presence rules (HTTP $code)")
        }
    }

    private fun evaluateStatusCode(
        rule: UsernameSiteRule,
        code: Int
    ): Triple<FindingStatus, ConfidenceLevel, String> {
        return when {
            code in 200..299 ->
                Triple(FindingStatus.FOUND, ConfidenceLevel.LOW, "HTTP $code status check positive")
            code == 404 || code == 410 ->
                Triple(FindingStatus.NOT_FOUND, ConfidenceLevel.MEDIUM, "Profile absent (HTTP $code)")
            code == 403 || code == 429 ->
                Triple(FindingStatus.ERROR, ConfidenceLevel.LOW, "Access restricted / rate limited (HTTP $code)")
            else ->
                Triple(FindingStatus.NOT_FOUND, ConfidenceLevel.LOW, "Unexpected status HTTP $code")
        }
    }

    private fun evaluateMessage(
        rule: UsernameSiteRule,
        code: Int,
        body: String
    ): Triple<FindingStatus, ConfidenceLevel, String> {
        val hasAbsence = rule.absenceStrings.any { it.isNotBlank() && body.contains(it, ignoreCase = true) }
        val hasPresence = rule.presenceStrings.isEmpty() ||
            rule.presenceStrings.any { it.isNotBlank() && body.contains(it, ignoreCase = true) }

        return when {
            code == 404 || hasAbsence ->
                Triple(FindingStatus.NOT_FOUND, ConfidenceLevel.MEDIUM, "Absence marker detected")
            code in 200..299 && hasPresence ->
                Triple(FindingStatus.FOUND, ConfidenceLevel.MEDIUM, "HTTP $code with content signature match")
            code == 403 || code == 429 ->
                Triple(FindingStatus.ERROR, ConfidenceLevel.LOW, "Blocked or rate-limited (HTTP $code)")
            else ->
                Triple(FindingStatus.NOT_FOUND, ConfidenceLevel.LOW, "No positive match (HTTP $code)")
        }
    }

    private fun evaluateResponseUrl(
        rule: UsernameSiteRule,
        code: Int,
        initialUrl: String,
        finalUrl: String
    ): Triple<FindingStatus, ConfidenceLevel, String> {
        val redirectedToGeneric = finalUrl != initialUrl &&
            (finalUrl.contains("login", ignoreCase = true) ||
                finalUrl.contains("404", ignoreCase = true) ||
                finalUrl.trimEnd('/') == initialUrl.substringBefore("/", initialUrl))
        return when {
            code in 200..299 && !redirectedToGeneric ->
                Triple(FindingStatus.FOUND, ConfidenceLevel.LOW, "Resolved final profile URL (HTTP $code)")
            else ->
                Triple(FindingStatus.NOT_FOUND, ConfidenceLevel.LOW, "Redirected or missing (HTTP $code)")
        }
    }

    private fun errorFinding(
        rule: UsernameSiteRule,
        displayUrl: String,
        moduleId: ModuleId,
        startMs: Long,
        status: FindingStatus,
        reason: String
    ): NormalizedFinding {
        return NormalizedFinding(
            id = UUID.randomUUID().toString(),
            sourceName = rule.name,
            category = rule.category,
            url = displayUrl,
            moduleId = moduleId,
            moduleName = moduleId.displayName,
            status = status,
            retrievedAtEpochMs = System.currentTimeMillis(),
            latencyMs = System.currentTimeMillis() - startMs,
            confidenceLevel = ConfidenceLevel.LOW,
            confidenceNote = reason,
            summary = reason,
            httpStatus = null
        )
    }
}
