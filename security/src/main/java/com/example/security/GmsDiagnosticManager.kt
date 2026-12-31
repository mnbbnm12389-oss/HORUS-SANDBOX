package com.example.security

import android.accounts.AccountManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager
import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import com.example.core.repo.HorusCoreRepository
import com.example.storage.HorusStorageManager
import com.example.storage.VaultZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class GmsComponentCheck(
  val packageName: String,
  val displayName: String,
  val installed: Boolean,
  val enabled: Boolean,
  val versionName: String,
  val versionCode: Long,
  val signerSha256: String,
  val installerPackage: String?,
)

data class GmsDiagnosticReport(
  val components: List<GmsComponentCheck>,
  val gmsDetected: Boolean,
  val gmsOperational: Boolean,
  val googleAuthAvailable: Boolean,
  val playStoreAvailable: Boolean,
  val playIntegrityPreconditionsMet: Boolean,
  val notificationsEnabled: Boolean,
  val userProfilesCount: Int,
  val playIntegrityNote: String,
  val licensingPolicyNote: String,
  val checkedAt: Long,
)

class GmsDiagnosticManager(
  private val context: Context,
  private val storageManager: HorusStorageManager,
  private val coreRepository: HorusCoreRepository,
) {
  private val targetPackages = listOf(
    "com.google.android.gms" to "Google Play Services",
    "com.android.vending" to "Google Play Store",
    "com.google.android.gsf" to "Google Services Framework",
  )

  suspend fun runLiveDiagnostics(): GmsDiagnosticReport = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val checks = targetPackages.map { (pkg, title) ->
      inspectGmsPackage(pm, pkg, title)
    }

    val gms = checks.firstOrNull { it.packageName == "com.google.android.gms" }
    val store = checks.firstOrNull { it.packageName == "com.android.vending" }

    val gmsDetected = gms?.installed == true
    val gmsOperational = gms != null && gms.installed && gms.enabled && gms.signerSha256 != "unavailable"
    val playStoreAvailable = store != null && store.installed && store.enabled

    val googleAuthAvailable = runCatching {
      val am = AccountManager.get(context)
      am.authenticatorTypes.any { it.type == "com.google" }
    }.getOrDefault(false)

    val playIntegrityPreconditionsMet = gmsOperational && playStoreAvailable &&
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP

    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    val notificationsEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      runCatching { notificationManager?.areNotificationsEnabled() ?: true }.getOrDefault(true)
    } else {
      true
    }
    val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
    val profilesCount = runCatching { userManager?.userProfiles?.size ?: 1 }.getOrDefault(1)

    val report = GmsDiagnosticReport(
      components = checks,
      gmsDetected = gmsDetected,
      gmsOperational = gmsOperational,
      googleAuthAvailable = googleAuthAvailable,
      playStoreAvailable = playStoreAvailable,
      playIntegrityPreconditionsMet = playIntegrityPreconditionsMet,
      notificationsEnabled = notificationsEnabled,
      userProfilesCount = profilesCount,
      playIntegrityNote = "Play Integrity availability reflects local preconditions only (GMS operational + Play Store enabled). Horus never spoofs Play Integrity verdicts, device certification, or installer provenance.",
      licensingPolicyNote = "Proprietary Google Play Services & Play Store binaries are not redistributed or patched by Horus. Account sign-in uses Android Credential Manager / system Google authenticators.",
      checkedAt = System.currentTimeMillis(),
    )

    runCatching {
      val snapshotFile = storageManager.resolveSafeZoneFile(VaultZone.GOOGLE_SERVICES, "gms_diagnostics.json")
      snapshotFile.writeText(
        JSONObject().apply {
          put("checkedAt", report.checkedAt)
          put("gmsDetected", report.gmsDetected)
          put("gmsOperational", report.gmsOperational)
          put("googleAuthAvailable", report.googleAuthAvailable)
          put("playStoreAvailable", report.playStoreAvailable)
          put("playIntegrityPreconditionsMet", report.playIntegrityPreconditionsMet)
          put("notificationsEnabled", report.notificationsEnabled)
          put("userProfilesCount", report.userProfilesCount)
          put("components", JSONArray().apply {
            report.components.forEach { c ->
              put(JSONObject().apply {
                put("packageName", c.packageName)
                put("installed", c.installed)
                put("enabled", c.enabled)
                put("versionName", c.versionName)
                put("versionCode", c.versionCode)
                put("signerSha256", c.signerSha256)
                put("installerPackage", c.installerPackage ?: "unknown")
              })
            }
          })
        }.toString(2),
      )
    }

    val installedCount = checks.count { it.installed }
    runCatching {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.GMS,
        severity = SecuritySeverity.INFO,
        packageName = null,
        title = "Google Services diagnostics complete",
        detail = "Detected=$gmsDetected, Operational=$gmsOperational, Auth=$googleAuthAvailable, PlayStore=$playStoreAvailable ($installedCount/${checks.size} packages).",
      )
    }
    report
  }

  private fun inspectGmsPackage(
    pm: PackageManager,
    packageName: String,
    displayName: String,
  ): GmsComponentCheck {
    val flags = @Suppress("DEPRECATION")
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      PackageManager.GET_SIGNING_CERTIFICATES
    } else {
      PackageManager.GET_SIGNATURES
    }

    val pkgInfo: PackageInfo? = runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(packageName, flags)
      }
    }.getOrNull()

    if (pkgInfo == null) {
      return GmsComponentCheck(
        packageName = packageName,
        displayName = displayName,
        installed = false,
        enabled = false,
        versionName = "Not present",
        versionCode = 0L,
        signerSha256 = "unavailable",
        installerPackage = null,
      )
    }

    val enabled = pkgInfo.applicationInfo?.enabled ?: false

    val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        ?: @Suppress("DEPRECATION") pkgInfo.signatures?.firstOrNull()?.toByteArray()
    } else {
      @Suppress("DEPRECATION")
      pkgInfo.signatures?.firstOrNull()?.toByteArray()
    }
    val sha256 = certBytes?.let { KeystoreVaultCipher.sha256Hex(it) } ?: "unavailable"

    val installer = runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        pm.getInstallSourceInfo(packageName).installingPackageName
      } else {
        @Suppress("DEPRECATION")
        pm.getInstallerPackageName(packageName)
      }
    }.getOrNull()

    val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      pkgInfo.longVersionCode
    } else {
      @Suppress("DEPRECATION")
      pkgInfo.versionCode.toLong()
    }

    return GmsComponentCheck(
      packageName = packageName,
      displayName = displayName,
      installed = true,
      enabled = enabled,
      versionName = pkgInfo.versionName ?: "unknown",
      versionCode = vCode,
      signerSha256 = sha256,
      installerPackage = installer,
    )
  }
}
