package com.example.core.model

enum class TargetType(val displayName: String, val hint: String) {
    AUTO("Auto-Detect", "username, domain.tld, email, or +phone"),
    USERNAME("Username", "e.g. octocat"),
    DOMAIN("Domain / Host", "e.g. example.org"),
    EMAIL("Authorized Email", "e.g. dev@example.org"),
    PHONE("Phone (E.164)", "e.g. +14155552671")
}

enum class ModuleId(
    val id: String,
    val displayName: String,
    val category: String,
    val licenseName: String,
    val sourceRepoUrl: String
) {
    OSINTSCAN_APP(
        id = "osintscan_app",
        displayName = "OSINTScan.app (Primary Hub)",
        category = "Primary OSINT Platform",
        licenseName = "osintscan.app Web + SSE Bridge",
        sourceRepoUrl = "https://www.osintscan.app"
    ),
    WHATSMYNAME(
        id = "whatsmyname",
        displayName = "WhatsMyName Engine",
        category = "Username Enumeration",
        licenseName = "CC BY-SA 4.0",
        sourceRepoUrl = "https://github.com/WebBreacher/WhatsMyName"
    ),
    SHERLOCK(
        id = "sherlock",
        displayName = "Sherlock Engine",
        category = "Username Enumeration",
        licenseName = "MIT License",
        sourceRepoUrl = "https://github.com/sherlock-project/sherlock"
    ),
    MAIGRET(
        id = "maigret",
        displayName = "Maigret Engine",
        category = "Username Enumeration",
        licenseName = "MIT License",
        sourceRepoUrl = "https://github.com/soxoj/maigret"
    ),
    GITHUB_PROFILE(
        id = "github_profile",
        displayName = "GitHub Public API",
        category = "Developer Intelligence",
        licenseName = "GitHub Public REST API",
        sourceRepoUrl = "https://api.github.com"
    ),
    DNS_DOH(
        id = "dns_doh",
        displayName = "DNS-over-HTTPS (Cloudflare)",
        category = "Domain & Network",
        licenseName = "RFC 8484 Public DoH",
        sourceRepoUrl = "https://cloudflare-dns.com/dns-query"
    ),
    RDAP_WHOIS(
        id = "rdap_whois",
        displayName = "RDAP / WHOIS Registry",
        category = "Domain & Network",
        licenseName = "ICANN RDAP Standard",
        sourceRepoUrl = "https://rdap.org"
    ),
    TLS_HEADERS(
        id = "tls_headers",
        displayName = "SSL/TLS & HTTP Headers",
        category = "Infrastructure",
        licenseName = "Standard TLS / HTTPS",
        sourceRepoUrl = "Direct HTTPS Handshake"
    ),
    CRT_SH(
        id = "crt_sh",
        displayName = "crt.sh Transparency Logs",
        category = "Subdomain Discovery",
        licenseName = "Sectigo Public CT Log",
        sourceRepoUrl = "https://crt.sh"
    ),
    GRAVATAR_MX(
        id = "gravatar_mx",
        displayName = "Gravatar & Email Domain MX",
        category = "Email Footprint",
        licenseName = "Public Gravatar + DoH",
        sourceRepoUrl = "https://en.gravatar.com"
    ),
    PHONE_INTEL(
        id = "phone_intel",
        displayName = "E.164 Phone Number Analyzer",
        category = "Telecom Metadata",
        licenseName = "ITU-T E.164 Numbering Plan",
        sourceRepoUrl = "On-Device ITU-T E.164"
    ),
    BREACH_EXPOSURE(
        id = "breach_exposure",
        displayName = "Public Breach Exposure Catalog",
        category = "Breach Databases",
        licenseName = "XposedOrNot & HIBP Public Catalog",
        sourceRepoUrl = "https://xposedornot.com"
    ),
    PUBLIC_INTEL_APIS(
        id = "public_intel_apis",
        displayName = "Developer & Web Footprint APIs",
        category = "Open Web Intelligence",
        licenseName = "Public JSON & RFC 9116 APIs",
        sourceRepoUrl = "https://gitlab.com"
    );

    companion object {
        fun fromId(id: String): ModuleId? = entries.firstOrNull { it.id == id }
    }
}

