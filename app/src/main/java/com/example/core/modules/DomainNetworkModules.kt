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
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

class DnsDohModule(
    private val httpClient: OkHttpClient
) : OsintModule {
    override val id: ModuleId = ModuleId.DNS_DOH
    override val description: String =
        "Resolves A, AAAA, MX, TXT, NS, and CNAME records via Cloudflare DNS-over-HTTPS."
    override val supportedTargets: Set<TargetType> = setOf(TargetType.DOMAIN, TargetType.EMAIL)

    private val recordTypes = listOf("A", "AAAA", "MX", "NS", "TXT", "CNAME")

    override suspend fun estimateSourceCount(context: ScanContext): Int = recordTypes.size

    override suspend fun checkHealth(): ModuleHealthStatus = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("https://cloudflare-dns.com/dns-query?name=example.com&type=A")
                .header("Accept", "application/dns-json")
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
                    rulesCount = recordTypes.size,
                    lastUpdatedEpochMs = System.currentTimeMillis(),
                    statusMessage = "Cloudflare DoH HTTP ${resp.code}"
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
        val domain = if (context.targetType == TargetType.EMAIL) {
            context.target.substringAfter("@").lowercase()
        } else {
            context.target.lowercase()
        }
        val client = httpClient.newBuilder()
            .connectTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .build()

        val findings = mutableListOf<NormalizedFinding>()
        var errors = 0

        for (type in recordTypes) {
            try {
                val url = "https://cloudflare-dns.com/dns-query?name=${InputValidator.urlEncode(domain)}&type=$type"
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .header("User-Agent", "Schsint-OSINT-Android/2.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        val answers = json.optJSONArray("Answer")
                        val values = mutableListOf<String>()
                        if (answers != null) {
                            for (i in 0 until answers.length()) {
                                answers.optJSONObject(i)?.optString("data")
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let(values::add)
                            }
                        }
                        if (values.isNotEmpty()) {
                            val f = NormalizedFinding(
                                id = UUID.randomUUID().toString(),
                                sourceName = "DNS $type ($domain)",
                                category = "DNS Records",
                                url = url,
                                moduleId = id,
                                moduleName = displayName,
                                status = FindingStatus.FOUND,
                                retrievedAtEpochMs = System.currentTimeMillis(),
                                latencyMs = System.currentTimeMillis() - start,
                                confidenceLevel = ConfidenceLevel.INFO,
                                confidenceNote = "Public authoritative DNS record via RFC 8484 DoH",
                                summary = values.joinToString(" | "),
                                httpStatus = resp.code
                            )
                            findings.add(f)
                            onItemProcessed(f, "DNS DoH: $type record")
                        } else {
                            onItemProcessed(null, "DNS DoH: $type empty")
                        }
                    } else {
                        errors++
                        onItemProcessed(null, "DNS DoH: $type HTTP ${resp.code}")
                    }
                }
            } catch (e: Exception) {
                errors++
                onItemProcessed(null, "DNS DoH: $type failed")
            }
        }

        ModuleExecutionResult(
            summary = ModuleExecutionSummary(
                moduleId = id,
                moduleName = displayName,
                status = if (errors == recordTypes.size) FindingStatus.ERROR else FindingStatus.FOUND,
                sourcesChecked = recordTypes.size,
                matchesFound = findings.size,
                errorsCount = errors,
                durationMs = System.currentTimeMillis() - start
            ),
            findings = findings
        )
    }
}

