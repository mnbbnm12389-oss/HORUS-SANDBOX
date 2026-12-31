package com.example.sandboxprofile

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.HorusDatabase
import com.example.core.db.SandboxAppEntity
import com.example.core.model.PackageFormat
import com.example.core.model.SandboxInstallState
import com.example.core.model.SignatureTrustStatus
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkProfileSecurityBoundaryTest {

  @Test
  fun `isolated install refuses host personal profile deployment when not profile owner`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = HorusDatabase.createInMemory(context)
    val repo = HorusCoreRepository(db)
    val prefs = HorusPreferencesRepository(context)
    val manager = WorkProfileManager(context, repo, prefs)

    val outcome = manager.installIntoIsolatedProfile("com.untrusted.app", context.filesDir.absolutePath)
    assertTrue(
      "Must require Work Profile provisioning instead of installing in host profile",
      outcome is IsolatedInstallOutcome.ProvisioningRequired,
    )
    assertFalse(manager.removeManagedWorkProfile())
  }

  @Test
  fun `profile owner enforces cross-profile paste and share restrictions and blocks tampered packages`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = HorusDatabase.createInMemory(context)
    val repo = HorusCoreRepository(db)
    val prefs = HorusPreferencesRepository(context)
    val manager = WorkProfileManager(context, repo, prefs)

    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    val um = context.getSystemService(Context.USER_SERVICE) as UserManager
    val shadowDpm = Shadows.shadowOf(dpm)
    shadowDpm.setActiveAdmin(manager.adminComponent)
    shadowDpm.setProfileOwner(manager.adminComponent)

    val applied = manager.enforceIsolationPolicies(allowCrossShare = false)
    assertTrue("Profile Owner should apply user restrictions", applied)
    val dpmRestrictions = dpm.getUserRestrictions(manager.adminComponent)
    val umRestrictions = um.userRestrictions
    assertTrue(
      dpmRestrictions.getBoolean(UserManager.DISALLOW_CROSS_PROFILE_COPY_PASTE, false) ||
        umRestrictions.getBoolean(UserManager.DISALLOW_CROSS_PROFILE_COPY_PASTE, false),
    )
    assertTrue(
      dpmRestrictions.getBoolean(UserManager.DISALLOW_SHARE_INTO_MANAGED_PROFILE, false) ||
        umRestrictions.getBoolean(UserManager.DISALLOW_SHARE_INTO_MANAGED_PROFILE, false),
    )

    val status = manager.inspectProfileStatus()
    assertTrue(status.isProfileOwner)
    assertTrue(status.crossProfilePasteBlocked)
    assertTrue(status.shareIntoProfileBlocked)

    // Uninspected package must be blocked before PackageInstaller
    val uninspected = manager.installIntoIsolatedProfile("com.unknown.pkg", context.filesDir.absolutePath)
    assertTrue(uninspected is IsolatedInstallOutcome.VerificationFailed)

    // Mismatched split signature package must be blocked even when Profile Owner is active
    repo.upsertApp(
      SandboxAppEntity(
        packageName = "com.mismatch.pkg",
        displayName = "Mismatch App",
        versionName = "1.0",
        versionCode = 1L,
        packageFormat = PackageFormat.APKS.name,
        installState = SandboxInstallState.STAGED.name,
        isCloned = false,
        sha256Signature = "abc",
        signerSubject = "CN=Test",
        signatureStatus = SignatureTrustStatus.MISMATCHED_SPLIT_SIGNATURES.name,
        minSdk = 24,
        targetSdk = 34,
        requestedPermissionsJson = "[]",
        riskScore = 80,
        splitCount = 2,
        vaultPath = context.filesDir.absolutePath,
        sizeBytes = 1024L,
        installedAt = 1L,
        updatedAt = 1L,
      ),
    )
    val mismatchOutcome = manager.installIntoIsolatedProfile("com.mismatch.pkg", context.filesDir.absolutePath)
    assertTrue(mismatchOutcome is IsolatedInstallOutcome.VerificationFailed)

    // Unsigned package blocked when requireTrustedSignatureForInstall = true
    prefs.setRequireTrustedSignature(true)
    repo.upsertApp(
      SandboxAppEntity(
        packageName = "com.unsigned.pkg",
        displayName = "Unsigned App",
        versionName = "1.0",
        versionCode = 1L,
        packageFormat = PackageFormat.APK.name,
        installState = SandboxInstallState.STAGED.name,
        isCloned = false,
        sha256Signature = "none",
        signerSubject = "Unsigned APK",
        signatureStatus = SignatureTrustStatus.UNSIGNED_OR_INVALID.name,
        minSdk = 24,
        targetSdk = 34,
        requestedPermissionsJson = "[]",
        riskScore = 50,
        splitCount = 1,
        vaultPath = context.filesDir.absolutePath,
        sizeBytes = 512L,
        installedAt = 1L,
        updatedAt = 1L,
      ),
    )
    val unsignedOutcome = manager.installIntoIsolatedProfile("com.unsigned.pkg", context.filesDir.absolutePath)
    assertTrue(unsignedOutcome is IsolatedInstallOutcome.VerificationFailed)
  }

  @Test
  fun `verifyInstalledInWorkProfile returns false when not profile owner and checks actual package when owner`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = HorusDatabase.createInMemory(context)
    val repo = HorusCoreRepository(db)
    val prefs = HorusPreferencesRepository(context)
    val manager = WorkProfileManager(context, repo, prefs)

    // Host-only / unprovisioned: even an installed package or staged package must NOT report as Work Profile installed
    assertFalse(manager.verifyInstalledInWorkProfile(context.packageName))
    assertFalse(manager.verifyInstalledInWorkProfile("com.nonexistent.staged"))
    assertTrue(manager.listVerifiedWorkProfilePackages(listOf("com.nonexistent.staged")).isEmpty())

    // Activate Profile Owner: when NOT running inside a managed profile, personal user 0 packages must NOT verify true
    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    val shadowDpm = Shadows.shadowOf(dpm)
    shadowDpm.setActiveAdmin(manager.adminComponent)
    shadowDpm.setProfileOwner(manager.adminComponent)
    assertFalse(manager.verifyInstalledInWorkProfile(context.packageName))

    // Inside a genuine managed profile: only actually installed packages verify true; arbitrary/staged ones remain false
    val userManager = context.getSystemService(Context.USER_SERVICE) as android.os.UserManager
    Shadows.shadowOf(userManager).setManagedProfile(true)
    assertFalse(manager.verifyInstalledInWorkProfile("com.staged.only.not.installed"))
    assertTrue(manager.verifyInstalledInWorkProfile(context.packageName))
  }
}
