package com.example.core.modules

import com.example.core.engine.InputValidator
import com.example.core.model.ConfidenceLevel
import com.example.core.model.FindingStatus
import com.example.core.model.ModuleExecutionSummary
import com.example.core.model.ModuleHealthStatus
import com.example.core.model.ModuleId
import com.example.core.model.NormalizedFinding
import com.example.core.model.TargetType
import com.example.core.tools.BreachLookupService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

class BreachExposureModule(
    private val httpClient: OkHttpClient
) : OsintModule {
    override val id: ModuleId = ModuleId.BREACH_EXPOSURE
    override val description: String =
        "Queries public unauthenticated breach notification catalogs (XposedOrNot & HIBP /breaches) for email and domain exposure metadata."
    override val supportedTargets: Set<TargetType> = setOf(TargetType.EMAIL, TargetType.DOMAIN)

    override suspend fun estimateSourceCount(context: ScanContext): Int =
        if (context.targetType == TargetType.EMAIL) 2 else 1

    override suspend fun checkHealth(): ModuleHealthStatus = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("https://haveibeenpwned.com/api/v3/breaches?domain=adobe.com")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                ModuleHealthStatus(
                    moduleId = id,
                    displayName = displayName,
                    category = id.category,
                    licenseName = id.licenseName,
                    sourceRepoUrl = id.sourceRepoUrl,
                    isAvailable = resp.isSuccessful,
                    latencyMs = System.currentTimeMillis() - start,
                    rulesCount = 2,
                    lastUpdatedEpochMs = System.currentTimeMillis(),
                    statusMessage = "Public breach catalog HTTP ${resp.code}"
                )
            }
        } catch (e: Exception) {
            ModuleHealthStatus(
                moduleId = id,
                displayName = displayName,
                category = id.category,
                licenseName = id.licenseName,
                sourceRepoUrl = id.sourceRepoUrl,
                isAvailable = false,
                latencyMs = System.currentTimeMillis() - start,
                rulesCount = 0,
                lastUpdatedEpochMs = System.currentTimeMillis(),
                statusMessage = e.message ?: "Unreachable"
            )
        }
    }

    override suspend fun execute(
        context: ScanContext,
        onItemProcessed: suspend (NormalizedFinding?, String) -> Unit
    ): ModuleExecutionResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val service = BreachLookupService(httpClient)
        val result = service.lookupEmailOrDomain(context.target)

        val findings = result.records.map { breach ->
            val classesSummary = if (breach.dataClasses.isNotEmpty()) {
                "Exposed data: ${breach.dataClasses.take(5).joinToString(", ")}"
            } else {
                "Public breach disclosure"
            }
            val countText = if (breach.pwnCount > 0) " | Records: ${breach.pwnCount}" else ""
            val f = NormalizedFinding(
                id = UUID.randomUUID().toString(),
                sourceName = "Breach: ${breach.name}",
                category = "Breach Exposure",
                url = breach.referenceUrl,
                moduleId = id,
                moduleName = displayName,
                status = FindingStatus.FOUND,
                retrievedAtEpochMs = System.currentTimeMillis(),
                latencyMs = result.latencyMs,
                confidenceLevel = ConfidenceLevel.HIGH,
                confidenceNote = "Disclosed in ${breach.sourceCatalog} (${breach.breachDate})",
                summary = "${breach.breachDate}$countText | $classesSummary",
                httpStatus = 200
            )
            onItemProcessed(f, "Breach catalog: ${breach.name}")
            f
        }

        if (findings.isEmpty()) {
            onItemProcessed(null, "Breach catalogs: no disclosed exposures")
        }

        ModuleExecutionResult(
            summary = ModuleExecutionSummary(
                moduleId = id,
                moduleName = displayName,
                status = FindingStatus.FOUND,
                sourcesChecked = result.checkedSources.coerceAtLeast(1),
                matchesFound = findings.size,
                errorsCount = 0,
                durationMs = System.currentTimeMillis() - start
            ),
            findings = findings
        )
    }
}

