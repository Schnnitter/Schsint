package com.example.data.repository

import com.example.core.engine.InputValidator
import com.example.core.engine.OsintScanBridgeStore
import com.example.core.model.ConfidenceLevel
import com.example.core.model.FindingStatus
import com.example.core.model.ModuleId
import com.example.core.model.NormalizedFinding
import com.example.core.model.TargetType
import com.example.data.remote.OsintScanApiService
import com.example.data.remote.OsintScanHealthDto
import com.example.data.remote.OsintScanRequestDto
import com.example.data.remote.OsintScanResponseDto
import com.example.data.remote.OsintScanSiteResultDto
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.UUID

sealed interface OsintScanApiResult<out T> {
    data class Success<T>(
        val data: T,
        val httpCode: Int,
        val sourceLabel: String
    ) : OsintScanApiResult<T>

    data class HtmlFrontendOnly(
        val httpCode: Int,
        val message: String
    ) : OsintScanApiResult<Nothing>

    data class HttpFailure(
        val httpCode: Int,
        val message: String,
        val isRateLimited: Boolean = httpCode == 429,
        val isAuthError: Boolean = httpCode == 401 || httpCode == 403
    ) : OsintScanApiResult<Nothing>

    data class TimeoutFailure(val message: String) : OsintScanApiResult<Nothing>
    data class NetworkFailure(val message: String) : OsintScanApiResult<Nothing>
    data class ParseFailure(val message: String) : OsintScanApiResult<Nothing>
}

data class OsintScanHealthInfo(
    val isReachable: Boolean,
    val isProgrammaticApi: Boolean,
    val httpCode: Int,
    val latencyMs: Long,
    val message: String,
    val capturedSessionCount: Int
)

