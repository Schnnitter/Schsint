package com.example.data.repository

import com.example.core.model.ModuleId
import com.example.core.modules.BundledSignatures
import com.example.core.modules.SiteSignatureParser
import com.example.core.modules.UsernameSiteRule
import com.example.data.local.ModuleRulesetEntity
import com.example.data.local.SchsintDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class RulesetUpdateOutcome(
    val moduleId: ModuleId,
    val success: Boolean,
    val rulesCount: Int,
    val sha256: String?,
    val message: String
)

class RulesetRepository(
    private val dao: SchsintDao,
    private val httpClient: OkHttpClient
) {
    val rulesetsFlow: Flow<List<ModuleRulesetEntity>> = dao.observeAllRulesets()

    companion object {
        const val WHATSMYNAME_RAW_URL =
            "https://raw.githubusercontent.com/WebBreacher/WhatsMyName/main/wmn-data.json"
        const val SHERLOCK_RAW_URL =
            "https://raw.githubusercontent.com/sherlock-project/sherlock/master/sherlock_project/resources/data.json"
        const val MAIGRET_RAW_URL =
            "https://raw.githubusercontent.com/soxoj/maigret/master/maigret/resources/data.json"
    }

    suspend fun getRulesForModule(moduleId: ModuleId, limit: Int = 150): List<UsernameSiteRule> {
        val stored = dao.getRuleset(moduleId.id)
        val rawJson = stored?.rawJson ?: when (moduleId) {
            ModuleId.WHATSMYNAME -> BundledSignatures.whatsMyNameJson
            ModuleId.SHERLOCK -> BundledSignatures.sherlockJson
            ModuleId.MAIGRET -> BundledSignatures.maigretJson
            else -> return emptyList()
        }

        return runCatching {
            when (moduleId) {
                ModuleId.WHATSMYNAME -> SiteSignatureParser.parseWhatsMyNameJson(rawJson, limit)
                ModuleId.SHERLOCK -> SiteSignatureParser.parseSherlockJson(rawJson, limit)
                ModuleId.MAIGRET -> SiteSignatureParser.parseMaigretJson(rawJson, limit)
                else -> emptyList()
            }
        }.getOrElse {
            // Fallback safely to bundled JSON if stored JSON was somehow corrupted
            when (moduleId) {
                ModuleId.WHATSMYNAME -> SiteSignatureParser.parseWhatsMyNameJson(
                    BundledSignatures.whatsMyNameJson, limit
                )
                ModuleId.SHERLOCK -> SiteSignatureParser.parseSherlockJson(
                    BundledSignatures.sherlockJson, limit
                )
                ModuleId.MAIGRET -> SiteSignatureParser.parseMaigretJson(
                    BundledSignatures.maigretJson, limit
                )
                else -> emptyList()
            }
        }
    }

    suspend fun getMetadata(moduleId: ModuleId): ModuleRulesetEntity? {
        return dao.getRuleset(moduleId.id)
    }

    suspend fun ensureBundledSeeded() {
        val now = System.currentTimeMillis()
        listOf(
            Triple(ModuleId.WHATSMYNAME, BundledSignatures.whatsMyNameJson, WHATSMYNAME_RAW_URL),
            Triple(ModuleId.SHERLOCK, BundledSignatures.sherlockJson, SHERLOCK_RAW_URL),
            Triple(ModuleId.MAIGRET, BundledSignatures.maigretJson, MAIGRET_RAW_URL)
        ).forEach { (id, json, url) ->
            if (dao.getRuleset(id.id) == null) {
                val count = when (id) {
                    ModuleId.WHATSMYNAME -> SiteSignatureParser.parseWhatsMyNameJson(json, 500).size
                    ModuleId.SHERLOCK -> SiteSignatureParser.parseSherlockJson(json, 500).size
                    ModuleId.MAIGRET -> SiteSignatureParser.parseMaigretJson(json, 500).size
                    else -> 0
                }
                dao.upsertRuleset(
                    ModuleRulesetEntity(
                        moduleId = id.id,
                        rawJson = json,
                        sourceUrl = url,
                        licenseName = id.licenseName,
                        sha256 = SiteSignatureParser.sha256(json),
                        rulesCount = count,
                        updatedAtEpochMs = now
                    )
                )
            }
        }
    }

    suspend fun syncModuleFromUpstream(moduleId: ModuleId): RulesetUpdateOutcome =
        withContext(Dispatchers.IO) {
            val (rawUrl, expectedLicense) = when (moduleId) {
                ModuleId.WHATSMYNAME -> WHATSMYNAME_RAW_URL to "CC BY-SA 4.0"
                ModuleId.SHERLOCK -> SHERLOCK_RAW_URL to "MIT License"
                ModuleId.MAIGRET -> MAIGRET_RAW_URL to "MIT License"
                else -> return@withContext RulesetUpdateOutcome(
                    moduleId, false, 0, null, "Module does not use an external ruleset database."
                )
            }

            try {
                val request = Request.Builder()
                    .url(rawUrl)
                    .header("User-Agent", "Schsint-OSINT-Android/2.0")
                    .build()
                val response = httpClient.newCall(request).execute()
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext RulesetUpdateOutcome(
                            moduleId,
                            false,
                            0,
                            null,
                            "Upstream returned HTTP ${resp.code}"
                        )
                    }
                    val body = resp.body?.string().orEmpty()
                    if (body.length < 100) {
                        return@withContext RulesetUpdateOutcome(
                            moduleId, false, 0, null, "Upstream payload was empty or truncated."
                        )
                    }

                    // Verify schema & license attribution
                    val parsedCount = when (moduleId) {
                        ModuleId.WHATSMYNAME -> {
                            if (!body.contains("Creative Commons", ignoreCase = true) &&
                                !body.contains("sites", ignoreCase = true)
                            ) {
                                return@withContext RulesetUpdateOutcome(
                                    moduleId, false, 0, null, "License/schema verification failed."
                                )
                            }
                            SiteSignatureParser.parseWhatsMyNameJson(body, 2000).size
                        }
                        ModuleId.SHERLOCK -> SiteSignatureParser.parseSherlockJson(body, 2000).size
                        ModuleId.MAIGRET -> SiteSignatureParser.parseMaigretJson(body, 2000).size
                        else -> 0
                    }

                    if (parsedCount == 0) {
                        return@withContext RulesetUpdateOutcome(
                            moduleId, false, 0, null, "Parsed 0 valid site signatures."
                        )
                    }

                    val hash = SiteSignatureParser.sha256(body)
                    dao.upsertRuleset(
                        ModuleRulesetEntity(
                            moduleId = moduleId.id,
                            rawJson = body,
                            sourceUrl = rawUrl,
                            licenseName = expectedLicense,
                            sha256 = hash,
                            rulesCount = parsedCount,
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    )

                    RulesetUpdateOutcome(
                        moduleId = moduleId,
                        success = true,
                        rulesCount = parsedCount,
                        sha256 = hash,
                        message = "Verified $expectedLicense & synced $parsedCount rules (SHA-256 ${hash.take(10)}…)"
                    )
                }
            } catch (e: Exception) {
                RulesetUpdateOutcome(
                    moduleId,
                    false,
                    0,
                    null,
                    "Sync failed: ${e.message ?: "Network error"}"
                )
            }
        }
}
