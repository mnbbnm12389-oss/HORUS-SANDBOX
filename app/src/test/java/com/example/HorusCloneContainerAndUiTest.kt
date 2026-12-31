package com.example

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.CloneExecutionBackend
import com.example.core.model.CloneRecordSummary
import com.example.core.model.CloneWorkflowStage
import com.example.core.model.PackageFormat
import com.example.sandboxprofile.CloneProgressEvent
import com.example.sandboxprofile.HostAppCategory
import com.example.sandboxprofile.HostAppInfo
import com.example.sandboxprofile.ProfileCapabilityState
import com.example.sandboxprofile.WorkProfileStatus
import com.example.ui.HorusUiState
import com.example.ui.components.HorusCloneControlBar
import com.example.ui.components.RecentCloneSession
import com.example.ui.screens.AppsHubTab
import com.example.ui.screens.HorusAppsHubScreen
import com.example.ui.theme.HorusSandboxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HorusCloneContainerAndUiTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private fun inactiveWorkProfile() = WorkProfileStatus(
    capabilityState = ProfileCapabilityState.SUPPORTED_NOT_PROVISIONED,
    supportsManagedUsers = true,
    isDeviceAdminActive = false,
    isProfileOwner = false,
    activeUserProfilesCount = 1,
    currentProcessUserId = 0,
    crossProfilePasteBlocked = false,
    shareIntoProfileBlocked = false,
    summary = "Optional Work Profile inactive",
    isRunningInsideManagedProfile = false,
  )

  @Test
  fun `HorusAppsHubScreen separates staged-only diagnostics from verified Work Profile launch`() {
    val hostApps = listOf(
      HostAppInfo("com.clone.staged", "Staged Only App", HostAppCategory.OTHER, false),
      HostAppInfo("com.clone.verified", "Verified WP App", HostAppCategory.OTHER, false),
      HostAppInfo("com.clone.fresh", "Fresh App", HostAppCategory.OTHER, false),
      HostAppInfo("com.clone.busy", "Busy App", HostAppCategory.OTHER, false),
    )
    val summaries = mapOf(
      "com.clone.staged" to CloneRecordSummary(
        packageName = "com.clone.staged",
        displayName = "Staged Only App",
        versionName = "1.0",
        versionCode = 1L,
        format = PackageFormat.APK,
        stage = CloneWorkflowStage.STAGED_ONLY,
        executionBackend = CloneExecutionBackend.ISOLATED_CONTAINER_ONLY,
        environmentCreated = true,
        apkCount = 1,
        obbCount = 0,
        nativeAbiCount = 1,
        totalBytes = 4096L,
        createdAt = 1L,
        updatedAt = 2L,
        canOpenInContainer = false,
        canLaunchWorkProfileTask = false,
        canLaunchRealApp = false,
        canInspectDiagnostics = true,
        statusMessage = "Staged only",
      ),
    )
    val progress = mapOf(
      "com.clone.busy" to CloneProgressEvent(
        packageName = "com.clone.busy",
        stage = CloneWorkflowStage.CONFIGURING,
        message = "إنشاء مجلدات العزل…",
      ),
    )

    var stagedPkg: String? = null
    var diagnosticsPkg: String? = null
    var launchedWpPkg: String? = null

    composeTestRule.setContent {
      HorusSandboxTheme {
        HorusAppsHubScreen(
          state = HorusUiState(
            hostApps = hostApps,
            workProfileStatus = inactiveWorkProfile(),
            verifiedWorkProfilePackages = setOf("com.clone.verified"),
            cloneSummaries = summaries,
            cloneProgress = progress,
          ),
          initialTab = AppsHubTab.HOST,
          onCloneHostApp = { stagedPkg = it },
          onLaunchWorkProfileApp = { launchedWpPkg = it },
          onInstallFromVault = { _, _ -> },
          onSecureDeleteApp = {},
          onOpenInstallCenter = {},
          onOpenCloneContainer = { diagnosticsPkg = it },
        )
      }
    }

    // Fresh app allows staging without mandatory Work Profile
    composeTestRule.onNodeWithTag("apps_hub_host_list")
      .performScrollToNode(hasTestTag("apps_hub_add_com.clone.fresh"))
    composeTestRule.onNodeWithTag("apps_hub_add_com.clone.fresh").assertIsDisplayed().assertIsEnabled().performClick()
    assertEquals("com.clone.fresh", stagedPkg)

    // Busy app shows live workflow stage
    composeTestRule.onNodeWithTag("apps_hub_host_list")
      .performScrollToNode(hasText(CloneWorkflowStage.CONFIGURING.labelAr))
    composeTestRule.onNodeWithText(CloneWorkflowStage.CONFIGURING.labelAr).assertIsDisplayed()

    // Staged-only clone MUST show honest badge + Diagnostics button (NO deceptive Open or WP badge!)
    composeTestRule.onNodeWithTag("apps_hub_host_list")
      .performScrollToNode(hasTestTag("apps_hub_diagnostics_com.clone.staged"))
    composeTestRule.onNodeWithTag("apps_hub_staged_badge_com.clone.staged").assertIsDisplayed()
    composeTestRule.onNodeWithTag("apps_hub_badge_com.clone.staged").assertDoesNotExist()
    composeTestRule.onNodeWithTag("apps_hub_launch_com.clone.staged").assertDoesNotExist()
    composeTestRule.onNodeWithTag("apps_hub_diagnostics_com.clone.staged").assertIsDisplayed().performClick()
    assertEquals("com.clone.staged", diagnosticsPkg)

    // Verified Work Profile app MUST show official miniature HORUS badge and Launch button
    composeTestRule.onNodeWithTag("apps_hub_host_list")
      .performScrollToNode(hasTestTag("apps_hub_launch_com.clone.verified"))
    composeTestRule.onNodeWithTag("apps_hub_badge_com.clone.verified").assertIsDisplayed()
    composeTestRule.onNodeWithTag("apps_hub_launch_com.clone.verified").assertIsDisplayed().performClick()
    assertEquals("com.clone.verified", launchedWpPkg)
  }

  @Test
  fun `CloneDiagnosticsScreen is strictly diagnostics with no fake note editor and logs crashes safely`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = HorusContainer(context)
    val pkg = "com.diagnostics.test"
    container.cloneEnvironmentStorage.createOrGetEnvironment(pkg)

    var crashTested = false

    val initialSnapshot = HorusCloneContainerActivity.loadSnapshot(
      context = context,
      cloneStorage = container.cloneEnvironmentStorage,
      cloneEngine = container.cloneEngine,
      workProfileManager = container.workProfileManager,
      packageName = pkg,
    )

    composeTestRule.setContent {
      HorusSandboxTheme {
        CloneDiagnosticsScreen(
          packageName = pkg,
          appIcon = null,
          snapshot = initialSnapshot,
          snackbarHostState = SnackbarHostState(),
          onBack = {},
          onClearCache = {},
          onLaunchWorkProfile = {},
          onCrashIsolationTest = { crashTested = true },
        )
      }
    }

    // Explicit honesty banner and zero fake note editor
    composeTestRule.onNodeWithTag("clone_diagnostics_honesty_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("clone_container_note_input").assertDoesNotExist()

    // Crash log test action works
    composeTestRule.onNodeWithTag("clone_diagnostics_list")
      .performScrollToNode(hasTestTag("clone_diagnostics_crash_test_btn"))
    composeTestRule.onNodeWithTag("clone_diagnostics_crash_test_btn").performClick()
    assertTrue(crashTested)

    // Verify crash-isolation helper logs safely without crashing host process
    HorusCloneContainerActivity.recordIsolatedCrash(
      cloneStorage = container.cloneEnvironmentStorage,
      packageName = pkg,
      threadName = "test-worker",
      throwable = IllegalStateException("isolated boom"),
    )
    val crashLog = container.cloneEnvironmentStorage.readCloneLog(pkg, HorusCloneContainerActivity.CRASH_LOG_NAME)
    assertTrue(crashLog.contains("ISOLATED_CRASH"))
    assertTrue(crashLog.contains("isolated boom"))
  }

  @Test
  fun `HorusCloneControlBar provides Back Home Recents Close and Error Reporting`() {
    var backClicked = false
    var homeClicked = false
    var closed = false
    var reportedError: String? = null
    val session = RecentCloneSession(
      packageName = "com.wp.demo",
      displayName = "WP Demo",
      canLaunchRealApp = true,
      lastDispatchedAt = 1L,
    )

    composeTestRule.setContent {
      HorusSandboxTheme {
        HorusCloneControlBar(
          activeSession = session,
          recentSessions = listOf(session),
          lastRuntimeError = "NO_EXECUTION_BACKEND: sample failure",
          appIcons = emptyMap(),
          onBack = { backClicked = true },
          onHome = { homeClicked = true },
          onSelectRecent = {},
          onCloseSession = { closed = true },
          onReportError = { reportedError = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("horus_clone_control_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("control_bar_back_btn").performClick()
    assertTrue(backClicked)

    composeTestRule.onNodeWithTag("control_bar_home_btn").performClick()
    assertTrue(homeClicked)

    composeTestRule.onNodeWithTag("control_bar_error_btn").performClick()
    composeTestRule.onNodeWithTag("control_bar_send_error_btn").performClick()
    assertEquals("NO_EXECUTION_BACKEND: sample failure", reportedError)

    composeTestRule.onNodeWithTag("control_bar_close_btn").performClick()
    assertTrue(closed)
  }
}
