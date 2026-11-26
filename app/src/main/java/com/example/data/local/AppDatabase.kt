package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ScanTaskEntity::class,
        ScanFindingEntity::class,
        DuplicateResultEntity::class,
        ModuleExecutionEntity::class,
        ScanCacheEntity::class,
        ModuleRulesetEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun schsintDao(): SchsintDao

    companion object {
        fun build(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "schsint_osint.db"
            ).fallbackToDestructiveMigration(dropAllTables = true).build()
        }
    }
}
