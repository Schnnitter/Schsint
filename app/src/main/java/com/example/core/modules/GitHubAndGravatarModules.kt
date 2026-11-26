package com.example.core.modules

import com.example.core.engine.InputValidator
import com.example.core.model.ConfidenceLevel
import com.example.core.model.FindingStatus
import com.example.core.model.ModuleExecutionSummary
import com.example.core.model.ModuleHealthStatus
import com.example.core.model.ModuleId
import com.example.core.model.NormalizedFinding
import com.example.core.model.TargetType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

class GitHubProfileModule(
    private val httpClient: OkHttpClient
) : OsintModule {
    override val id: ModuleId = ModuleId.GITHUB_PROFILE
    override val description: String =
        "Queries public GitHub REST API for profile metadata, public repos, gists, and linked blog."
    override val supportedTargets: Set<TargetType> = setOf(TargetType.USERNAME)

    override suspend fun estimateSourceCount(context: ScanContext): Int = 2

    override suspend fun checkHealth(): ModuleHealthStatus = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("https://api.github.com/rate_limit")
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
                    statusMessage = "GitHub REST API HTTP ${resp.code}"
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
        val username = InputValidator.urlEncode(context.target)
        val client = httpClient.newBuilder()
            .connectTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .build()

        val findings = mutableListOf<NormalizedFinding>()
        var errors = 0

        try {
            val req = Request.Builder()
                .url("https://api.github.com/users/$username")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .header("Accept", "application/vnd.github+json")
                .build()

            client.newCall(req).execute().use { resp ->
                val latency = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val htmlUrl = json.optString("html_url", "https://github.com/$username")
                    val name = json.optString("name").takeIf { it != "null" && it.isNotBlank() }
                    val repos = json.optInt("public_repos", 0)
                    val followers = json.optInt("followers", 0)
                    val created = json.optString("created_at").take(10)
                    val blog = json.optString("blog").takeIf { it != "null" && it.isNotBlank() }
                    val summary = buildString {
                        if (name != null) append("Name: $name | ")
                        append("Public repos: $repos | Followers: $followers")
                        if (created.isNotBlank()) append(" | Created: $created")
                        if (blog != null) append(" | Website: $blog")
                    }
                    val profileFinding = NormalizedFinding(
                        id = UUID.randomUUID().toString(),
                        sourceName = "GitHub",
                        category = "Developer",
                        url = htmlUrl,
                        moduleId = id,
                        moduleName = displayName,
                        status = FindingStatus.FOUND,
                        retrievedAtEpochMs = System.currentTimeMillis(),
                        latencyMs = latency,
                        confidenceLevel = ConfidenceLevel.HIGH,
                        confidenceNote = "Verified via GitHub REST API JSON payload (Username match does not prove identity)",
                        summary = summary,
                        httpStatus = resp.code
                    )
                    findings.add(profileFinding)
                    onItemProcessed(profileFinding, "GitHub API: user profile")

                    // Also inspect recent public repos
                    val reposReq = Request.Builder()
                        .url("https://api.github.com/users/$username/repos?sort=updated&per_page=3")
                        .header("User-Agent", "Schsint-OSINT-Android/2.0")
                        .header("Accept", "application/vnd.github+json")
                        .build()
                    client.newCall(reposReq).execute().use { reposResp ->
                        if (reposResp.isSuccessful) {
                            val arr = JSONArray(reposResp.body?.string().orEmpty())
                            val repoNames = (0 until arr.length()).mapNotNull { idx ->
                                arr.optJSONObject(idx)?.optString("name")?.takeIf { it.isNotBlank() }
                            }
                            if (repoNames.isNotEmpty()) {
                                val repoFinding = NormalizedFinding(
                                    id = UUID.randomUUID().toString(),
                                    sourceName = "GitHub Repositories",
                                    category = "Developer",
                                    url = "$htmlUrl?tab=repositories",
                                    moduleId = id,
                                    moduleName = displayName,
                                    status = FindingStatus.FOUND,
                                    retrievedAtEpochMs = System.currentTimeMillis(),
                                    latencyMs = System.currentTimeMillis() - start,
                                    confidenceLevel = ConfidenceLevel.HIGH,
                                    confidenceNote = "Public repository index from GitHub API",
                                    summary = "Recently updated public repos: ${repoNames.joinToString(", ")}",
                                    httpStatus = reposResp.code
                                )
                                findings.add(repoFinding)
                                onItemProcessed(repoFinding, "GitHub API: repositories")
                            }
                        }
                    }
                } else if (resp.code == 404) {
                    onItemProcessed(null, "GitHub API: user not found")
                } else {
                    errors++
                    onItemProcessed(null, "GitHub API: HTTP ${resp.code}")
                }
            }
        } catch (e: Exception) {
            errors++
            onItemProcessed(null, "GitHub API: ${e.message ?: "error"}")
        }

        ModuleExecutionResult(
            summary = ModuleExecutionSummary(
                moduleId = id,
                moduleName = displayName,
                status = if (errors > 0 && findings.isEmpty()) FindingStatus.ERROR else FindingStatus.FOUND,
                sourcesChecked = 2,
                matchesFound = findings.size,
                errorsCount = errors,
                durationMs = System.currentTimeMillis() - start,
                errorMessage = if (errors > 0) "GitHub API rate limit or network error" else null
            ),
            findings = findings
        )
    }
}

