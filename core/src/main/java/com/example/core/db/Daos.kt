package com.example.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SandboxAppDao {
  @Query("SELECT * FROM sandbox_apps ORDER BY updatedAt DESC")
  fun observeAllApps(): Flow<List<SandboxAppEntity>>

  @Query("SELECT * FROM sandbox_apps WHERE packageName = :packageName LIMIT 1")
  suspend fun getByPackage(packageName: String): SandboxAppEntity?

  @Query("SELECT * FROM sandbox_apps ORDER BY updatedAt DESC")
  suspend fun getAllSnapshot(): List<SandboxAppEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertApp(app: SandboxAppEntity)

  @Query("UPDATE sandbox_apps SET installState = :state, updatedAt = :updatedAt WHERE packageName = :packageName")
  suspend fun updateInstallState(packageName: String, state: String, updatedAt: Long)

  @Query("UPDATE sandbox_apps SET isCloned = :isCloned, updatedAt = :updatedAt WHERE packageName = :packageName")
  suspend fun updateCloneFlag(packageName: String, isCloned: Boolean, updatedAt: Long)

  @Query("DELETE FROM sandbox_apps WHERE packageName = :packageName")
  suspend fun deleteByPackage(packageName: String)
}

@Dao
interface SecurityEventDao {
  @Query("SELECT * FROM security_events ORDER BY timestamp DESC LIMIT 200")
  fun observeRecentEvents(): Flow<List<SecurityEventEntity>>

  @Query("SELECT * FROM security_events ORDER BY timestamp DESC")
  suspend fun getAllSnapshot(): List<SecurityEventEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertEvent(event: SecurityEventEntity)

  @Query("DELETE FROM security_events")
  suspend fun clearAll()
}

@Dao
interface VirtualRootDao {
  @Query("SELECT * FROM virtual_root_rules ORDER BY lastRequestedAt DESC")
  fun observeRules(): Flow<List<VirtualRootRuleEntity>>

  @Query("SELECT * FROM virtual_root_rules WHERE packageName = :packageName LIMIT 1")
  suspend fun getRule(packageName: String): VirtualRootRuleEntity?

  @Query("SELECT * FROM virtual_root_rules")
  suspend fun getAllSnapshot(): List<VirtualRootRuleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRule(rule: VirtualRootRuleEntity)

  @Query("DELETE FROM virtual_root_rules WHERE packageName = :packageName")
  suspend fun deleteRule(packageName: String)
}

@Dao
interface AppPolicyDao {
  @Query("SELECT * FROM app_security_policies ORDER BY updatedAt DESC")
  fun observePolicies(): Flow<List<AppSecurityPolicyEntity>>

  @Query("SELECT * FROM app_security_policies WHERE packageName = :packageName LIMIT 1")
  suspend fun getPolicy(packageName: String): AppSecurityPolicyEntity?

  @Query("SELECT * FROM app_security_policies")
  suspend fun getAllSnapshot(): List<AppSecurityPolicyEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPolicy(policy: AppSecurityPolicyEntity)

  @Query("DELETE FROM app_security_policies WHERE packageName = :packageName")
  suspend fun deletePolicy(packageName: String)
}

@Dao
interface BackupDao {
  @Query("SELECT * FROM backup_records ORDER BY createdAt DESC")
  fun observeBackups(): Flow<List<BackupRecordEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertBackup(record: BackupRecordEntity)

  @Query("DELETE FROM backup_records WHERE id = :id")
  suspend fun deleteById(id: Long)
}