class RdapWhoisModule(
    private val httpClient: OkHttpClient
) : OsintModule {
    override val id: ModuleId = ModuleId.RDAP_WHOIS
    override val description: String =
        "Queries ICANN RDAP public registry for registrar, domain status, dates, and nameservers."
    override val supportedTargets: Set<TargetType> = setOf(TargetType.DOMAIN, TargetType.EMAIL)

    override suspend fun estimateSourceCount(context: ScanContext): Int = 1

    override suspend fun checkHealth(): ModuleHealthStatus = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("https://rdap.org/domain/example.org")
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
                    isAvailable = resp.isSuccessful,
                    latencyMs = System.currentTimeMillis() - start,
                    rulesCount = 1,
                    lastUpdatedEpochMs = System.currentTimeMillis(),
                    statusMessage = "RDAP registry gateway HTTP ${resp.code}"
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
        val domain = if (context.targetType == TargetType.EMAIL) {
            context.target.substringAfter("@").lowercase()
        } else {
            context.target.lowercase()
        }
        val url = "https://rdap.org/domain/${InputValidator.urlEncode(domain)}"
        val findings = mutableListOf<NormalizedFinding>()
        var errors = 0

        val client = httpClient.newBuilder()
            .connectTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .build()

        try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/rdap+json, application/json")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val handle = json.optString("ldhName", domain)
                    val statuses = jsonArrayStrings(json.optJSONArray("status"))
                    val nameservers = mutableListOf<String>()
                    val nsArr = json.optJSONArray("nameservers")
                    if (nsArr != null) {
                        for (i in 0 until nsArr.length()) {
                            nsArr.optJSONObject(i)?.optString("ldhName")
                                ?.takeIf { it.isNotBlank() }?.let(nameservers::add)
                        }
                    }
                    val events = mutableListOf<String>()
                    val evArr = json.optJSONArray("events")
                    if (evArr != null) {
                        for (i in 0 until evArr.length()) {
                            val ev = evArr.optJSONObject(i) ?: continue
                            val action = ev.optString("eventAction")
                            val date = ev.optString("eventDate").take(10)
                            if (action.isNotBlank() && date.isNotBlank()) {
                                events.add("$action: $date")
                            }
                        }
                    }
                    val summary = buildString {
                        append("Domain: $handle")
                        if (statuses.isNotEmpty()) append(" | Status: ${statuses.take(3).joinToString(", ")}")
                        if (nameservers.isNotEmpty()) append(" | NS: ${nameservers.take(3).joinToString(", ")}")
                        if (events.isNotEmpty()) append(" | ${events.take(3).joinToString(", ")}")
                    }
                    val f = NormalizedFinding(
                        id = UUID.randomUUID().toString(),
                        sourceName = "RDAP Registry ($domain)",
                        category = "Domain Registration",
                        url = url,
                        moduleId = id,
                        moduleName = displayName,
                        status = FindingStatus.FOUND,
                        retrievedAtEpochMs = System.currentTimeMillis(),
                        latencyMs = System.currentTimeMillis() - start,
                        confidenceLevel = ConfidenceLevel.HIGH,
                        confidenceNote = "Official public RDAP registry record",
                        summary = summary,
                        httpStatus = resp.code
                    )
                    findings.add(f)
                    onItemProcessed(f, "RDAP: registry record found")
                } else {
                    if (resp.code != 404) errors++
                    onItemProcessed(null, "RDAP: HTTP ${resp.code}")
                }
            }
        } catch (e: Exception) {
            errors++
            onItemProcessed(null, "RDAP: ${e.message}")
        }

        ModuleExecutionResult(
            summary = ModuleExecutionSummary(
                moduleId = id,
                moduleName = displayName,
                status = if (errors > 0 && findings.isEmpty()) FindingStatus.ERROR else FindingStatus.FOUND,
                sourcesChecked = 1,
                matchesFound = findings.size,
                errorsCount = errors,
                durationMs = System.currentTimeMillis() - start
            ),
            findings = findings
        )
    }

    private fun jsonArrayStrings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
    }
}

class TlsHeadersModule(
    private val httpClient: OkHttpClient
) : OsintModule {
    override val id: ModuleId = ModuleId.TLS_HEADERS
    override val description: String =
        "Inspects live HTTPS TLS certificate issuer/expiry and security response headers."
    override val supportedTargets: Set<TargetType> = setOf(TargetType.DOMAIN)

    override suspend fun estimateSourceCount(context: ScanContext): Int = 1

    override suspend fun checkHealth(): ModuleHealthStatus = ModuleHealthStatus(
        moduleId = id,
        displayName = displayName,
        category = id.category,
        licenseName = id.licenseName,
        sourceRepoUrl = id.sourceRepoUrl,
        isAvailable = true,
        latencyMs = 1L,
        rulesCount = 1,
        lastUpdatedEpochMs = System.currentTimeMillis(),
        statusMessage = "Local TLS & HTTP header inspector ready"
    )

    override suspend fun execute(
        context: ScanContext,
        onItemProcessed: suspend (NormalizedFinding?, String) -> Unit
    ): ModuleExecutionResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val domain = context.target.lowercase()
        val targetUrl = "https://$domain"
        val findings = mutableListOf<NormalizedFinding>()
        var errors = 0

        val client = httpClient.newBuilder()
            .connectTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .build()

        try {
            val req = Request.Builder()
                .url(targetUrl)
                .head()
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                val handshake = resp.handshake
                val peerCert = handshake?.peerCertificates?.firstOrNull() as? X509Certificate
                val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val certSummary = if (peerCert != null) {
                    "TLS ${handshake.tlsVersion.javaName} | Issuer: ${peerCert.issuerX500Principal.name.take(60)} | Expires: ${dateFmt.format(peerCert.notAfter)}"
                } else {
                    "HTTP ${resp.code}"
                }

                val hsts = resp.header("Strict-Transport-Security") != null
                val csp = resp.header("Content-Security-Policy") != null
                val xfo = resp.header("X-Frame-Options") != null
                val server = resp.header("Server") ?: "Hidden"

                val f = NormalizedFinding(
                    id = UUID.randomUUID().toString(),
                    sourceName = "TLS & Security Headers ($domain)",
                    category = "Infrastructure",
                    url = targetUrl,
                    moduleId = id,
                    moduleName = displayName,
                    status = FindingStatus.FOUND,
                    retrievedAtEpochMs = System.currentTimeMillis(),
                    latencyMs = System.currentTimeMillis() - start,
                    confidenceLevel = ConfidenceLevel.HIGH,
                    confidenceNote = "Direct live HTTPS handshake & header inspection",
                    summary = "$certSummary | Server: $server | HSTS=$hsts, CSP=$csp, XFO=$xfo",
                    httpStatus = resp.code
                )
                findings.add(f)
                onItemProcessed(f, "TLS & Headers: inspected $domain")
            }
        } catch (e: Exception) {
            errors++
            onItemProcessed(null, "TLS & Headers: ${e.message ?: "HTTPS unreachable"}")
        }

        ModuleExecutionResult(
            summary = ModuleExecutionSummary(
                moduleId = id,
                moduleName = displayName,
                status = if (errors > 0) FindingStatus.ERROR else FindingStatus.FOUND,
                sourcesChecked = 1,
                matchesFound = findings.size,
                errorsCount = errors,
                durationMs = System.currentTimeMillis() - start,
                errorMessage = if (errors > 0) "HTTPS connection failed" else null
            ),
            findings = findings
        )
    }
}

