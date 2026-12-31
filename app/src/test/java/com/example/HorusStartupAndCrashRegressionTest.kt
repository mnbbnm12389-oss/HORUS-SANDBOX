package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.core.diagnostics.HorusStartupDiagnostics
import com.example.core.prefs.HorusPreferencesRepository
import com.example.storage.HostAccessResult
import com.example.ui.HorusSandboxRoot
import com.example.ui.HorusStartupRecoveryScreen
import com.example.ui.HorusViewModel
import com.example.ui.desktop.HorusDesktopWorkspace
import com.example.ui.theme.HorusSandboxTheme
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HorusStartupAndCrashRegressionTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `MainActivity launches to RESUMED and writes redacted startup diagnostic milestones`() {
    val app = ApplicationProvider.getApplicationContext<HorusSandboxApp>()
    app.containerFactory = ::HorusContainer

    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        assertTrue(activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
      }
      scenario.moveToState(Lifecycle.State.RESUMED)
      scenario.onActivity { activity ->
        assertEquals(Lifecycle.State.RESUMED, activity.lifecycle.currentState)
      }
    }

    assertNotNull(app.containerOrNull)
    assertNull(app.startupFailureSummary)
    val logFile = HorusStartupDiagnostics.diagnosticLogFile(app)
    assertTrue(logFile.exists())
    val logText = logFile.readText()
    assertTrue(logText.contains("MAIN_ACTIVITY_ON_CREATE"))
    assertTrue(logText.contains("CONTAINER_INIT_READY"))
  }

  @Test
  fun `MainActivity survives container initialization failure and recovers when factory succeeds`() {
    val app = ApplicationProvider.getApplicationContext<HorusSandboxApp>()
    val originalFactory = app.containerFactory
    try {
      // Simulate a fresh Application startup failure before container initialization
      val failingApp = HorusSandboxApp()
      val baseMethod = android.content.ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
      baseMethod.isAccessible = true
      baseMethod.invoke(failingApp, app.applicationContext)
      failingApp.containerFactory = { throw IllegalStateException("Simulated Room/Keystore cold-start fault") }

      val failedContainer = failingApp.ensureContainerInitialized()
      assertNull(failedContainer)
      assertNotNull(failingApp.startupFailureSummary)
      assertTrue(failingApp.startupFailureSummary!!.contains("IllegalStateException"))

      failingApp.containerFactory = ::HorusContainer
      val recovered = failingApp.ensureContainerInitialized()
      assertNotNull(recovered)
      assertNull(failingApp.startupFailureSummary)
    } finally {
      app.containerFactory = originalFactory
    }
  }

  @Test
  fun `startup recovery screen displays redacted diagnostics and invokes retry`() {
    var retried = false
    composeTestRule.setContent {
      HorusSandboxTheme {
        HorusStartupRecoveryScreen(
          errorSummary = "IllegalStateException: Simulated storage fault",
          diagnosticLogPath = "/data/user/0/com.aistudio.horussandbox.vxqrkm/files/HORUS_SANDBOX/Logs/horus_startup_diagnostics.log",
          recentDiagnostics = "[INFO] stage=APP_ON_CREATE_START\n[WARN] stage=SUBSYSTEM_HorusContainer",
          onRetry = { retried = true },
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("startup_recovery_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("startup_recovery_summary").assertIsDisplayed()
    composeTestRule.onNodeWithText("Retry Initialization").performClick()
    assertTrue(retried)
  }

  @Test
  fun `HorusDesktopWorkspace renders safely in constrained small height below 180dp with launcher open`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vm = HorusViewModel(HorusContainer(context))

    composeTestRule.setContent {
      HorusSandboxTheme {
        Box(modifier = Modifier.size(320.dp, 120.dp)) {
          HorusDesktopWorkspace(
            state = vm.uiState.value,
            launcherOpen = true,
            onToggleLauncher = {},
            onViewportChanged = { _, _ -> },
            onOpenConsole = { _, _ -> },
            onOpenDesktopTool = { _, _ -> },
            onOpenAppCompanion = { _, _ -> },
            onFocusWindow = {},
            onMoveWindow = { _, _, _ -> },
            onResizeWindow = { _, _, _ -> },
            onMinimizeWindow = {},
            onToggleMaximizeWindow = {},
            onRestoreWindow = {},
            onCloseWindow = {},
            onAttachExtraWindow = {},
            onTilePair = {},
            onMarkAllNotificationsRead = {},
            onClearNotifications = {},
            onUpdateDisplayProfile = { _, _, _, _, _, _ -> },
            onSaveAppDisplayPreference = {},
            onLaunchWorkProfileWindowApp = { _, _ -> },
            onImportPackageUri = {},
            onInstallToProfile = { _, _ -> },
            onLaunchSandboxedApp = {},
            onSecureDeleteApp = {},
            onToggleClone = { _, _ -> },
            canLaunchWorkProvisioning = false,
            buildWorkProvisioningIntent = { android.content.Intent() },
            onRefreshTelemetry = {},
            onToggleVirtualRootMaster = {},
            onSetVirtualRootRule = { _, _, _ -> },
            onTestVirtualSu = { _, _, _ -> },
            onRunGmsDiagnostics = {},
            onSelectVaultZone = {},
            onToggleHostFileAccess = {},
            onRegisterHostTree = {},
            onCopyHostDoc = {},
            onSecureWipeFile = {},
            onUpdateAppPolicy = { _, _, _, _ -> },
            onClearSecurityLogs = {},
            onLaunchHostApp = {},
            onToggleRequireSignature = {},
            onToggleAutoAudit = {},
            onToggleCrossShare = {},
            onToggleCryptographicDeletion = {},
            onCreateBackup = {},
            onRestoreBackup = {},
            onExportBackup = { _, _ -> },
            onDeleteBackup = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("horus_virtual_desktop").assertIsDisplayed()
  }

  @Test
  fun `viewModel refreshAllTelemetry succeeds without Work Profile GMS or host apps`() {
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = HorusContainer(context)
      val vm = HorusViewModel(container)

      vm.refreshAllTelemetry()

      composeTestRule.setContent {
        HorusSandboxTheme {
          HorusSandboxRoot(viewModel = vm)
        }
      }
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("horus_home_dashboard").assertIsDisplayed()
      composeTestRule.onNodeWithTag("nav_tab_tab_desktop").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("horus_virtual_desktop").assertIsDisplayed()
    }
  }

  @Test
  fun `HorusStorageManager handles corrupted SAF URI safely without throwing`() {
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val container = HorusContainer(context)
      container.preferencesRepository.setHostFileAccessEnabled(true)
      container.preferencesRepository.setApprovedHostTreeUri("not-a-valid-saf-tree-uri")

      val result = container.storageManager.queryApprovedHostFiles()
      assertTrue(result is HostAccessResult.Blocked)
    }
  }

  @Test
  fun `DataStore recovers cleanly when preferences_pb file is corrupted`() {
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val corruptFile = File(context.cacheDir, "corrupt_horus_test_${System.nanoTime()}.preferences_pb")
      corruptFile.writeBytes(byteArrayOf(0x00, 0xFF.toByte(), 0x13, 0x37, 0x42))

      val store = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
        corruptionHandler = HorusPreferencesRepository.createCorruptionHandler(),
        produceFile = { corruptFile },
      )
      val prefs = store.data.first()
      assertTrue(prefs.asMap().isEmpty())
    }
  }

  @Test
  fun `HorusStartupDiagnostics redacts secrets URIs and hex keys in fatal logs`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val secretHex = "abcdef0123456789abcdef0123456789abcdef0123456789"
    val err = RuntimeException(
      "Failed opening content://com.android.externalstorage/secret.txt with password=TopSecretValue digest $secretHex",
    )
    HorusStartupDiagnostics.recordFatalException(context, "test-main", err)

    val text = HorusStartupDiagnostics.readRecentDiagnostics(context, maxLines = 60)
    assertTrue(text.contains("[FATAL]"))
    assertTrue(text.contains("<redacted-uri>"))
    assertTrue(text.contains("password=<redacted>"))
    assertTrue(text.contains("<redacted-hex>"))
    assertFalse(text.contains("TopSecretValue"))
    assertFalse(text.contains(secretHex))
    assertFalse(text.contains("com.android.externalstorage/secret.txt"))
  }
}
