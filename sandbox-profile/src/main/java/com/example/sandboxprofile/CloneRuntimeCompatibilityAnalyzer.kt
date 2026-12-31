package com.example.sandboxprofile

import android.content.pm.PackageInfo
import android.os.Build
import com.example.core.model.CloneCompatibilityBlocker
import com.example.core.model.CloneExecutionBackend
import com.example.core.model.CloneRuntimeCompatibility
import com.example.core.model.SecuritySeverity
import com.example.packageengine.SplitBundleAnalysis

/**
 * Performs honest static compatibility analysis for cloned Android applications.
 * Never claims arbitrary unmodified APKs can run in-process on stock unprivileged Android 14–16.
 */
object CloneRuntimeCompatibilityAnalyzer {
  private val gmsIndicators = setOf(
    "com.google.android.gms",
    "com.google.android.c2dm.permission.RECEIVE",
    "com.google.android.providers.gsf.permission.READ_GSERVICES",
    "com.android.vending.BILLING",
  )

  private val drmOrIntegrityIndicators = setOf(
    "com.android.vending.CHECK_LICENSE",
    "com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE",
  )

  private val privilegedPermissionIndicators = setOf(
    "android.permission.BIND_DEVICE_ADMIN",
    "android.permission.WRITE_SECURE_SETTINGS",
    "android.permission.READ_PRIVILEGED_PHONE_STATE",
    "android.permission.INSTALL_PACKAGES",
    "android.permission.DELETE_PACKAGES",
    "android.permission.SYSTEM_ALERT_WINDOW",
    "android.permission.BIND_ACCESSIBILITY_SERVICE",
  )

  private val dangerousRuntimePermissions = setOf(
    "android.permission.CAMERA",
    "android.permission.RECORD_AUDIO",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_COARSE_LOCATION",
    "android.permission.ACCESS_BACKGROUND_LOCATION",
    "android.permission.READ_CONTACTS",
    "android.permission.WRITE_CONTACTS",
    "android.permission.READ_CALL_LOG",
    "android.permission.READ_SMS",
    "android.permission.SEND_SMS",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.BLUETOOTH_CONNECT",
    "android.permission.BLUETOOTH_SCAN",
    "android.permission.READ_MEDIA_IMAGES",
    "android.permission.READ_MEDIA_VIDEO",
    "android.permission.READ_MEDIA_AUDIO",
    "android.permission.READ_PHONE_STATE",
  )

  fun analyze(
    packageName: String,
    pkgInfo: PackageInfo?,
    splitAnalysis: SplitBundleAnalysis,
    obbFiles: List<String>,
    hasLauncherActivity: Boolean,
    workProfileVerified: Boolean,
    hostSdkInt: Int = Build.VERSION.SDK_INT,
    hostSupportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty().ifEmpty { listOf("arm64-v8a") },
  ): CloneRuntimeCompatibility {
    val permissions = pkgInfo?.requestedPermissions?.toList().orEmpty()
    val runtimePerms = permissions.filter { it in dangerousRuntimePermissions }
    val requiresGms = permissions.any { it in gmsIndicators } ||
      pkgInfo?.applicationInfo?.metaData?.keySet()?.any { it.contains("com.google.android.gms", ignoreCase = true) } == true
    val hasDrmOrIntegrity = permissions.any { it in drmOrIntegrityIndicators }
    val hasPrivileged = permissions.any { it in privilegedPermissionIndicators }

    val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && pkgInfo?.applicationInfo != null) {
      pkgInfo.applicationInfo!!.minSdkVersion
    } else {
      0
    }
    val minSdkCompatible = minSdk <= 0 || minSdk <= hostSdkInt

    val blockers = mutableListOf<CloneCompatibilityBlocker>()

    if (splitAnalysis.hasMissingBaseApk) {
      blockers += CloneCompatibilityBlocker(
        code = "MISSING_BASE_APK",
        severity = SecuritySeverity.CRITICAL,
        title = "Base APK missing",
        detail = "The bundle does not contain a valid base.apk and cannot be cloned or launched.",
      )
    }

    if (!splitAnalysis.isAbiCompatible) {
      blockers += CloneCompatibilityBlocker(
        code = "ABI_INCOMPATIBLE",
        severity = SecuritySeverity.CRITICAL,
        title = "Incompatible native ABI",
        detail = "Provides ${splitAnalysis.allNativeAbis.joinToString(", ")} but host supports ${hostSupportedAbis.joinToString(", ")}.",
      )
    }

