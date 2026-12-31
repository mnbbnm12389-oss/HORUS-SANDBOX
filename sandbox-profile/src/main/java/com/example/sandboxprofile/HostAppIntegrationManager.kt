package com.example.sandboxprofile

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.db.SandboxAppEntity
import com.example.core.model.PackageFormat
import com.example.core.model.SandboxInstallState
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import com.example.core.model.SignatureTrustStatus
import com.example.core.repo.HorusCoreRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class HostAppCategory(val label: String) {
  CAMERA("Camera"),
  GALLERY("Gallery & Photos"),
  PHONE("Phone"),
  MESSAGES("Messages"),
  CALCULATOR("Calculator"),
  BROWSER("Browser"),
  SETTINGS("Settings"),
  OTHER("Installed Apps"),
}

data class HostAppInfo(
  val packageName: String,
  val label: String,
  val category: HostAppCategory,
  val isSystemApp: Boolean,
  val versionName: String = "",
  val versionCode: Long = 0L,
  val splitCount: Int = 1,
)

sealed interface CloneInstallState {
  data object Idle : CloneInstallState
  data object Extracting : CloneInstallState // جاري النسخ
  data object Installing : CloneInstallState // جاري التثبيت
  data class Installed(val message: String) : CloneInstallState // تم التثبيت
  data class Failed(val reason: String) : CloneInstallState // فشل التثبيت
}

