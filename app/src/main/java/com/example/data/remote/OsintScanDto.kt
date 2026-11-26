package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class OsintScanRequestDto(
    @Json(name = "query") val query: String,
    @Json(name = "type") val type: String
)

@JsonClass(generateAdapter = true)
data class OsintScanHealthDto(
    @Json(name = "status") val status: String? = null,
    @Json(name = "version") val version: String? = null,
    @Json(name = "sitesCount") val sitesCount: Int? = null
)

@JsonClass(generateAdapter = true)
data class OsintScanResponseDto(
    @Json(name = "status") val status: String? = null,
    @Json(name = "query") val query: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "message") val message: String? = null,
    @Json(name = "error") val error: String? = null,
    @Json(name = "results") val results: List<OsintScanSiteResultDto>? = null,
    @Json(name = "sites") val sites: List<OsintScanSiteResultDto>? = null,
    @Json(name = "matches") val matches: List<OsintScanSiteResultDto>? = null
)

@JsonClass(generateAdapter = true)
data class OsintScanSiteResultDto(
    @Json(name = "site") val site: String? = null,
    @Json(name = "platform") val platform: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "service") val service: String? = null,
    @Json(name = "url") val url: String? = null,
    @Json(name = "profileUrl") val profileUrl: String? = null,
    @Json(name = "link") val link: String? = null,
    @Json(name = "category") val category: String? = null,
    @Json(name = "found") val found: Boolean? = null,
    @Json(name = "exists") val exists: Boolean? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "latencyMs") val latencyMs: Long? = null,
    @Json(name = "elapsed") val elapsed: Long? = null,
    @Json(name = "summary") val summary: String? = null,
    @Json(name = "httpStatus") val httpStatus: Int? = null
) {
    fun resolvedSiteName(): String? =
        listOfNotNull(site, platform, name, service).firstOrNull { it.isNotBlank() }

    fun resolvedUrl(): String? =
        listOfNotNull(url, profileUrl, link).firstOrNull { it.isNotBlank() }

    fun isPositiveMatch(): Boolean {
        if (found == true || exists == true) return true
        return status.equals("found", ignoreCase = true) ||
            status.equals("hit", ignoreCase = true) ||
            status.equals("registered", ignoreCase = true)
    }
}
