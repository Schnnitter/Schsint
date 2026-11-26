package com.example.core.tools

import com.example.core.engine.InputValidator
import com.example.core.engine.ValidationResult
import com.example.core.model.TargetType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

enum class DorkCategory(val label: String) {
    ALL("All"),
    CONTACT_PHONE("Phone & Contact"),
    PROFILES("Profiles"),
    PASTES_LEAKS("Pastes & Leaks"),
    DOMAIN_FILES("Docs & Domain")
}

data class GoogleDorkQuery(
    val id: String,
    val title: String,
    val category: DorkCategory,
    val description: String,
    val query: String
) {
    val googleSearchUrl: String
        get() = "https://www.google.com/search?q=${InputValidator.urlEncode(query)}"
}

data class BreachRecord(
    val name: String,
    val domain: String,
    val breachDate: String,
    val pwnCount: Long,
    val dataClasses: List<String>,
    val description: String,
    val sourceCatalog: String,
    val referenceUrl: String
)

data class BreachAuditResult(
    val queryTarget: String,
    val queryType: String,
    val records: List<BreachRecord>,
    val statusNote: String,
    val checkedSources: Int,
    val latencyMs: Long
)

data class HashToolkitResult(
    val input: String,
    val md5: String,
    val sha1: String,
    val sha256: String,
    val gravatarJsonUrl: String
)

data class PhoneMetadataResult(
    val normalizedE164: String,
    val regionLabel: String,
    val countryCode: String,
    val nationalDigits: String,
    val searchVariants: List<String>
)

object OsintToolkit {

    private val countryPrefixes = listOf(
        "1" to "North America (US / Canada)",
        "7" to "Russia / Kazakhstan",
        "20" to "Egypt",
        "27" to "South Africa",
        "30" to "Greece",
        "31" to "Netherlands",
        "32" to "Belgium",
        "33" to "France",
        "34" to "Spain",
        "36" to "Hungary",
        "39" to "Italy",
        "40" to "Romania",
        "41" to "Switzerland",
        "43" to "Austria",
        "44" to "United Kingdom",
        "45" to "Denmark",
        "46" to "Sweden",
        "47" to "Norway",
        "48" to "Poland",
        "49" to "Germany",
        "52" to "Mexico",
        "55" to "Brazil",
        "61" to "Australia",
        "62" to "Indonesia",
        "65" to "Singapore",
        "81" to "Japan",
        "82" to "South Korea",
        "86" to "China",
        "90" to "Turkey",
        "91" to "India",
        "351" to "Portugal",
        "353" to "Ireland",
        "358" to "Finland",
        "375" to "Belarus",
        "380" to "Ukraine",
        "971" to "UAE",
        "972" to "Israel"
    ).sortedByDescending { it.first.length }

