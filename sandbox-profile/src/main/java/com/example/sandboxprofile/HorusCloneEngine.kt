package com.example.sandboxprofile

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.db.SandboxAppEntity
import com.example.core.model.CloneExecutionBackend
import com.example.core.model.CloneRecordSummary
import com.example.core.model.CloneRuntimeCompatibility
import com.example.core.model.CloneWorkflowStage
import com.example.core.model.PackageFormat
import com.example.core.model.SandboxInstallState
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import com.example.core.model.SignatureTrustStatus
import com.example.core.repo.HorusCoreRepository
import com.example.packageengine.PackageInspectionReport
import com.example.packageengine.SplitBundleAnalyzer
import com.example.storage.CloneEnvironmentStorage
import com.example.storage.HorusStorageManager
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class CloneProgressEvent(
  val packageName: String,
  val stage: CloneWorkflowStage,
  val message: String,
  val compatibility: CloneRuntimeCompatibility? = null,
  val backend: CloneExecutionBackend? = null,
)

/**
 * Work-Profile-independent cloning & isolated environment engine for HORUS SANDBOX.
 *
 * Implements the real 7-stage lifecycle:
 *   Preparing -> Extracting -> Installing -> Configuring -> Verifying -> Ready / Failed
 *
 * Guarantees:
 * - Zero mandatory dependency on Android Work Profile or DevicePolicyManager.
 * - Never silently installs into the phone's personal profile.
 * - Creates genuine isolated storage compartments inside HORUS_SANDBOX/Applications/[PackageName]/.
 * - Preserves host apps & host data untouched.
 * - Cleans up incomplete clone environments automatically on failure.
 * - Persists clone metadata in Room AND Configuration/clone_manifest.json across restarts.
 * - Clearly distinguishes between isolated container readiness and optional Work Profile OS execution.
 */