class CrtShModule(
    private val httpClient: OkHttpClient
) : OsintModule {
    override val id: ModuleId = ModuleId.CRT_SH
    override val description: String =
        "Discovers publicly logged subdomains from Certificate Transparency logs (crt.sh)."
    override val supportedTargets: Set<TargetType> = setOf(TargetType.DOMAIN)

    override suspend fun estimateSourceCount(context: ScanContext): Int = 1

    override suspend fun checkHealth(): ModuleHealthStatus = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url("https://crt.sh/")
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
                    isAvailable = resp.isSuccessful,
                    latencyMs = System.currentTimeMillis() - start,
                    rulesCount = 1,
                    lastUpdatedEpochMs = System.currentTimeMillis(),
                    statusMessage = "crt.sh CT log gateway HTTP ${resp.code}"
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
        val domain = context.target.lowercase()
        val queryUrl = "https://crt.sh/?q=${InputValidator.urlEncode("%.$domain")}&output=json"
        val findings = mutableListOf<NormalizedFinding>()
        var errors = 0

        val client = httpClient.newBuilder()
            .connectTimeout(context.settings.requestTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout((context.settings.requestTimeoutSeconds + 5).toLong(), TimeUnit.SECONDS)
            .build()

        try {
            val req = Request.Builder()
                .url(queryUrl)
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty().trim()
                    if (raw.startsWith("[")) {
                        val arr = JSONArray(raw)
                        val hosts = linkedSetOf<String>()
                        for (i in 0 until arr.length()) {
                            val nameValue = arr.optJSONObject(i)?.optString("name_value").orEmpty()
                            nameValue.lines()
                                .map { it.trim().lowercase().removePrefix("*.") }
                                .filter { it.endsWith(domain) && it.isNotBlank() }
                                .forEach { hosts.add(it) }
                            if (hosts.size >= 25) break
                        }
                        if (hosts.isNotEmpty()) {
                            val f = NormalizedFinding(
                                id = UUID.randomUUID().toString(),
                                sourceName = "CT Subdomains ($domain)",
                                category = "Subdomains",
                                url = "https://crt.sh/?q=${InputValidator.urlEncode(domain)}",
                                moduleId = id,
                                moduleName = displayName,
                                status = FindingStatus.FOUND,
                                retrievedAtEpochMs = System.currentTimeMillis(),
                                latencyMs = System.currentTimeMillis() - start,
                                confidenceLevel = ConfidenceLevel.HIGH,
                                confidenceNote = "Public Certificate Transparency log entries",
                                summary = "${hosts.size} unique hostnames observed: ${hosts.take(10).joinToString(", ")}",
                                httpStatus = resp.code
                            )
                            findings.add(f)
                            onItemProcessed(f, "crt.sh: ${hosts.size} hostnames")
                        } else {
                            onItemProcessed(null, "crt.sh: no certificates logged")
                        }
                    } else {
                        onItemProcessed(null, "crt.sh: non-JSON response")
                    }
                } else {
                    errors++
                    onItemProcessed(null, "crt.sh: HTTP ${resp.code}")
                }
            }
        } catch (e: Exception) {
            errors++
            onItemProcessed(null, "crt.sh: ${e.message ?: "timeout"}")
        }

        ModuleExecutionResult(
            summary = ModuleExecutionSummary(
                moduleId = id,
                moduleName = displayName,
                status = if (errors > 0 && findings.isEmpty()) FindingStatus.ERROR else FindingStatus.FOUND,
                sourcesChecked = 1,
                matchesFound = findings.size,
                errorsCount = errors,
                durationMs = System.currentTimeMillis() - start,
                errorMessage = if (errors > 0) "crt.sh query failed or timed out" else null
            ),
            findings = findings
        )
    }
}