    fun buildGoogleDorks(
        rawTarget: String,
        filterCategory: DorkCategory = DorkCategory.ALL
    ): List<GoogleDorkQuery> {
        val clean = rawTarget.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
        if (clean.isBlank()) return emptyList()

        val resolved = when (val res = InputValidator.validateAndResolve(clean, TargetType.AUTO)) {
            is ValidationResult.Valid -> res.resolvedType
            is ValidationResult.Invalid -> TargetType.USERNAME
        }
        val token = if (resolved == TargetType.USERNAME) clean.removePrefix("@") else clean
        val quoted = "\"$token\""

        val allQueries = buildList {
            // 1. Phone & Public Contact Exposure Dorks (works cleanly for username, email, phone)
            if (resolved == TargetType.PHONE) {
                val digits = token.filter { it.isDigit() }
                val noPlus = digits
                val last10 = if (digits.length > 10) digits.takeLast(10) else digits
                val dashed = if (last10.length == 10) {
                    "${last10.substring(0, 3)}-${last10.substring(3, 6)}-${last10.substring(6)}"
                } else last10
                add(
                    GoogleDorkQuery(
                        id = "phone_variants",
                        title = "Phone Format Variants",
                        category = DorkCategory.CONTACT_PHONE,
                        description = "Searches public web pages indexing E.164, unformatted, or dashed phone notations.",
                        query = "\"+$noPlus\" OR \"$noPlus\" OR \"$dashed\""
                    )
                )
                add(
                    GoogleDorkQuery(
                        id = "phone_messengers",
                        title = "Public Messenger Links",
                        category = DorkCategory.CONTACT_PHONE,
                        description = "Checks public click-to-chat URLs and contact pages referencing this number.",
                        query = "(\"+$noPlus\" OR \"$noPlus\") (site:t.me OR site:wa.me OR site:viber.com OR \"whatsapp\" OR \"telegram\")"
                    )
                )
            } else {
                add(
                    GoogleDorkQuery(
                        id = "user_phone_keywords",
                        title = "Username + Phone / Contact Mentions",
                        category = DorkCategory.CONTACT_PHONE,
                        description = "Audits whether public pages list contact or phone keywords alongside this identifier.",
                        query = "$quoted (\"phone\" OR \"tel\" OR \"mobile\" OR \"whatsapp\" OR \"telegram\" OR \"номер\")"
                    )
                )
                add(
                    GoogleDorkQuery(
                        id = "user_e164_prefixes",
                        title = "Username + International Number Prefixes",
                        category = DorkCategory.CONTACT_PHONE,
                        description = "Checks public bios, resumes, or contact pages pairing the handle with dialing prefixes.",
                        query = "$quoted (\"+1\" OR \"+44\" OR \"+49\" OR \"+7\" OR \"+380\" OR \"+375\")"
                    )
                )
                add(
                    GoogleDorkQuery(
                        id = "user_messenger_handles",
                        title = "Public Messenger & Bio Handles",
                        category = DorkCategory.CONTACT_PHONE,
                        description = "Searches indexed Telegram, WhatsApp, or public contact directories matching the handle.",
                        query = "$quoted (site:t.me OR site:wa.me OR site:linktr.ee OR site:about.me)"
                    )
                )
                add(
                    GoogleDorkQuery(
                        id = "user_contact_intext",
                        title = "Public Email & Contact Strings",
                        category = DorkCategory.CONTACT_PHONE,
                        description = "Finds publicly indexed contact blocks, resumes, or developer profiles containing the handle.",
                        query = "$quoted (intext:\"contact\" OR intext:\"email\" OR intext:\"call\" OR intext:\"viber\")"
                    )
                )
            }

            // 2. Profiles & Social
            add(
                GoogleDorkQuery(
                    id = "profiles_dev",
                    title = "Developer & Code Forges",
                    category = DorkCategory.PROFILES,
                    description = "Inspects public commits, repositories, and developer profiles matching the target.",
                    query = "$quoted (site:github.com OR site:gitlab.com OR site:bitbucket.org OR site:stackoverflow.com)"
                )
            )
            add(
                GoogleDorkQuery(
                    id = "profiles_social",
                    title = "Forums & Social Platforms",
                    category = DorkCategory.PROFILES,
                    description = "Locates publicly indexed discussions, posts, and user pages.",
                    query = "$quoted (site:reddit.com OR site:x.com OR site:linkedin.com OR site:vk.com OR site:habr.com)"
                )
            )
            add(
                GoogleDorkQuery(
                    id = "profiles_inurl",
                    title = "URL & Title Footprint",
                    category = DorkCategory.PROFILES,
                    description = "Matches web pages where the identifier appears directly in the page title or URL path.",
                    query = "inurl:\"$token\" OR intitle:\"$token\""
                )
            )

            // 3. Pastes & Public Leak Mentions
            add(
                GoogleDorkQuery(
                    id = "pastes_sites",
                    title = "Public Pastes & Gists",
                    category = DorkCategory.PASTES_LEAKS,
                    description = "Audits public paste services and GitHub Gists for accidental identifier exposure.",
                    query = "$quoted (site:pastebin.com OR site:gist.github.com OR site:rentry.co OR site:ghostbin.com)"
                )
            )
            add(
                GoogleDorkQuery(
                    id = "pastes_files",
                    title = "Indexed Text & CSV Files",
                    category = DorkCategory.PASTES_LEAKS,
                    description = "Finds publicly indexed plain text, CSV, or log files mentioning the identifier.",
                    query = "$quoted (filetype:txt OR filetype:csv OR filetype:log OR filetype:json)"
                )
            )
            add(
                GoogleDorkQuery(
                    id = "pastes_breach_refs",
                    title = "Public Breach / Exposure References",
                    category = DorkCategory.PASTES_LEAKS,
                    description = "Checks public disclosure advisories or indexed reports referencing this identifier.",
                    query = "$quoted (\"breach\" OR \"exposed\" OR \"disclosure\" OR \"osint\")"
                )
            )

            // 4. Documents & Domain Infrastructure
            add(
                GoogleDorkQuery(
                    id = "docs_office",
                    title = "Indexed Documents (PDF / DOCX / XLSX)",
                    category = DorkCategory.DOMAIN_FILES,
                    description = "Checks publicly crawled documents that mention the identifier or target.",
                    query = "$quoted (filetype:pdf OR filetype:docx OR filetype:xlsx OR filetype:pptx)"
                )
            )

            val domainTarget = when (resolved) {
                TargetType.DOMAIN -> token.lowercase()
                TargetType.EMAIL -> token.substringAfter("@").lowercase()
                else -> null
            }
            if (domainTarget != null) {
                add(
                    GoogleDorkQuery(
                        id = "domain_subdomains",
                        title = "Indexed Subdomains ($domainTarget)",
                        category = DorkCategory.DOMAIN_FILES,
                        description = "Lists subdomains of $domainTarget indexed in search results excluding www.",
                        query = "site:$domainTarget -www"
                    )
                )
                add(
                    GoogleDorkQuery(
                        id = "domain_configs",
                        title = "Exposed Configs & Endpoints",
                        category = DorkCategory.DOMAIN_FILES,
                        description = "Audits whether sensitive config extensions or directory listings on $domainTarget are indexed.",
                        query = "site:$domainTarget (ext:env OR ext:yml OR ext:xml OR ext:bak OR intitle:\"index of\")"
                    )
                )
            }
        }

        return if (filterCategory == DorkCategory.ALL) {
            allQueries
        } else {
            allQueries.filter { it.category == filterCategory }
        }
    }

