package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.SandboxInstallState
import com.example.sandboxprofile.CloneInstallState
import com.example.sandboxprofile.HostAppCategory
import com.example.sandboxprofile.HostAppInfo
import com.example.sandboxprofile.HostAppIntegrationManager
import com.example.sandboxprofile.WorkProfileManager
import com.example.ui.HorusUiState
import com.example.ui.screens.HostApplicationsScreen
import com.example.ui.theme.HorusSandboxTheme
import java.io.File
import kotlinx.coroutines.flow.first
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
          state = HorusUiState(hostApps = testApps, cloneStates = cloneStates),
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

  @Test
  fun `HostApplicationsScreen renders Failed state with technical error and retry action`() {
    val testApps = listOf(
      HostAppInfo("com.test.failed", "Failed App", HostAppCategory.OTHER, false),
    )
    val cloneStates = mapOf(
      "com.test.failed" to CloneInstallState.Failed("DevicePolicyManager: Profile Owner is not active"),
    )
    var clonedPackage: String? = null

    composeTestRule.setContent {
      HorusSandboxTheme {
        HostApplicationsScreen(
          state = HorusUiState(
            hostApps = testApps,
            cloneStates = cloneStates,
          ),
          onLaunchHostApp = {},
          onCloneHostApp = { pkg -> clonedPackage = pkg },
          onLaunchWorkProfileApp = {},
        )
      }
    }

    composeTestRule.onNodeWithText("فشل التثبيت").assertIsDisplayed()
    composeTestRule.onNodeWithText("Profile Owner is not active", substring = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("clone_host_com.test.failed").assertIsDisplayed().performClick()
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
