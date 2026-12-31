package com.example.core.repo

import com.example.core.db.AppPolicyDao
import com.example.core.db.AppSecurityPolicyEntity
import com.example.core.db.BackupDao
import com.example.core.db.BackupRecordEntity
import com.example.core.db.HorusDatabase
import com.example.core.db.SandboxAppDao
import com.example.core.db.SandboxAppEntity
import com.example.core.db.SecurityEventDao
import com.example.core.db.SecurityEventEntity
import com.example.core.db.VirtualRootDao
import com.example.core.db.VirtualRootRuleEntity
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import kotlinx.coroutines.flow.Flow

class HorusCoreRepository(private val db: HorusDatabase) {
  private val appDao: SandboxAppDao = db.sandboxAppDao()
  private val eventDao: SecurityEventDao = db.securityEventDao()
  private val rootDao: VirtualRootDao = db.virtualRootDao()
  private val policyDao: AppPolicyDao = db.appPolicyDao()
  private val backupDao: BackupDao = db.backupDao()

  val appsFlow: Flow<List<SandboxAppEntity>> = appDao.observeAllApps()
  val eventsFlow: Flow<List<SecurityEventEntity>> = eventDao.observeRecentEvents()
  val rootRulesFlow: Flow<List<VirtualRootRuleEntity>> = rootDao.observeRules()
  val appPoliciesFlow: Flow<List<AppSecurityPolicyEntity>> = policyDao.observePolicies()
  val backupsFlow: Flow<List<BackupRecordEntity>> = backupDao.observeBackups()

  suspend fun upsertApp(app: SandboxAppEntity) = appDao.upsertApp(app)

  suspend fun getApp(packageName: String): SandboxAppEntity? = appDao.getByPackage(packageName)

  suspend fun getAppsSnapshot(): List<SandboxAppEntity> = appDao.getAllSnapshot()

  suspend fun updateInstallState(packageName: String, state: String) {
    appDao.updateInstallState(packageName, state, System.currentTimeMillis())
  }

  suspend fun updateCloneFlag(packageName: String, isCloned: Boolean) {
    appDao.updateCloneFlag(packageName, isCloned, System.currentTimeMillis())
  }

  suspend fun deleteAppRecord(packageName: String) {
    appDao.deleteByPackage(packageName)
    policyDao.deletePolicy(packageName)
    rootDao.deleteRule(packageName)
  }

  suspend fun logSecurityEvent(
    category: SecurityCategory,
    severity: SecuritySeverity,
    packageName: String?,
    title: String,
    detail: String,
  ) {
    eventDao.insertEvent(
      SecurityEventEntity(
        timestamp = System.currentTimeMillis(),
        category = category.name,
        severity = severity.name,
        packageName = packageName,
        title = title,
        detail = detail,
      ),
    )
  }

  suspend fun getEventsSnapshot(): List<SecurityEventEntity> = eventDao.getAllSnapshot()

  suspend fun clearEvents() = eventDao.clearAll()

  suspend fun upsertVirtualRootRule(rule: VirtualRootRuleEntity) = rootDao.upsertRule(rule)

  suspend fun getVirtualRootRule(packageName: String): VirtualRootRuleEntity? = rootDao.getRule(packageName)

  suspend fun getVirtualRootRulesSnapshot(): List<VirtualRootRuleEntity> = rootDao.getAllSnapshot()

  suspend fun upsertAppPolicy(policy: AppSecurityPolicyEntity) = policyDao.upsertPolicy(policy)

  suspend fun getAppPolicy(packageName: String): AppSecurityPolicyEntity? = policyDao.getPolicy(packageName)

  suspend fun getAppPoliciesSnapshot(): List<AppSecurityPolicyEntity> = policyDao.getAllSnapshot()

  suspend fun insertBackupRecord(record: BackupRecordEntity) = backupDao.insertBackup(record)

  suspend fun deleteBackupRecord(id: Long) = backupDao.deleteById(id)
}