    fun computeHashes(rawInput: String): HashToolkitResult {
        val trimmed = rawInput.trim()
        val normalizedForGravatar = trimmed.lowercase()
        val md5 = digest("MD5", normalizedForGravatar)
        val sha1 = digest("SHA-1", trimmed)
        val sha256 = digest("SHA-256", normalizedForGravatar)
        return HashToolkitResult(
            input = trimmed,
            md5 = md5,
            sha1 = sha1,
            sha256 = sha256,
            gravatarJsonUrl = "https://en.gravatar.com/$sha256.json"
        )
    }

    fun parsePhoneMetadata(rawPhone: String): PhoneMetadataResult? {
        val res = InputValidator.validateAndResolve(rawPhone, TargetType.PHONE)
        if (res !is ValidationResult.Valid) return null
        val digits = res.sanitizedTarget.removePrefix("+")
        val matched = countryPrefixes.firstOrNull { (prefix, _) -> digits.startsWith(prefix) }
        val countryCode = matched?.first ?: digits.take(2)
        val region = matched?.second ?: "International E.164 (+$countryCode)"
        val national = digits.removePrefix(countryCode)
        val variants = buildList {
            add("+$digits")
            add(digits)
            if (national.length == 10) {
                add("${national.substring(0, 3)}-${national.substring(3, 6)}-${national.substring(6)}")
                add("(${national.substring(0, 3)}) ${national.substring(3, 6)}-${national.substring(6)}")
            }
        }
        return PhoneMetadataResult(
            normalizedE164 = "+$digits",
            regionLabel = region,
            countryCode = "+$countryCode",
            nationalDigits = national,
            searchVariants = variants
        )
    }

