package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "scan_tasks")
data class ScanTaskEntity(
    @PrimaryKey val scanId: String,
    val target: String,
    val targetType: String,
    val status: String,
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

@Entity(
    tableName = "scan_findings",
    foreignKeys = [
        ForeignKey(
            entity = ScanTaskEntity::class,
            parentColumns = ["scanId"],
            childColumns = ["scanId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("scanId")]
)
data class ScanFindingEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val scanId: String,
    val findingId: String,
    val sourceName: String,
    val category: String,
    val url: String,
    val moduleId: String,
    val moduleName: String,
    val status: String,
    val retrievedAtEpochMs: Long,
    val latencyMs: Long,
    val confidenceLevel: String,
    val confidenceNote: String,
    val summary: String,
    val httpStatus: Int?
)

@Entity(
    tableName = "duplicate_results",
    foreignKeys = [
        ForeignKey(
            entity = ScanTaskEntity::class,
            parentColumns = ["scanId"],
            childColumns = ["scanId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("scanId")]
)
data class DuplicateResultEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val scanId: String,
    val canonicalUrl: String,
    val sourceName: String,
    val primaryModuleName: String,
    val duplicateModuleName: String,
    val originalUrl: String,
    val detectedAtEpochMs: Long
)

@Entity(
    tableName = "module_executions",
    foreignKeys = [
        ForeignKey(
            entity = ScanTaskEntity::class,
            parentColumns = ["scanId"],
            childColumns = ["scanId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("scanId")]
)
data class ModuleExecutionEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val scanId: String,
    val moduleId: String,
    val moduleName: String,
    val status: String,
    val sourcesChecked: Int,
    val matchesFound: Int,
    val errorsCount: Int,
    val durationMs: Long,
    val errorMessage: String?,
    val licenseName: String,
    val sourceRepoUrl: String
)

@Entity(tableName = "scan_cache")
data class ScanCacheEntity(
    @PrimaryKey val cacheKey: String,
    val target: String,
    val targetType: String,
    val scanId: String,
    val cachedAtEpochMs: Long
)

@Entity(tableName = "module_rulesets")
data class ModuleRulesetEntity(
    @PrimaryKey val moduleId: String,
    val rawJson: String,
    val sourceUrl: String,
    val licenseName: String,
    val sha256: String,
    val rulesCount: Int,
    val updatedAtEpochMs: Long
)