class OsintScanApiRepository(
    private val apiService: OsintScanApiService,
    private val moshi: Moshi,
    private val bridgeStore: OsintScanBridgeStore
) {
    private val responseAdapter by lazy { moshi.adapter(OsintScanResponseDto::class.java) }
    private val siteAdapter by lazy { moshi.adapter(OsintScanSiteResultDto::class.java) }
    private val healthAdapter by lazy { moshi.adapter(OsintScanHealthDto::class.java) }

    suspend fun checkEndpointHealth(baseUrl: String): OsintScanApiResult<OsintScanHealthInfo> =
        withContext(Dispatchers.IO) {
            val normalizedBase = normalizeBaseUrl(baseUrl)
            val start = System.currentTimeMillis()
            val capturedCount = bridgeStore.session.value.capturedFindings.size

            // First try /api/health, then fall back to root URL probe
            val probeUrls = listOf("$normalizedBase/api/health", normalizedBase)
            var lastFailure: OsintScanApiResult<OsintScanHealthInfo>? = null

            for (probeUrl in probeUrls) {
                try {
                    val response = apiService.checkHealth(probeUrl)
                    val latency = System.currentTimeMillis() - start
                    val contentType = response.headers()["Content-Type"].orEmpty()
                    val bodyText = response.body()?.string().orEmpty()

                    if (response.isSuccessful) {
                        val isJsonOrSse = contentType.contains("json", true) ||
                            contentType.contains("event-stream", true)
                        val parsedHealth = if (contentType.contains("json", true) && bodyText.isNotBlank()) {
                            runCatching { healthAdapter.fromJson(bodyText) }.getOrNull()
                        } else null

                        val msg = when {
                            isJsonOrSse -> buildString {
                                append("Retrofit API endpoint reachable (HTTP ${response.code()}")
                                parsedHealth?.version?.let { append(", v$it") }
                                parsedHealth?.sitesCount?.let { append(", $it sites") }
                                append(")")
                            }
                            else ->
                                "Primary osintscan.app Live Hub reachable (HTTP ${response.code()}). Captured in session: $capturedCount."
                        }

                        return@withContext OsintScanApiResult.Success(
                            data = OsintScanHealthInfo(
                                isReachable = true,
                                isProgrammaticApi = isJsonOrSse,
                                httpCode = response.code(),
                                latencyMs = latency,
                                message = msg,
                                capturedSessionCount = capturedCount
                            ),
                            httpCode = response.code(),
                            sourceLabel = probeUrl
                        )
                    } else if (probeUrl == normalizedBase) {
                        lastFailure = mapHttpFailure(response.code(), response.message())
                    }
                } catch (e: Exception) {
                    if (probeUrl == normalizedBase) {
                        lastFailure = mapException(e)
                    }
                }
            }

            lastFailure ?: OsintScanApiResult.NetworkFailure("Unable to reach $normalizedBase")
        }

    suspend fun executeScan(
        baseUrl: String,
        target: String,
        targetType: TargetType
    ): OsintScanApiResult<List<NormalizedFinding>> = withContext(Dispatchers.IO) {
        // 1. Reuse live findings already streamed from the embedded osintscan.app WebView session
        val liveSession = bridgeStore.session.value
        val targetMatchesSession = liveSession.activeTarget.isBlank() ||
            liveSession.activeTarget.equals(target, ignoreCase = true)

        if (targetMatchesSession && liveSession.capturedFindings.isNotEmpty()) {
            return@withContext OsintScanApiResult.Success(
                data = liveSession.capturedFindings,
                httpCode = 200,
                sourceLabel = "osintscan.app Live SSE Session"
            )
        }

        // 2. Query dedicated Retrofit API endpoints with typed query parameters
        val normalizedBase = normalizeBaseUrl(baseUrl)
        val isDefaultHost = normalizedBase.equals("https://www.osintscan.app", ignoreCase = true) ||
            normalizedBase.equals("https://osintscan.app", ignoreCase = true)
        val encodedTarget = InputValidator.urlEncode(target)
        val typeKey = when (targetType) {
            TargetType.EMAIL -> "email"
            TargetType.PHONE -> "phone"
            TargetType.DOMAIN -> "domain"
            else -> "username"
        }

        val primaryOutcome = executeRetrofitCall(target) {
            when (targetType) {
                TargetType.DOMAIN -> {
                    if (isDefaultHost) apiService.lookupDomain(domain = target)
                    else apiService.lookupDomainAtUrl("$normalizedBase/api/domain/lookup", domain = target)
                }
                TargetType.EMAIL -> {
                    if (isDefaultHost) apiService.lookupEmail(email = target)
                    else apiService.scanGet("$normalizedBase/api/email/lookup", mapOf("email" to target))
                }
                TargetType.PHONE -> {
                    if (isDefaultHost) apiService.lookupPhone(phone = target)
                    else apiService.scanGet("$normalizedBase/api/phone/lookup", mapOf("phone" to target))
                }
                else -> {
                    if (isDefaultHost) apiService.lookupUser(username = target)
                    else apiService.lookupUserAtUrl("$normalizedBase/api/user/lookup", username = target)
                }
            }
        }
        if (primaryOutcome is OsintScanApiResult.Success) {
            return@withContext primaryOutcome
        }

        val getAttempts = listOf(
            "$normalizedBase/api/scan" to mapOf(typeKey to target),
            "$normalizedBase/api/search" to mapOf(typeKey to target),
            "$normalizedBase/api/username/$encodedTarget" to emptyMap()
        )

        var lastNonSuccess: OsintScanApiResult<List<NormalizedFinding>> = primaryOutcome

        for ((url, params) in getAttempts) {
            val outcome = executeRetrofitCall(target) {
                apiService.scanGet(url, params)
            }
            when (outcome) {
                is OsintScanApiResult.Success -> return@withContext outcome
                else -> lastNonSuccess = outcome
            }
        }

        // 3. Also attempt POST /api/scan with typed JSON body (common FastAPI/REST pattern)
        val postOutcome = executeRetrofitCall(target) {
            apiService.scanPost(
                scanUrl = "$normalizedBase/api/scan",
                request = OsintScanRequestDto(query = target, type = typeKey)
            )
        }
        if (postOutcome is OsintScanApiResult.Success) {
            return@withContext postOutcome
        }

        lastNonSuccess
    }

    private suspend fun executeRetrofitCall(
        target: String,
        call: suspend () -> Response<ResponseBody>
    ): OsintScanApiResult<List<NormalizedFinding>> {
        return try {
            val response = call()
            val code = response.code()
            val contentType = response.headers()["Content-Type"].orEmpty()

            if (!response.isSuccessful) {
                val errSnippet = response.errorBody()?.string()?.take(200).orEmpty()
                return mapHttpFailure(code, errSnippet.ifBlank { response.message() })
            }

            val body = response.body()?.string().orEmpty()

            when {
                contentType.contains("event-stream", ignoreCase = true) -> {
                    val findings = parseSsePayload(body, target)
                    OsintScanApiResult.Success(findings, code, "SSE Stream")
                }
                contentType.contains("json", ignoreCase = true) ||
                    body.trimStart().startsWith("{") ||
                    body.trimStart().startsWith("[") -> {
                    val findings = parseJsonPayload(body, target)
                    OsintScanApiResult.Success(findings, code, "JSON API")
                }
                contentType.contains("html", ignoreCase = true) ||
                    body.trimStart().startsWith("<!DOCTYPE", ignoreCase = true) ||
                    body.trimStart().startsWith("<html", ignoreCase = true) -> {
                    OsintScanApiResult.HtmlFrontendOnly(
                        httpCode = code,
                        message = "osintscan.app returned web HTML (HTTP $code) instead of JSON/SSE. Native open-source engines remain active, or configure a compatible JSON/SSE endpoint in Settings."
                    )
                }
                else -> {
                    OsintScanApiResult.ParseFailure(
                        "Unsupported response Content-Type '$contentType' (HTTP $code)"
                    )
                }
            }
        } catch (e: Exception) {
            mapException(e)
        }
    }

    internal fun parseSsePayload(sseBody: String, target: String): List<NormalizedFinding> {
        val findings = mutableListOf<NormalizedFinding>()
        sseBody.lineSequence()
            .filter { it.startsWith("data:") }
            .map { it.removePrefix("data:").trim() }
            .filter { it.startsWith("{") || it.startsWith("[") }
            .forEach { chunk ->
                runCatching { parseJsonPayload(chunk, target) }
                    .getOrNull()
                    ?.let(findings::addAll)
            }
        return findings
    }

    internal fun parseJsonPayload(jsonBody: String, target: String): List<NormalizedFinding> {
        val trimmed = jsonBody.trim()
        if (trimmed.isEmpty()) return emptyList()

        val dtos: List<OsintScanSiteResultDto> = when {
            trimmed.startsWith("[") -> {
                val listType = com.squareup.moshi.Types.newParameterizedType(
                    List::class.java,
                    OsintScanSiteResultDto::class.java
                )
                val listAdapter = moshi.adapter<List<OsintScanSiteResultDto>>(listType)
                listAdapter.fromJson(trimmed).orEmpty()
            }
            trimmed.startsWith("{") -> {
                val wrapper = responseAdapter.fromJson(trimmed)
                val nested = wrapper?.results
                    ?: wrapper?.sites
                    ?: wrapper?.matches
                if (nested != null) {
                    nested
                } else {
                    listOfNotNull(siteAdapter.fromJson(trimmed))
                }
            }
            else -> throw JsonDataException("Expected JSON object or array")
        }

        val now = System.currentTimeMillis()
        return dtos.mapNotNull { dto ->
            val siteName = dto.resolvedSiteName() ?: return@mapNotNull null
            val url = dto.resolvedUrl() ?: "https://www.osintscan.app"
            val status = if (dto.isPositiveMatch()) FindingStatus.FOUND else FindingStatus.NOT_FOUND
            NormalizedFinding(
                id = UUID.randomUUID().toString(),
                sourceName = siteName,
                category = dto.category?.takeIf { it.isNotBlank() } ?: "OSINTScan.app",
                url = url,
                moduleId = ModuleId.OSINTSCAN_APP,
                moduleName = ModuleId.OSINTSCAN_APP.displayName,
                status = status,
                retrievedAtEpochMs = now,
                latencyMs = dto.latencyMs ?: dto.elapsed ?: 0L,
                confidenceLevel = ConfidenceLevel.MEDIUM,
                confidenceNote = "Returned by osintscan.app API for '$target' (Username match does not prove identity)",
                summary = dto.summary?.takeIf { it.isNotBlank() } ?: "API match reported",
                httpStatus = dto.httpStatus ?: 200
            )
        }
    }

    private fun mapHttpFailure(code: Int, detail: String): OsintScanApiResult.HttpFailure {
        val label = when (code) {
            401 -> "Unauthorized (HTTP 401): check API Bearer token in Settings."
            403 -> "Forbidden (HTTP 403): endpoint rejected programmatic access."
            404 -> "API endpoint not found (HTTP 404): $detail"
            429 -> "Rate limited (HTTP 429): too many requests to OsintScan API."
            in 500..599 -> "Server error (HTTP $code): $detail"
            else -> "HTTP $code: $detail"
        }
        return OsintScanApiResult.HttpFailure(httpCode = code, message = label)
    }

    private fun mapException(e: Exception): OsintScanApiResult<Nothing> = when (e) {
        is HttpException -> mapHttpFailure(e.code(), e.message())
        is SocketTimeoutException, is InterruptedIOException ->
            OsintScanApiResult.TimeoutFailure("Request timed out: ${e.message ?: "timeout"}")
        is JsonDataException ->
            OsintScanApiResult.ParseFailure("Malformed JSON payload: ${e.message}")
        is IOException ->
            OsintScanApiResult.NetworkFailure("Network I/O error: ${e.message ?: "connection failed"}")
        else ->
            OsintScanApiResult.NetworkFailure(e.message ?: "Unexpected API error")
    }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}