    if (!minSdkCompatible) {
      blockers += CloneCompatibilityBlocker(
        code = "MIN_SDK_TOO_HIGH",
        severity = SecuritySeverity.CRITICAL,
        title = "Android version too old",
        detail = "App requires API $minSdk, but device runs API $hostSdkInt.",
      )
    }

    if (requiresGms) {
      blockers += CloneCompatibilityBlocker(
        code = "GMS_DEPENDENCY",
        severity = SecuritySeverity.WARNING,
        title = "Google Play Services dependency",
        detail = "App declares GMS/Firebase/Billing permissions; full functionality requires Play Services in the active OS execution user.",
      )
    }

    if (hasDrmOrIntegrity) {
      blockers += CloneCompatibilityBlocker(
        code = "DRM_OR_INTEGRITY",
        severity = SecuritySeverity.WARNING,
        title = "DRM / Play Licensing / Integrity signals",
        detail = "App references CHECK_LICENSE or Play Store referrer; anti-tamper/hardware integrity checks may reject virtualized or re-signed execution.",
      )
    }

    if (hasPrivileged) {
      blockers += CloneCompatibilityBlocker(
        code = "PRIVILEGED_PERMISSIONS",
        severity = SecuritySeverity.WARNING,
        title = "Special system privileges requested",
        detail = "App requests special permissions (e.g., overlay, accessibility, device admin, or install packages) that cannot be silently granted inside an unprivileged container.",
      )
    }

    // Honest OS boundary explanation for arbitrary third-party APK execution
    if (!workProfileVerified) {
      blockers += CloneCompatibilityBlocker(
        code = "UNPRIVILEGED_EXECUTION_BOUNDARY",
        severity = SecuritySeverity.WARNING,
        title = "External APK execution requires OS-isolated runtime",
        detail = "Standard unprivileged Android apps cannot safely load arbitrary third-party .dex/.so bytecode in-process due to Android 14+ writable-DEX restrictions, hidden-API blocks, and Google Play DCL policy.",
      )
    }

    val isStructurallyIncompatible = splitAnalysis.hasMissingBaseApk || !splitAnalysis.isAbiCompatible || !minSdkCompatible

    val backend = when {
      isStructurallyIncompatible -> CloneExecutionBackend.INCOMPATIBLE
      workProfileVerified -> CloneExecutionBackend.OPTIONAL_WORK_PROFILE
      else -> CloneExecutionBackend.ISOLATED_CONTAINER_ONLY
    }

    val summary = when (backend) {
      CloneExecutionBackend.OPTIONAL_WORK_PROFILE ->
        "Verified in optional OS Managed Work Profile; launches as a real isolated OS task."
      CloneExecutionBackend.ISOLATED_CONTAINER_ONLY ->
        "Isolated clone environment (APK, Data, Cache, OBB, Config, Logs) created inside HORUS without Work Profile. Unmodified third-party APK bytecode cannot be executed in-process on stock unprivileged Android."
      CloneExecutionBackend.INCOMPATIBLE ->
        blockers.firstOrNull { it.severity == SecuritySeverity.CRITICAL }?.detail
          ?: "Package is incompatible with this device."
    }

    return CloneRuntimeCompatibility(
      packageName = packageName,
      canStageEnvironment = !isStructurallyIncompatible,
      canLaunchArbitraryCodeInProcess = false, // Honest: never fakes in-process DCL virtualization
      hasLauncherActivity = hasLauncherActivity,
      activitiesCount = pkgInfo?.activities?.size ?: 0,
      servicesCount = pkgInfo?.services?.size ?: 0,
      receiversCount = pkgInfo?.receivers?.size ?: 0,
      providersCount = pkgInfo?.providers?.size ?: 0,
      runtimePermissions = runtimePerms,
      nativeAbisFound = splitAnalysis.allNativeAbis,
      matchedHostAbi = splitAnalysis.matchedHostAbi,
      obbFiles = obbFiles,
      requiresGooglePlayServices = requiresGms,
      hasDrmOrIntegritySignals = hasDrmOrIntegrity,
      hasPrivilegedPermissions = hasPrivileged,
      minSdkCompatible = minSdkCompatible,
      backend = backend,
      blockers = blockers,
      summary = summary,
    )
  }
}
