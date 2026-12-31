package com.example.security

import com.example.core.crypto.KeystoreStatus
import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.db.AppSecurityPolicyEntity
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import com.example.core.repo.HorusCoreRepository
import com.example.storage.DeletionReport
import com.example.storage.HorusStorageManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SecurityCenterAuditor(
  private val coreRepository: HorusCoreRepository,
  private val storageManager: HorusStorageManager,
  private val keystoreCipher: KeystoreVaultCipher = KeystoreVaultCipher(),
) {
  fun inspectKeystore(): KeystoreStatus = keystoreCipher.inspectStatus()

  suspend fun updateAppPolicy(
    packageName: String,
    allowSharedFiles: Boolean,
    networkPolicyHint: String,
    blockBackgroundLaunch: Boolean,
  ) {
    val policy = AppSecurityPolicyEntity(
      packageName = packageName,
      allowSharedFiles = allowSharedFiles,
      networkPolicyHint = networkPolicyHint,
      blockBackgroundLaunch = blockBackgroundLaunch,
      updatedAt = System.currentTimeMillis(),
    )
    coreRepository.upsertAppPolicy(policy)
    storageManager.appendAuditLogLine(
      "SECURITY_POLICY pkg=$packageName sharedFiles=$allowSharedFiles net=$networkPolicyHint bgBlock=$blockBackgroundLaunch",
    )
    coreRepository.logSecurityEvent(
      category = SecurityCategory.FILE_GATE,
      severity = if (allowSharedFiles) SecuritySeverity.WARNING else SecuritySeverity.INFO,
      packageName = packageName,
      title = if (allowSharedFiles) {
        "Shared host resource warning for $packageName"
      } else {
        "Isolated file policy enforced for $packageName"
      },
      detail = if (allowSharedFiles) {
        "App marked eligible to access HORUS_SANDBOX/SharedFiles/ bridge. Review files placed in SharedFiles/."
      } else {
        "App restricted from SharedFiles/ bridge; network posture: $networkPolicyHint."
      },
    )
  }

  suspend fun securelyDeleteAppAndData(packageName: String): DeletionReport = withContext(Dispatchers.IO) {
    val app = coreRepository.getApp(packageName)
    var totalFiles = 0
    var totalBytes = 0L
    var keysDestroyed = 0

    app?.vaultPath?.let { path ->
      val dir = File(path)
      if (dir.exists()) {
        val report = storageManager.cryptographicDelete(dir, associatedKeyId = packageName)
        totalFiles += report.filesUnlinked
        totalBytes += report.bytesUnlinked
        keysDestroyed += report.cryptographicKeysDestroyed
      }
    }

    coreRepository.deleteAppRecord(packageName)
    coreRepository.logSecurityEvent(
      category = SecurityCategory.WIPE,
      severity = SecuritySeverity.INFO,
      packageName = packageName,
      title = "Cryptographically removed $packageName",
      detail = "Unlinked $totalFiles artifact(s) ($totalBytes bytes), destroyed $keysDestroyed DEK key(s), and purged Room inventory.",
    )
    DeletionReport(
      filesUnlinked = totalFiles,
      bytesUnlinked = totalBytes,
      cryptographicKeysDestroyed = keysDestroyed,
    )
  }
}
