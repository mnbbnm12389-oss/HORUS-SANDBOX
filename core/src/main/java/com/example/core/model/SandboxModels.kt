package com.example.core.model

enum class PackageFormat(val extension: String, val label: String) {
  APK("apk", "Standard APK"),
  APKS("apks", "Split APK Set (APKS)"),
  APKM("apkm", "APKMirror Bundle (APKM)"),
  XAPK("xapk", "Extended Bundle (XAPK)"),
}

enum class SandboxInstallState(val label: String) {
  STAGED("Staged in Vault"),
  PENDING_INSTALL("Pending Profile Install"),
  WORK_PROFILE_INSTALLED("Installed in Work Profile"),
  SUSPENDED("Suspended in Profile"),
  UNINSTALLED("Removed"),
}

enum class SignatureTrustStatus(val label: String) {
  VERIFIED_SIGNER("Cryptographic Signature Valid"),
  MISMATCHED_SPLIT_SIGNATURES("Mismatched Split Signatures"),
  UNSIGNED_OR_INVALID("Unsigned or Invalid Signature"),
  TAMPERED("Corrupted or Tampered Package"),
}

enum class SecuritySeverity {
  INFO,
  WARNING,
  CRITICAL,
}

enum class SecurityCategory {
  IMPORT,
  SIGNATURE,
  FILE_GATE,
  VIRTUAL_ROOT,
  PROFILE,
  WIPE,
  GMS,
  BACKUP,
  HOST_LAUNCH,
  DESKTOP,
}

enum class VirtualRootPolicy(val label: String) {
  ALLOW("Allow"),
  DENY("Deny"),
  PROMPT("Prompt"),
}

data class SandboxSettingsState(
  val hostFileAccessEnabled: Boolean = false,
  val virtualRootMasterEnabled: Boolean = false,
  val requireTrustedSignatureForInstall: Boolean = true,
  val cryptographicDeletionEnabled: Boolean = true,
  val autoAuditOnImport: Boolean = true,
  val allowWorkProfileCrossShare: Boolean = false,
)