enum class FindingStatus(val label: String) {
    FOUND("Found"),
    NOT_FOUND("Not Found"),
    ERROR("Error"),
    TIMEOUT("Timeout"),
    UNAVAILABLE("Unavailable")
}

enum class ConfidenceLevel(val label: String) {
    HIGH("High (Verified Payload/API)"),
    MEDIUM("Medium (HTTP + Content Match)"),
    LOW("Low (Status Code / Heuristic)"),
    INFO("Informational (Registry / Technical)")
}

enum class ScanStatus(val label: String) {
    RUNNING("Running"),
    COMPLETED("Completed"),
    PARTIAL("Completed with Module Errors"),
    CANCELLED("Cancelled"),
    FAILED("Failed")
}

data class NormalizedFinding(
    val id: String,
    val sourceName: String,
    val category: String,
    val url: String,
    val moduleId: ModuleId,
    val moduleName: String,
    val status: FindingStatus,
    val retrievedAtEpochMs: Long,
    val latencyMs: Long,
    val confidenceLevel: ConfidenceLevel,
    val confidenceNote: String,
    val summary: String = "",
    val httpStatus: Int? = null
)

data class DuplicateFinding(
    val canonicalUrl: String,
    val sourceName: String,
    val primaryModuleName: String,
    val duplicateModuleName: String,
    val originalUrl: String,
    val detectedAtEpochMs: Long
)

data class ModuleExecutionSummary(
    val moduleId: ModuleId,
    val moduleName: String,
    val status: FindingStatus,
    val sourcesChecked: Int,
    val matchesFound: Int,
    val errorsCount: Int,
    val durationMs: Long,
    val errorMessage: String? = null,
    val licenseName: String = moduleId.licenseName,
    val sourceRepoUrl: String = moduleId.sourceRepoUrl
)

data class ScanLogEntry(
    val timestampEpochMs: Long,
    val moduleName: String,
    val message: String,
    val isError: Boolean = false
)

data class ScanProgress(
    val isRunning: Boolean = false,
    val scanId: String? = null,
    val target: String = "",
    val resolvedTargetType: TargetType = TargetType.USERNAME,
    val activeModuleName: String = "",
    val processedSources: Int = 0,
    val totalEstimatedSources: Int = 0,
    val matchesFound: Int = 0,
    val errorCount: Int = 0,
    val recentLogs: List<ScanLogEntry> = emptyList(),
    val liveFindings: List<NormalizedFinding> = emptyList()
)

data class ScanTaskSummary(
    val scanId: String,
    val target: String,
    val targetType: TargetType,
    val status: ScanStatus,
    val startedAtEpochMs: Long,
    val completedAtEpochMs: Long?,
    val durationMs: Long,
    val totalSourcesChecked: Int,
    val matchesFound: Int,
    val duplicateCount: Int,
    val failedModulesCount: Int,
    val reportVersion: String,
    val cacheUsed: Boolean
)

data class ScanReportData(
    val summary: ScanTaskSummary,
    val findings: List<NormalizedFinding>,
    val duplicates: List<DuplicateFinding>,
    val moduleExecutions: List<ModuleExecutionSummary>,
    val schemaVersion: String = "schsint-report-2.0",
    val engineVersion: String = "Schsint Core 2.0 (Android)"
)

data class ModuleHealthStatus(
    val moduleId: ModuleId,
    val displayName: String,
    val category: String,
    val licenseName: String,
    val sourceRepoUrl: String,
    val isAvailable: Boolean,
    val latencyMs: Long,
    val rulesCount: Int,
    val lastUpdatedEpochMs: Long?,
    val statusMessage: String,
    val rulesetSha256: String? = null
)

data class AppSettings(
    val maxConcurrency: Int = 8,
    val requestTimeoutSeconds: Int = 10,
    val rateLimitDelayMs: Long = 50L,
    val maxSourcesPerScan: Int = 120,
    val cacheEnabled: Boolean = true,
    val cacheTtlMinutes: Int = 60,
    val osintScanEndpointUrl: String = "https://www.osintscan.app",
    val osintScanApiToken: String = "",
    val defaultExportFormat: ExportFormat = ExportFormat.HTML
)

enum class ExportFormat(val label: String, val mimeType: String, val extension: String) {
    HTML("HTML Report", "text/html", "html"),
    JSON("JSON Data", "application/json", "json"),
    PDF("PDF Document", "application/pdf", "pdf")
}
