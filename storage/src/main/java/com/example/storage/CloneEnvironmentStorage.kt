package com.example.storage

import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.model.CloneEnvironmentPaths
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Manages strictly isolated per-clone directory compartments inside:
 *   HORUS_SANDBOX/Applications/[PackageName]/
 *     ├── APK/
 *     ├── Data/
 *     ├── Cache/
 *     ├── OBB/
 *     ├── NativeLibraries/
 *     ├── Configuration/
 *     └── Logs/
 *
 * Guarantees:
 * - Strict canonical-path boundary checks (prevents path traversal and cross-clone access).
 * - Independent per-clone AES-256 DEK key material for encrypted clone data blobs.
 * - Safe rollback cleanup of incomplete clone environments without affecting host apps or other clones.
 * - Redacted lifecycle/crash logging inside Logs/.
 */
class CloneEnvironmentStorage(
  private val storageManager: HorusStorageManager,
  private val keystoreCipher: KeystoreVaultCipher = KeystoreVaultCipher(),
) {
  companion object {
    val SUBFOLDERS = listOf(
      "APK",
      "Data",
      "Cache",
      "OBB",
      "NativeLibraries",
      "Configuration",
      "Logs",
    )

    private val SAFE_PKG_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
  }

  private fun sanitizePackageSegment(packageName: String): String {
    require(SAFE_PKG_REGEX.matches(packageName)) {
      "Invalid clone package identifier: $packageName"
    }
    return packageName
  }

  private val applicationsRoot: File
    get() = storageManager.zoneDir(VaultZone.APPLICATIONS).apply { if (!exists()) mkdirs() }

  fun cloneRoot(packageName: String): File {
    val safePkg = sanitizePackageSegment(packageName)
    val candidate = File(applicationsRoot, safePkg)
    val rootCanonical = applicationsRoot.canonicalFile
    val targetCanonical = candidate.canonicalFile
    val prefix = rootCanonical.path.let { if (it.endsWith(File.separator)) it else "$it${File.separator}" }
    require(targetCanonical.path.startsWith(prefix)) {
      "Path traversal blocked outside HORUS_SANDBOX/Applications/"
    }
    return candidate
  }

  fun createOrGetEnvironment(packageName: String): CloneEnvironmentPaths {
    val root = cloneRoot(packageName).apply { mkdirs() }
    val apk = File(root, "APK").apply { mkdirs() }
    val data = File(root, "Data").apply { mkdirs() }
    val cache = File(root, "Cache").apply { mkdirs() }
    val obb = File(root, "OBB").apply { mkdirs() }
    val nativeLibs = File(root, "NativeLibraries").apply { mkdirs() }
    val config = File(root, "Configuration").apply { mkdirs() }
    val logs = File(root, "Logs").apply { mkdirs() }

    return CloneEnvironmentPaths(
      packageName = packageName,
      rootPath = root.absolutePath,
      apkDirPath = apk.absolutePath,
      dataDirPath = data.absolutePath,
      cacheDirPath = cache.absolutePath,
      obbDirPath = obb.absolutePath,
      nativeLibsDirPath = nativeLibs.absolutePath,
      configDirPath = config.absolutePath,
      logsDirPath = logs.absolutePath,
    )
  }

  fun hasCompleteStructure(packageName: String): Boolean {
    val root = runCatching { cloneRoot(packageName) }.getOrNull() ?: return false
    if (!root.exists() || !root.isDirectory) return false
    return SUBFOLDERS.all { File(root, it).isDirectory }
  }

  /**
   * Resolves a relative path strictly inside a single clone's subfolder.
   * Blocks traversal attempts like "../other.pkg/Data/secret.db".
   */
  fun resolveSafeCloneFile(packageName: String, subfolder: String, relativeName: String): File {
    require(subfolder in SUBFOLDERS) { "Unsupported clone compartment: $subfolder" }
    val env = createOrGetEnvironment(packageName)
    val baseDir = File(env.rootPath, subfolder).canonicalFile
    val normalizedRel = ZipSecurityGuards.validateSafeEntryName(relativeName)
    val target = File(baseDir, normalizedRel).canonicalFile
    val basePrefix = baseDir.path.let { if (it.endsWith(File.separator)) it else "$it${File.separator}" }
    require(target.path.startsWith(basePrefix)) {
      "Cross-clone or path traversal access blocked for $packageName/$subfolder/$relativeName"
    }
    target.parentFile?.mkdirs()
    return target
  }

  fun isFileInsideClone(packageName: String, candidate: File): Boolean {
    val root = runCatching { cloneRoot(packageName).canonicalFile }.getOrNull() ?: return false
    val target = runCatching { candidate.canonicalFile }.getOrNull() ?: return false
    val prefix = root.path.let { if (it.endsWith(File.separator)) it else "$it${File.separator}" }
    return target.path == root.path || target.path.startsWith(prefix)
  }

  /**
   * Reads/writes encrypted private clone data using an independent per-clone AES-256 DEK.
   * Clone A cannot decrypt Clone B's blobs because each package uses a distinct DEK file.
   */
  fun writeClonePrivateData(packageName: String, fileName: String, plaintext: ByteArray): File {
    val keyFile = storageManager.keyFileForId("clone_$packageName")
    val dek = keystoreCipher.loadDekFromStorage(keyFile)
      ?: keystoreCipher.generateIndependentDek().also { keystoreCipher.wrapDekForStorage(it, keyFile) }
    val encrypted = keystoreCipher.encryptWithKey(dek, plaintext)
    val outFile = resolveSafeCloneFile(packageName, "Data", fileName)
    outFile.writeBytes(encrypted)
    return outFile
  }

  fun readClonePrivateData(packageName: String, fileName: String): ByteArray? {
    val file = runCatching { resolveSafeCloneFile(packageName, "Data", fileName) }.getOrNull() ?: return null
    if (!file.exists() || !file.isFile) return null
    val keyFile = storageManager.keyFileForId("clone_$packageName")
    val dek = keystoreCipher.loadDekFromStorage(keyFile) ?: return null
    return runCatching { keystoreCipher.decryptWithKey(dek, file.readBytes()) }.getOrNull()
  }

  fun writeCloneConfig(packageName: String, fileName: String, jsonContent: String): File {
    val file = resolveSafeCloneFile(packageName, "Configuration", fileName)
    file.writeText(jsonContent, Charsets.UTF_8)
    return file
  }

  fun readCloneConfig(packageName: String, fileName: String): String? {
    val file = runCatching { resolveSafeCloneFile(packageName, "Configuration", fileName) }.getOrNull() ?: return null
    return if (file.exists() && file.isFile) file.readText(Charsets.UTF_8) else null
  }

  fun appendCloneLog(packageName: String, logFileName: String = "lifecycle.log", line: String) {
    runCatching {
      val safeLog = redactSensitiveTokens(line)
      val file = resolveSafeCloneFile(packageName, "Logs", logFileName)
      val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
      file.appendText("[$stamp] $safeLog\n", Charsets.UTF_8)
    }
  }

  fun readCloneLog(packageName: String, logFileName: String = "lifecycle.log"): String {
    val file = runCatching { resolveSafeCloneFile(packageName, "Logs", logFileName) }.getOrNull() ?: return ""
    return if (file.exists() && file.isFile) file.readText(Charsets.UTF_8) else ""
  }

  fun listCompartmentFiles(packageName: String, subfolder: String): List<File> {
    if (subfolder !in SUBFOLDERS) return emptyList()
    val env = createOrGetEnvironment(packageName)
    val dir = File(env.rootPath, subfolder)
    if (!dir.exists()) return emptyList()
    return dir.walkTopDown().filter { it.isFile }.sortedBy { it.name.lowercase() }.toList()
  }

  fun totalBytes(packageName: String): Long {
    val root = runCatching { cloneRoot(packageName) }.getOrNull() ?: return 0L
    if (!root.exists()) return 0L
    return root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
  }

  fun clearCloneCache(packageName: String): Int {
    val env = createOrGetEnvironment(packageName)
    var removed = 0
    File(env.cacheDirPath).walkBottomUp().forEach { item ->
      if (item.isFile && item.delete()) removed++
    }
    appendCloneLog(packageName, line = "CACHE_CLEARED filesRemoved=$removed")
    return removed
  }

  /**
   * Safely deletes an entire clone environment (used both for uninstall and rollback on failed cloning)
   * and destroys its independent AES-256 DEK key material.
   */
  fun removeCloneEnvironment(packageName: String): Boolean {
    val root = runCatching { cloneRoot(packageName) }.getOrNull() ?: return false
    val keyFile = storageManager.keyFileForId("clone_$packageName")
    runCatching {
      if (keyFile.exists()) {
        keystoreCipher.destroyKeyMaterial(keyFile)
      }
    }
    return if (root.exists()) root.deleteRecursively() else true
  }

  /**
   * Creates a SHA-256-verified backup archive of a single clone's Data, OBB, Configuration, and Logs.
   * Returns (zipFile, sha256Hex).
   */
  fun backupCloneData(packageName: String, includeApk: Boolean = false): Pair<File, String> {
    val root = cloneRoot(packageName)
    require(root.exists()) { "Clone environment does not exist for $packageName" }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val backupFile = storageManager.resolveSafeZoneFile(
      VaultZone.BACKUPS,
      "clone_${packageName}_$stamp.zip",
    )
    val foldersToBackup = buildList {
      add("Data")
      add("OBB")
      add("Configuration")
      add("Logs")
      if (includeApk) add("APK")
    }
    ZipOutputStream(BufferedOutputStream(FileOutputStream(backupFile))).use { zos ->
      foldersToBackup.forEach { folder ->
        val dir = File(root, folder)
        if (dir.exists()) {
          dir.walkTopDown().filter { it.isFile }.forEach { file ->
            val rel = "$folder/${file.relativeTo(dir).path.replace('\\', '/')}"
            zos.putNextEntry(ZipEntry(rel))
            BufferedInputStream(FileInputStream(file)).use { it.copyTo(zos) }
            zos.closeEntry()
          }
        }
      }
    }
    val sha = computeSha256(backupFile)
    appendCloneLog(packageName, line = "CLONE_BACKUP_CREATED file=${backupFile.name} sha256=${sha.take(16)}")
    return backupFile to sha
  }

  fun restoreCloneData(
    packageName: String,
    backupZip: File,
    expectedSha256: String? = null,
    limits: ArchiveExtractionLimits = ArchiveExtractionLimits.forSplitBundleInspection(),
  ): Result<Int> = runCatching {
    require(backupZip.exists() && backupZip.isFile) { "Backup file missing: ${backupZip.name}" }
    val actualSha = computeSha256(backupZip)
    if (!expectedSha256.isNullOrBlank() && !actualSha.equals(expectedSha256, ignoreCase = true)) {
      throw SecurityException("Clone backup SHA-256 mismatch")
    }
    val env = createOrGetEnvironment(packageName)
    val root = File(env.rootPath).canonicalFile
    var restored = 0
    var entryCount = 0
    var totalBytes = 0L
    val seen = HashSet<String>()
    ZipInputStream(BufferedInputStream(FileInputStream(backupZip))).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        entryCount++
        if (entryCount > limits.maxEntries) {
          throw ZipLimitExceededException("Clone backup exceeds max ZIP entries (${limits.maxEntries})")
        }
        val normalized = ZipSecurityGuards.validateSafeEntryName(entry.name)
        if (!entry.isDirectory) {
          val topFolder = normalized.substringBefore('/')
          if (topFolder !in SUBFOLDERS) {
            throw ZipSecurityViolationException("Unexpected clone backup compartment: $topFolder")
          }
          if (!seen.add(normalized)) {
            throw ZipSecurityViolationException("Duplicate entry in clone backup: $normalized")
          }
          val out = ZipSecurityGuards.resolveSafeEntryTarget(root, normalized)
          out.parentFile?.mkdirs()
          FileOutputStream(out).use { fos ->
            totalBytes += ZipSecurityGuards.copyEntryBounded(entry, zis, fos, totalBytes, limits)
          }
          restored++
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }
    appendCloneLog(packageName, line = "CLONE_BACKUP_RESTORED count=$restored bytes=$totalBytes")
    restored
  }

  private fun computeSha256(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(16 * 1024)
    FileInputStream(file).use { fis ->
      while (true) {
        val r = fis.read(buf)
        if (r <= 0) break
        md.update(buf, 0, r)
      }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
  }

  private fun redactSensitiveTokens(raw: String): String {
    return raw
      .replace(Regex("(password|token|secret|authorization|cookie|bearer)=[^\\s&]+", RegexOption.IGNORE_CASE), "$1=[REDACTED]")
      .replace(Regex("eyJ[a-zA-Z0-9_-]{10,}\\.[a-zA-Z0-9_-]{10,}\\.[a-zA-Z0-9_-]{5,}"), "[REDACTED_JWT]")
      .take(4096)
  }
}