class HostAppIntegrationManager(
  private val context: Context,
  private val coreRepository: HorusCoreRepository,
) {
  suspend fun queryLauncherHostApps(): List<HostAppInfo> = withContext(Dispatchers.IO) {
    val pm = context.packageManager

    // 1. Query all installed packages
    val installed = runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
      } else {
        @Suppress("DEPRECATION")
        pm.getInstalledPackages(0)
      }
    }.getOrDefault(emptyList())

    // 2. Query launcher activities
    val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
      addCategory(Intent.CATEGORY_LAUNCHER)
    }
    val launcherActivities = runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
      } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(launcherIntent, 0)
      }
    }.getOrDefault(emptyList())

    val launcherPkgs = launcherActivities.mapNotNull { it.activityInfo?.packageName }.toSet()

    val fromInstalled = installed.asSequence().mapNotNull { pkgInfo ->
      runCatching {
        val pkg = pkgInfo.packageName
        if (pkg == context.packageName) return@runCatching null
        val appInfo = pkgInfo.applicationInfo ?: return@runCatching null
        val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
        val isSys = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
        val vName = pkgInfo.versionName ?: ""
        val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
        else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
        val splits = (appInfo.splitSourceDirs?.size ?: 0) + 1
        HostAppInfo(
          packageName = pkg,
          label = label,
          category = classify(pkg, label),
          isSystemApp = isSys,
          versionName = vName,
          versionCode = vCode,
          splitCount = splits,
        )
      }.getOrNull()
    }

    val fromLauncher = launcherActivities.asSequence().mapNotNull { resInfo ->
      runCatching {
        val actInfo = resInfo.activityInfo ?: return@runCatching null
        val pkg = actInfo.packageName ?: return@runCatching null
        if (pkg == context.packageName) return@runCatching null
        val appInfo = actInfo.applicationInfo
        val label = runCatching { resInfo.loadLabel(pm).toString() }.getOrDefault(pkg)
        val isSys = appInfo?.let { (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 } ?: false
        val splits = (appInfo?.splitSourceDirs?.size ?: 0) + 1
        HostAppInfo(
          packageName = pkg,
          label = label,
          category = classify(pkg, label),
          isSystemApp = isSys,
          versionName = "",
          versionCode = 0L,
          splitCount = splits,
        )
      }.getOrNull()
    }

    (fromInstalled + fromLauncher)
      .distinctBy { it.packageName }
      .sortedWith(
        compareBy<HostAppInfo> {
          // Prioritize non-system launcher apps, then launcher system apps, then other apps
          if (it.packageName in launcherPkgs && !it.isSystemApp) 0
          else if (it.packageName in launcherPkgs) 1
          else if (!it.isSystemApp) 2
          else 3
        }.thenBy { it.category.ordinal }.thenBy { it.label.lowercase() },
      )
      .toList()
  }

  suspend fun extractAndStageHostApp(packageName: String): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
      val pm = context.packageManager
      val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
      } else {
        @Suppress("DEPRECATION")
        pm.getApplicationInfo(packageName, 0)
      }

      val sourcePath = appInfo.sourceDir ?: throw IllegalStateException("Source APK path not found for $packageName")
      val sourceFile = File(sourcePath)
      require(sourceFile.exists()) { "Source APK file does not exist at $sourcePath" }

      val stagingDir = File(context.cacheDir, "horus_clone_stage_$packageName").apply {
        if (exists()) deleteRecursively()
        mkdirs()
      }

      val targetBase = File(stagingDir, "base.apk")
      sourceFile.copyTo(targetBase, overwrite = true)

      appInfo.splitSourceDirs?.forEachIndexed { index, splitPath ->
        val splitFile = File(splitPath)
        if (splitFile.exists()) {
          val targetSplit = File(stagingDir, "split_$index.apk")
          splitFile.copyTo(targetSplit, overwrite = true)
        }
      }

      stagingDir
    }
  }

  suspend fun cloneHostAppToWorkProfile(
    packageName: String,
    workProfileManager: WorkProfileManager,
    onStateChange: (CloneInstallState) -> Unit,
  ): Result<Boolean> = withContext(Dispatchers.IO) {
    onStateChange(CloneInstallState.Extracting)

    // Check if package already exists inside Work Profile
    if (workProfileManager.verifyInstalledInWorkProfile(packageName)) {
      coreRepository.updateInstallState(packageName, SandboxInstallState.WORK_PROFILE_INSTALLED.name)
      val msg = "التطبيق مثبت ومؤكد وجوده بالفعل داخل بيئة HORUS Work Profile."
      onStateChange(CloneInstallState.Installed(msg))
      return@withContext Result.success(true)
    }

    // 1. Check profile status first
    val profileStatus = workProfileManager.inspectProfileStatus()
    if (!profileStatus.isProfileOwner) {
      val reason = "فشل التثبيت: بيئة HORUS Work Profile غير مفعلة بصلاحية Profile Owner على هذا الجهاز. لا يمكن تثبيت التطبيقات في بيئة العمل بدون تفعيل Work Profile أولاً. التطبيق الأصلي على الهاتف آمن ولم يتم تعديله أو حذفه."
      onStateChange(CloneInstallState.Failed(reason))
      return@withContext Result.failure(Exception(reason))
    }

    // 2. Try Direct System Installation via DevicePolicyManager (cleanest & fastest)
    onStateChange(CloneInstallState.Installing)
    val directSuccess = workProfileManager.installExistingHostPackage(packageName)
    if (directSuccess && workProfileManager.verifyInstalledInWorkProfile(packageName)) {
      registerInstalledCloneEntity(packageName)
      val msg = "تم تثبيت التطبيق بنجاح داخل HORUS Work Profile عبر واجهة النظام المباشرة."
      onStateChange(CloneInstallState.Installed(msg))
      return@withContext Result.success(true)
    }

    // 3. Fallback: Extract APK and Split APKs
    onStateChange(CloneInstallState.Extracting)
    val stageResult = extractAndStageHostApp(packageName)
    if (stageResult.isFailure) {
      val err = stageResult.exceptionOrNull()?.message ?: "تعذر استخراج ملفات APK الأصلية من التطبيق المثبت على الهاتف."
      val reason = "فشل استخراج ملفات APK: $err. التطبيق الأصلي على الهاتف آمن ولم يتم تعديله."
      onStateChange(CloneInstallState.Failed(reason))
      return@withContext Result.failure(Exception(reason))
    }
    val stagingDir = stageResult.getOrThrow()

    // Stage in Vault & Core Repository
    val stagingArchive = File(stagingDir, "base.apk")
    val sha = KeystoreVaultCipher.sha256Hex(stagingArchive.readBytes())
    val now = System.currentTimeMillis()
    val pm = context.packageManager
    val pkgInfo = runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageArchiveInfo(stagingArchive.absolutePath, PackageManager.PackageInfoFlags.of(0L))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageArchiveInfo(stagingArchive.absolutePath, 0)
      }
    }.getOrNull()
    val appLabel = runCatching {
      pkgInfo?.applicationInfo?.let { pm.getApplicationLabel(it).toString() }
    }.getOrNull() ?: packageName

    val hostCertsMatch = runCatching {
      val hostInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
      }
      val archInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pm.getPackageArchiveInfo(stagingArchive.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageArchiveInfo(stagingArchive.absolutePath, PackageManager.GET_SIGNATURES)
      }
      val hostSigners = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        hostInfo.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
      } else {
        @Suppress("DEPRECATION")
        hostInfo.signatures?.map { it.toCharsString() }?.toSet().orEmpty()
      }
      val archSigners = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        archInfo?.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
      } else {
        @Suppress("DEPRECATION")
        archInfo?.signatures?.map { it.toCharsString() }?.toSet().orEmpty()
      }
      hostSigners.isNotEmpty() && hostSigners == archSigners
    }.getOrDefault(false)

    val realMinSdk = pkgInfo?.applicationInfo?.minSdkVersion ?: 0
    val realTargetSdk = pkgInfo?.applicationInfo?.targetSdkVersion ?: 0

    val stagedEntity = SandboxAppEntity(
      packageName = packageName,
      displayName = appLabel,
      versionName = pkgInfo?.versionName ?: "",
      versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo?.longVersionCode ?: 0L
      else @Suppress("DEPRECATION") (pkgInfo?.versionCode?.toLong() ?: 0L),
      packageFormat = PackageFormat.APK.name,
      installState = SandboxInstallState.STAGED.name,
      isCloned = true,
      sha256Signature = sha,
      signerSubject = if (hostCertsMatch) "Matched Original Host Signer" else "Unverified Extracted APK",
      signatureStatus = if (hostCertsMatch) SignatureTrustStatus.VERIFIED_SIGNER.name else SignatureTrustStatus.UNSIGNED_OR_INVALID.name,
      minSdk = realMinSdk,
      targetSdk = realTargetSdk,
      requestedPermissionsJson = "[]",
      riskScore = if (hostCertsMatch) 10 else 35,
      splitCount = stagingDir.listFiles { f -> f.extension.equals("apk", ignoreCase = true) }?.size?.coerceAtLeast(1) ?: 1,
      vaultPath = stagingDir.absolutePath,
      sizeBytes = stagingArchive.length(),
      installedAt = now,
      updatedAt = now,
    )
    coreRepository.upsertApp(stagedEntity)

    // 4. Install via PackageInstaller into isolated profile
    onStateChange(CloneInstallState.Installing)
    val installOutcome = workProfileManager.installIntoIsolatedProfile(packageName, stagingDir.absolutePath)
    when (installOutcome) {
      is IsolatedInstallOutcome.SessionCommitted -> {
        // Poll OS verification AND real PackageInstaller broadcast callback
        var isNowInstalled = false
        var terminalCallback: PackageInstallCallbackResult? = null
        for (i in 1..6) {
          delay(500L)
          val cb = HorusInstallStatusTracker.latestFor(packageName)
          if (cb != null && (cb.isFailure || cb.requiresUserAction)) {
            terminalCallback = cb
            break
          }
          if (workProfileManager.verifyInstalledInWorkProfile(packageName)) {
            isNowInstalled = true
            break
          }
        }
        when {
          isNowInstalled -> {
            coreRepository.updateInstallState(packageName, SandboxInstallState.WORK_PROFILE_INSTALLED.name)
            val msg = "تم التحقق من تثبيت التطبيق فعليًا داخل HORUS Work Profile."
            onStateChange(CloneInstallState.Installed(msg))
            Result.success(true)
          }
          terminalCallback?.requiresUserAction == true -> {
            val reason = "يتطلب تدخل المستخدم: ${terminalCallback.statusLabel} — ${terminalCallback.statusMessage}"
            onStateChange(CloneInstallState.Failed(reason))
            Result.failure(Exception(reason))
          }
          terminalCallback?.isFailure == true -> {
            val reason = "رفض نظام Android التثبيت: ${terminalCallback.statusLabel} — ${terminalCallback.statusMessage}"
            onStateChange(CloneInstallState.Failed(reason))
            Result.failure(Exception(reason))
          }
          else -> {
            val reason = "فشل التحقق: تم إرسال ملفات APK إلى PackageInstaller (session #${installOutcome.sessionId}) لكن نظام Android لم يؤكد وجود التطبيق داخل Work Profile المعزول بعد انتهاء المهلة."
            onStateChange(CloneInstallState.Failed(reason))
            Result.failure(Exception(reason))
          }
        }
      }
      is IsolatedInstallOutcome.ProvisioningRequired -> {
        val reason = "فشل التثبيت: ${installOutcome.reason}"
        onStateChange(CloneInstallState.Failed(reason))
        Result.failure(Exception(reason))
      }
      is IsolatedInstallOutcome.VerificationFailed -> {
        val reason = "فشل التثبيت: فحص الأمان رفض الحزمة (${installOutcome.reason})"
        onStateChange(CloneInstallState.Failed(reason))
        Result.failure(Exception(reason))
      }
      is IsolatedInstallOutcome.Failed -> {
        val reason = "فشل التثبيت عبر PackageInstaller: ${installOutcome.reason}"
        onStateChange(CloneInstallState.Failed(reason))
        Result.failure(Exception(reason))
      }
    }
  }

  private suspend fun registerInstalledCloneEntity(packageName: String) {
    val pm = context.packageManager
    val pkgInfo = runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(packageName, 0)
      }
    }.getOrNull()
    val appInfo = pkgInfo?.applicationInfo
    val label = appInfo?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() } ?: packageName
    val vName = pkgInfo?.versionName ?: ""
    val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo?.longVersionCode ?: 0L
    else @Suppress("DEPRECATION") (pkgInfo?.versionCode?.toLong() ?: 0L)
    val now = System.currentTimeMillis()
    val entity = SandboxAppEntity(
      packageName = packageName,
      displayName = label,
      versionName = vName,
      versionCode = vCode,
      packageFormat = PackageFormat.APK.name,
      installState = SandboxInstallState.WORK_PROFILE_INSTALLED.name,
      isCloned = true,
      sha256Signature = "device_installed",
      signerSubject = "OS Managed Profile Verified",
      signatureStatus = SignatureTrustStatus.VERIFIED_SIGNER.name,
      minSdk = appInfo?.minSdkVersion ?: 0,
      targetSdk = appInfo?.targetSdkVersion ?: 0,
      requestedPermissionsJson = "[]",
      riskScore = 5,
      splitCount = (appInfo?.splitSourceDirs?.size ?: 0) + 1,
      vaultPath = appInfo?.sourceDir ?: "",
      sizeBytes = appInfo?.sourceDir?.let { File(it).length() } ?: 0L,
      installedAt = now,
      updatedAt = now,
    )
    coreRepository.upsertApp(entity)
  }

  suspend fun launchHostApp(packageName: String): Boolean = withContext(Dispatchers.Main) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } ?: return@withContext false

    val started = runCatching {
      context.startActivity(intent)
      true
    }.getOrDefault(false)

    if (started) {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.HOST_LAUNCH,
        severity = SecuritySeverity.INFO,
        packageName = packageName,
        title = "Launched host application",
        detail = "Started $packageName via standard Android launcher Intent without cloning or copying APK.",
      )
    }
    started
  }

  private fun classify(pkg: String, label: String): HostAppCategory {
    val combined = "${pkg.lowercase()} ${label.lowercase()}"
    return when {
      "camera" in combined -> HostAppCategory.CAMERA
      "gallery" in combined || "photos" in combined -> HostAppCategory.GALLERY
      "dialer" in combined || "phone" in combined || "telecom" in combined -> HostAppCategory.PHONE
      "messaging" in combined || "messages" in combined || "sms" in combined -> HostAppCategory.MESSAGES
      "calculator" in combined -> HostAppCategory.CALCULATOR
      "browser" in combined || "chrome" in combined || "firefox" in combined -> HostAppCategory.BROWSER
      "settings" in combined -> HostAppCategory.SETTINGS
      else -> HostAppCategory.OTHER
    }
  }
}
