package com.example.storage

enum class VaultZone(
  val folderName: String,
  val displayTitle: String,
  val purpose: String,
  val isIsolatedFromHost: Boolean = true,
) {
  APPLICATIONS("Applications", "Applications", "Verified packages staged for isolated execution"),
  PACKAGES("Packages", "Packages", "Raw imported APK, APKS, APKM, and XAPK archives"),
  CLONES("Clones", "Clones", "Independent secondary profile instance manifests"),
  VIRTUAL_SYSTEM("VirtualSystem", "Virtual System", "Managed profile runtime state & wrapped DEK keys"),
  VIRTUAL_ROOT("VirtualRoot", "Virtual Root", "Virtual SU policy rules & compatibility descriptors"),
  GOOGLE_SERVICES("GoogleServices", "Google Services", "GMS diagnostic snapshots & certificate checks"),
  SHARED_FILES("SharedFiles", "Shared Files", "Explicitly approved host-bridge transfer files", isIsolatedFromHost = false),
  BACKUPS("Backups", "Backups", "SHA-256 verified sandbox backup archives"),
  LOGS("Logs", "Logs", "Append-only security & Virtual SU audit logs"),
}

data class VaultZoneUsage(
  val zone: VaultZone,
  val absolutePath: String,
  val fileCount: Int,
  val totalBytes: Long,
)

data class VaultFileEntry(
  val name: String,
  val relativePath: String,
  val absolutePath: String,
  val sizeBytes: Long,
  val lastModified: Long,
  val isDirectory: Boolean,
  val zone: VaultZone,
)

data class HostFileEntry(
  val uriString: String,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
)

sealed interface HostAccessResult {
  data class Allowed(val treeUri: String?, val files: List<HostFileEntry>) : HostAccessResult
  data class Blocked(val reason: String) : HostAccessResult
}

data class DeletionReport(
  val filesUnlinked: Int,
  val bytesUnlinked: Long,
  val cryptographicKeysDestroyed: Int,
  val limitationNote: String =
    "Unlinks files and destroys associated AES-256 DEK keys. Physical erasure of prior flash NAND blocks cannot be guaranteed by unprivileged apps due to FTL wear-leveling.",
)
