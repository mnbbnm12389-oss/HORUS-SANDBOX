package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.AppProcessState
import com.example.core.model.InspectionVerdict
import com.example.core.model.PackageFormat
import com.example.core.model.SandboxInstallState
import com.example.core.model.SignatureTrustStatus
import com.example.packageengine.PackageInspectionReport
import com.example.sandboxprofile.CloneInstallState
import com.example.sandboxprofile.HostAppCategory
import com.example.sandboxprofile.HostAppInfo
import com.example.sandboxprofile.ProfileCapabilityState
import com.example.sandboxprofile.WorkProfileStatus
import com.example.ui.HorusUiState
import com.example.ui.screens.HostApplicationsScreen
import com.example.ui.screens.InstallCenterScreen
import com.example.ui.theme.HorusSandboxTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HostAppCloningAndVerificationTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private fun createContainer(): HorusContainer {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return HorusContainer(context)
  }

  @Test
  fun `queryLauncherHostApps successfully queries host package manager without crash`() = runBlocking {
    val container = createContainer()
    val apps = container.hostAppIntegrationManager.queryLauncherHostApps()
    // Ensure the query completes successfully and returns a list
    assertNotNull(apps)
    // Every discovered app must have a non-empty package name and valid label
    for (app in apps) {
      assertTrue(app.packageName.isNotBlank())
      assertTrue(app.label.isNotBlank())
    }
  }

  @Test
  fun `verifyInstalledInWorkProfile returns false when package is not in work profile`() {
    val container = createContainer()
    val isInstalled = container.workProfileManager.verifyInstalledInWorkProfile("com.nonexistent.arbitrary.app")
    assertFalse("Uninstalled app must never report as verified in work profile", isInstalled)
  }

  @Test
  fun `cloneHostAppToWorkProfile refuses false success and reports failure when profile is unmanaged`() = runBlocking {
    val container = createContainer()
    val targetPkg = container.appContext.packageName // Use current package as an installed package

    val statesObserved = mutableListOf<CloneInstallState>()

    container.hostAppIntegrationManager.cloneHostAppToWorkProfile(
      packageName = targetPkg,
      workProfileManager = container.workProfileManager,
      onStateChange = { state ->
        statesObserved.add(state)
      },
    )

    // Ensure state transitions occurred
    assertTrue("Should have emitted at least one state transition", statesObserved.isNotEmpty())

    // It MUST NOT report Installed because this test environment lacks an active Work Profile with Profile Owner
    val lastState = statesObserved.last()
    assertFalse("Must never report Installed without verified work profile presence", lastState is CloneInstallState.Installed)
    assertTrue("Must emit Failed with technical reason when Work Profile is inactive", lastState is CloneInstallState.Failed)

    val failureReason = (lastState as CloneInstallState.Failed).reason
    assertTrue(failureReason.isNotBlank())

    // Verify database record was NOT marked as WORK_PROFILE_INSTALLED
    val dbApp = container.coreRepository.getApp(targetPkg)
    if (dbApp != null) {
      assertNotEquals(SandboxInstallState.WORK_PROFILE_INSTALLED, dbApp.installState)
    }
  }

  @Test
  fun `extractAndStageHostApp safely extracts host APK without deleting or modifying host package`() = runBlocking {
    val container = createContainer()
    val pkg = container.appContext.packageName
    val sourceApk = File(container.appContext.applicationInfo.sourceDir)

    assertTrue("Host source APK should exist on device", sourceApk.exists())
    val originalLength = sourceApk.length()

    val stagedResult = container.hostAppIntegrationManager.extractAndStageHostApp(pkg)
    val stagedDir = stagedResult.getOrNull()
    if (stagedDir != null) {
      val baseApk = File(stagedDir, "base.apk")
      assertTrue("Extracted base.apk must exist in staging directory", baseApk.exists())
      assertEquals("Extracted APK must match original byte size", originalLength, baseApk.length())

      // Crucial: original file must still be present and intact
      assertTrue("Original host APK must NEVER be deleted", sourceApk.exists())
      assertEquals("Original host APK must not be altered", originalLength, sourceApk.length())
    }
  }

  @Test
  fun `HostApplicationsScreen renders Extracting and Installing lifecycle states`() {
    val testApps = listOf(
      HostAppInfo("com.test.extracting", "Extracting App", HostAppCategory.OTHER, false),
      HostAppInfo("com.test.installing", "Installing App", HostAppCategory.OTHER, false),
    )
    val cloneStates = mapOf(
      "com.test.extracting" to CloneInstallState.Extracting,
      "com.test.installing" to CloneInstallState.Installing,
    )

    composeTestRule.setContent {
      HorusSandboxTheme {
        HostApplicationsScreen(
          state = HorusUiState(
            hostApps = testApps,
            cloneStates = cloneStates,
            workProfileStatus = readyWorkProfileStatus(),
          ),
          onLaunchHostApp = {},
          onCloneHostApp = {},
          onLaunchWorkProfileApp = {},
        )
      }
    }

    composeTestRule.onNodeWithText("جاري النسخ").assertIsDisplayed()
    composeTestRule.onNodeWithText("جاري التثبيت").assertIsDisplayed()
  }

  @Test
  fun `HostApplicationsScreen renders Installed state with work profile launch action`() {
    val testApps = listOf(
      HostAppInfo("com.test.installed", "Installed App", HostAppCategory.OTHER, false),
    )
    val cloneStates = mapOf(
      "com.test.installed" to CloneInstallState.Installed("تم التحقق بنجاح داخل HORUS"),
    )
    var launchedPackage: String? = null

    composeTestRule.setContent {
      HorusSandboxTheme {
        HostApplicationsScreen(
          state = HorusUiState(
            hostApps = testApps,
            cloneStates = cloneStates,
            verifiedWorkProfilePackages = setOf("com.test.installed"),
            workProfileStatus = readyWorkProfileStatus(),
          ),
          onLaunchHostApp = {},
          onCloneHostApp = {},
          onLaunchWorkProfileApp = { pkg -> launchedPackage = pkg },
        )
      }
    }

    composeTestRule.onNodeWithText("تم التثبيت").assertIsDisplayed()
    composeTestRule.onNodeWithTag("launch_work_profile_com.test.installed").assertIsDisplayed().performClick()
    assertEquals("com.test.installed", launchedPackage)
  }

  private fun readyWorkProfileStatus() = WorkProfileStatus(
    capabilityState = ProfileCapabilityState.PROFILE_OWNER_ACTIVE,
    supportsManagedUsers = true,
    isDeviceAdminActive = true,
    isProfileOwner = true,
    activeUserProfilesCount = 2,
    currentProcessUserId = 10,
    crossProfilePasteBlocked = true,
    shareIntoProfileBlocked = true,
    summary = "Managed Work Profile active",
    isRunningInsideManagedProfile = true,
  )

  private fun unmanagedWorkProfileStatus() = WorkProfileStatus(
    capabilityState = ProfileCapabilityState.SUPPORTED_NOT_PROVISIONED,
    supportsManagedUsers = true,
    isDeviceAdminActive = false,
    isProfileOwner = false,
    activeUserProfilesCount = 1,
    currentProcessUserId = 0,
    crossProfilePasteBlocked = false,
    shareIntoProfileBlocked = false,
    summary = "Work Profile not provisioned",
    isRunningInsideManagedProfile = false,
  )

  @Test
  fun `HostApplicationsScreen disables clone and shows provisioning card when Work Profile is inactive`() {
    val testApps = listOf(
      HostAppInfo("com.test.blocked", "Blocked App", HostAppCategory.OTHER, false),
    )

    composeTestRule.setContent {
      HorusSandboxTheme {
        HostApplicationsScreen(
          state = HorusUiState(
            hostApps = testApps,
            workProfileStatus = unmanagedWorkProfileStatus(),
          ),
          onLaunchHostApp = {},
          onCloneHostApp = {},
          onLaunchWorkProfileApp = {},
          canLaunchWorkProvisioning = true,
        )
      }
    }

    composeTestRule.onNodeWithTag("host_work_profile_required_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("host_provision_work_profile_btn").performScrollTo().assertIsDisplayed().assertIsEnabled()
    composeTestRule.onNodeWithTag("host_applications_screen")
      .performScrollToNode(hasTestTag("clone_host_com.test.blocked"))
    composeTestRule.onNodeWithTag("clone_host_com.test.blocked").assertIsDisplayed().assertIsNotEnabled()
    composeTestRule.onNodeWithTag("launch_host_com.test.blocked").assertIsDisplayed().assertIsEnabled()
  }

  @Test
  fun `HostApplicationsScreen disables duplicate clone click while operation is in flight`() {
    val testApps = listOf(
      HostAppInfo("com.test.inflight", "InFlight App", HostAppCategory.OTHER, false),
    )

    composeTestRule.setContent {
      HorusSandboxTheme {
        HostApplicationsScreen(
          state = HorusUiState(
            hostApps = testApps,
            workProfileStatus = readyWorkProfileStatus(),
            inFlightPackageOps = setOf("com.test.inflight"),
          ),
          onLaunchHostApp = {},
          onCloneHostApp = {},
          onLaunchWorkProfileApp = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("clone_host_com.test.inflight").assertIsNotEnabled()
  }

  @Test
  fun `HostApplicationsScreen renders Failed state with technical error and retry action when profile ready`() {
    val testApps = listOf(
      HostAppInfo("com.test.failed", "Failed App", HostAppCategory.OTHER, false),
    )
    val cloneStates = mapOf(
      "com.test.failed" to CloneInstallState.Failed("DevicePolicyManager: session rejected"),
    )
    var clonedPackage: String? = null

    composeTestRule.setContent {
      HorusSandboxTheme {
        HostApplicationsScreen(
          state = HorusUiState(
            hostApps = testApps,
            cloneStates = cloneStates,
            workProfileStatus = readyWorkProfileStatus(),
          ),
          onLaunchHostApp = {},
          onCloneHostApp = { pkg -> clonedPackage = pkg },
          onLaunchWorkProfileApp = {},
        )
      }
    }

    composeTestRule.onNodeWithText("فشل التثبيت").assertIsDisplayed()
    composeTestRule.onNodeWithText("session rejected", substring = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("clone_host_com.test.failed").assertIsDisplayed().assertIsEnabled().performClick()
    assertEquals("com.test.failed", clonedPackage)
  }

  @Test
  fun `HostApplicationsScreen refuses Installed badge and launch button when package is not verified in Work Profile`() {
    val testApps = listOf(
      HostAppInfo("com.test.unverified", "Unverified App", HostAppCategory.OTHER, false),
    )
    // Even if a stale CloneInstallState.Installed exists, live verification must win!
    val cloneStates = mapOf(
      "com.test.unverified" to CloneInstallState.Installed("stale state"),
    )

    composeTestRule.setContent {
      HorusSandboxTheme {
        HostApplicationsScreen(
          state = HorusUiState(
            hostApps = testApps,
            cloneStates = cloneStates,
            verifiedWorkProfilePackages = emptySet(),
            workProfileStatus = readyWorkProfileStatus(),
          ),
          onLaunchHostApp = {},
          onCloneHostApp = {},
          onLaunchWorkProfileApp = {},
        )
      }
    }

    composeTestRule.onNodeWithText("غير متحقق").assertIsDisplayed()
    composeTestRule.onNodeWithText("تم التثبيت").assertDoesNotExist()
    composeTestRule.onNodeWithTag("launch_work_profile_com.test.unverified").assertDoesNotExist()
    composeTestRule.onNodeWithTag("host_screen_badge_com.test.unverified").assertDoesNotExist()
  }

  @Test
  fun `WorkProfileCompanionContent hides launch button when package is not verified in Work Profile`() {
    val now = System.currentTimeMillis()
    val stagedApp = com.example.core.db.SandboxAppEntity(
      packageName = "com.test.staged",
      displayName = "Staged App",
      versionName = "1.0",
      versionCode = 1L,
      packageFormat = "APK",
      installState = SandboxInstallState.STAGED.name,
      isCloned = false,
      sha256Signature = "abc",
      signerSubject = "Test",
      signatureStatus = "UNSIGNED_OR_INVALID",
      minSdk = 24,
      targetSdk = 35,
      requestedPermissionsJson = "[]",
      riskScore = 10,
      splitCount = 1,
      vaultPath = "/tmp/fake.apk",
      sizeBytes = 1024L,
      installedAt = now,
      updatedAt = now,
    )

    composeTestRule.setContent {
      HorusSandboxTheme {
        com.example.ui.desktop.WorkProfileCompanionContent(
          app = stagedApp,
          windowId = "win_1",
          instance = null,
          state = HorusUiState(apps = listOf(stagedApp), verifiedWorkProfilePackages = emptySet()),
          onLaunchInWorkProfile = { _, _ -> },
          onDeployToWorkProfile = { _, _ -> },
          onOpenNewInstance = {},
          onOpenSecurityCenter = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("companion_launch_work_profile_com.test.staged").assertDoesNotExist()
    composeTestRule.onNodeWithTag("companion_app_badge_com.test.staged").assertDoesNotExist()
    composeTestRule.onNodeWithTag("companion_lifecycle_pills").assertIsDisplayed()
    composeTestRule.onNodeWithTag("companion_provision_work_profile_btn").assertIsDisplayed()
  }

  @Test
  fun `InstallCenterScreen shows SECURITY_LIMIT_EXCEEDED separately from TAMPERED with reinspect button`() {
    var reinspected = false
    val report = PackageInspectionReport(
      fileName = "big_valid.apk",
      format = PackageFormat.APK,
      packageName = "com.example.bigvalid",
      displayName = "Big Valid App",
      versionName = "2.0",
      versionCode = 20L,
      minSdk = 24,
      targetSdk = 35,
      requestedPermissions = emptyList(),
      sensitivePermissions = emptyList(),
      activitiesCount = 4,
      servicesCount = 1,
      receiversCount = 1,
      splitApks = listOf("base.apk"),
      obbFiles = emptyList(),
      archiveSha256 = "abc123",
      signingSha256 = "def456",
      signerSubject = "CN=Valid Dev",
      signatureStatus = SignatureTrustStatus.VERIFIED_SIGNER,
      riskScore = 40,
      riskFindings = listOf("Archive exceeded inspection quota (NOT proof of tampering or malware)"),
      stagedVaultPath = "/tmp/big",
      sizeBytes = 50_000_000L,
      inspectionVerdict = InspectionVerdict.SECURITY_LIMIT_EXCEEDED,
      archiveEntryCount = 20_001,
      archiveEntryLimit = 20_000,
      archiveTotalUncompressedBytes = 120_000_000L,
      rejectionReason = "APK contains more than 20000 ZIP entries",
    )

    composeTestRule.setContent {
      HorusSandboxTheme {
        InstallCenterScreen(
          state = HorusUiState(
            latestInspection = report,
            workProfileStatus = readyWorkProfileStatus(),
          ),
          onPickPackageUri = {},
          onInstallToProfile = { _, _ -> },
          onReinspectLatest = { reinspected = true },
        )
      }
    }

    composeTestRule.onNodeWithTag("inspection_verdict_badge").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Security Limit Exceeded (Review Required)").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("inspection_signature_badge").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Cryptographic Signature Valid").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Corrupted or Tampered Package").assertDoesNotExist()
    composeTestRule.onNodeWithTag("inspection_rejection_banner").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("deploy_inspected_to_profile_btn").performScrollTo().assertIsNotEnabled()
    composeTestRule.onNodeWithTag("reinspect_package_btn").performScrollTo().assertIsDisplayed().performClick()
    assertTrue(reinspected)
  }

  @Test
  fun `AppProcessState distinguishes launch request from confirmed active execution`() {
    assertTrue(AppProcessState.WORK_PROFILE_LAUNCH_DISPATCHED.label.contains("Launch Requested"))
    assertFalse(AppProcessState.WORK_PROFILE_LAUNCH_DISPATCHED.label.equals("Running", ignoreCase = true))
    assertTrue(AppProcessState.STAGED_IN_VAULT.label.contains("Not Installed"))
  }

  @Test
  fun `HorusInstallStatusReceiver records real OS status codes and failure messages`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val receiver = com.example.sandboxprofile.HorusInstallStatusReceiver()
    val pkg = "com.test.receiver.pkg"

    com.example.sandboxprofile.HorusInstallStatusTracker.clear(pkg)

    val intent = android.content.Intent(com.example.sandboxprofile.HorusInstallStatusReceiver.ACTION_INSTALL_STATUS).apply {
      putExtra(android.content.pm.PackageInstaller.EXTRA_PACKAGE_NAME, pkg)
      putExtra(android.content.pm.PackageInstaller.EXTRA_SESSION_ID, 42)
      putExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, android.content.pm.PackageInstaller.STATUS_FAILURE_BLOCKED)
      putExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE, "Blocked by device policy")
    }
    receiver.onReceive(context, intent)

    val result = com.example.sandboxprofile.HorusInstallStatusTracker.latestFor(pkg)
    assertNotNull(result)
    assertTrue(result!!.isFailure)
    assertEquals("STATUS_FAILURE_BLOCKED", result.statusLabel)
    assertEquals("Blocked by device policy", result.statusMessage)
    assertEquals(42, result.sessionId)
  }

  @Test
  fun `HorusAnimatedBackground renders cleanly behind UI`() {
    composeTestRule.setContent {
      HorusSandboxTheme {
        com.example.ui.components.HorusAnimatedBackground()
      }
    }
    composeTestRule.onNodeWithTag("horus_animated_background").assertIsDisplayed()
  }
}
