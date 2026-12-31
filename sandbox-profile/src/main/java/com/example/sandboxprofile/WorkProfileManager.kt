package com.example.sandboxprofile

import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserHandle
import android.os.UserManager
import com.example.core.model.SandboxInstallState
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import com.example.core.model.SignatureTrustStatus
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ProfileCapabilityState {
  PROFILE_OWNER_ACTIVE,
  MANAGED_PROFILE_PRESENT_OTHER_OWNER,
  SUPPORTED_NOT_PROVISIONED,
  UNSUPPORTED_BY_DEVICE,
}

data class WorkProfileStatus(
  val capabilityState: ProfileCapabilityState,
  val supportsManagedUsers: Boolean,
  val isDeviceAdminActive: Boolean,
  val isProfileOwner: Boolean,
  val activeUserProfilesCount: Int,
  val currentProcessUserId: Int,
  val crossProfilePasteBlocked: Boolean,
  val shareIntoProfileBlocked: Boolean,
  val summary: String,
  val isRunningInsideManagedProfile: Boolean = false,
)

sealed interface IsolatedInstallOutcome {
  data class SessionCommitted(val sessionId: Int, val packageName: String) : IsolatedInstallOutcome
  data class ProvisioningRequired(val reason: String) : IsolatedInstallOutcome
  data class VerificationFailed(val reason: String) : IsolatedInstallOutcome
  data class Failed(val reason: String) : IsolatedInstallOutcome
}

