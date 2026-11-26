package com.example.core.engine

import com.example.core.model.ConfidenceLevel
import com.example.core.model.FindingStatus
import com.example.core.model.ModuleId
import com.example.core.model.NormalizedFinding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class OsintScanLiveSession(
    val activeTarget: String = "",
    val capturedFindings: List<NormalizedFinding> = emptyList(),
    val rawEventCount: Int = 0,
    val lastUpdatedEpochMs: Long? = null
)

/**
 * Holds live findings streamed by https://www.osintscan.app inside the primary WebView hub
 * so they can be inspected and merged directly into Schsint's unified Core Engine reports.
 */
class OsintScanBridgeStore {

    private val _session = MutableStateFlow(OsintScanLiveSession())
    val session: StateFlow<OsintScanLiveSession> = _session.asStateFlow()

    fun updateTarget(target: String) {
        val clean = target.trim()
        if (clean.isBlank()) return
        _session.update { cur ->
            if (cur.activeTarget.equals(clean, ignoreCase = true)) {
                cur
            } else {
                OsintScanLiveSession(activeTarget = clean, lastUpdatedEpochMs = System.currentTimeMillis())
            }
        }
    }

    fun clearSession() {
        _session.value = OsintScanLiveSession()
    }

    fun ingestStreamPayload(jsonText: String) {
        val trimmed = jsonText.trim()
        if (trimmed.isBlank()) return

        val parsed = runCatching { parsePayload(trimmed) }.getOrNull().orEmpty()
        if (parsed.isEmpty()) return

        _session.update { cur ->
            val existingUrls = cur.capturedFindings.map { it.url.lowercase() }.toMutableSet()
            val merged = cur.capturedFindings.toMutableList()
            parsed.forEach { item ->
                if (existingUrls.add(item.url.lowercase())) {
                    merged.add(item)
                }
            }
            cur.copy(
                capturedFindings = merged,
                rawEventCount = cur.rawEventCount + parsed.size,
                lastUpdatedEpochMs = System.currentTimeMillis()
            )
        }
    }

    private fun parsePayload(raw: String): List<NormalizedFinding> {
        val results = mutableListOf<NormalizedFinding>()
        val objects = mutableListOf<JSONObject>()

        when {
            raw.startsWith("{") -> {
                val obj = JSONObject(raw)
                val nested = obj.optJSONArray("results")
                    ?: obj.optJSONArray("sites")
                    ?: obj.optJSONArray("matches")
                if (nested != null) {
                    for (i in 0 until nested.length()) {
                        nested.optJSONObject(i)?.let(objects::add)
                    }
                } else {
                    objects.add(obj)
                }
            }
            raw.startsWith("[") -> {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let(objects::add)
                }
            }
        }

        val now = System.currentTimeMillis()
        for (obj in objects) {
            val site = obj.optString("site")
                .ifBlank { obj.optString("platform") }
                .ifBlank { obj.optString("name") }
                .ifBlank { obj.optString("service") }
            val url = obj.optString("url")
                .ifBlank { obj.optString("profileUrl") }
                .ifBlank { obj.optString("link") }
            if (site.isBlank() || url.isBlank()) continue

            val statusStr = obj.optString("status")
            val isFound = obj.optBoolean("found", false) ||
                obj.optBoolean("exists", false) ||
                statusStr.equals("found", ignoreCase = true) ||
                statusStr.equals("hit", ignoreCase = true) ||
                statusStr.equals("registered", ignoreCase = true)

            if (!isFound) continue

            results.add(
                NormalizedFinding(
                    id = UUID.randomUUID().toString(),
                    sourceName = site,
                    category = obj.optString("category", "OSINTScan.app").ifBlank { "OSINTScan.app" },
                    url = url,
                    moduleId = ModuleId.OSINTSCAN_APP,
                    moduleName = ModuleId.OSINTSCAN_APP.displayName,
                    status = FindingStatus.FOUND,
                    retrievedAtEpochMs = now,
                    latencyMs = obj.optLong("latencyMs", obj.optLong("elapsed", 0L)),
                    confidenceLevel = ConfidenceLevel.MEDIUM,
                    confidenceNote = "Live finding streamed from osintscan.app (Username/identifier match does not prove identity)",
                    summary = obj.optString("summary", "Detected via osintscan.app"),
                    httpStatus = obj.optInt("httpStatus", 200).takeIf { it > 0 }
                )
            )
        }
        return results
    }
}
