package com.example.core.engine

import com.example.core.model.ConfidenceLevel
import com.example.core.model.DuplicateFinding
import com.example.core.model.FindingStatus
import com.example.core.model.NormalizedFinding
import java.util.Locale

data class DeduplicationOutcome(
    val uniqueFindings: List<NormalizedFinding>,
    val duplicates: List<DuplicateFinding>
)

object NormalizerAndDeduplicator {

    fun normalizeAndDeduplicate(findings: List<NormalizedFinding>): DeduplicationOutcome {
        val seenByCanonicalKey = LinkedHashMap<String, NormalizedFinding>()
        val nonFoundFindings = mutableListOf<NormalizedFinding>()
        val duplicates = mutableListOf<DuplicateFinding>()

        for (item in findings) {
            val normalizedItem = item.copy(
                sourceName = item.sourceName.trim(),
                url = item.url.trim(),
                category = item.category.trim().replaceFirstChar {
                    if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
                }
            )

            if (normalizedItem.status != FindingStatus.FOUND) {
                nonFoundFindings.add(normalizedItem)
                continue
            }

            val canonicalUrl = InputValidator.canonicalizeUrl(normalizedItem.url)
            val dedupKey = if (canonicalUrl.isNotBlank() && canonicalUrl.contains("://")) {
                canonicalUrl
            } else {
                "${normalizedItem.sourceName.lowercase(Locale.ROOT)}|${normalizedItem.category.lowercase(Locale.ROOT)}"
            }

            val existing = seenByCanonicalKey[dedupKey]
            if (existing == null) {
                seenByCanonicalKey[dedupKey] = normalizedItem
            } else {
                // Keep the higher-confidence finding as primary
                val (primary, secondary) = if (
                    confidenceRank(normalizedItem.confidenceLevel) > confidenceRank(existing.confidenceLevel)
                ) {
                    normalizedItem to existing
                } else {
                    existing to normalizedItem
                }

                seenByCanonicalKey[dedupKey] = primary.copy(
                    confidenceNote = buildCorroboratedNote(primary.confidenceNote, secondary.moduleName)
                )

                duplicates.add(
                    DuplicateFinding(
                        canonicalUrl = canonicalUrl,
                        sourceName = primary.sourceName,
                        primaryModuleName = primary.moduleName,
                        duplicateModuleName = secondary.moduleName,
                        originalUrl = secondary.url,
                        detectedAtEpochMs = secondary.retrievedAtEpochMs
                    )
                )
            }
        }

        val combined = seenByCanonicalKey.values.toList() + nonFoundFindings
        return DeduplicationOutcome(
            uniqueFindings = combined,
            duplicates = duplicates
        )
    }

    private fun confidenceRank(level: ConfidenceLevel): Int = when (level) {
        ConfidenceLevel.HIGH -> 4
        ConfidenceLevel.MEDIUM -> 3
        ConfidenceLevel.INFO -> 2
        ConfidenceLevel.LOW -> 1
    }

    private fun buildCorroboratedNote(existingNote: String, otherModule: String): String {
        val tag = "Corroborated by $otherModule"
        return if (existingNote.contains(tag)) existingNote else "$existingNote | $tag"
    }
}