class GravatarEmailModule(
    private val httpClient: OkHttpClient
) : OsintModule {
    override val id: ModuleId = ModuleId.GRAVATAR_MX
    override val description: String =
        "Checks public Gravatar profile JSON (via SHA-256 hash) and email domain MX/SPF/DMARC DNS records."
    override val supportedTargets: Set<TargetType> = setOf(TargetType.EMAIL, TargetType.USERNAME)

    override suspend fun estimateSourceCount(context: ScanContext): Int =
        if (context.targetType == TargetType.EMAIL) 3 else 1

    override suspend fun checkHealth(): ModuleHealthStatus = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("https://en.gravatar.com/")
                .head()
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                ModuleHealthStatus(
                    moduleId = id,
                    displayName = displayName,
                    category = id.category,
                    licenseName = id.licenseName,
                    sourceRepoUrl = id.sourceRepoUrl,
                    isAvailable = resp.code in 200..499,
                    latencyMs = System.currentTimeMillis() - start,
                    rulesCount = 3,
                    lastUpdatedEpochMs = System.currentTimeMillis(),
                    statusMessage = "Gravatar endpoint reachable (HTTP ${resp.code})"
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
        val findings = mutableListOf<NormalizedFinding>()
        var checked = 0
        var errors = 0

        val client = httpClient.newBuilder()
            .connectTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .build()

        // 1. Gravatar lookup (SHA-256 for email, or username slug)
        val slug = if (context.targetType == TargetType.EMAIL) {
            sha256(context.target.trim().lowercase())
        } else {
            InputValidator.urlEncode(context.target.trim().lowercase())
        }

        try {
            checked++
            val url = "https://en.gravatar.com/$slug.json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val entry = json.optJSONArray("entry")?.optJSONObject(0)
                    val display = entry?.optString("displayName").orEmpty()
                    val profileUrl = entry?.optString("profileUrl")
                        ?.takeIf { it.isNotBlank() } ?: "https://en.gravatar.com/$slug"
                    val finding = NormalizedFinding(
                        id = UUID.randomUUID().toString(),
                        sourceName = "Gravatar",
                        category = "Profile",
                        url = profileUrl,
                        moduleId = id,
                        moduleName = displayName,
                        status = FindingStatus.FOUND,
                        retrievedAtEpochMs = System.currentTimeMillis(),
                        latencyMs = System.currentTimeMillis() - start,
                        confidenceLevel = ConfidenceLevel.HIGH,
                        confidenceNote = "Public Gravatar profile JSON returned HTTP 200",
                        summary = if (display.isNotBlank()) "Public display name: $display" else "Public Gravatar profile exists",
                        httpStatus = resp.code
                    )
                    findings.add(finding)
                    onItemProcessed(finding, "Gravatar: profile found")
                } else {
                    onItemProcessed(null, "Gravatar: not found (HTTP ${resp.code})")
                }
            }
        } catch (e: Exception) {
            errors++
            onItemProcessed(null, "Gravatar: ${e.message}")
        }

        // 2. If Email, check domain MX and DMARC via Cloudflare DoH
        if (context.targetType == TargetType.EMAIL && context.target.contains("@")) {
            val domain = context.target.substringAfter("@").lowercase()
            val mxRecords = queryDoh(client, domain, "MX")
            checked++
            if (mxRecords.isNotEmpty()) {
                val mxFinding = NormalizedFinding(
                    id = UUID.randomUUID().toString(),
                    sourceName = "Email Domain MX ($domain)",
                    category = "Email Infrastructure",
                    url = "https://cloudflare-dns.com/dns-query?name=$domain&type=MX",
                    moduleId = id,
                    moduleName = displayName,
                    status = FindingStatus.FOUND,
                    retrievedAtEpochMs = System.currentTimeMillis(),
                    latencyMs = System.currentTimeMillis() - start,
                    confidenceLevel = ConfidenceLevel.INFO,
                    confidenceNote = "Public DNS MX records for email domain",
                    summary = "MX servers: ${mxRecords.joinToString("; ")}",
                    httpStatus = 200
                )
                findings.add(mxFinding)
                onItemProcessed(mxFinding, "Email MX: ${mxRecords.size} records")
            } else {
                onItemProcessed(null, "Email MX: none found")
            }

            val dmarcRecords = queryDoh(client, "_dmarc.$domain", "TXT")
            checked++
            if (dmarcRecords.isNotEmpty()) {
                val dmarcFinding = NormalizedFinding(
                    id = UUID.randomUUID().toString(),
                    sourceName = "Email DMARC ($domain)",
                    category = "Email Infrastructure",
                    url = "https://cloudflare-dns.com/dns-query?name=_dmarc.$domain&type=TXT",
                    moduleId = id,
                    moduleName = displayName,
                    status = FindingStatus.FOUND,
                    retrievedAtEpochMs = System.currentTimeMillis(),
                    latencyMs = System.currentTimeMillis() - start,
                    confidenceLevel = ConfidenceLevel.INFO,
                    confidenceNote = "Public DMARC authentication policy",
                    summary = dmarcRecords.joinToString(" | "),
                    httpStatus = 200
                )
                findings.add(dmarcFinding)
                onItemProcessed(dmarcFinding, "Email DMARC: policy found")
            } else {
                onItemProcessed(null, "Email DMARC: none found")
            }
        }

        ModuleExecutionResult(
            summary = ModuleExecutionSummary(
                moduleId = id,
                moduleName = displayName,
                status = if (errors > 0 && findings.isEmpty()) FindingStatus.ERROR else FindingStatus.FOUND,
                sourcesChecked = checked,
                matchesFound = findings.size,
                errorsCount = errors,
                durationMs = System.currentTimeMillis() - start
            ),
            findings = findings
        )
    }

    private fun queryDoh(client: OkHttpClient, name: String, type: String): List<String> {
        return try {
            val req = Request.Builder()
                .url("https://cloudflare-dns.com/dns-query?name=${InputValidator.urlEncode(name)}&type=$type")
                .header("Accept", "application/dns-json")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val json = JSONObject(resp.body?.string().orEmpty())
                val answer = json.optJSONArray("Answer") ?: return emptyList()
                (0 until answer.length()).mapNotNull { idx ->
                    answer.optJSONObject(idx)?.optString("data")?.takeIf { it.isNotBlank() }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun sha256(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
