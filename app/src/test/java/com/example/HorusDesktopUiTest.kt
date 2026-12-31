package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.WindowDisplayState
import com.example.ui.HorusSandboxRoot
import com.example.ui.HorusViewModel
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
class HorusDesktopUiTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `desktop launches with taskbar window chrome and multi-window launcher controls`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vm = HorusViewModel(HorusContainer(context))

    composeTestRule.setContent {
      HorusSandboxTheme {
        HorusSandboxRoot(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()

    // App opens on clear Home Dashboard first; open the Desktop tab to access virtual workspace
    composeTestRule.onNodeWithTag("horus_home_dashboard").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_tab_desktop").performClick()
    composeTestRule.waitForIdle()

    // Desktop workspace renders taskbar and initial Command Center window
    composeTestRule.onNodeWithTag("horus_virtual_desktop").assertIsDisplayed()
    composeTestRule.onNodeWithTag("desktop_internal_taskbar").assertIsDisplayed()
    val firstWinId = vm.uiState.value.desktopState.windows.first().windowId
    composeTestRule.onNodeWithTag("desktop_window_$firstWinId").assertIsDisplayed()
    composeTestRule.onNodeWithTag("window_titlebar_$firstWinId").assertIsDisplayed()
    composeTestRule.onNodeWithTag("taskbar_win_$firstWinId").assertIsDisplayed()

    // Open App Launcher and launch Desktop Settings as a second simultaneous window
    composeTestRule.onNodeWithTag("desktop_launcher_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("desktop_app_launcher").assertIsDisplayed()
    composeTestRule.onNodeWithTag("launcher_open_desktop_settings").performClick()
    composeTestRule.waitForIdle()

    assertEquals(2, vm.uiState.value.desktopState.windows.size)
    val settingsWin = vm.uiState.value.desktopState.windows.last()
    composeTestRule.onNodeWithTag("desktop_window_${settingsWin.windowId}").assertIsDisplayed()
    composeTestRule.onNodeWithTag("desktop_settings_screen").assertIsDisplayed()
    composeTestRule.onNodeWithText("Virtual Display Profile Boundary").assertIsDisplayed()

    // Maximize, restore, minimize, restore via taskbar, and close window
    composeTestRule.onNodeWithTag("window_maximize_${settingsWin.windowId}").performClick()
    composeTestRule.waitForIdle()
    assertEquals(
      WindowDisplayState.MAXIMIZED,
      vm.uiState.value.desktopState.windows.first { it.windowId == settingsWin.windowId }.windowState,
    )

    composeTestRule.onNodeWithTag("window_maximize_${settingsWin.windowId}").performClick()
    composeTestRule.waitForIdle()
    assertEquals(
      WindowDisplayState.NORMAL,
      vm.uiState.value.desktopState.windows.first { it.windowId == settingsWin.windowId }.windowState,
    )

    composeTestRule.onNodeWithTag("window_minimize_${settingsWin.windowId}").performClick()
    composeTestRule.waitForIdle()
    assertEquals(
      WindowDisplayState.MINIMIZED,
      vm.uiState.value.desktopState.windows.first { it.windowId == settingsWin.windowId }.windowState,
    )
    assertTrue(composeTestRule.onAllNodesWithTag("desktop_window_${settingsWin.windowId}").fetchSemanticsNodes().isEmpty())

    // Restore from taskbar pill
    composeTestRule.onNodeWithTag("taskbar_win_${settingsWin.windowId}").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("desktop_window_${settingsWin.windowId}").assertIsDisplayed()

    // Close window
    composeTestRule.onNodeWithTag("window_close_${settingsWin.windowId}").performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, vm.uiState.value.desktopState.windows.size)
  }

  @Test
  fun `running applications and notification center windows work from desktop top bar`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vm = HorusViewModel(HorusContainer(context))

    composeTestRule.setContent {
      HorusSandboxTheme {
        HorusSandboxRoot(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("nav_tab_tab_desktop").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("desktop_running_apps_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("running_apps_panel").assertIsDisplayed()

    composeTestRule.onNodeWithTag("desktop_notifications_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("desktop_notification_center").assertIsDisplayed()
  }
}
