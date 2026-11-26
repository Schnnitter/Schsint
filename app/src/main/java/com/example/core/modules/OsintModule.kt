package com.example.core.modules

import com.example.core.model.AppSettings
import com.example.core.model.ModuleExecutionSummary
import com.example.core.model.ModuleHealthStatus
import com.example.core.model.ModuleId
import com.example.core.model.NormalizedFinding
import com.example.core.model.TargetType

data class ScanContext(
    val target: String,
    val targetType: TargetType,
    val settings: AppSettings,
    val maxSourcesBudget: Int
)

data class ModuleExecutionResult(
    val summary: ModuleExecutionSummary,
    val findings: List<NormalizedFinding>
)

interface OsintModule {
    val id: ModuleId
    val displayName: String get() = id.displayName
    val description: String
    val supportedTargets: Set<TargetType>

    fun supports(targetType: TargetType): Boolean = targetType in supportedTargets

    suspend fun estimateSourceCount(context: ScanContext): Int

    suspend fun checkHealth(): ModuleHealthStatus

    suspend fun execute(
        context: ScanContext,
        onItemProcessed: suspend (NormalizedFinding?, String) -> Unit
    ): ModuleExecutionResult
}
