package com.example.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    SandboxAppEntity::class,
    SecurityEventEntity::class,
    VirtualRootRuleEntity::class,
    AppSecurityPolicyEntity::class,
    BackupRecordEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class HorusDatabase : RoomDatabase() {
  abstract fun sandboxAppDao(): SandboxAppDao
  abstract fun securityEventDao(): SecurityEventDao
  abstract fun virtualRootDao(): VirtualRootDao
  abstract fun appPolicyDao(): AppPolicyDao
  abstract fun backupDao(): BackupDao

  companion object {
    @Volatile private var instance: HorusDatabase? = null

    fun getInstance(context: Context): HorusDatabase {
      return instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          HorusDatabase::class.java,
          "horus_sandbox.db",
        ).build().also { instance = it }
      }
    }

    fun createInMemory(context: Context): HorusDatabase {
      return Room.inMemoryDatabaseBuilder(
        context.applicationContext,
        HorusDatabase::class.java,
      ).allowMainThreadQueries().build()
    }
  }
}