class WorkProfileManager(
  private val context: Context,
  private val coreRepository: HorusCoreRepository,
  private val preferences: HorusPreferencesRepository = HorusPreferencesRepository(context),
) {
  private val dpm: DevicePolicyManager? =
    context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
  private val userManager: UserManager? =
    context.getSystemService(Context.USER_SERVICE) as? UserManager
  private val launcherApps: LauncherApps? =
    context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps

  val adminComponent: ComponentName
    get() = ComponentName(context, HorusDeviceAdminReceiver::class.java)

  fun inspectProfileStatus(): WorkProfileStatus {
    val supportsManaged = runCatching {
      context.packageManager.hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS)
    }.getOrDefault(false)
    val isAdmin = runCatching { dpm?.isAdminActive(adminComponent) ?: false }.getOrDefault(false)
    val isProfileOwner = runCatching { dpm?.isProfileOwnerApp(context.packageName) ?: false }.getOrDefault(false)
    val profiles = runCatching { userManager?.userProfiles.orEmpty() }.getOrDefault(emptyList())
    val hasWorkProfile = profiles.size > 1 || isProfileOwner
    val currentUid = android.os.Process.myUid()
    val currentUserId = currentUid / 100_000

    val restrictions = if (isProfileOwner && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      runCatching { dpm?.getUserRestrictions(adminComponent) }.getOrNull()
    } else {
      null
    }
    val effectiveRestrictions = runCatching { userManager?.userRestrictions }.getOrNull()
    val pasteBlocked = (restrictions?.getBoolean(UserManager.DISALLOW_CROSS_PROFILE_COPY_PASTE, false) == true) ||
      (effectiveRestrictions?.getBoolean(UserManager.DISALLOW_CROSS_PROFILE_COPY_PASTE, false) == true)
    val shareBlocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      (restrictions?.getBoolean(UserManager.DISALLOW_SHARE_INTO_MANAGED_PROFILE, false) == true) ||
        (effectiveRestrictions?.getBoolean(UserManager.DISALLOW_SHARE_INTO_MANAGED_PROFILE, false) == true)
    } else {
      false
    }

    val capability = when {
      !supportsManaged -> ProfileCapabilityState.UNSUPPORTED_BY_DEVICE
      isProfileOwner -> ProfileCapabilityState.PROFILE_OWNER_ACTIVE
      hasWorkProfile -> ProfileCapabilityState.MANAGED_PROFILE_PRESENT_OTHER_OWNER
      else -> ProfileCapabilityState.SUPPORTED_NOT_PROVISIONED
    }

    val summary = when (capability) {
      ProfileCapabilityState.PROFILE_OWNER_ACTIVE ->
        "Horus is active Profile Owner (OS userId $currentUserId). PackageInstaller & work-profile isolation enforced by kernel."
      ProfileCapabilityState.MANAGED_PROFILE_PRESENT_OTHER_OWNER ->
        "Device has ${profiles.size} OS user profiles, but Horus is not the Work Profile owner. Horus runs in local vault inspection mode."
      ProfileCapabilityState.SUPPORTED_NOT_PROVISIONED ->
        "Device supports Managed Work Profiles (FEATURE_MANAGED_USERS), not yet provisioned. Packages remain safely staged in vault."
      ProfileCapabilityState.UNSUPPORTED_BY_DEVICE ->
        "This device/ROM does not advertise FEATURE_MANAGED_USERS. Local vault static inspection remains active."
    }

    return WorkProfileStatus(
      capabilityState = capability,
      supportsManagedUsers = supportsManaged,
      isDeviceAdminActive = isAdmin,
      isProfileOwner = isProfileOwner,
      activeUserProfilesCount = profiles.size,
      currentProcessUserId = currentUserId,
      crossProfilePasteBlocked = pasteBlocked,
      shareIntoProfileBlocked = shareBlocked,
      summary = summary,
      isRunningInsideManagedProfile = isRunningInsideManagedProfile(),
    )
  }

  fun buildProvisionManagedProfileIntent(): Intent {
    return Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE).apply {
      putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, adminComponent)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        putExtra(DevicePolicyManager.EXTRA_PROVISIONING_SKIP_ENCRYPTION, false)
      }
    }
  }

  fun canLaunchProvisioningFlow(): Boolean {
    val intent = buildProvisionManagedProfileIntent()
    return intent.resolveActivity(context.packageManager) != null
  }

  suspend fun enforceIsolationPolicies(allowCrossShare: Boolean): Boolean = withContext(Dispatchers.IO) {
    val status = inspectProfileStatus()
    if (!status.isProfileOwner) return@withContext false

    val applied = runCatching {
      val policyDpm = dpm ?: return@runCatching false
      policyDpm.addUserRestriction(adminComponent, UserManager.DISALLOW_CROSS_PROFILE_COPY_PASTE)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        if (allowCrossShare) {
          policyDpm.clearUserRestriction(adminComponent, UserManager.DISALLOW_SHARE_INTO_MANAGED_PROFILE)
        } else {
          policyDpm.addUserRestriction(adminComponent, UserManager.DISALLOW_SHARE_INTO_MANAGED_PROFILE)
        }
      }
      policyDpm.setCrossProfileContactsSearchDisabled(adminComponent, true)
      policyDpm.setCrossProfileCallerIdDisabled(adminComponent, true)
      true
    }.getOrDefault(false)

    if (applied) {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.PROFILE,
        severity = SecuritySeverity.INFO,
        packageName = null,
        title = "Updated Work Profile isolation restrictions",
        detail = "Clipboard cross-paste blocked; share-into-profile=${if (allowCrossShare) "allowed" else "blocked"}.",
      )
    }
    applied
  }

  suspend fun installIntoIsolatedProfile(
    packageName: String,
    stagingDirPath: String,
  ): IsolatedInstallOutcome = withContext(Dispatchers.IO) {
    val status = inspectProfileStatus()
    if (!status.isProfileOwner) {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.PROFILE,
        severity = SecuritySeverity.WARNING,
        packageName = packageName,
        title = "Isolated install requires active Work Profile",
        detail = "Blocked execution attempt: Horus is not Profile Owner (${status.capabilityState.name}). Package remains staged in Vault and will NOT install in host personal profile.",
      )
      return@withContext IsolatedInstallOutcome.ProvisioningRequired(
        "Managed Work Profile is not active as Profile Owner on this user. Provision a Horus Work Profile first—packages will never silently install into your personal user profile.",
      )
    }

    // Pre-deployment signature & integrity gate
    val settings = preferences.getSettingsSnapshot()
    val stagedApp = coreRepository.getApp(packageName)
    if (stagedApp == null) {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.SIGNATURE,
        severity = SecuritySeverity.CRITICAL,
        packageName = packageName,
        title = "Blocked uninspected package deployment",
        detail = "$packageName has no verified inspection record in Vault; deployment aborted.",
      )
      return@withContext IsolatedInstallOutcome.VerificationFailed(
        "Package must be inspected and staged via Install Center before Work Profile deployment.",
      )
    }

    if (stagedApp.signatureStatus == SignatureTrustStatus.MISMATCHED_SPLIT_SIGNATURES.name ||
      stagedApp.signatureStatus == SignatureTrustStatus.TAMPERED.name
    ) {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.SIGNATURE,
        severity = SecuritySeverity.CRITICAL,
        packageName = packageName,
        title = "Blocked tampered or split-mismatched package",
        detail = "Deployment aborted due to ${stagedApp.signatureStatus}.",
      )
      return@withContext IsolatedInstallOutcome.VerificationFailed(
        "Deployment blocked: ${stagedApp.signatureStatus}. Split APK signatures do not match or archive is tampered.",
      )
    }

    if (settings.requireTrustedSignatureForInstall &&
      stagedApp.signatureStatus != SignatureTrustStatus.VERIFIED_SIGNER.name
    ) {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.SIGNATURE,
        severity = SecuritySeverity.WARNING,
        packageName = packageName,
        title = "Blocked unsigned package deployment",
        detail = "Require Trusted Signature is ON and $packageName has status ${stagedApp.signatureStatus}.",
      )
      return@withContext IsolatedInstallOutcome.VerificationFailed(
        "Deployment blocked: package is unsigned or failed signature verification.",
      )
    }

    val isManagedUser = isRunningInsideManagedProfile()
    if (!isManagedUser) {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.PROFILE,
        severity = SecuritySeverity.CRITICAL,
        packageName = packageName,
        title = "Blocked PackageInstaller targeting personal profile",
        detail = "Current process userId=${status.currentProcessUserId} is not a managed Work Profile user. Refusing to commit PackageInstaller session to personal profile.",
      )
      return@withContext IsolatedInstallOutcome.ProvisioningRequired(
        "Refused to run PackageInstaller because current process (userId=${status.currentProcessUserId}) is not inside a managed Work Profile user. HORUS will never silently install into the personal profile.",
      )
    }

    val dir = File(stagingDirPath)
    val apkFiles = dir.walkTopDown()
      .filter { it.isFile && it.extension.equals("apk", ignoreCase = true) && it.length() > 0L }
      .sortedBy { if (it.name.equals("base.apk", ignoreCase = true)) 0 else 1 }
      .toList()
    if (apkFiles.isEmpty()) {
      return@withContext IsolatedInstallOutcome.Failed("No valid staged .apk payload found in $stagingDirPath")
    }

    HorusInstallStatusTracker.clear(packageName)

    return@withContext runCatching {
      val installer = context.packageManager.packageInstaller
      val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
      params.setAppPackageName(packageName)
      val sessionId = installer.createSession(params)
      val session = installer.openSession(sessionId)
      session.use { activeSession ->
        apkFiles.forEachIndexed { idx, apkFile ->
          val entryName = if (apkFile.name.equals("base.apk", ignoreCase = true)) {
            "base.apk"
          } else {
            "split_${idx}_${apkFile.name}"
          }
          activeSession.openWrite(entryName, 0, apkFile.length()).use { out ->
            FileInputStream(apkFile).use { input -> input.copyTo(out) }
            activeSession.fsync(out)
          }
        }
        val callbackIntent = Intent(context, HorusInstallStatusReceiver::class.java).apply {
          action = HorusInstallStatusReceiver.ACTION_INSTALL_STATUS
          putExtra(HorusInstallStatusReceiver.EXTRA_TARGET_PACKAGE, packageName)
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, piFlags)
        activeSession.commit(pendingIntent.intentSender)
      }
      coreRepository.updateInstallState(packageName, SandboxInstallState.PENDING_INSTALL.name)
      coreRepository.logSecurityEvent(
        category = SecurityCategory.PROFILE,
        severity = SecuritySeverity.INFO,
        packageName = packageName,
        title = "Dispatched PackageInstaller session",
        detail = "Committed ${apkFiles.size} APK part(s) to PackageInstaller for managed userId=${status.currentProcessUserId} (session $sessionId).",
      )
      IsolatedInstallOutcome.SessionCommitted(sessionId, packageName)
    }.getOrElse { err ->
      IsolatedInstallOutcome.Failed(err.message ?: "PackageInstaller commit failed")
    }
  }

  suspend fun installExistingHostPackage(packageName: String): Boolean = withContext(Dispatchers.IO) {
    val status = inspectProfileStatus()
    if (!status.isProfileOwner) return@withContext false
    val policyDpm = dpm ?: return@withContext false

    val directOk = runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        policyDpm.installExistingPackage(adminComponent, packageName)
      } else {
        false
      }
    }.getOrDefault(false)

    if (directOk && verifyInstalledInWorkProfile(packageName)) {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.PROFILE,
        severity = SecuritySeverity.INFO,
        packageName = packageName,
        title = "Installed existing package into Work Profile",
        detail = "Successfully installed $packageName into Managed Work Profile using DevicePolicyManager.installExistingPackage.",
      )
      return@withContext true
    }

    val systemOk = runCatching {
      policyDpm.enableSystemApp(adminComponent, packageName)
      true
    }.getOrDefault(false)

    if (systemOk && verifyInstalledInWorkProfile(packageName)) {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.PROFILE,
        severity = SecuritySeverity.INFO,
        packageName = packageName,
        title = "Enabled system package in Work Profile",
        detail = "Successfully enabled system package $packageName inside Managed Work Profile.",
      )
      return@withContext true
    }

    false
  }

  suspend fun removeManagedWorkProfile(): Boolean = withContext(Dispatchers.IO) {
    val status = inspectProfileStatus()
    if (!status.isProfileOwner) return@withContext false
    runCatching {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.PROFILE,
        severity = SecuritySeverity.WARNING,
        packageName = null,
        title = "Managed Work Profile wipe initiated",
        detail = "Invoking DevicePolicyManager.wipeData(0) exclusively on Horus Work Profile.",
      )
      dpm?.wipeData(0)
      true
    }.getOrDefault(false)
  }

  fun isFreeformWindowingSupported(): Boolean {
    return runCatching {
      context.packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
    }.getOrDefault(false)
  }

  fun launchIsolatedPackage(packageName: String): Boolean {
    return launchIsolatedPackageWithOptions(packageName, null).launched
  }

  fun launchIsolatedPackageWithOptions(
    packageName: String,
    launchBoundsPx: android.graphics.Rect? = null,
  ): WorkProfileLaunchResult {
    // Strictly query ONLY verified isolated Work Profile handles — never the personal host profile.
    val profiles: List<UserHandle> = getVerifiedWorkProfileHandles()
    val targetProfile = profiles.firstOrNull { profile ->
      runCatching {
        launcherApps?.getActivityList(packageName, profile)?.isNotEmpty() == true
      }.getOrDefault(false)
    } ?: return WorkProfileLaunchResult(
      launched = false,
      usedFreeformBounds = false,
      targetUserHandle = null,
      detail = "Package $packageName is not verified in an isolated Managed Work Profile.",
    )

    val activityInfo = launcherApps?.getActivityList(packageName, targetProfile)?.firstOrNull()
      ?: return WorkProfileLaunchResult(
        launched = false,
        usedFreeformBounds = false,
        targetUserHandle = targetProfile,
        detail = "No launcher activity found for $packageName in Work Profile.",
      )

    val canUseBounds = launchBoundsPx != null &&
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
      isFreeformWindowingSupported()
    val optionsBundle = if (canUseBounds && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      android.app.ActivityOptions.makeBasic().setLaunchBounds(launchBoundsPx).toBundle()
    } else {
      null
    }

    val ok = runCatching {
      launcherApps?.startMainActivity(activityInfo.componentName, targetProfile, null, optionsBundle)
      true
    }.getOrDefault(false)

    return WorkProfileLaunchResult(
      launched = ok,
      usedFreeformBounds = ok && canUseBounds,
      targetUserHandle = targetProfile,
      detail = when {
        ok && canUseBounds -> "Launched $packageName inside Managed Work Profile with OS freeform bounds."
        ok -> "Launched $packageName inside Managed Work Profile via standard OS task (device lacks native freeform windowing)."
        else -> "LauncherApps failed to start $packageName."
      },
    )
  }

  fun isInstalledInAnyProfile(packageName: String): Boolean {
    val profiles = runCatching { userManager?.userProfiles.orEmpty() }.getOrDefault(emptyList())
    return profiles.any { profile ->
      runCatching {
        launcherApps?.getActivityList(packageName, profile)?.isNotEmpty() == true
      }.getOrDefault(false)
    }
  }

  fun isRunningInsideManagedProfile(): Boolean {
    val currentUserId = android.os.Process.myUid() / 100_000
    val osManagedFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      runCatching { userManager?.isManagedProfile == true }.getOrDefault(false)
    } else {
      false
    }
    return osManagedFlag || (currentUserId != 0 && runCatching { dpm?.isProfileOwnerApp(context.packageName) == true }.getOrDefault(false))
  }

  /**
   * Returns ONLY the UserHandle(s) that represent the isolated Managed Work Profile.
   *
   * Critical isolation rule:
   * - When HORUS is the active Profile Owner, HORUS runs INSIDE the managed profile user itself.
   *   UserManager.getUserProfiles() returns BOTH personal user 0 and the work profile user.
   *   Therefore we must return strictly [android.os.Process.myUserHandle()] — NEVER all profiles.
   * - When HORUS is NOT Profile Owner (running in personal user), return only profiles != myUserHandle.
   */
  internal fun getVerifiedWorkProfileHandles(): List<UserHandle> {
    val status = inspectProfileStatus()
    val myHandle = android.os.Process.myUserHandle()
    val profiles = runCatching { userManager?.userProfiles.orEmpty() }.getOrDefault(emptyList())
    if (status.isProfileOwner) {
      return if (isRunningInsideManagedProfile()) listOf(myHandle) else emptyList()
    }
    return profiles.filter { it != myHandle }
  }

  fun verifyInstalledInWorkProfile(packageName: String): Boolean {
    if (packageName.isBlank()) return false
    val status = inspectProfileStatus()
    val workHandles = getVerifiedWorkProfileHandles()
    if (workHandles.isEmpty()) return false

    val viaLauncherApps = workHandles.any { handle ->
      runCatching {
        launcherApps?.getActivityList(packageName, handle)?.isNotEmpty() == true
      }.getOrDefault(false)
    }
    if (viaLauncherApps) return true

    // Only fall back to context.packageManager when HORUS itself is running INSIDE the managed profile user.
    if (status.isProfileOwner && isRunningInsideManagedProfile()) {
      return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
          @Suppress("DEPRECATION")
          context.packageManager.getPackageInfo(packageName, 0)
        }
        true
      }.getOrDefault(false)
    }
    return false
  }

  fun listVerifiedWorkProfilePackages(trackedPackages: Collection<String> = emptyList()): Set<String> {
    val status = inspectProfileStatus()
    val workHandles = getVerifiedWorkProfileHandles()
    if (!status.isProfileOwner && workHandles.isEmpty()) return emptySet()

    val found = linkedSetOf<String>()
    workHandles.forEach { handle ->
      runCatching {
        launcherApps?.getActivityList(null, handle).orEmpty().forEach { info ->
          val pkg = info.componentName.packageName
          if (pkg != context.packageName) {
            found += pkg
          }
        }
      }
    }
    trackedPackages.forEach { pkg ->
      if (pkg != context.packageName && verifyInstalledInWorkProfile(pkg)) {
        found += pkg
      }
    }
    return found
  }

  fun loadWorkProfileAppIconDrawable(packageName: String): android.graphics.drawable.Drawable? {
    if (!verifyInstalledInWorkProfile(packageName)) return null
    val status = inspectProfileStatus()
    val workHandles = getVerifiedWorkProfileHandles()
    for (handle in workHandles) {
      val icon = runCatching {
        launcherApps?.getActivityList(packageName, handle)?.firstOrNull()?.getIcon(0)
      }.getOrNull()
      if (icon != null) return icon
    }
    if (status.isProfileOwner) {
      return runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
    }
    return null
  }
}

data class WorkProfileLaunchResult(
  val launched: Boolean,
  val usedFreeformBounds: Boolean,
  val targetUserHandle: UserHandle?,
  val detail: String,
)
