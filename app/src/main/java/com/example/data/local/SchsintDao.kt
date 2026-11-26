package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SchsintDao {

    @Query("SELECT * FROM scan_tasks ORDER BY startedAtEpochMs DESC")
    fun observeAllScanTasks(): Flow<List<ScanTaskEntity>>

    @Query("SELECT * FROM scan_tasks WHERE scanId = :scanId LIMIT 1")
    fun observeScanTask(scanId: String): Flow<ScanTaskEntity?>

    @Query("SELECT * FROM scan_tasks WHERE scanId = :scanId LIMIT 1")
    suspend fun getScanTask(scanId: String): ScanTaskEntity?

    @Query("SELECT * FROM scan_findings WHERE scanId = :scanId")
    fun observeFindingsForScan(scanId: String): Flow<List<ScanFindingEntity>>

    @Query("SELECT * FROM scan_findings WHERE scanId = :scanId")
    suspend fun getFindingsForScan(scanId: String): List<ScanFindingEntity>

    @Query("SELECT * FROM duplicate_results WHERE scanId = :scanId")
    fun observeDuplicatesForScan(scanId: String): Flow<List<DuplicateResultEntity>>

    @Query("SELECT * FROM duplicate_results WHERE scanId = :scanId")
    suspend fun getDuplicatesForScan(scanId: String): List<DuplicateResultEntity>

    @Query("SELECT * FROM module_executions WHERE scanId = :scanId")
    fun observeModuleExecutionsForScan(scanId: String): Flow<List<ModuleExecutionEntity>>

    @Query("SELECT * FROM module_executions WHERE scanId = :scanId")
    suspend fun getModuleExecutionsForScan(scanId: String): List<ModuleExecutionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScanTask(task: ScanTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFindings(findings: List<ScanFindingEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDuplicates(duplicates: List<DuplicateResultEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertModuleExecutions(executions: List<ModuleExecutionEntity>)

    @Transaction
    suspend fun saveFullScanReport(
        task: ScanTaskEntity,
        findings: List<ScanFindingEntity>,
        duplicates: List<DuplicateResultEntity>,
        executions: List<ModuleExecutionEntity>
    ) {
        insertScanTask(task)
        if (findings.isNotEmpty()) insertFindings(findings)
        if (duplicates.isNotEmpty()) insertDuplicates(duplicates)
        if (executions.isNotEmpty()) insertModuleExecutions(executions)
    }

    @Query("UPDATE scan_tasks SET reportVersion = :newVersion WHERE scanId = :scanId")
    suspend fun updateReportVersion(scanId: String, newVersion: String)

    @Query("DELETE FROM scan_tasks WHERE scanId = :scanId")
    suspend fun deleteScanById(scanId: String)

    @Query("DELETE FROM scan_cache WHERE scanId = :scanId")
    suspend fun deleteCacheByScanId(scanId: String)

    @Query("DELETE FROM scan_tasks")
    suspend fun deleteAllScans()

    @Query("SELECT * FROM scan_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getCacheEntry(cacheKey: String): ScanCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCacheEntry(entry: ScanCacheEntity)

    @Query("DELETE FROM scan_cache")
    suspend fun clearAllCache()

    @Query("SELECT COUNT(*) FROM scan_cache")
    fun observeCacheCount(): Flow<Int>

    @Query("SELECT * FROM module_rulesets")
    fun observeAllRulesets(): Flow<List<ModuleRulesetEntity>>

    @Query("SELECT * FROM module_rulesets WHERE moduleId = :moduleId LIMIT 1")
    suspend fun getRuleset(moduleId: String): ModuleRulesetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRuleset(ruleset: ModuleRulesetEntity)
}
