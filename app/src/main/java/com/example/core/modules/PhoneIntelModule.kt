package com.example.core.modules

import com.example.core.model.ConfidenceLevel
import com.example.core.model.FindingStatus
import com.example.core.model.ModuleExecutionSummary
import com.example.core.model.ModuleHealthStatus
import com.example.core.model.ModuleId
import com.example.core.model.NormalizedFinding
import com.example.core.model.TargetType
import java.util.UUID

/**
 * Passive ITU-T E.164 public numbering-plan & format analyzer.
 * Performs no intrusive lookups and requests no device telephony permissions.
 */
class PhoneIntelModule : OsintModule {
    override val id: ModuleId = ModuleId.PHONE_INTEL
    override val description: String =
        "Analyzes ITU-T E.164 international dialing prefix, region metadata, and formatting."
    override val supportedTargets: Set<TargetType> = setOf(TargetType.PHONE)

    private val countryPrefixes = listOf(
        "1" to "North America (NANP: US / Canada)",
        "7" to "Russia / Kazakhstan (+7)",
        "20" to "Egypt (+20)",
        "27" to "South Africa (+27)",
        "30" to "Greece (+30)",
        "31" to "Netherlands (+31)",
        "32" to "Belgium (+32)",
        "33" to "France (+33)",
        "34" to "Spain (+34)",
        "36" to "Hungary (+36)",
        "39" to "Italy (+39)",
        "40" to "Romania (+40)",
        "41" to "Switzerland (+41)",
        "43" to "Austria (+43)",
        "44" to "United Kingdom (+44)",
        "45" to "Denmark (+45)",
        "46" to "Sweden (+46)",
        "47" to "Norway (+47)",
        "48" to "Poland (+48)",
        "49" to "Germany (+49)",
        "52" to "Mexico (+52)",
        "55" to "Brazil (+55)",
        "61" to "Australia (+61)",
        "62" to "Indonesia (+62)",
        "65" to "Singapore (+65)",
        "81" to "Japan (+81)",
        "82" to "South Korea (+82)",
        "86" to "China (+86)",
        "90" to "Turkey (+90)",
        "91" to "India (+91)",
        "351" to "Portugal (+351)",
        "353" to "Ireland (+353)",
        "358" to "Finland (+358)",
        "375" to "Belarus (+375)",
        "380" to "Ukraine (+380)",
        "971" to "UAE (+971)",
        "972" to "Israel (+972)"
    ).sortedByDescending { it.first.length }

    override suspend fun estimateSourceCount(context: ScanContext): Int = 1

    override suspend fun checkHealth(): ModuleHealthStatus = ModuleHealthStatus(
        moduleId = id,
        displayName = displayName,
        category = id.category,
        licenseName = id.licenseName,
        sourceRepoUrl = id.sourceRepoUrl,
        isAvailable = true,
        latencyMs = 1L,
        rulesCount = countryPrefixes.size,
        lastUpdatedEpochMs = System.currentTimeMillis(),
        statusMessage = "On-device E.164 numbering-plan analyzer ready"
    )

    override suspend fun execute(
        context: ScanContext,
        onItemProcessed: suspend (NormalizedFinding?, String) -> Unit
    ): ModuleExecutionResult {
        val start = System.currentTimeMillis()
        val digits = context.target.removePrefix("+")
        val matched = countryPrefixes.firstOrNull { (prefix, _) -> digits.startsWith(prefix) }
        val regionLabel = matched?.second ?: "International E.164 Prefix (+${digits.take(3)})"
        val nationalPart = if (matched != null) digits.removePrefix(matched.first) else digits

        val finding = NormalizedFinding(
            id = UUID.randomUUID().toString(),
            sourceName = "ITU-T E.164 Numbering Plan",
            category = "Telecom Metadata",
            url = "https://www.osintscan.app",
            moduleId = id,
            moduleName = displayName,
            status = FindingStatus.FOUND,
            retrievedAtEpochMs = System.currentTimeMillis(),
            latencyMs = System.currentTimeMillis() - start,
            confidenceLevel = ConfidenceLevel.INFO,
            confidenceNote = "Public ITU-T E.164 structural metadata only (no subscriber lookup performed)",
            summary = "E.164: +$digits | Region: $regionLabel | Subscriber digits: ${nationalPart.length}",
            httpStatus = null
        )
        onItemProcessed(finding, "Phone E.164: $regionLabel")

        return ModuleExecutionResult(
            summary = ModuleExecutionSummary(
                moduleId = id,
                moduleName = displayName,
                status = FindingStatus.FOUND,
                sourcesChecked = 1,
                matchesFound = 1,
                errorsCount = 0,
                durationMs = System.currentTimeMillis() - start
            ),
            findings = listOf(finding)
        )
    }
}
