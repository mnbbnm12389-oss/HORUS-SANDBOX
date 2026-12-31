package com.example.packageengine

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.db.AppSecurityPolicyEntity
import com.example.core.db.SandboxAppEntity
import com.example.core.model.InspectionVerdict
import com.example.core.model.PackageFormat
import com.example.core.model.SandboxInstallState
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import com.example.core.model.SignatureTrustStatus
import com.example.core.repo.HorusCoreRepository
import com.example.storage.ArchiveExtractionLimits
import com.example.storage.HorusStorageManager
import com.example.storage.VaultZone
import com.example.storage.ZipLimitExceededException
import com.example.storage.ZipSecurityGuards
import com.example.storage.ZipSecurityViolationException
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class PackageInspector(
  private val context: Context,
  private val storageManager: HorusStorageManager,
  private val coreRepository: HorusCoreRepository,
  private val apkInspectionLimits: ArchiveExtractionLimits = ArchiveExtractionLimits.forApkInspection(),
  private val bundleInspectionLimits: ArchiveExtractionLimits = ArchiveExtractionLimits.forSplitBundleInspection(),
) {

  /** Secondary constructor preserving compatibility with callers passing a single custom limits object. */
  constructor(
    context: Context,
    storageManager: HorusStorageManager,
    coreRepository: HorusCoreRepository,
    extractionLimits: ArchiveExtractionLimits,
  ) : this(
    context = context,
    storageManager = storageManager,
    coreRepository = coreRepository,
    apkInspectionLimits = extractionLimits,
    bundleInspectionLimits = extractionLimits,
  )

  internal var testArchiveInfoOverride: ((File) -> PackageInfo?)? = null

  private val validPackageRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

  private val sensitivePermissionSet = setOf(
    "android.permission.READ_SMS",
    "android.permission.SEND_SMS",
    "android.permission.READ_CONTACTS",
    "android.permission.READ_CALL_LOG",
    "android.permission.RECORD_AUDIO",
    "android.permission.CAMERA",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_BACKGROUND_LOCATION",
    "android.permission.SYSTEM_ALERT_WINDOW",
    "android.permission.REQUEST_INSTALL_PACKAGES",
    "android.permission.MANAGE_EXTERNAL_STORAGE",
    "android.permission.READ_EXTERNAL_STORAGE",
    "android.permission.WRITE_EXTERNAL_STORAGE",
    "android.permission.BIND_ACCESSIBILITY_SERVICE",
    "android.permission.BIND_DEVICE_ADMIN",
  )

  suspend fun importAndInspectFromUri(uri: Uri): Result<PackageInspectionReport> = withContext(Dispatchers.IO) {
    runCatching {
      storageManager.initializeVaultStructure()
      val (importedFile, sha256) = storageManager.importUriToZone(
        uri = uri,
        zone = VaultZone.PACKAGES,
        maxImportBytes = maxOf(apkInspectionLimits.maxTotalExtractedBytes, bundleInspectionLimits.maxTotalExtractedBytes),
      )
      inspectLocalArchive(importedFile, precomputedSha256 = sha256)
    }
  }

  private data class ZipScanStats(
    val entryCount: Int = 0,
    val totalUncompressedBytes: Long = 0L,
    val duplicateEntryName: String? = null,
  )

  suspend fun inspectLocalArchive(
    archiveFile: File,
    precomputedSha256: String? = null,
  ): PackageInspectionReport = withContext(Dispatchers.IO) {
    require(archiveFile.exists() && archiveFile.isFile) {
      "Package archive not found: ${archiveFile.name}"
    }
    val format = detectFormat(archiveFile)
    val activeLimits = if (format == PackageFormat.APK) apkInspectionLimits else bundleInspectionLimits

    if (archiveFile.length() > activeLimits.maxTotalExtractedBytes) {
      throw SecurityException("Package archive exceeds maximum permitted size (${activeLimits.maxTotalExtractedBytes} bytes)")
    }
    if (archiveFile.length() < 4L) {
      throw IllegalArgumentException("Corrupted or empty package archive: ${archiveFile.name}")
    }

    val archiveSha = precomputedSha256 ?: computeFileSha256(archiveFile)
    val stagingDir = File(
      storageManager.zoneDir(VaultZone.APPLICATIONS),
      archiveFile.nameWithoutExtension.replace(Regex("[^a-zA-Z0-9._-]"), "_") + "_" + archiveSha.take(8),
    ).apply { mkdirs() }

    val extractedApks = mutableListOf<File>()
    val obbFiles = mutableListOf<String>()
    val obbExtractedPaths = mutableListOf<String>()
    var baseApkFile: File? = null
    var bundleManifestJson: JSONObject? = null
    var corruptArchiveError: String? = null
    var limitExceededError: String? = null
    var securityViolationError: String? = null
    var scanStats = ZipScanStats()

    if (format == PackageFormat.APK) {
      // Streaming bounded ZIP verification — NEVER unpacks the whole APK onto disk
      runCatching {
        scanStats = verifyZipIntegrity(archiveFile, activeLimits)
      }.onFailure { err ->
        when (err) {
          is ZipLimitExceededException -> limitExceededError = err.message ?: "APK exceeded configured security quota"
          is ZipSecurityViolationException -> securityViolationError = err.message ?: "Active ZIP security violation"
          is IllegalArgumentException -> securityViolationError = err.message ?: "Unsafe archive entry path"
          else -> corruptArchiveError = err.message ?: "Invalid APK ZIP structure"
        }
      }
      val stagedBase = File(stagingDir, "base.apk")
      archiveFile.copyTo(stagedBase, overwrite = true)
      baseApkFile = stagedBase
      extractedApks += stagedBase
    } else {
      var entryCount = 0
      var totalExtractedBytes = 0L
      val seenEntries = HashSet<String>()
      runCatching {
        ZipInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { zis ->
          var entry = zis.nextEntry
          while (entry != null) {
            entryCount++
            if (entryCount > activeLimits.maxEntries) {
              throw ZipLimitExceededException(
                "Bundle contains more than ${activeLimits.maxEntries} ZIP entries (quota exceeded — review required)",
              )
            }
            val normalizedName = ZipSecurityGuards.validateSafeEntryName(entry.name)
            if (!entry.isDirectory) {
              if (activeLimits.rejectDuplicateEntries && !seenEntries.add(normalizedName)) {
                throw ZipSecurityViolationException("Duplicate/conflicting ZIP entry detected: $normalizedName")
              }
              val target = ZipSecurityGuards.resolveSafeEntryTarget(stagingDir, normalizedName)
              val lower = normalizedName.lowercase()
              if (lower.endsWith(".apk")) {
                target.parentFile?.mkdirs()
                FileOutputStream(target).use { fos ->
                  totalExtractedBytes += ZipSecurityGuards.copyEntryBounded(entry, zis, fos, totalExtractedBytes, activeLimits)
                }
                extractedApks += target
                if (target.name.equals("base.apk", ignoreCase = true) ||
                  (baseApkFile == null && !target.name.startsWith("split_config", ignoreCase = true))
                ) {
                  baseApkFile = target
                }
              } else if (lower.endsWith(".obb")) {
                val obbDir = File(stagingDir, "OBB").apply { mkdirs() }
                val safeObbFile = ZipSecurityGuards.resolveSafeEntryTarget(obbDir, File(normalizedName).name)
                FileOutputStream(safeObbFile).use { fos ->
                  totalExtractedBytes += ZipSecurityGuards.copyEntryBounded(entry, zis, fos, totalExtractedBytes, activeLimits)
                }
                obbFiles += safeObbFile.name
                obbExtractedPaths += safeObbFile.absolutePath
              } else if (lower == "manifest.json" || lower == "info.json") {
                val baos = ByteArrayOutputStream()
                totalExtractedBytes += ZipSecurityGuards.copyEntryBounded(entry, zis, baos, totalExtractedBytes, activeLimits)
                val raw = baos.toByteArray().toString(Charsets.UTF_8)
                bundleManifestJson = runCatching { JSONObject(raw) }.getOrNull()
              } else {
                totalExtractedBytes += ZipSecurityGuards.copyEntryBounded(entry, zis, null, totalExtractedBytes, activeLimits)
              }
            }
            zis.closeEntry()
            entry = zis.nextEntry
          }
        }
        scanStats = ZipScanStats(entryCount = entryCount, totalUncompressedBytes = totalExtractedBytes)
      }.onFailure { err ->
        scanStats = ZipScanStats(entryCount = entryCount, totalUncompressedBytes = totalExtractedBytes)
        when (err) {
          is ZipLimitExceededException -> limitExceededError = err.message ?: "Bundle exceeded configured security quota"
          is ZipSecurityViolationException -> securityViolationError = err.message ?: "Active ZIP security violation"
          is IllegalArgumentException -> securityViolationError = err.message ?: "Unsafe archive entry path"
          else -> corruptArchiveError = err.message ?: "Corrupted bundle ZIP stream"
        }
      }
      if (baseApkFile == null && extractedApks.isNotEmpty()) {
        baseApkFile = extractedApks.first()
      }
      if (entryCount == 0 && corruptArchiveError == null && limitExceededError == null && securityViolationError == null) {
        corruptArchiveError = "Bundle archive contains 0 ZIP entries"
      }
    }

    val splitAnalysis = SplitBundleAnalyzer.analyze(
      apkFiles = extractedApks,
      scanLimits = activeLimits,
    )
    if (baseApkFile == null && splitAnalysis.baseApkFile != null) {
      baseApkFile = splitAnalysis.baseApkFile
    }

    val pm = context.packageManager
    val basePkgInfo = baseApkFile?.let { queryArchiveInfo(pm, it) }
    val appInfo = basePkgInfo?.applicationInfo?.apply {
      baseApkFile.let {
        sourceDir = it.absolutePath
        publicSourceDir = it.absolutePath
      }
    }

    val rawManifestPkg = basePkgInfo?.packageName
      ?: bundleManifestJson?.optString("package_name")?.takeIf { it.isNotBlank() }
      ?: bundleManifestJson?.optString("pname")?.takeIf { it.isNotBlank() }
    val hasMalformedPkgName = rawManifestPkg != null && !validPackageRegex.matches(rawManifestPkg)
    val packageName = rawManifestPkg?.takeIf { validPackageRegex.matches(it) }
      ?: "invalid.${archiveSha.take(10)}"

    val displayName = appInfo?.let {
      runCatching { pm.getApplicationLabel(it).toString() }.getOrNull()
    }?.takeIf { it.isNotBlank() }
      ?: bundleManifestJson?.optString("name")?.takeIf { it.isNotBlank() }
      ?: archiveFile.nameWithoutExtension

    val versionName = basePkgInfo?.versionName
      ?: bundleManifestJson?.optString("version_name")?.takeIf { it.isNotBlank() }
      ?: "unknown"

    val versionCode = if (basePkgInfo != null) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) basePkgInfo.longVersionCode
      else @Suppress("DEPRECATION") basePkgInfo.versionCode.toLong()
    } else {
      bundleManifestJson?.optLong("version_code", 0L) ?: 0L
    }

    val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && appInfo != null) {
      appInfo.minSdkVersion
    } else {
      0
    }
    val targetSdk = appInfo?.targetSdkVersion ?: 0

    val requestedPermissions = basePkgInfo?.requestedPermissions?.toList().orEmpty()
    val sensitive = requestedPermissions.filter { it in sensitivePermissionSet }

    val (baseSigSha, signerSubject, baseSigStatus) = extractSignatureDetails(basePkgInfo)
    val splitMismatchNames = detectSplitSignatureOrPackageMismatches(
      pm = pm,
      baseApk = baseApkFile,
      basePackageName = rawManifestPkg,
      baseSigSha = baseSigSha,
      allApks = extractedApks,
    )

    // Keep SignatureTrustStatus honest and separate from resource quota limits
    val finalSigStatus = when {
      securityViolationError != null || corruptArchiveError != null || hasMalformedPkgName -> SignatureTrustStatus.TAMPERED
      splitMismatchNames.isNotEmpty() -> SignatureTrustStatus.MISMATCHED_SPLIT_SIGNATURES
      else -> baseSigStatus
    }

    val verdict = when {
      securityViolationError != null || corruptArchiveError != null || hasMalformedPkgName ->
        InspectionVerdict.CORRUPTED_OR_TAMPERED
      limitExceededError != null ->
        InspectionVerdict.SECURITY_LIMIT_EXCEEDED
      splitMismatchNames.isNotEmpty() ->
        InspectionVerdict.SPLIT_SIGNATURE_MISMATCH
      finalSigStatus == SignatureTrustStatus.UNSIGNED_OR_INVALID ->
        InspectionVerdict.UNSIGNED_OR_INVALID_SIGNATURE
      sensitive.isNotEmpty() || targetSdk in 1..28 ->
        InspectionVerdict.VALID_NEEDS_REVIEW
      else ->
        InspectionVerdict.VALID_VERIFIED
    }

    val rejectionReason = securityViolationError
      ?: corruptArchiveError
      ?: limitExceededError
      ?: splitAnalysis.rejectionReasons.firstOrNull()?.takeIf { format != PackageFormat.APK || !splitAnalysis.isAbiCompatible }

    val findings = buildList {
      if (securityViolationError != null) {
        add("Security violation blocked: $securityViolationError")
      }
      if (corruptArchiveError != null) {
        add("Corrupted or invalid archive detected: $corruptArchiveError")
      }
      if (limitExceededError != null) {
        add("Archive exceeded inspection quota (NOT proof of tampering or malware): $limitExceededError")
      }
      if (hasMalformedPkgName) {
        add("Malformed package identifier '$rawManifestPkg' rejected by metadata validator.")
      }
      if (basePkgInfo == null) {
        add("Binary AndroidManifest could not be parsed by host PackageManager.")
      }
      if (splitMismatchNames.isNotEmpty()) {
        add("Split signature or package mismatch detected in: ${splitMismatchNames.joinToString(", ")}.")
      }
      if (finalSigStatus == SignatureTrustStatus.UNSIGNED_OR_INVALID) {
        add("No valid APK signing certificate detected; Android PackageInstaller will reject unsigned packages.")
      }
      if (sensitive.isNotEmpty()) {
        add("Requests ${sensitive.size} sensitive permission(s): ${sensitive.take(4).joinToString { it.substringAfterLast('.') }}.")
      }
      if (requestedPermissions.contains("android.permission.SYSTEM_ALERT_WINDOW")) {
        add("Requests overlay permission (SYSTEM_ALERT_WINDOW).")
      }
      if (requestedPermissions.contains("android.permission.REQUEST_INSTALL_PACKAGES")) {
        add("Requests package installation capability (REQUEST_INSTALL_PACKAGES).")
      }
      if (extractedApks.size > 1) {
        add("Multi-APK split bundle with ${extractedApks.size} APK splits.")
      }
      if (targetSdk in 1..29) {
        add("Targets older Android API level $targetSdk (reduced scoped storage restrictions).")
      }
    }

    // Nuanced risk scoring — exceeding a single ZIP quota NEVER auto-scores 100/100
    val rawRisk = when (verdict) {
      InspectionVerdict.CORRUPTED_OR_TAMPERED -> 85 + (if (securityViolationError != null) 15 else 0)
      InspectionVerdict.SECURITY_LIMIT_EXCEEDED ->
        40 + (if (finalSigStatus != SignatureTrustStatus.VERIFIED_SIGNER) 20 else 0) + (sensitive.size * 5).coerceAtMost(20)
      InspectionVerdict.SPLIT_SIGNATURE_MISMATCH -> 75 + (sensitive.size * 5).coerceAtMost(20)
      InspectionVerdict.UNSIGNED_OR_INVALID_SIGNATURE -> 45 + (sensitive.size * 8).coerceAtMost(35)
      InspectionVerdict.VALID_NEEDS_REVIEW -> 10 + (sensitive.size * 8).coerceAtMost(45) + (if (targetSdk in 1..28) 10 else 0)
      InspectionVerdict.VALID_VERIFIED -> 5
    }
    val riskScore = rawRisk.coerceIn(5, 100)

    val report = PackageInspectionReport(
      fileName = archiveFile.name,
      format = format,
      packageName = packageName,
      displayName = displayName,
      versionName = versionName,
      versionCode = versionCode,
      minSdk = minSdk,
      targetSdk = targetSdk,
      requestedPermissions = requestedPermissions,
      sensitivePermissions = sensitive,
      activitiesCount = basePkgInfo?.activities?.size ?: 0,
      servicesCount = basePkgInfo?.services?.size ?: 0,
      receiversCount = basePkgInfo?.receivers?.size ?: 0,
      splitApks = extractedApks.map { it.name },
      obbFiles = obbFiles,
      archiveSha256 = archiveSha,
      signingSha256 = baseSigSha,
      signerSubject = signerSubject,
      signatureStatus = finalSigStatus,
      riskScore = riskScore,
      riskFindings = findings + splitAnalysis.rejectionReasons,
      stagedVaultPath = stagingDir.absolutePath,
      sizeBytes = archiveFile.length(),
      inspectionVerdict = verdict,
      archiveEntryCount = scanStats.entryCount,
      archiveEntryLimit = activeLimits.maxEntries,
      archiveTotalUncompressedBytes = scanStats.totalUncompressedBytes,
      rejectionReason = rejectionReason,
      splitParts = splitAnalysis.parts,
      nativeAbis = splitAnalysis.allNativeAbis,
      matchedHostAbi = splitAnalysis.matchedHostAbi,
      obbExtractedPaths = obbExtractedPaths,
      providersCount = basePkgInfo?.providers?.size ?: 0,
    )

    persistInspectionReport(report)
    report
  }

  private fun verifyZipIntegrity(file: File, limits: ArchiveExtractionLimits): ZipScanStats {
    var count = 0
    var total = 0L
    val seen = HashSet<String>()
    ZipInputStream(BufferedInputStream(FileInputStream(file))).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        count++
        if (count > limits.maxEntries) {
          throw ZipLimitExceededException(
            "APK contains more than ${limits.maxEntries} ZIP entries (quota exceeded — not proof of tampering)",
          )
        }
        val normalized = ZipSecurityGuards.validateSafeEntryName(entry.name)
        if (!entry.isDirectory) {
          if (limits.rejectDuplicateEntries && !seen.add(normalized)) {
            throw ZipSecurityViolationException("Duplicate or conflicting ZIP entry detected: $normalized")
          }
          total += ZipSecurityGuards.copyEntryBounded(entry, zis, null, total, limits)
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }
    if (count == 0) {
      throw java.util.zip.ZipException("File is not a valid ZIP/APK archive (0 entries)")
    }
    return ZipScanStats(entryCount = count, totalUncompressedBytes = total)
  }

  private fun queryArchiveInfo(pm: PackageManager, apkFile: File): PackageInfo? {
    testArchiveInfoOverride?.invoke(apkFile)?.let { return it }
    val flags = PackageManager.GET_PERMISSIONS or
      PackageManager.GET_ACTIVITIES or
      PackageManager.GET_SERVICES or
      PackageManager.GET_RECEIVERS or
      PackageManager.GET_PROVIDERS or
      @Suppress("DEPRECATION")
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
      } else {
        PackageManager.GET_SIGNATURES
      }
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
      }
    }.getOrNull()
  }

  private fun detectSplitSignatureOrPackageMismatches(
    pm: PackageManager,
    baseApk: File?,
    basePackageName: String?,
    baseSigSha: String,
    allApks: List<File>,
  ): List<String> {
    if (baseApk == null || allApks.size <= 1) return emptyList()
    val mismatches = mutableListOf<String>()
    allApks.filter { it != baseApk }.forEach { split ->
      val splitInfo = queryArchiveInfo(pm, split)
      if (splitInfo == null) {
        if (basePackageName != null && baseSigSha != "unavailable") {
          mismatches += "${split.name} (unparseable)"
        }
        return@forEach
      }
      if (basePackageName != null && splitInfo.packageName != basePackageName) {
        mismatches += "${split.name} (package=${splitInfo.packageName})"
      }
      val (splitSha, _, _) = extractSignatureDetails(splitInfo)
      if (baseSigSha != "unavailable" && splitSha != baseSigSha) {
        mismatches += "${split.name} (signature mismatch)"
      }
    }
    return mismatches
  }

  private suspend fun persistInspectionReport(report: PackageInspectionReport) {
    val now = System.currentTimeMillis()
    val existing = coreRepository.getApp(report.packageName)
    val nextState = when {
      existing?.installState == SandboxInstallState.WORK_PROFILE_INSTALLED.name -> existing.installState
      report.inspectionVerdict == InspectionVerdict.VALID_VERIFIED ||
        report.inspectionVerdict == InspectionVerdict.VALID_NEEDS_REVIEW ->
        SandboxInstallState.INSPECTED.name
      else -> SandboxInstallState.STAGED.name
    }
    val entity = SandboxAppEntity(
      packageName = report.packageName,
      displayName = report.displayName,
      versionName = report.versionName,
      versionCode = report.versionCode,
      packageFormat = report.format.name,
      installState = nextState,
      isCloned = existing?.isCloned ?: false,
      sha256Signature = report.signingSha256,
      signerSubject = report.signerSubject,
      signatureStatus = report.signatureStatus.name,
      minSdk = report.minSdk,
      targetSdk = report.targetSdk,
      requestedPermissionsJson = JSONArray(report.requestedPermissions).toString(),
      riskScore = report.riskScore,
      splitCount = report.splitApks.size.coerceAtLeast(1),
      vaultPath = report.stagedVaultPath,
      sizeBytes = report.sizeBytes,
      installedAt = existing?.installedAt ?: now,
      updatedAt = now,
    )
    coreRepository.upsertApp(entity)
    if (coreRepository.getAppPolicy(report.packageName) == null) {
      coreRepository.upsertAppPolicy(
        AppSecurityPolicyEntity(
          packageName = report.packageName,
          allowSharedFiles = false,
          networkPolicyHint = "Work Profile VPN / Firewall Recommended",
          blockBackgroundLaunch = true,
          updatedAt = now,
        ),
      )
    }

    val summaryFile = File(report.stagedVaultPath, "inspection_report.json")
    summaryFile.writeText(
      JSONObject().apply {
        put("packageName", report.packageName)
        put("format", report.format.name)
        put("verdict", report.inspectionVerdict.name)
        put("archiveEntryCount", report.archiveEntryCount)
        put("archiveEntryLimit", report.archiveEntryLimit)
        put("archiveSha256", report.archiveSha256)
        put("signingSha256", report.signingSha256)
        put("signatureStatus", report.signatureStatus.name)
        put("riskScore", report.riskScore)
        put("splitCount", report.splitApks.size)
        put("rejectionReason", report.rejectionReason ?: "")
        put("disclaimer", report.disclaimer)
      }.toString(2),
    )

    storageManager.appendAuditLogLine(
      "PACKAGE_INSPECTED pkg=${report.packageName} format=${report.format.name} verdict=${report.inspectionVerdict.name} sig=${report.signatureStatus.name} entries=${report.archiveEntryCount} risk=${report.riskScore}",
    )
    coreRepository.logSecurityEvent(
      category = SecurityCategory.IMPORT,
      severity = when (report.inspectionVerdict) {
        InspectionVerdict.VALID_VERIFIED -> SecuritySeverity.INFO
        InspectionVerdict.VALID_NEEDS_REVIEW, InspectionVerdict.UNSIGNED_OR_INVALID_SIGNATURE, InspectionVerdict.SECURITY_LIMIT_EXCEEDED -> SecuritySeverity.WARNING
        InspectionVerdict.SPLIT_SIGNATURE_MISMATCH, InspectionVerdict.CORRUPTED_OR_TAMPERED -> SecuritySeverity.CRITICAL
      },
      packageName = report.packageName,
      title = "Inspected ${report.displayName}: ${report.inspectionVerdict.label}",
      detail = "${report.format.label} (${report.splitApks.size} APK part(s), ${report.archiveEntryCount} entries). Signature: ${report.signatureStatus.label}. Risk: ${report.riskScore}/100.",
    )
  }

  private fun detectFormat(file: File): PackageFormat {
    val ext = file.extension.lowercase()
    return when (ext) {
      "apks" -> PackageFormat.APKS
      "apkm" -> PackageFormat.APKM
      "xapk" -> PackageFormat.XAPK
      else -> PackageFormat.APK
    }
  }

  private fun extractSignatureDetails(pkgInfo: PackageInfo?): Triple<String, String, SignatureTrustStatus> {
    if (pkgInfo == null) {
      return Triple("unavailable", "No parsed PackageInfo", SignatureTrustStatus.UNSIGNED_OR_INVALID)
    }
    val rawCertBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val info = pkgInfo.signingInfo
      val signers = info?.apkContentsSigners ?: info?.signingCertificateHistory
      signers?.firstOrNull()?.toByteArray()
        ?: @Suppress("DEPRECATION") pkgInfo.signatures?.firstOrNull()?.toByteArray()
    } else {
      @Suppress("DEPRECATION")
      pkgInfo.signatures?.firstOrNull()?.toByteArray()
    }

    if (rawCertBytes == null || rawCertBytes.isEmpty()) {
      return Triple("none", "Unsigned APK", SignatureTrustStatus.UNSIGNED_OR_INVALID)
    }

    val sha256 = KeystoreVaultCipher.sha256Hex(rawCertBytes)
    val subject = runCatching {
      val cf = CertificateFactory.getInstance("X.509")
      val cert = cf.generateCertificate(ByteArrayInputStream(rawCertBytes)) as X509Certificate
      cert.subjectX500Principal.name
    }.getOrDefault("X.509 Certificate")

    return Triple(sha256, subject, SignatureTrustStatus.VERIFIED_SIGNER)
  }

  private fun computeFileSha256(file: File): String {
    val md = java.security.MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(16 * 1024)
    FileInputStream(file).use { fis ->
      while (true) {
        val read = fis.read(buf)
        if (read <= 0) break
        md.update(buf, 0, read)
      }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
  }
}
