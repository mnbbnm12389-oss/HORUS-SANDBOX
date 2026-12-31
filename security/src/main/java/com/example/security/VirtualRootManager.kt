package com.example.security

import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.db.VirtualRootRuleEntity
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import com.example.core.model.VirtualRootPolicy
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import com.example.storage.HorusStorageManager
import com.example.storage.VaultZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface VirtualSuDecision {
  data class Granted(val virtualUid: Int, val scope: String, val command: String) : VirtualSuDecision
  data class Denied(val reason: String, val command: String) : VirtualSuDecision
  data class PromptRequired(val packageName: String, val command: String) : VirtualSuDecision
}

data class VirtualRootCapabilityItem(
  val capability: String,
  val supported: Boolean,
  val detail: String,
)

class VirtualRootManager(
  private val preferences: HorusPreferencesRepository,
  private val coreRepository: HorusCoreRepository,
  private val storageManager: HorusStorageManager,
) {
  val capabilityMatrix: List<VirtualRootCapabilityItem> = listOf(
    VirtualRootCapabilityItem(
      capability = "Local Virtual SU Policy Registry",
      supported = true,
      detail = "Enforces Allow / Deny / Prompt rules and writes hash-chained audit records inside HORUS_SANDBOX/VirtualRoot/.",
    ),
    VirtualRootCapabilityItem(
      capability = "Virtual Environment Policy Metadata",
      supported = true,
      detail = "Evaluates virtual capability tokens for sandbox-aware tools without modifying host Android OS.",
    ),
    VirtualRootCapabilityItem(
      capability = "Host Kernel Root / Magisk Modules",
      supported = false,
      detail = "Unsupported on non-rooted Android devices. Horus never modifies host /system, boot, or kernel SELinux policy.",
    ),
    VirtualRootCapabilityItem(
      capability = "Systemless Host Partition Mounts",
      supported = false,
      detail = "Requires unlocked bootloader and kernel privileges; blocked by Android security model.",
    ),
  )

  suspend fun setMasterEnabled(enabled: Boolean) {
    preferences.setVirtualRootMasterEnabled(enabled)
    syncRegistrySnapshotToVault()
    appendImmutableAuditRecord("MASTER_SWITCH", null, "masterEnabled=$enabled")
    storageManager.appendAuditLogLine("VIRTUAL_ROOT_MASTER enabled=$enabled")
    coreRepository.logSecurityEvent(
      category = SecurityCategory.VIRTUAL_ROOT,
      severity = if (enabled) SecuritySeverity.WARNING else SecuritySeverity.INFO,
      packageName = null,
      title = if (enabled) "Local Virtual SU policy engine enabled" else "Local Virtual SU policy engine disabled",
      detail = if (enabled) {
        "Local Virtual SU policy evaluation active for sandbox-registered tools (host OS remains unrooted)."
      } else {
        "All Virtual SU elevation requests are strictly denied."
      },
    )
  }

  suspend fun setAppPolicy(
    packageName: String,
    appName: String,
    policy: VirtualRootPolicy,
  ) {
    val existing = coreRepository.getVirtualRootRule(packageName)
    val updated = VirtualRootRuleEntity(
      packageName = packageName,
      appName = appName,
      policy = policy.name,
      grantedCount = existing?.grantedCount ?: 0,
      deniedCount = existing?.deniedCount ?: 0,
      lastRequestedAt = System.currentTimeMillis(),
    )
    coreRepository.upsertVirtualRootRule(updated)
    syncRegistrySnapshotToVault()
    appendImmutableAuditRecord("POLICY_UPDATE", packageName, "policy=${policy.name}")
    storageManager.appendAuditLogLine("VIRTUAL_ROOT_POLICY pkg=$packageName policy=${policy.name}")
    coreRepository.logSecurityEvent(
      category = SecurityCategory.VIRTUAL_ROOT,
      severity = if (policy == VirtualRootPolicy.ALLOW) SecuritySeverity.WARNING else SecuritySeverity.INFO,
      packageName = packageName,
      title = "Virtual SU policy set to ${policy.label}",
      detail = "$appName ($packageName) local policy updated in HORUS_SANDBOX/VirtualRoot/.",
    )
  }

  suspend fun evaluateVirtualSuRequest(
    packageName: String,
    appName: String,
    command: String,
  ): VirtualSuDecision {
    val settings = preferences.getSettingsSnapshot()
    val existing = coreRepository.getVirtualRootRule(packageName) ?: VirtualRootRuleEntity(
      packageName = packageName,
      appName = appName,
      policy = VirtualRootPolicy.DENY.name,
      grantedCount = 0,
      deniedCount = 0,
      lastRequestedAt = System.currentTimeMillis(),
    )
    val now = System.currentTimeMillis()

    if (!settings.virtualRootMasterEnabled) {
      coreRepository.upsertVirtualRootRule(
        existing.copy(deniedCount = existing.deniedCount + 1, lastRequestedAt = now),
      )
      appendImmutableAuditRecord("SU_DENIED_MASTER_OFF", packageName, command)
      coreRepository.logSecurityEvent(
        category = SecurityCategory.VIRTUAL_ROOT,
        severity = SecuritySeverity.WARNING,
        packageName = packageName,
        title = "Virtual SU denied (Master OFF)",
        detail = "Blocked '$command' for $packageName because Virtual Root policy engine is disabled.",
      )
      return VirtualSuDecision.Denied(
        reason = "Horus Virtual Root master switch is disabled.",
        command = command,
      )
    }

    val policy = runCatching { VirtualRootPolicy.valueOf(existing.policy) }.getOrDefault(VirtualRootPolicy.DENY)
    return when (policy) {
      VirtualRootPolicy.ALLOW -> {
        coreRepository.upsertVirtualRootRule(
          existing.copy(grantedCount = existing.grantedCount + 1, lastRequestedAt = now),
        )
        syncRegistrySnapshotToVault()
        appendImmutableAuditRecord("SU_GRANTED", packageName, command)
        storageManager.appendAuditLogLine("VIRTUAL_SU_GRANT pkg=$packageName cmd=$command")
        coreRepository.logSecurityEvent(
          category = SecurityCategory.VIRTUAL_ROOT,
          severity = SecuritySeverity.INFO,
          packageName = packageName,
          title = "Virtual SU policy granted (Local Registry)",
          detail = "Allowed virtual policy command '$command' for $packageName (local virtual policy UID 0; host OS unrooted).",
        )
        VirtualSuDecision.Granted(
          virtualUid = 0,
          scope = "HORUS_LOCAL_VIRTUAL_SU_POLICY",
          command = command,
        )
      }
      VirtualRootPolicy.PROMPT -> {
        coreRepository.upsertVirtualRootRule(existing.copy(lastRequestedAt = now))
        appendImmutableAuditRecord("SU_PROMPT", packageName, command)
        coreRepository.logSecurityEvent(
          category = SecurityCategory.VIRTUAL_ROOT,
          severity = SecuritySeverity.WARNING,
          packageName = packageName,
          title = "Virtual SU prompt required",
          detail = "$packageName requested '$command'; awaiting explicit user confirmation.",
        )
        VirtualSuDecision.PromptRequired(packageName = packageName, command = command)
      }
      VirtualRootPolicy.DENY -> {
        coreRepository.upsertVirtualRootRule(
          existing.copy(deniedCount = existing.deniedCount + 1, lastRequestedAt = now),
        )
        appendImmutableAuditRecord("SU_DENIED_RULE", packageName, command)
        storageManager.appendAuditLogLine("VIRTUAL_SU_DENY pkg=$packageName cmd=$command")
        coreRepository.logSecurityEvent(
          category = SecurityCategory.VIRTUAL_ROOT,
          severity = SecuritySeverity.WARNING,
          packageName = packageName,
          title = "Virtual SU denied by app rule",
          detail = "Blocked '$command' for $packageName per DENY rule.",
        )
        VirtualSuDecision.Denied(
          reason = "Per-app Virtual SU policy for $packageName is set to DENY.",
          command = command,
        )
      }
    }
  }

  suspend fun verifyAuditChainIntegrity(): Boolean = withContext(Dispatchers.IO) {
    val logFile = storageManager.resolveSafeZoneFile(VaultZone.VIRTUAL_ROOT, "virtual_su_audit.jsonl")
    if (!logFile.exists()) return@withContext true
    var expectedPrev = "GENESIS"
    val lines = logFile.readLines().filter { it.isNotBlank() }
    for (line in lines) {
      val obj = runCatching { JSONObject(line) }.getOrNull() ?: return@withContext false
      if (obj.optString("prevHash") != expectedPrev) return@withContext false
      val entryHash = obj.optString("entryHash")
      val payload = "${obj.optLong("timestamp")}|${obj.optString("action")}|${obj.optString("packageName")}|${obj.optString("detail")}|$expectedPrev"
      val computed = KeystoreVaultCipher.sha256Hex(payload.toByteArray(Charsets.UTF_8))
      if (computed != entryHash) return@withContext false
      expectedPrev = entryHash
    }
    true
  }

  private suspend fun appendImmutableAuditRecord(
    action: String,
    packageName: String?,
    detail: String,
  ) = withContext(Dispatchers.IO) {
    val logFile = storageManager.resolveSafeZoneFile(VaultZone.VIRTUAL_ROOT, "virtual_su_audit.jsonl")
    val prevHash = if (logFile.exists()) {
      logFile.readLines().lastOrNull { it.isNotBlank() }?.let { lastLine ->
        runCatching { JSONObject(lastLine).optString("entryHash", "GENESIS") }.getOrDefault("GENESIS")
      } ?: "GENESIS"
    } else {
      "GENESIS"
    }
    val ts = System.currentTimeMillis()
    val pkg = packageName ?: "-"
    val payload = "$ts|$action|$pkg|$detail|$prevHash"
    val entryHash = KeystoreVaultCipher.sha256Hex(payload.toByteArray(Charsets.UTF_8))
    val entry = JSONObject().apply {
      put("timestamp", ts)
      put("action", action)
      put("packageName", pkg)
      put("detail", detail)
      put("prevHash", prevHash)
      put("entryHash", entryHash)
    }
    logFile.appendText(entry.toString() + "\n")
  }

  private suspend fun syncRegistrySnapshotToVault() = withContext(Dispatchers.IO) {
    val rules = coreRepository.getVirtualRootRulesSnapshot()
    val settings = preferences.getSettingsSnapshot()
    val file = storageManager.resolveSafeZoneFile(VaultZone.VIRTUAL_ROOT, "su_policy_registry.json")
    val json = JSONObject().apply {
      put("masterEnabled", settings.virtualRootMasterEnabled)
      put("policyScope", "LOCAL_VIRTUAL_PERMISSION_REGISTRY")
      put("hostRootClaimed", false)
      put("updatedAt", System.currentTimeMillis())
      put("rules", JSONArray().apply {
        rules.forEach { r ->
          put(JSONObject().apply {
            put("packageName", r.packageName)
            put("appName", r.appName)
            put("policy", r.policy)
            put("grantedCount", r.grantedCount)
            put("deniedCount", r.deniedCount)
          })
        }
      })
    }
    file.writeText(json.toString(2))
  }
}
