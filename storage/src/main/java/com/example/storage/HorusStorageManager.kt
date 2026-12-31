package com.example.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.db.AppSecurityPolicyEntity
import com.example.core.db.BackupRecordEntity
import com.example.core.db.VirtualRootRuleEntity
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class HorusStorageManager(
  private val context: Context,
  private val preferences: HorusPreferencesRepository,
  private val coreRepository: HorusCoreRepository,
  private val keystoreCipher: KeystoreVaultCipher = KeystoreVaultCipher(),
  private val extractionLimits: ArchiveExtractionLimits = ArchiveExtractionLimits(),
) {
  val vaultRoot: File
    get() = File(context.filesDir, "HORUS_SANDBOX")

  private val keysDir: File
    get() = File(zoneDir(VaultZone.VIRTUAL_SYSTEM), "keys")

  suspend fun initializeVaultStructure(): List<VaultZoneUsage> = withContext(Dispatchers.IO) {
    if (!vaultRoot.exists()) {
      vaultRoot.mkdirs()
    }
    VaultZone.entries.forEach { zone ->
      val dir = zoneDir(zone)
      if (!dir.exists()) {
        dir.mkdirs()
      }
    }
    if (!keysDir.exists()) {
      keysDir.mkdirs()
    }
    val readme = File(zoneDir(VaultZone.VIRTUAL_SYSTEM), "boundary_manifest.txt")
    if (!readme.exists()) {
      readme.writeText(
        "HORUS SANDBOX STORAGE ISOLATION\n" +
          "Boundary: Private app-scoped internal filesDir + Managed Work Profile userId separation.\n" +
          "Host File Access: Strictly gated behind DataStore kill switch & user-approved SAF URIs.\n" +
          "Deletion Model: Cryptographic DEK key destruction + file unlink (flash wear-leveling prevents physical NAND erasure claims).\n"
      )
    }
    computeAllZoneUsage()
  }

  fun zoneDir(zone: VaultZone): File = File(vaultRoot, zone.folderName)

  fun resolveSafeZoneFile(zone: VaultZone, fileName: String): File {
    val sanitized = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "item.bin" }
    val dir = zoneDir(zone).apply { if (!exists()) mkdirs() }
    val candidate = File(dir, sanitized)
    val canonicalRoot = dir.canonicalFile
    val canonicalTarget = candidate.canonicalFile
    val rootPrefix = canonicalRoot.path.let { if (it.endsWith(File.separator)) it else "$it${File.separator}" }
    require(canonicalTarget.path.startsWith(rootPrefix)) {
      "Path traversal blocked outside ${zone.folderName}"
    }
    return candidate
  }

  fun keyFileForId(keyId: String): File {
    val safeKeyId = keyId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    keysDir.mkdirs()
    return File(keysDir, "$safeKeyId.dek")
  }

  suspend fun writeEncryptedVaultBlob(
    zone: VaultZone,
    fileName: String,
    keyId: String,
    plaintext: ByteArray,
  ): File = withContext(Dispatchers.IO) {
    val keyFile = keyFileForId(keyId)
    val dek = keystoreCipher.loadDekFromStorage(keyFile)
      ?: keystoreCipher.generateIndependentDek().also { keystoreCipher.wrapDekForStorage(it, keyFile) }
    val encrypted = keystoreCipher.encryptWithKey(dek, plaintext)
    val outFile = resolveSafeZoneFile(zone, fileName)
    outFile.writeBytes(encrypted)
    outFile
  }

  suspend fun readEncryptedVaultBlob(
    zone: VaultZone,
    fileName: String,
    keyId: String,
  ): ByteArray? = withContext(Dispatchers.IO) {
    val file = resolveSafeZoneFile(zone, fileName)
    val keyFile = keyFileForId(keyId)
    if (!file.exists() || !keyFile.exists()) return@withContext null
    val dek = keystoreCipher.loadDekFromStorage(keyFile) ?: return@withContext null
    runCatching { keystoreCipher.decryptWithKey(dek, file.readBytes()) }.getOrNull()
  }

  suspend fun computeAllZoneUsage(): List<VaultZoneUsage> = withContext(Dispatchers.IO) {
    VaultZone.entries.map { zone ->
      val dir = zoneDir(zone)
      val files = dir.walkTopDown().filter { it.isFile }.toList()
      VaultZoneUsage(
        zone = zone,
        absolutePath = dir.absolutePath,
        fileCount = files.size,
        totalBytes = files.sumOf { it.length() },
      )
    }
  }

  suspend fun listZoneFiles(zone: VaultZone): List<VaultFileEntry> = withContext(Dispatchers.IO) {
    val dir = zoneDir(zone)
    if (!dir.exists()) return@withContext emptyList()
    (dir.listFiles() ?: emptyArray())
      .sortedByDescending { it.lastModified() }
      .map { file ->
        VaultFileEntry(
          name = file.name,
          relativePath = "HORUS_SANDBOX/${zone.folderName}/${file.name}",
          absolutePath = file.absolutePath,
          sizeBytes = if (file.isFile) file.length() else file.walkTopDown().filter { it.isFile }.sumOf { it.length() },
          lastModified = file.lastModified(),
          isDirectory = file.isDirectory,
          zone = zone,
        )
      }
  }

  suspend fun importUriToZone(
    uri: Uri,
    zone: VaultZone,
    targetFileName: String? = null,
    maxImportBytes: Long = extractionLimits.maxTotalExtractedBytes,
  ): Pair<File, String> = withContext(Dispatchers.IO) {
    val resolvedName = targetFileName ?: queryDisplayName(uri) ?: "package_${System.currentTimeMillis()}.apk"
    val dest = resolveSafeZoneFile(zone, resolvedName)
    val digest = MessageDigest.getInstance("SHA-256")
    val input = context.contentResolver.openInputStream(uri)
      ?: throw IllegalStateException("Unable to open SAF URI stream: $uri")
    var totalRead = 0L
    input.use { stream ->
      FileOutputStream(dest).use { out ->
        val buffer = ByteArray(16 * 1024)
        var read = stream.read(buffer)
        while (read >= 0) {
          if (read > 0) {
            totalRead += read
            if (totalRead > maxImportBytes) {
              out.close()
              dest.delete()
              throw SecurityException("Imported archive exceeds maximum allowed size ($maxImportBytes bytes)")
            }
            digest.update(buffer, 0, read)
            out.write(buffer, 0, read)
          }
          read = stream.read(buffer)
        }
        out.flush()
      }
    }
    val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
    dest to sha256
  }

  suspend fun appendAuditLogLine(line: String) = withContext(Dispatchers.IO) {
    runCatching {
      val logFile = resolveSafeZoneFile(VaultZone.LOGS, "horus_security_audit.log")
      val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
      logFile.appendText("[$stamp] $line\n")
    }
    Unit
  }

  suspend fun setHostFileAccessEnabled(enabled: Boolean) {
    val previousUri = preferences.approvedHostTreeUriFlow.first()
    preferences.setHostFileAccessEnabled(enabled)
    if (!enabled && !previousUri.isNullOrBlank()) {
      runCatching {
        context.contentResolver.releasePersistableUriPermission(
          Uri.parse(previousUri),
          Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
      }
    }
    appendAuditLogLine("HOST_FILE_GATE changed to enabled=$enabled")
    coreRepository.logSecurityEvent(
      category = SecurityCategory.FILE_GATE,
      severity = if (enabled) SecuritySeverity.WARNING else SecuritySeverity.INFO,
      packageName = null,
      title = if (enabled) "Host file access enabled" else "Host file access locked",
      detail = if (enabled) {
        "User enabled SAF bridge to host documents. Only explicitly picked folders/files are visible."
      } else {
        "Host file access disabled. Cached SAF tree grants released and host queries blocked."
      },
    )
  }

  suspend fun registerApprovedHostTree(treeUri: Uri): Boolean = withContext(Dispatchers.IO) {
    val settings = preferences.getSettingsSnapshot()
    if (!settings.hostFileAccessEnabled) {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.FILE_GATE,
        severity = SecuritySeverity.WARNING,
        packageName = null,
        title = "Blocked host folder registration",
        detail = "Attempted to register host SAF tree while Host File Access switch is OFF.",
      )
      return@withContext false
    }
    runCatching {
      context.contentResolver.takePersistableUriPermission(
        treeUri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    }
    preferences.setApprovedHostTreeUri(treeUri.toString())
    appendAuditLogLine("HOST_TREE_APPROVED uri=$treeUri")
    coreRepository.logSecurityEvent(
      category = SecurityCategory.FILE_GATE,
      severity = SecuritySeverity.WARNING,
      packageName = null,
      title = "Approved host SAF directory",
      detail = "User granted scoped SAF read access to $treeUri",
    )
    true
  }

  suspend fun queryApprovedHostFiles(): HostAccessResult = withContext(Dispatchers.IO) {
    val settings = preferences.getSettingsSnapshot()
    if (!settings.hostFileAccessEnabled) {
      return@withContext HostAccessResult.Blocked(
        "Host File Access is disabled. Enable it in Settings or File Manager to browse user-approved SAF folders.",
      )
    }
    val treeUriStr = preferences.approvedHostTreeUriFlow.first()
      ?: return@withContext HostAccessResult.Allowed(treeUri = null, files = emptyList())

    val results = mutableListOf<HostFileEntry>()
    val projection = arrayOf(
      DocumentsContract.Document.COLUMN_DOCUMENT_ID,
      DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      DocumentsContract.Document.COLUMN_MIME_TYPE,
      DocumentsContract.Document.COLUMN_SIZE,
    )
    runCatching {
      val treeUri = Uri.parse(treeUriStr)
      val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
        treeUri,
        DocumentsContract.getTreeDocumentId(treeUri),
      )
      context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        while (cursor.moveToNext()) {
          val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
          val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: docId else docId
          val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "application/octet-stream" else "application/octet-stream"
          val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
          results += HostFileEntry(
            uriString = docUri.toString(),
            displayName = name,
            mimeType = mime,
            sizeBytes = size,
          )
        }
      }
    }.onFailure { err ->
      return@withContext HostAccessResult.Blocked(
        "Host SAF folder grant expired or unavailable: ${err.message ?: "permission revoked"}",
      )
    }

    HostAccessResult.Allowed(treeUri = treeUriStr, files = results)
  }

  suspend fun copyHostDocumentToSharedFiles(docUri: Uri): Result<File> = withContext(Dispatchers.IO) {
    val settings = preferences.getSettingsSnapshot()
    if (!settings.hostFileAccessEnabled) {
      return@withContext Result.failure(
        SecurityException("Host File Access is OFF; copying from host storage is blocked."),
      )
    }
    runCatching {
      val (file, sha) = importUriToZone(docUri, VaultZone.SHARED_FILES)
      appendAuditLogLine("SHARED_IMPORT file=${file.name} sha256=$sha")
      coreRepository.logSecurityEvent(
        category = SecurityCategory.FILE_GATE,
        severity = SecuritySeverity.WARNING,
        packageName = null,
        title = "Copied host file to SharedFiles/",
        detail = "${file.name} (${file.length()} bytes) imported into HORUS_SANDBOX/SharedFiles/",
      )
      file
    }
  }

  /**
   * Unlinks files strictly inside HORUS_SANDBOX/ and destroys any associated independent AES-256
   * Data Encryption Key (DEK) so encrypted metadata/blobs become cryptographically unrecoverable.
   * Does NOT claim physical NAND erasure on wear-leveled flash storage.
   */
  suspend fun cryptographicDelete(
    target: File,
    associatedKeyId: String? = null,
  ): DeletionReport = withContext(Dispatchers.IO) {
    val canonicalVault = vaultRoot.canonicalFile
    val canonicalTarget = target.canonicalFile
    val vaultPrefix = canonicalVault.path.let { if (it.endsWith(File.separator)) it else "$it${File.separator}" }
    require(canonicalTarget.path.startsWith(vaultPrefix)) {
      "Refusing to delete file outside HORUS_SANDBOX vault: ${target.path}"
    }

    var keysDestroyed = 0
    if (!associatedKeyId.isNullOrBlank()) {
      if (keystoreCipher.destroyKeyMaterial(keyFileForId(associatedKeyId))) {
        keysDestroyed++
      }
    }

    var filesUnlinked = 0
    var bytesUnlinked = 0L

    fun unlinkFile(file: File) {
      if (!file.exists() || !file.isFile) return
      val length = file.length()
      if (file.extension.equals("dek", ignoreCase = true)) {
        if (keystoreCipher.destroyKeyMaterial(file)) {
          keysDestroyed++
          filesUnlinked++
          bytesUnlinked += length
        }
        return
      }
      if (file.delete()) {
        filesUnlinked++
        bytesUnlinked += length
      }
    }

    if (target.isDirectory) {
      target.walkBottomUp().forEach { item ->
        if (item.isFile) {
          unlinkFile(item)
        } else if (item != vaultRoot && !VaultZone.entries.any { zoneDir(it) == item }) {
          item.delete()
        }
      }
    } else {
      unlinkFile(target)
    }

    appendAuditLogLine(
      "CRYPTO_DELETE target=${target.name} unlinked=$filesUnlinked bytes=$bytesUnlinked keysDestroyed=$keysDestroyed",
    )
    coreRepository.logSecurityEvent(
      category = SecurityCategory.WIPE,
      severity = SecuritySeverity.INFO,
      packageName = null,
      title = "Cryptographic deletion & unlink complete",
      detail = "Unlinked $filesUnlinked file(s) ($bytesUnlinked bytes), destroyed $keysDestroyed DEK key(s). Physical flash NAND blocks depend on OS File-Based Encryption.",
    )
    DeletionReport(
      filesUnlinked = filesUnlinked,
      bytesUnlinked = bytesUnlinked,
      cryptographicKeysDestroyed = keysDestroyed,
    )
  }

  suspend fun createBackupArchive(includeLogs: Boolean = true): BackupRecordEntity = withContext(Dispatchers.IO) {
    initializeVaultStructure()
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val fileName = "horus_backup_$stamp.zip"
    val outFile = resolveSafeZoneFile(VaultZone.BACKUPS, fileName)

    val apps = coreRepository.getAppsSnapshot()
    val rootRules = coreRepository.getVirtualRootRulesSnapshot()
    val policies = coreRepository.getAppPoliciesSnapshot()
    val settings = preferences.getSettingsSnapshot()

    val manifestJson = JSONObject().apply {
      put("formatVersion", 2)
      put("createdAt", System.currentTimeMillis())
      put("settings", JSONObject().apply {
        put("hostFileAccessEnabled", settings.hostFileAccessEnabled)
        put("virtualRootMasterEnabled", settings.virtualRootMasterEnabled)
        put("requireTrustedSignatureForInstall", settings.requireTrustedSignatureForInstall)
        put("cryptographicDeletionEnabled", settings.cryptographicDeletionEnabled)
        put("autoAuditOnImport", settings.autoAuditOnImport)
        put("allowWorkProfileCrossShare", settings.allowWorkProfileCrossShare)
      })
      put("apps", JSONArray().apply {
        apps.forEach { app ->
          put(JSONObject().apply {
            put("packageName", app.packageName)
            put("displayName", app.displayName)
            put("versionName", app.versionName)
            put("versionCode", app.versionCode)
            put("packageFormat", app.packageFormat)
            put("installState", app.installState)
            put("isCloned", app.isCloned)
          })
        }
      })
      put("virtualRootRules", JSONArray().apply {
        rootRules.forEach { r ->
          put(JSONObject().apply {
            put("packageName", r.packageName)
            put("appName", r.appName)
            put("policy", r.policy)
            put("grantedCount", r.grantedCount)
            put("deniedCount", r.deniedCount)
          })
        }
      })
      put("appPolicies", JSONArray().apply {
        policies.forEach { p ->
          put(JSONObject().apply {
            put("packageName", p.packageName)
            put("allowSharedFiles", p.allowSharedFiles)
            put("networkPolicyHint", p.networkPolicyHint)
            put("blockBackgroundLaunch", p.blockBackgroundLaunch)
          })
        }
      })
    }.toString(2)

    val manifestBytes = manifestJson.toByteArray(Charsets.UTF_8)
    val manifestSha = KeystoreVaultCipher.sha256Hex(manifestBytes)

    var itemCount = 1
    ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
      zip.putNextEntry(ZipEntry("horus_manifest.json"))
      zip.write(manifestBytes)
      zip.closeEntry()

      zip.putNextEntry(ZipEntry("horus_manifest.sha256"))
      zip.write(manifestSha.toByteArray(Charsets.UTF_8))
      zip.closeEntry()

      val zonesToArchive = buildList {
        add(VaultZone.VIRTUAL_ROOT)
        add(VaultZone.VIRTUAL_SYSTEM)
        add(VaultZone.GOOGLE_SERVICES)
        if (includeLogs) add(VaultZone.LOGS)
      }
      zonesToArchive.forEach { zone ->
        zoneDir(zone).walkTopDown().filter { it.isFile && !it.extension.equals("dek", ignoreCase = true) }.forEach { file ->
          val rel = "HORUS_SANDBOX/${zone.folderName}/${file.relativeTo(zoneDir(zone)).path}"
          zip.putNextEntry(ZipEntry(rel))
          BufferedInputStream(FileInputStream(file)).use { it.copyTo(zip) }
          zip.closeEntry()
          itemCount++
        }
      }
    }

    val sha256 = KeystoreVaultCipher.sha256Hex(outFile.readBytes())
    val record = BackupRecordEntity(
      fileName = fileName,
      filePath = outFile.absolutePath,
      createdAt = System.currentTimeMillis(),
      sizeBytes = outFile.length(),
      itemCount = itemCount,
      checksumSha256 = sha256,
    )
    coreRepository.insertBackupRecord(record)
    coreRepository.logSecurityEvent(
      category = SecurityCategory.BACKUP,
      severity = SecuritySeverity.INFO,
      packageName = null,
      title = "Sandbox backup created",
      detail = "$fileName ($itemCount entries, SHA-256 ${sha256.take(16)}…)",
    )
    record
  }

  suspend fun restoreBackupArchive(
    zipFile: File,
    expectedSha256: String? = null,
  ): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      require(zipFile.exists() && zipFile.isFile) { "Backup archive missing: ${zipFile.name}" }
      val actualArchiveSha = KeystoreVaultCipher.sha256Hex(zipFile.readBytes())
      if (!expectedSha256.isNullOrBlank() && !actualArchiveSha.equals(expectedSha256, ignoreCase = true)) {
        throw SecurityException("Backup SHA-256 integrity mismatch (expected ${expectedSha256.take(12)}…, got ${actualArchiveSha.take(12)}…)")
      }

      var manifestBytes: ByteArray? = null
      var declaredManifestSha: String? = null
      var restoredEntries = 0
      var entryCount = 0
      var totalExtractedBytes = 0L

      ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          entryCount++
          if (entryCount > extractionLimits.maxEntries) {
            throw SecurityException("Backup archive exceeds max ZIP entry count (${extractionLimits.maxEntries})")
          }
          if (!entry.isDirectory) {
            when {
              entry.name == "horus_manifest.json" -> {
                val baos = ByteArrayOutputStream()
                totalExtractedBytes += ZipSecurityGuards.copyEntryBounded(entry, zis, baos, totalExtractedBytes, extractionLimits)
                manifestBytes = baos.toByteArray()
                restoredEntries++
              }
              entry.name == "horus_manifest.sha256" -> {
                val baos = ByteArrayOutputStream()
                totalExtractedBytes += ZipSecurityGuards.copyEntryBounded(entry, zis, baos, totalExtractedBytes, extractionLimits)
                declaredManifestSha = baos.toByteArray().toString(Charsets.UTF_8).trim()
              }
              entry.name.startsWith("HORUS_SANDBOX/") -> {
                val rel = entry.name.removePrefix("HORUS_SANDBOX/")
                val out = ZipSecurityGuards.resolveSafeEntryTarget(vaultRoot, rel)
                out.parentFile?.mkdirs()
                FileOutputStream(out).use { fos ->
                  totalExtractedBytes += ZipSecurityGuards.copyEntryBounded(entry, zis, fos, totalExtractedBytes, extractionLimits)
                }
                restoredEntries++
              }
            }
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }

      val manifestRaw = manifestBytes
        ?: throw SecurityException("Backup archive rejected: missing horus_manifest.json")

      if (!declaredManifestSha.isNullOrBlank()) {
        val actualManifestSha = KeystoreVaultCipher.sha256Hex(manifestRaw)
        if (!actualManifestSha.equals(declaredManifestSha, ignoreCase = true)) {
          throw SecurityException("Backup manifest SHA-256 verification failed")
        }
      }

      val root = JSONObject(manifestRaw.toString(Charsets.UTF_8))
      root.optJSONObject("settings")?.let { s ->
        preferences.setRequireTrustedSignature(s.optBoolean("requireTrustedSignatureForInstall", true))
        preferences.setCryptographicDeletionEnabled(s.optBoolean("cryptographicDeletionEnabled", true))
        preferences.setAutoAuditOnImport(s.optBoolean("autoAuditOnImport", true))
        preferences.setVirtualRootMasterEnabled(s.optBoolean("virtualRootMasterEnabled", false))
      }
      root.optJSONArray("virtualRootRules")?.let { arr ->
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          coreRepository.upsertVirtualRootRule(
            VirtualRootRuleEntity(
              packageName = obj.getString("packageName"),
              appName = obj.optString("appName", obj.getString("packageName")),
              policy = obj.optString("policy", "DENY"),
              grantedCount = obj.optInt("grantedCount", 0),
              deniedCount = obj.optInt("deniedCount", 0),
              lastRequestedAt = System.currentTimeMillis(),
            ),
          )
        }
      }
      root.optJSONArray("appPolicies")?.let { arr ->
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          coreRepository.upsertAppPolicy(
            AppSecurityPolicyEntity(
              packageName = obj.getString("packageName"),
              allowSharedFiles = obj.optBoolean("allowSharedFiles", false),
              networkPolicyHint = obj.optString("networkPolicyHint", "Work Profile VPN / Firewall Recommended"),
              blockBackgroundLaunch = obj.optBoolean("blockBackgroundLaunch", true),
              updatedAt = System.currentTimeMillis(),
            ),
          )
        }
      }

      coreRepository.logSecurityEvent(
        category = SecurityCategory.BACKUP,
        severity = SecuritySeverity.INFO,
        packageName = null,
        title = "Sandbox backup restored",
        detail = "Verified & restored $restoredEntries item(s) from ${zipFile.name}",
      )
      restoredEntries
    }
  }

  suspend fun exportBackupToUri(backupFile: File, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      context.contentResolver.openOutputStream(destUri)?.use { out ->
        FileInputStream(backupFile).use { it.copyTo(out) }
      } ?: error("Cannot open destination SAF output stream")
      Unit
    }
  }

  private fun queryDisplayName(uri: Uri): String? {
    if (uri.scheme == ContentResolver.SCHEME_FILE) {
      return uri.lastPathSegment
    }
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
      }
    }.getOrNull()
  }
}