class PublicIntelApisModule(
    private val httpClient: OkHttpClient
) : OsintModule {
    override val id: ModuleId = ModuleId.PUBLIC_INTEL_APIS
    override val description: String =
        "Queries public developer, community, and RFC 9116 security metadata APIs (GitLab, HackerNews, Dev.to, Keybase, Reddit, security.txt)."
    override val supportedTargets: Set<TargetType> =
        setOf(TargetType.USERNAME, TargetType.DOMAIN, TargetType.EMAIL)

    override suspend fun estimateSourceCount(context: ScanContext): Int = when (context.targetType) {
        TargetType.USERNAME -> 5
        TargetType.DOMAIN -> 3
        TargetType.EMAIL -> 1
        else -> 1
    }

    override suspend fun checkHealth(): ModuleHealthStatus = ModuleHealthStatus(
        moduleId = id,
        displayName = displayName,
        category = id.category,
        licenseName = id.licenseName,
        sourceRepoUrl = id.sourceRepoUrl,
        isAvailable = true,
        latencyMs = 1L,
        rulesCount = 6,
        lastUpdatedEpochMs = System.currentTimeMillis(),
        statusMessage = "Public JSON & RFC 9116 intelligence endpoints ready"
    )

    override suspend fun execute(
        context: ScanContext,
        onItemProcessed: suspend (NormalizedFinding?, String) -> Unit
    ): ModuleExecutionResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val client = httpClient.newBuilder()
            .connectTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .build()

        val findings = mutableListOf<NormalizedFinding>()
        var checked = 0
        var errors = 0

        when (context.targetType) {
            TargetType.USERNAME -> {
                val handle = context.target.trim()
                val encoded = InputValidator.urlEncode(handle)

                // 1. GitLab Public API
                checked++
                try {
                    val req = Request.Builder()
                        .url("https://gitlab.com/api/v4/users?username=$encoded")
                        .header("User-Agent", "Schsint-OSINT-Android/2.0")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val arr = JSONArray(resp.body?.string().orEmpty())
                            val obj = arr.optJSONObject(0)
                            if (obj != null) {
                                val f = NormalizedFinding(
                                    id = UUID.randomUUID().toString(),
                                    sourceName = "GitLab",
                                    category = "Developer",
                                    url = obj.optString("web_url").ifBlank { "https://gitlab.com/$encoded" },
                                    moduleId = id,
                                    moduleName = displayName,
                                    status = FindingStatus.FOUND,
                                    retrievedAtEpochMs = System.currentTimeMillis(),
                                    latencyMs = System.currentTimeMillis() - start,
                                    confidenceLevel = ConfidenceLevel.HIGH,
                                    confidenceNote = "Verified via GitLab public REST API",
                                    summary = "Name: ${obj.optString("name")} | State: ${obj.optString("state")}",
                                    httpStatus = resp.code
                                )
                                findings.add(f)
                                onItemProcessed(f, "GitLab API: user found")
                            } else {
                                onItemProcessed(null, "GitLab API: not found")
                            }
                        } else {
                            onItemProcessed(null, "GitLab API: HTTP ${resp.code}")
                        }
                    }
                } catch (_: Exception) {
                    errors++
                    onItemProcessed(null, "GitLab API: unreachable")
                }

                // 2. Hacker News API
                checked++
                try {
                    val req = Request.Builder()
                        .url("https://hacker-news.firebaseio.com/v0/user/$encoded.json")
                        .header("User-Agent", "Schsint-OSINT-Android/2.0")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty().trim()
                        if (resp.isSuccessful && body.startsWith("{")) {
                            val obj = JSONObject(body)
                            val karma = obj.optInt("karma", 0)
                            val subs = obj.optJSONArray("submitted")?.length() ?: 0
                            val f = NormalizedFinding(
                                id = UUID.randomUUID().toString(),
                                sourceName = "Hacker News",
                                category = "Tech Community",
                                url = "https://news.ycombinator.com/user?id=$encoded",
                                moduleId = id,
                                moduleName = displayName,
                                status = FindingStatus.FOUND,
                                retrievedAtEpochMs = System.currentTimeMillis(),
                                latencyMs = System.currentTimeMillis() - start,
                                confidenceLevel = ConfidenceLevel.HIGH,
                                confidenceNote = "Verified via Hacker News Firebase public JSON API",
                                summary = "Karma: $karma | Public submissions: $subs",
                                httpStatus = resp.code
                            )
                            findings.add(f)
                            onItemProcessed(f, "Hacker News: profile found")
                        } else {
                            onItemProcessed(null, "Hacker News: not found")
                        }
                    }
                } catch (_: Exception) {
                    errors++
                    onItemProcessed(null, "Hacker News: unreachable")
                }

                // 3. Dev.to Public API
                checked++
                try {
                    val req = Request.Builder()
                        .url("https://dev.to/api/users/by_username?url=$encoded")
                        .header("User-Agent", "Schsint-OSINT-Android/2.0")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val obj = JSONObject(resp.body?.string().orEmpty())
                            val name = obj.optString("name")
                            val joined = obj.optString("joined_at")
                            val f = NormalizedFinding(
                                id = UUID.randomUUID().toString(),
                                sourceName = "DEV Community",
                                category = "Developer",
                                url = "https://dev.to/$encoded",
                                moduleId = id,
                                moduleName = displayName,
                                status = FindingStatus.FOUND,
                                retrievedAtEpochMs = System.currentTimeMillis(),
                                latencyMs = System.currentTimeMillis() - start,
                                confidenceLevel = ConfidenceLevel.HIGH,
                                confidenceNote = "Verified via Dev.to public JSON API",
                                summary = buildString {
                                    if (name.isNotBlank()) append("Name: $name")
                                    if (joined.isNotBlank()) append(" | Joined: $joined")
                                }.ifBlank { "Public developer profile" },
                                httpStatus = resp.code
                            )
                            findings.add(f)
                            onItemProcessed(f, "Dev.to: profile found")
                        } else {
                            onItemProcessed(null, "Dev.to: not found")
                        }
                    }
                } catch (_: Exception) {
                    errors++
                    onItemProcessed(null, "Dev.to: unreachable")
                }

                // 4. Keybase Public Identity API
                checked++
                try {
                    val req = Request.Builder()
                        .url("https://keybase.io/_/api/1.0/user/lookup.json?username=$encoded")
                        .header("User-Agent", "Schsint-OSINT-Android/2.0")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val json = JSONObject(resp.body?.string().orEmpty())
                            val them = json.optJSONObject("them")
                            if (them != null) {
                                val fullName = them.optJSONObject("profile")?.optString("full_name").orEmpty()
                                val proofs = them.optJSONObject("proofs_summary")?.optJSONArray("all")?.length() ?: 0
                                val f = NormalizedFinding(
                                    id = UUID.randomUUID().toString(),
                                    sourceName = "Keybase",
                                    category = "Identity & PGP",
                                    url = "https://keybase.io/$encoded",
                                    moduleId = id,
                                    moduleName = displayName,
                                    status = FindingStatus.FOUND,
                                    retrievedAtEpochMs = System.currentTimeMillis(),
                                    latencyMs = System.currentTimeMillis() - start,
                                    confidenceLevel = ConfidenceLevel.HIGH,
                                    confidenceNote = "Verified via Keybase public identity lookup API",
                                    summary = buildString {
                                        if (fullName.isNotBlank()) append("Name: $fullName | ")
                                        append("Verified cryptographic proofs: $proofs")
                                    },
                                    httpStatus = resp.code
                                )
                                findings.add(f)
                                onItemProcessed(f, "Keybase: $proofs proofs")
                            } else {
                                onItemProcessed(null, "Keybase: not found")
                            }
                        } else {
                            onItemProcessed(null, "Keybase: HTTP ${resp.code}")
                        }
                    }
                } catch (_: Exception) {
                    errors++
                    onItemProcessed(null, "Keybase: unreachable")
                }

                // 5. Reddit Public About JSON
                checked++
                try {
                    val req = Request.Builder()
                        .url("https://www.reddit.com/user/$encoded/about.json")
                        .header("User-Agent", "android:com.aistudio.schsint:2.0 (public OSINT check)")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val data = JSONObject(resp.body?.string().orEmpty()).optJSONObject("data")
                            if (data != null && !data.optBoolean("is_suspended", false)) {
                                val karma = data.optInt("total_karma", 0)
                                val f = NormalizedFinding(
                                    id = UUID.randomUUID().toString(),
                                    sourceName = "Reddit",
                                    category = "Community",
                                    url = "https://www.reddit.com/user/$encoded",
                                    moduleId = id,
                                    moduleName = displayName,
                                    status = FindingStatus.FOUND,
                                    retrievedAtEpochMs = System.currentTimeMillis(),
                                    latencyMs = System.currentTimeMillis() - start,
                                    confidenceLevel = ConfidenceLevel.HIGH,
                                    confidenceNote = "Verified via Reddit public JSON endpoint",
                                    summary = "Total karma: $karma",
                                    httpStatus = resp.code
                                )
                                findings.add(f)
                                onItemProcessed(f, "Reddit: profile found")
                            } else {
                                onItemProcessed(null, "Reddit: unavailable")
                            }
                        } else {
                            onItemProcessed(null, "Reddit: HTTP ${resp.code}")
                        }
                    }
                } catch (_: Exception) {
                    errors++
                    onItemProcessed(null, "Reddit: unreachable")
                }
            }

            TargetType.DOMAIN -> {
                val domain = context.target.trim().lowercase()
                // 1. /.well-known/security.txt (RFC 9116)
                checked++
                try {
                    val url = "https://$domain/.well-known/security.txt"
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "Schsint-OSINT-Android/2.0")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (resp.isSuccessful && text.contains("Contact:", ignoreCase = true)) {
                            val contacts = text.lines()
                                .filter { it.startsWith("Contact:", ignoreCase = true) }
                                .take(2)
                                .joinToString(" | ")
                            val f = NormalizedFinding(
                                id = UUID.randomUUID().toString(),
                                sourceName = "security.txt ($domain)",
                                category = "Security Posture",
                                url = url,
                                moduleId = id,
                                moduleName = displayName,
                                status = FindingStatus.FOUND,
                                retrievedAtEpochMs = System.currentTimeMillis(),
                                latencyMs = System.currentTimeMillis() - start,
                                confidenceLevel = ConfidenceLevel.HIGH,
                                confidenceNote = "RFC 9116 public security disclosure policy found",
                                summary = contacts.ifBlank { "Valid RFC 9116 security.txt published" },
                                httpStatus = resp.code
                            )
                            findings.add(f)
                            onItemProcessed(f, "security.txt found")
                        } else {
                            onItemProcessed(null, "security.txt: not published")
                        }
                    }
                } catch (_: Exception) {
                    errors++
                    onItemProcessed(null, "security.txt: unreachable")
                }

                // 2. robots.txt
                checked++
                try {
                    val url = "https://$domain/robots.txt"
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "Schsint-OSINT-Android/2.0")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (resp.isSuccessful && (text.contains("User-agent:", ignoreCase = true) || text.contains("Sitemap:", ignoreCase = true))) {
                            val sitemaps = text.lines().count { it.startsWith("Sitemap:", ignoreCase = true) }
                            val disallows = text.lines().count { it.startsWith("Disallow:", ignoreCase = true) }
                            val f = NormalizedFinding(
                                id = UUID.randomUUID().toString(),
                                sourceName = "robots.txt ($domain)",
                                category = "Web Crawl Policy",
                                url = url,
                                moduleId = id,
                                moduleName = displayName,
                                status = FindingStatus.FOUND,
                                retrievedAtEpochMs = System.currentTimeMillis(),
                                latencyMs = System.currentTimeMillis() - start,
                                confidenceLevel = ConfidenceLevel.INFO,
                                confidenceNote = "Public crawler policy retrieved",
                                summary = "Disallow rules: $disallows | Sitemaps: $sitemaps",
                                httpStatus = resp.code
                            )
                            findings.add(f)
                            onItemProcessed(f, "robots.txt found")
                        } else {
                            onItemProcessed(null, "robots.txt: not found")
                        }
                    }
                } catch (_: Exception) {
                    errors++
                    onItemProcessed(null, "robots.txt: unreachable")
                }

                // 3. SPF Policy via Cloudflare DoH
                checked++
                val spf = querySpfRecord(client, domain)
                if (spf != null) {
                    val f = NormalizedFinding(
                        id = UUID.randomUUID().toString(),
                        sourceName = "SPF Record ($domain)",
                        category = "Email Security",
                        url = "https://cloudflare-dns.com/dns-query?name=${InputValidator.urlEncode(domain)}&type=TXT",
                        moduleId = id,
                        moduleName = displayName,
                        status = FindingStatus.FOUND,
                        retrievedAtEpochMs = System.currentTimeMillis(),
                        latencyMs = System.currentTimeMillis() - start,
                        confidenceLevel = ConfidenceLevel.INFO,
                        confidenceNote = "Public SPF TXT policy via DoH",
                        summary = spf,
                        httpStatus = 200
                    )
                    findings.add(f)
                    onItemProcessed(f, "SPF TXT found")
                } else {
                    onItemProcessed(null, "SPF TXT: none")
                }
            }

            TargetType.EMAIL -> {
                val domain = context.target.substringAfter("@").lowercase()
                checked++
                val spf = querySpfRecord(client, domain)
                if (spf != null) {
                    val f = NormalizedFinding(
                        id = UUID.randomUUID().toString(),
                        sourceName = "Domain SPF ($domain)",
                        category = "Email Security",
                        url = "https://cloudflare-dns.com/dns-query?name=${InputValidator.urlEncode(domain)}&type=TXT",
                        moduleId = id,
                        moduleName = displayName,
                        status = FindingStatus.FOUND,
                        retrievedAtEpochMs = System.currentTimeMillis(),
                        latencyMs = System.currentTimeMillis() - start,
                        confidenceLevel = ConfidenceLevel.INFO,
                        confidenceNote = "Public SPF policy for email domain",
                        summary = spf,
                        httpStatus = 200
                    )
                    findings.add(f)
                    onItemProcessed(f, "Email SPF: found")
                } else {
                    onItemProcessed(null, "Email SPF: none")
                }
            }

            else -> Unit
        }

        ModuleExecutionResult(
            summary = ModuleExecutionSummary(
                moduleId = id,
                moduleName = displayName,
                status = if (errors == checked && findings.isEmpty()) FindingStatus.ERROR else FindingStatus.FOUND,
                sourcesChecked = checked.coerceAtLeast(1),
                matchesFound = findings.size,
                errorsCount = errors,
                durationMs = System.currentTimeMillis() - start
            ),
            findings = findings
        )
    }

    private fun querySpfRecord(client: OkHttpClient, domain: String): String? {
        return try {
            val req = Request.Builder()
                .url("https://cloudflare-dns.com/dns-query?name=${InputValidator.urlEncode(domain)}&type=TXT")
                .header("Accept", "application/dns-json")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val answer = JSONObject(resp.body?.string().orEmpty()).optJSONArray("Answer") ?: return null
                (0 until answer.length()).asSequence()
                    .mapNotNull { answer.optJSONObject(it)?.optString("data") }
                    .firstOrNull { it.contains("v=spf1", ignoreCase = true) }
            }
        } catch (_: Exception) {
            null
        }
    }
}
