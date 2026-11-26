package com.example.core.tools

import com.example.core.engine.InputValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

data class PasswordAuditResult(
    val sha1Prefix: String,
    val isPwned: Boolean,
    val exposureCount: Long,
    val statusMessage: String,
    val latencyMs: Long
)

data class DnsRecordEntry(
    val type: String,
    val values: List<String>
)

data class NetworkReconResult(
    val target: String,
    val targetKind: String,
    val summaryLine: String,
    val asnInfo: String?,
    val geoInfo: String?,
    val registryHandle: String?,
    val spfStatus: String?,
    val dmarcStatus: String?,
    val dnsRecords: List<DnsRecordEntry>,
    val ctSubdomains: List<String>,
    val latencyMs: Long,
    val notes: String
)

class NetworkReconService(
    private val httpClient: OkHttpClient
) {
    private val ipv4Regex = Regex("""^((25[0-5]|2[0-4]\d|[01]?\d\d?)\.){3}(25[0-5]|2[0-4]\d|[01]?\d\d?)$""")
    private val ipv6Regex = Regex("""^[0-9a-fA-F:]+$""")

    fun isIpAddress(input: String): Boolean {
        val clean = input.trim()
        return ipv4Regex.matches(clean) || (clean.contains(":") && ipv6Regex.matches(clean))
    }

    /**
     * Checks password breach exposure using the HIBP k-Anonymity model.
     * Computes SHA-1 locally and transmits only the first 5 hex characters.
     */
    suspend fun checkPasswordKAnonymity(password: String): PasswordAuditResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val digestBytes = MessageDigest.getInstance("SHA-1").digest(password.toByteArray(Charsets.UTF_8))
        val fullSha1 = digestBytes.joinToString("") { "%02X".format(Locale.US, it) }
        val prefix = fullSha1.substring(0, 5)
        val suffix = fullSha1.substring(5)

        val client = httpClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

        val req = Request.Builder()
            .url("https://api.pwnedpasswords.com/range/$prefix")
            .header("User-Agent", "Schsint-OSINT-Android/2.0")
            .header("Add-Padding", "true")
            .build()

        var exposureCount = 0L
        var statusMsg = "No exposures found in Pwned Passwords k-Anonymity range ($prefix*****)."

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Range API returned HTTP ${resp.code}")
            }
            val body = resp.body?.string().orEmpty()
            for (line in body.lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                val parts = trimmed.split(":")
                if (parts.size == 2 && parts[0].equals(suffix, ignoreCase = true)) {
                    exposureCount = parts[1].trim().toLongOrNull() ?: 0L
                    break
                }
            }
        }

        val isPwned = exposureCount > 0L
        if (isPwned) {
            statusMsg = "Found $exposureCount time(s) in public credential dumps (prefix $prefix*****)."
        }

        PasswordAuditResult(
            prefix,
            isPwned,
            exposureCount,
            statusMsg,
            System.currentTimeMillis() - start
        )
    }

    suspend fun inspectTarget(rawInput: String): NetworkReconResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val clean = rawInput.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .trim()
            .lowercase(Locale.US)

        if (clean.isBlank()) {
            return@withContext NetworkReconResult(
                target = "",
                targetKind = "Invalid",
                summaryLine = "Enter a domain name or IP address.",
                asnInfo = null,
                geoInfo = null,
                registryHandle = null,
                spfStatus = null,
                dmarcStatus = null,
                dnsRecords = emptyList(),
                ctSubdomains = emptyList(),
                latencyMs = 0L,
                notes = "Empty target"
            )
        }

        val client = httpClient.newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        if (isIpAddress(clean)) {
            return@withContext inspectIp(client, clean, start)
        }
        return@withContext inspectDomain(client, clean, start)
    }

    private fun inspectIp(client: OkHttpClient, ip: String, startMs: Long): NetworkReconResult {
        var asnInfo: String? = null
        var geoInfo: String? = null
        var registryHandle: String? = null
        val notes = mutableListOf<String>()

        try {
            val req = Request.Builder()
                .url("https://ipwho.is/${InputValidator.urlEncode(ip)}")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    if (json.optBoolean("success", true)) {
                        val conn = json.optJSONObject("connection")
                        val asn = conn?.optLong("asn", 0L) ?: 0L
                        val org = conn?.optString("org").orEmpty().ifBlank { conn?.optString("isp").orEmpty() }
                        val domain = conn?.optString("domain").orEmpty()
                        asnInfo = buildString {
                            if (asn > 0L) append("AS$asn")
                            if (org.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(org)
                            }
                            if (domain.isNotBlank()) {
                                if (isNotEmpty()) append(" ($domain)")
                            }
                        }.ifBlank { null }

                        val city = json.optString("city")
                        val region = json.optString("region")
                        val country = json.optString("country")
                        val tz = json.optJSONObject("timezone")?.optString("id").orEmpty()
                        geoInfo = listOf(city, region, country).filter { it.isNotBlank() }.joinToString(", ")
                            .let { loc -> if (tz.isNotBlank() && loc.isNotBlank()) "$loc • $tz" else loc }
                            .ifBlank { null }
                        notes.add("ipwho.is resolved")
                    }
                }
            }
        } catch (e: Exception) {
            notes.add("ipwho.is: ${e.message ?: "unavailable"}")
        }

        try {
            val req = Request.Builder()
                .url("https://rdap.org/ip/${InputValidator.urlEncode(ip)}")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .header("Accept", "application/rdap+json, application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val handle = json.optString("handle")
                    val name = json.optString("name")
                    val startAddr = json.optString("startAddress")
                    val endAddr = json.optString("endAddress")
                    val range = if (startAddr.isNotBlank() && endAddr.isNotBlank()) "$startAddr - $endAddr" else ""
                    registryHandle = listOf(handle, name, range).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { null }
                    notes.add("RDAP IP HTTP ${resp.code}")
                }
            }
        } catch (_: Exception) {
        }

        return NetworkReconResult(
            target = ip,
            targetKind = if (ip.contains(":")) "IPv6" else "IPv4",
            summaryLine = asnInfo ?: registryHandle ?: "Public IP telemetry lookup complete",
            asnInfo = asnInfo,
            geoInfo = geoInfo,
            registryHandle = registryHandle,
            spfStatus = null,
            dmarcStatus = null,
            dnsRecords = emptyList(),
            ctSubdomains = emptyList(),
            latencyMs = System.currentTimeMillis() - startMs,
            notes = notes.joinToString(" • ").ifBlank { "IP recon complete" }
        )
    }

    private fun inspectDomain(client: OkHttpClient, domain: String, startMs: Long): NetworkReconResult {
        val types = listOf("A", "AAAA", "MX", "NS", "TXT")
        val dnsEntries = mutableListOf<DnsRecordEntry>()

        for (type in types) {
            val values = queryDoh(client, domain, type)
            if (values.isNotEmpty()) {
                dnsEntries.add(DnsRecordEntry(type, values))
            }
        }
        val dmarcValues = queryDoh(client, "_dmarc.$domain", "TXT")
        if (dmarcValues.isNotEmpty()) {
            dnsEntries.add(DnsRecordEntry("DMARC", dmarcValues))
        }

        val txtRecords = dnsEntries.firstOrNull { it.type == "TXT" }?.values.orEmpty()
        val spfRecord = txtRecords.firstOrNull { it.contains("v=spf1", ignoreCase = true) }
        val spfStatus = if (spfRecord != null) {
            "SPF configured (${spfRecord.take(48)})"
        } else {
            "No SPF TXT record found"
        }

        val dmarcRecord = dmarcValues.firstOrNull { it.contains("v=DMARC1", ignoreCase = true) }
        val dmarcStatus = if (dmarcRecord != null) {
            val policy = Regex("""p=([a-zA-Z]+)""").find(dmarcRecord)?.groupValues?.getOrNull(1) ?: "present"
            "DMARC policy: $policy"
        } else {
            "No _dmarc record found"
        }

        val subdomains = queryCrtShSubdomains(client, domain)
        val primaryIp = dnsEntries.firstOrNull { it.type == "A" }?.values?.firstOrNull()
        val ipGeo = primaryIp?.let { queryCompactIpSummary(client, it) }

        val summary = buildString {
            append("${dnsEntries.size} DNS record sets")
            if (primaryIp != null) append(" • A: $primaryIp")
            if (subdomains.isNotEmpty()) append(" • ${subdomains.size} CT hosts")
        }

        return NetworkReconResult(
            target = domain,
            targetKind = "Domain",
            summaryLine = summary,
            asnInfo = ipGeo?.first,
            geoInfo = ipGeo?.second,
            registryHandle = primaryIp?.let { "Primary A: $it" },
            spfStatus = spfStatus,
            dmarcStatus = dmarcStatus,
            dnsRecords = dnsEntries,
            ctSubdomains = subdomains,
            latencyMs = System.currentTimeMillis() - startMs,
            notes = "Cloudflare DoH + Certificate Transparency"
        )
    }

    private fun queryDoh(client: OkHttpClient, name: String, type: String): List<String> {
        return try {
            val url = "https://cloudflare-dns.com/dns-query?name=${InputValidator.urlEncode(name)}&type=$type"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val json = JSONObject(resp.body?.string().orEmpty())
                val answers = json.optJSONArray("Answer") ?: return emptyList()
                buildList {
                    for (i in 0 until answers.length()) {
                        answers.optJSONObject(i)?.optString("data")
                            ?.trim('"')
                            ?.takeIf { it.isNotBlank() }
                            ?.let(::add)
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun queryCrtShSubdomains(client: OkHttpClient, domain: String): List<String> {
        return try {
            val url = "https://crt.sh/?q=${InputValidator.urlEncode("%.$domain")}&output=json"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val raw = resp.body?.string().orEmpty().trim()
                if (!raw.startsWith("[")) return emptyList()
                val arr = JSONArray(raw)
                val hosts = linkedSetOf<String>()
                for (i in 0 until arr.length()) {
                    val nv = arr.optJSONObject(i)?.optString("name_value").orEmpty()
                    nv.lines()
                        .map { it.trim().lowercase(Locale.US).removePrefix("*.") }
                        .filter { it.endsWith(domain) && it.isNotBlank() }
                        .forEach { hosts.add(it) }
                    if (hosts.size >= 30) break
                }
                hosts.toList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun queryCompactIpSummary(client: OkHttpClient, ip: String): Pair<String?, String?>? {
        return try {
            val req = Request.Builder()
                .url("https://ipwho.is/${InputValidator.urlEncode(ip)}")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                if (!json.optBoolean("success", true)) return null
                val conn = json.optJSONObject("connection")
                val asn = conn?.optLong("asn", 0L) ?: 0L
                val org = conn?.optString("org").orEmpty().ifBlank { conn?.optString("isp").orEmpty() }
                val asnStr = buildString {
                    if (asn > 0L) append("AS$asn")
                    if (org.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(org)
                    }
                }.ifBlank { null }
                val geoStr = listOf(json.optString("city"), json.optString("country"))
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
                    .ifBlank { null }
                asnStr to geoStr
            }
        } catch (_: Exception) {
            null
        }
    }
}