    private fun digest(algorithm: String, value: String): String {
        val bytes = MessageDigest.getInstance(algorithm).digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

class BreachLookupService(
    private val httpClient: OkHttpClient
) {
    suspend fun lookupEmailOrDomain(rawInput: String): BreachAuditResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val clean = rawInput.trim().removePrefix("https://").removePrefix("http://").trimEnd('/').lowercase()
        if (clean.isBlank()) {
            return@withContext BreachAuditResult(
                queryTarget = "",
                queryType = "Invalid",
                records = emptyList(),
                statusNote = "Enter an email address or domain name to query public breach catalogs.",
                checkedSources = 0,
                latencyMs = 0L
            )
        }

        val client = httpClient.newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        val isEmail = clean.contains("@") && !clean.startsWith("@")
        val domain = if (isEmail) clean.substringAfter("@") else clean
        val records = mutableListOf<BreachRecord>()
        var checkedSources = 0
        val notes = mutableListOf<String>()

        if (isEmail) {
            checkedSources++
            val emailRecords = queryXposedOrNotEmail(client, clean)
            records.addAll(emailRecords)
            notes.add(
                if (emailRecords.isNotEmpty()) "XposedOrNot: ${emailRecords.size} exposure(s)"
                else "XposedOrNot: 0 email disclosures"
            )
        }

        if (domain.contains(".")) {
            checkedSources++
            val hibpDomainRecords = queryHibpPublicCatalogByDomain(client, domain)
            hibpDomainRecords.forEach { r ->
                if (records.none { it.name.equals(r.name, ignoreCase = true) }) {
                    records.add(r)
                }
            }
            notes.add(
                if (hibpDomainRecords.isNotEmpty()) "HIBP Catalog: ${hibpDomainRecords.size} domain incident(s)"
                else "HIBP Catalog: 0 domain incidents"
            )
        }

        BreachAuditResult(
            queryTarget = clean,
            queryType = if (isEmail) "Email" else "Domain",
            records = records.sortedByDescending { it.breachDate },
            statusNote = notes.joinToString(" • ").ifBlank { "No public catalogs queried" },
            checkedSources = checkedSources,
            latencyMs = System.currentTimeMillis() - start
        )
    }

    fun queryXposedOrNotEmail(client: OkHttpClient, email: String): List<BreachRecord> {
        val encoded = InputValidator.urlEncode(email)
        val out = mutableListOf<BreachRecord>()
        try {
            val req = Request.Builder()
                .url("https://api.xposedornot.com/v1/breach-analytics?email=$encoded")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val exposed = json.optJSONObject("ExposedBreaches")
                    val details = exposed?.optJSONArray("breaches_details")
                    if (details != null) {
                        for (i in 0 until details.length()) {
                            val item = details.optJSONObject(i) ?: continue
                            val name = item.optString("breach").takeIf { it.isNotBlank() } ?: continue
                            val domain = item.optString("domain")
                            val date = item.optString("xposed_date")
                            val count = item.optLong("xposed_records", 0L)
                            val dataRaw = item.optString("xposed_data")
                            val dataClasses = dataRaw.split(";", ",")
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                            val desc = item.optString("details")
                            out.add(
                                BreachRecord(
                                    name = name,
                                    domain = domain,
                                    breachDate = date,
                                    pwnCount = count,
                                    dataClasses = dataClasses,
                                    description = desc,
                                    sourceCatalog = "XposedOrNot",
                                    referenceUrl = "https://xposedornot.com/"
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        if (out.isEmpty()) {
            try {
                val req = Request.Builder()
                    .url("https://api.xposedornot.com/v1/check-email/$encoded")
                    .header("User-Agent", "Schsint-OSINT-Android/2.0")
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        val breachesOuter = json.optJSONArray("breaches")
                        val inner = breachesOuter?.optJSONArray(0)
                        if (inner != null) {
                            for (i in 0 until inner.length()) {
                                val name = inner.optString(i).takeIf { it.isNotBlank() } ?: continue
                                out.add(
                                    BreachRecord(
                                        name = name,
                                        domain = "",
                                        breachDate = "Disclosed",
                                        pwnCount = 0L,
                                        dataClasses = listOf("Email addresses"),
                                        description = "Listed in XposedOrNot public breach index.",
                                        sourceCatalog = "XposedOrNot",
                                        referenceUrl = "https://xposedornot.com/"
                                    )
                                )
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        return out
    }

    fun queryHibpPublicCatalogByDomain(client: OkHttpClient, domain: String): List<BreachRecord> {
        val out = mutableListOf<BreachRecord>()
        try {
            val encoded = InputValidator.urlEncode(domain.lowercase())
            val req = Request.Builder()
                .url("https://haveibeenpwned.com/api/v3/breaches?domain=$encoded")
                .header("User-Agent", "Schsint-OSINT-Android/2.0")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val title = item.optString("Title").ifBlank { item.optString("Name") }
                        if (title.isBlank()) continue
                        val d = item.optString("Domain")
                        val date = item.optString("BreachDate")
                        val pwnCount = item.optLong("PwnCount", 0L)
                        val classesArr = item.optJSONArray("DataClasses")
                        val classes = buildList {
                            if (classesArr != null) {
                                for (j in 0 until classesArr.length()) {
                                    classesArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                                }
                            }
                        }
                        val rawDesc = item.optString("Description")
                            .replace(Regex("<[^>]+>"), " ")
                            .replace(Regex("\\s+"), " ")
                            .trim()
                        out.add(
                            BreachRecord(
                                name = title,
                                domain = d,
                                breachDate = date,
                                pwnCount = pwnCount,
                                dataClasses = classes,
                                description = rawDesc,
                                sourceCatalog = "HIBP Public Catalog",
                                referenceUrl = "https://haveibeenpwned.com/PwnedWebsites#${item.optString("Name")}"
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }
        return out
    }
}
