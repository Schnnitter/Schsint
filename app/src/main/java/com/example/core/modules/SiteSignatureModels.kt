package com.example.core.modules

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class UsernameSiteRule(
    val name: String,
    val category: String,
    val uriCheck: String,
    val uriPretty: String? = null,
    val checkMode: RuleCheckMode,
    val expectedCode: Int = 200,
    val presenceStrings: List<String> = emptyList(),
    val missingCode: Int = 404,
    val absenceStrings: List<String> = emptyList()
)

enum class RuleCheckMode {
    WMN_HYBRID,
    STATUS_CODE,
    MESSAGE,
    RESPONSE_URL
}

object SiteSignatureParser {

    fun sha256(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Parses WebBreacher/WhatsMyName wmn-data.json format (CC BY-SA 4.0).
     */
    fun parseWhatsMyNameJson(json: String, limit: Int = 150): List<UsernameSiteRule> {
        val root = JSONObject(json)
        val sites = root.optJSONArray("sites") ?: return emptyList()
        val result = mutableListOf<UsernameSiteRule>()
        for (i in 0 until sites.length()) {
            val obj = sites.optJSONObject(i) ?: continue
            val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
            val uriCheck = obj.optString("uri_check").takeIf { it.contains("{account}") } ?: continue
            // Skip POST-only endpoints for simple GET verification safety
            if (obj.has("post_body") && !obj.isNull("post_body")) continue
            val uriPretty = obj.optString("uri_pretty").takeIf { it.isNotBlank() }
            val cat = obj.optString("cat", "social")
            val eCode = obj.optInt("e_code", 200)
            val eStr = obj.optString("e_string").takeIf { it.isNotBlank() }
            val mCode = obj.optInt("m_code", 404)
            val mStr = obj.optString("m_string").takeIf { it.isNotBlank() }

            result.add(
                UsernameSiteRule(
                    name = name,
                    category = cat,
                    uriCheck = uriCheck,
                    uriPretty = uriPretty,
                    checkMode = RuleCheckMode.WMN_HYBRID,
                    expectedCode = eCode,
                    presenceStrings = listOfNotNull(eStr),
                    missingCode = mCode,
                    absenceStrings = listOfNotNull(mStr)
                )
            )
            if (result.size >= limit) break
        }
        return result
    }

    /**
     * Parses sherlock-project/sherlock resources/data.json format (MIT License).
     */
    fun parseSherlockJson(json: String, limit: Int = 150): List<UsernameSiteRule> {
        val root = JSONObject(json)
        val result = mutableListOf<UsernameSiteRule>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            if (name == "\$schema") continue
            val obj = root.optJSONObject(name) ?: continue
            val url = obj.optString("url").takeIf { it.contains("{}") } ?: continue
            val urlMain = obj.optString("urlMain")
            val errorType = obj.optString("errorType", "status_code")
            val errorMsgs = mutableListOf<String>()
            when (val rawErr = obj.opt("errorMsg")) {
                is String -> if (rawErr.isNotBlank()) errorMsgs.add(rawErr)
                is JSONArray -> {
                    for (j in 0 until rawErr.length()) {
                        rawErr.optString(j).takeIf { it.isNotBlank() }?.let(errorMsgs::add)
                    }
                }
            }

            val mode = when (errorType) {
                "message" -> RuleCheckMode.MESSAGE
                "response_url" -> RuleCheckMode.RESPONSE_URL
                else -> RuleCheckMode.STATUS_CODE
            }

            result.add(
                UsernameSiteRule(
                    name = name,
                    category = obj.optString("isNSFW").let { if (it == "true") "restricted" else "social" },
                    uriCheck = url.replace("{}", "{account}"),
                    uriPretty = if (urlMain.isNotBlank() && url.contains("api")) null else null,
                    checkMode = mode,
                    expectedCode = 200,
                    presenceStrings = emptyList(),
                    missingCode = 404,
                    absenceStrings = errorMsgs
                )
            )
            if (result.size >= limit) break
        }
        return result
    }

    /**
     * Parses soxoj/maigret maigret/resources/data.json format (MIT License).
     */
    fun parseMaigretJson(json: String, limit: Int = 150): List<UsernameSiteRule> {
        val root = JSONObject(json)
        val sitesObj = root.optJSONObject("sites") ?: root
        val result = mutableListOf<UsernameSiteRule>()
        val keys = sitesObj.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            val obj = sitesObj.optJSONObject(name) ?: continue
            if (obj.optBoolean("disabled", false)) continue
            val url = obj.optString("url").takeIf { it.contains("{username}") } ?: continue
            val urlProbe = obj.optString("urlProbe").takeIf { it.contains("{username}") }
            val checkType = obj.optString("checkType", "status_code")
            val tagsArr = obj.optJSONArray("tags")
            val category = tagsArr?.optString(0)?.takeIf { it.isNotBlank() } ?: "community"

            val presenceList = jsonArrayToList(obj.optJSONArray("presenseStrs"))
            val absenceList = jsonArrayToList(obj.optJSONArray("absenceStrs"))

            val mode = when (checkType) {
                "message" -> RuleCheckMode.MESSAGE
                "response_url" -> RuleCheckMode.RESPONSE_URL
                else -> RuleCheckMode.STATUS_CODE
            }

            result.add(
                UsernameSiteRule(
                    name = name,
                    category = category,
                    uriCheck = (urlProbe ?: url).replace("{username}", "{account}"),
                    uriPretty = if (urlProbe != null) url.replace("{username}", "{account}") else null,
                    checkMode = mode,
                    expectedCode = 200,
                    presenceStrings = presenceList,
                    missingCode = 404,
                    absenceStrings = absenceList
                )
            )
            if (result.size >= limit) break
        }
        return result
    }

    private fun jsonArrayToList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until array.length()) {
            array.optString(i).takeIf { it.isNotBlank() }?.let(list::add)
        }
        return list
    }
}