class HorusCloneEngine(
  private val context: Context,
  private val storageManager: HorusStorageManager,
  private val cloneStorage: CloneEnvironmentStorage,
  private val coreRepository: HorusCoreRepository,
  private val workProfileManager: WorkProfileManager? = null,
) {
  internal var archiveInfoProvider: ((File) -> PackageInfo?)? = null

  suspend fun cloneInstalledHostApp(
    packageName: String,
    onProgress: (CloneProgressEvent) -> Unit,
  ): Result<CloneRecordSummary> = withContext(Dispatchers.IO) {
    val createdNewEnv = !cloneStorage.hasCompleteStructure(packageName)
    runCatching {
      onProgress(
        CloneProgressEvent(
          packageName = packageName,
          stage = CloneWorkflowStage.PREPARING,
          message = "فحص معلومات التطبيق المثبت وتجهيز بيئة العزل…",
        ),
      )

      val pm = context.packageManager
      val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
      } else {
        @Suppress("DEPRECATION")
        pm.getApplicationInfo(packageName, 0)
      }
      val sourceApk = File(appInfo.sourceDir ?: error("Source APK path unavailable for $packageName"))
      require(sourceApk.exists() && sourceApk.isFile) { "Source APK file not readable for $packageName" }

      val displayName = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(packageName)
      val pkgInfo = runCatching {
        val flags = PackageManager.GET_PERMISSIONS or
          PackageManager.GET_ACTIVITIES or
          PackageManager.GET_SERVICES or
          PackageManager.GET_RECEIVERS or
          PackageManager.GET_PROVIDERS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageInfo(packageName, flags)
        }
      }.getOrNull()

      onProgress(
        CloneProgressEvent(
          packageName = packageName,
          stage = CloneWorkflowStage.EXTRACTING,
          message = "نسخ ملف APK الأساسي والملفات المقسمة (Splits) دون تعديل التطبيق الأصلي…",
        ),
      )

      val env = cloneStorage.createOrGetEnvironment(packageName)
      val apkDir = File(env.apkDirPath).apply { mkdirs() }
      val copiedApks = mutableListOf<File>()

      val destBase = File(apkDir, "base.apk")
      sourceApk.copyTo(destBase, overwrite = true)
      copiedApks += destBase

      appInfo.splitSourceDirs?.forEachIndexed { idx, splitPath ->
        val splitFile = File(splitPath)
        if (splitFile.exists() && splitFile.isFile) {
          val safeName = splitFile.name.takeIf { it.endsWith(".apk", ignoreCase = true) } ?: "split_$idx.apk"
          val destSplit = File(apkDir, safeName)
          splitFile.copyTo(destSplit, overwrite = true)
          copiedApks += destSplit
        }
      }

      val hasLauncher = runCatching { pm.getLaunchIntentForPackage(packageName) != null }.getOrDefault(false)
      val format = if (copiedApks.size > 1) PackageFormat.APKS else PackageFormat.APK

      finalizeCloneEnvironment(
        packageName = packageName,
        displayName = displayName,
        versionName = pkgInfo?.versionName ?: "unknown",
        versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo?.longVersionCode ?: 0L
        else @Suppress("DEPRECATION") (pkgInfo?.versionCode?.toLong() ?: 0L),
        format = format,
        pkgInfo = pkgInfo,
        apkFiles = copiedApks,
        obbFiles = emptyList(),
        hasLauncherActivity = hasLauncher,
        signatureStatus = SignatureTrustStatus.VERIFIED_SIGNER,
        signerSubject = "Extracted from host package",
        onProgress = onProgress,
      )
    }.onFailure { err ->
      if (createdNewEnv) {
        cloneStorage.removeCloneEnvironment(packageName)
      }
      val reason = err.message ?: "Unknown cloning failure"
      onProgress(
        CloneProgressEvent(
          packageName = packageName,
          stage = CloneWorkflowStage.FAILED,
          message = "فشل الاستنساخ: $reason",
          backend = CloneExecutionBackend.INCOMPATIBLE,
        ),
      )
      coreRepository.logSecurityEvent(
        category = SecurityCategory.PROFILE,
        severity = SecuritySeverity.WARNING,
        packageName = packageName,
        title = "Clone failed & rolled back",
        detail = "Cleaned incomplete environment for $packageName: $reason",
      )
    }
  }

  suspend fun cloneFromInspectionReport(
    report: PackageInspectionReport,
    onProgress: (CloneProgressEvent) -> Unit,
  ): Result<CloneRecordSummary> = withContext(Dispatchers.IO) {
    val packageName = report.packageName
    val createdNewEnv = !cloneStorage.hasCompleteStructure(packageName)
    runCatching {
      onProgress(
        CloneProgressEvent(
          packageName = packageName,
          stage = CloneWorkflowStage.PREPARING,
          message = "تجهيز بيئة العزل لحزمة ${report.format.label}…",
        ),
      )

      val stageDir = File(report.stagedVaultPath)
      require(stageDir.exists() && stageDir.isDirectory) { "Staged package directory missing: ${report.stagedVaultPath}" }

      val sourceApks = stageDir.walkTopDown()
        .filter { it.isFile && it.extension.equals("apk", ignoreCase = true) && it.length() > 0L }
        .toList()
      require(sourceApks.isNotEmpty()) { "No valid APK files found inside staged archive." }

      onProgress(
        CloneProgressEvent(
          packageName = packageName,
          stage = CloneWorkflowStage.EXTRACTING,
          message = "نقل ملفات APK/Splits وملفات OBB إلى البيئة المعزولة…",
        ),
      )

      val env = cloneStorage.createOrGetEnvironment(packageName)
      val apkDir = File(env.apkDirPath).apply { mkdirs() }
      val obbDir = File(env.obbDirPath).apply { mkdirs() }

      val copiedApks = mutableListOf<File>()
      sourceApks.forEach { src ->
        val dst = File(apkDir, src.name)
        if (src.canonicalFile != dst.canonicalFile) {
          src.copyTo(dst, overwrite = true)
        }
        copiedApks += dst
      }

      val copiedObbs = mutableListOf<String>()
      val stagedObbFiles = report.obbExtractedPaths.map { File(it) }.filter { it.exists() && it.isFile }
      stagedObbFiles.forEach { srcObb ->
        val dstObb = cloneStorage.resolveSafeCloneFile(packageName, "OBB", srcObb.name)
        if (srcObb.canonicalFile != dstObb.canonicalFile) {
          srcObb.copyTo(dstObb, overwrite = true)
        }
        copiedObbs += dstObb.name
      }

      val baseApk = copiedApks.firstOrNull { it.name.equals("base.apk", ignoreCase = true) } ?: copiedApks.first()
      val pkgInfo = queryArchiveInfo(baseApk)

      finalizeCloneEnvironment(
        packageName = packageName,
        displayName = report.displayName,
        versionName = report.versionName,
        versionCode = report.versionCode,
        format = report.format,
        pkgInfo = pkgInfo,
        apkFiles = copiedApks,
        obbFiles = copiedObbs,
        hasLauncherActivity = report.activitiesCount > 0,
        signatureStatus = report.signatureStatus,
        signerSubject = report.signerSubject,
        onProgress = onProgress,
      )
    }.onFailure { err ->
      if (createdNewEnv) {
        cloneStorage.removeCloneEnvironment(packageName)
      }
      val reason = err.message ?: "Unknown bundle clone failure"
      onProgress(
        CloneProgressEvent(
          packageName = packageName,
          stage = CloneWorkflowStage.FAILED,
          message = "فشل استنساخ الحزمة: $reason",
          backend = CloneExecutionBackend.INCOMPATIBLE,
        ),
      )
    }
  }

  private suspend fun finalizeCloneEnvironment(
    packageName: String,
    displayName: String,
    versionName: String,
    versionCode: Long,
    format: PackageFormat,
    pkgInfo: PackageInfo?,
    apkFiles: List<File>,
    obbFiles: List<String>,
    hasLauncherActivity: Boolean,
    signatureStatus: SignatureTrustStatus,
    signerSubject: String,
    onProgress: (CloneProgressEvent) -> Unit,
  ): CloneRecordSummary {
    val env = cloneStorage.createOrGetEnvironment(packageName)

    // Stage 3: INSTALLING / Registering splits & compatibility
    onProgress(
      CloneProgressEvent(
        packageName = packageName,
        stage = CloneWorkflowStage.INSTALLING,
        message = "تحليل ملفات Splits والمكتبات الأصلية (ABI) وتسجيل النسخة…",
      ),
    )

    val splitAnalysis = SplitBundleAnalyzer.analyze(apkFiles = apkFiles)
    if (splitAnalysis.hasMissingBaseApk || !splitAnalysis.isAbiCompatible) {
      val reason = splitAnalysis.rejectionReasons.joinToString(" | ").ifBlank { "Package incompatible with device." }
      throw IllegalStateException(reason)
    }

    val verifiedInWorkProfile = runCatching {
      workProfileManager?.verifyInstalledInWorkProfile(packageName) == true
    }.getOrDefault(false)

    val compatibility = CloneRuntimeCompatibilityAnalyzer.analyze(
      packageName = packageName,
      pkgInfo = pkgInfo,
      splitAnalysis = splitAnalysis,
      obbFiles = obbFiles,
      hasLauncherActivity = hasLauncherActivity,
      workProfileVerified = verifiedInWorkProfile,
    )

    if (!compatibility.canStageEnvironment) {
      throw IllegalStateException(compatibility.summary)
    }

    // Stage 4: CONFIGURING isolated environment manifests, native ABI index, permissions & logs
    onProgress(
      CloneProgressEvent(
        packageName = packageName,
        stage = CloneWorkflowStage.CONFIGURING,
        message = "إنشاء مجلدات Data وCache وOBB وConfiguration المعزولة…",
      ),
    )

    val baseApk = splitAnalysis.baseApkFile ?: apkFiles.first()
    val baseSha = computeFileSha256(baseApk)
    val now = System.currentTimeMillis()

    // Write native ABI inventory (never executes untrusted .so code in-process)
    val nativeManifest = JSONObject().apply {
      put("packageName", packageName)
      put("detectedAbis", JSONArray(splitAnalysis.allNativeAbis))
      put("matchedHostAbi", splitAnalysis.matchedHostAbi ?: "")
      put("abiCompatible", splitAnalysis.isAbiCompatible)
      put("hostSupportedAbis", JSONArray(Build.SUPPORTED_ABIS?.toList().orEmpty()))
    }
    cloneStorage.resolveSafeCloneFile(packageName, "NativeLibraries", "native_abi_manifest.json")
      .writeText(nativeManifest.toString(2), Charsets.UTF_8)

    // Write permissions snapshot
    val permsJson = JSONObject().apply {
      put("requested", JSONArray(pkgInfo?.requestedPermissions?.toList().orEmpty()))
      put("runtimeDangerous", JSONArray(compatibility.runtimePermissions))
      put("requiresGms", compatibility.requiresGooglePlayServices)
      put("hasDrmOrIntegrity", compatibility.hasDrmOrIntegritySignals)
      put("hasPrivilegedPermissions", compatibility.hasPrivilegedPermissions)
    }
    cloneStorage.writeCloneConfig(packageName, "permissions.json", permsJson.toString(2))

    // Write compatibility report
    val compatJson = JSONObject().apply {
      put("backend", compatibility.backend.name)
      put("canLaunchArbitraryCodeInProcess", compatibility.canLaunchArbitraryCodeInProcess)
      put("hasLauncherActivity", compatibility.hasLauncherActivity)
      put("activitiesCount", compatibility.activitiesCount)
      put("servicesCount", compatibility.servicesCount)
      put("receiversCount", compatibility.receiversCount)
      put("providersCount", compatibility.providersCount)
      put("minSdkCompatible", compatibility.minSdkCompatible)
      put("summary", compatibility.summary)
      put("blockers", JSONArray().apply {
        compatibility.blockers.forEach { b ->
          put(JSONObject().apply {
            put("code", b.code)
            put("severity", b.severity.name)
            put("title", b.title)
            put("detail", b.detail)
          })
        }
      })
    }
    cloneStorage.writeCloneConfig(packageName, "runtime_compat.json", compatJson.toString(2))

    // Initialize isolated Data compartment sentinel (never copies host private data!)
    val initPayload = JSONObject().apply {
      put("packageName", packageName)
      put("createdAt", now)
      put("hostPrivateDataCopied", false)
      put("note", "Fresh isolated HORUS clone storage. Host private app data is never accessed or modified.")
    }.toString().toByteArray(Charsets.UTF_8)
    cloneStorage.writeClonePrivateData(packageName, "clone_init.json", initPayload)

    // Stage 5: VERIFYING structure, files, and isolation
    onProgress(
      CloneProgressEvent(
        packageName = packageName,
        stage = CloneWorkflowStage.VERIFYING,
        message = "التحقق من سلامة البيئة المعزولة وبنية الملفات والتوافق…",
      ),
    )

    check(cloneStorage.hasCompleteStructure(packageName)) {
      "Clone environment structure verification failed for $packageName"
    }
    check(baseApk.exists() && baseApk.length() > 0L) {
      "Base APK verification failed inside clone compartment."
    }

    val verifiedRead = cloneStorage.readClonePrivateData(packageName, "clone_init.json")
    check(verifiedRead != null && verifiedRead.isNotEmpty()) {
      "Encrypted isolated Data/ compartment verification failed."
    }

    val finalStage = if (verifiedInWorkProfile) {
      CloneWorkflowStage.READY
    } else {
      CloneWorkflowStage.STAGED_ONLY
    }
    val executionBlocker = if (verifiedInWorkProfile) {
      ""
    } else {
      "لا يوجد محرك تشغيل فعلي متاح لتنفيذ شيفرة APK خارجية بدون Work Profile أو محرك NDK افتراضي (خارج قيود Android 14–16 وسياسة Play DCL)."
    }

    val manifestJson = JSONObject().apply {
      put("packageName", packageName)
      put("displayName", displayName)
      put("versionName", versionName)
      put("versionCode", versionCode)
      put("format", format.name)
      put("stage", finalStage.name)
      put("backend", compatibility.backend.name)
      put("canLaunchRealApp", verifiedInWorkProfile)
      put("executionBlockerSummary", executionBlocker)
      put("baseApkSha256", baseSha)
      put("apkCount", apkFiles.size)
      put("obbCount", obbFiles.size)
      put("nativeAbis", JSONArray(splitAnalysis.allNativeAbis))
      put("createdAt", now)
      put("updatedAt", now)
    }
    cloneStorage.writeCloneConfig(packageName, "clone_manifest.json", manifestJson.toString(2))
    cloneStorage.appendCloneLog(
      packageName,
      line = "${if (verifiedInWorkProfile) "CLONE_READY" else "CLONE_STAGED_ONLY"} pkg=$packageName format=${format.name} backend=${compatibility.backend.name} canLaunchRealApp=$verifiedInWorkProfile apks=${apkFiles.size} obbs=${obbFiles.size} abis=${splitAnalysis.allNativeAbis.joinToString(",")}",
    )

    // Persist in Room (preserving optional Work Profile install state if genuinely verified)
    val dbState = if (verifiedInWorkProfile) {
      SandboxInstallState.WORK_PROFILE_INSTALLED.name
    } else {
      SandboxInstallState.INSPECTED.name
    }
    val existing = coreRepository.getApp(packageName)
    val entity = SandboxAppEntity(
      packageName = packageName,
      displayName = displayName,
      versionName = versionName,
      versionCode = versionCode,
      packageFormat = format.name,
      installState = dbState,
      isCloned = true,
      sha256Signature = baseSha,
      signerSubject = signerSubject,
      signatureStatus = signatureStatus.name,
      minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) pkgInfo?.applicationInfo?.minSdkVersion ?: 0 else 0,
      targetSdk = pkgInfo?.applicationInfo?.targetSdkVersion ?: 0,
      requestedPermissionsJson = JSONArray(pkgInfo?.requestedPermissions?.toList().orEmpty()).toString(),
      riskScore = existing?.riskScore ?: if (compatibility.hasDrmOrIntegritySignals) 35 else 10,
      splitCount = apkFiles.size,
      vaultPath = env.rootPath,
      sizeBytes = cloneStorage.totalBytes(packageName),
      installedAt = existing?.installedAt ?: now,
      updatedAt = now,
    )
    coreRepository.upsertApp(entity)

    storageManager.appendAuditLogLine(
      "CLONE_CREATED pkg=$packageName backend=${compatibility.backend.name} apks=${apkFiles.size} obbs=${obbFiles.size}",
    )
    coreRepository.logSecurityEvent(
      category = SecurityCategory.PROFILE,
      severity = SecuritySeverity.INFO,
      packageName = packageName,
      title = "Clone environment prepared",
      detail = "${displayName} (${format.label}, ${apkFiles.size} APK part(s), ${obbFiles.size} OBB). Backend: ${compatibility.backend.labelEn}.",
    )

    val summaryMessage = if (verifiedInWorkProfile) {
      "التطبيق مثبّت وموثق داخل Work Profile الاختياري — جاهز لتشغيل واجهته الحقيقية."
    } else {
      "تم استخراج الحزمة وتهيئة البيئة التخزينية المعزولة فقط. لا يمكن تشغيل واجهة التطبيق الحقيقية بدون Work Profile أو محرك افتراضي أصلي (NDK)."
    }

    onProgress(
      CloneProgressEvent(
        packageName = packageName,
        stage = finalStage,
        message = summaryMessage,
        compatibility = compatibility,
        backend = compatibility.backend,
      ),
    )

    return CloneRecordSummary(
      packageName = packageName,
      displayName = displayName,
      versionName = versionName,
      versionCode = versionCode,
      format = format,
      stage = finalStage,
      executionBackend = compatibility.backend,
      environmentCreated = true,
      apkCount = apkFiles.size,
      obbCount = obbFiles.size,
      nativeAbiCount = splitAnalysis.allNativeAbis.size,
      totalBytes = cloneStorage.totalBytes(packageName),
      createdAt = existing?.installedAt ?: now,
      updatedAt = now,
      canOpenInContainer = false,
      canLaunchWorkProfileTask = verifiedInWorkProfile,
      canLaunchRealApp = verifiedInWorkProfile,
      canInspectDiagnostics = true,
      executionBlockerSummary = executionBlocker,
      statusMessage = summaryMessage,
    )
  }

  fun readCloneSummary(packageName: String, verifiedInWorkProfile: Boolean): CloneRecordSummary? {
    val raw = cloneStorage.readCloneConfig(packageName, "clone_manifest.json") ?: return null
    return runCatching {
      val json = JSONObject(raw)
      val backend = if (verifiedInWorkProfile) {
        CloneExecutionBackend.OPTIONAL_WORK_PROFILE
      } else {
        runCatching { CloneExecutionBackend.valueOf(json.optString("backend")) }
          .getOrDefault(CloneExecutionBackend.ISOLATED_CONTAINER_ONLY)
      }
      val persistedStage = runCatching { CloneWorkflowStage.valueOf(json.optString("stage", "STAGED_ONLY")) }
        .getOrDefault(CloneWorkflowStage.STAGED_ONLY)
      // Truthful guard: older manifests written as READY without Work Profile must be treated as STAGED_ONLY.
      val effectiveStage = when {
        verifiedInWorkProfile -> CloneWorkflowStage.READY
        backend == CloneExecutionBackend.INCOMPATIBLE -> CloneWorkflowStage.FAILED
        persistedStage == CloneWorkflowStage.READY -> CloneWorkflowStage.STAGED_ONLY
        else -> persistedStage
      }
      val envCreated = cloneStorage.hasCompleteStructure(packageName)
      val blocker = if (verifiedInWorkProfile) {
        ""
      } else {
        json.optString("executionBlockerSummary").ifBlank {
          "لا يوجد محرك تشغيل فعلي متاح لتنفيذ شيفرة APK خارجية بدون Work Profile أو محرك NDK افتراضي."
        }
      }
      CloneRecordSummary(
        packageName = packageName,
        displayName = json.optString("displayName", packageName),
        versionName = json.optString("versionName", "unknown"),
        versionCode = json.optLong("versionCode", 0L),
        format = runCatching { PackageFormat.valueOf(json.optString("format", "APK")) }.getOrDefault(PackageFormat.APK),
        stage = effectiveStage,
        executionBackend = backend,
        environmentCreated = envCreated,
        apkCount = json.optInt("apkCount", 1),
        obbCount = json.optInt("obbCount", 0),
        nativeAbiCount = json.optJSONArray("nativeAbis")?.length() ?: 0,
        totalBytes = cloneStorage.totalBytes(packageName),
        createdAt = json.optLong("createdAt", 0L),
        updatedAt = json.optLong("updatedAt", 0L),
        canOpenInContainer = false,
        canLaunchWorkProfileTask = verifiedInWorkProfile,
        canLaunchRealApp = verifiedInWorkProfile,
        canInspectDiagnostics = envCreated,
        executionBlockerSummary = blocker,
        statusMessage = if (verifiedInWorkProfile) {
          "التطبيق مثبّت وموثق داخل Work Profile الاختياري — جاهز للتشغيل الفعلي."
        } else {
          backend.labelAr
        },
      )
    }.getOrNull()
  }

  private fun queryArchiveInfo(apkFile: File): PackageInfo? {
    archiveInfoProvider?.invoke(apkFile)?.let { return it }
    val flags = PackageManager.GET_PERMISSIONS or
      PackageManager.GET_ACTIVITIES or
      PackageManager.GET_SERVICES or
      PackageManager.GET_RECEIVERS or
      PackageManager.GET_PROVIDERS
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
      }
    }.getOrNull()
  }

  private fun computeFileSha256(file: File): String {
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
}
