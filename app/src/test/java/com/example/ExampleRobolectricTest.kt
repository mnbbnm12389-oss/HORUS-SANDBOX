package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.ui.HorusSandboxRoot
import com.example.ui.HorusViewModel
import com.example.ui.theme.HorusSandboxTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `app name matches Horus Sandbox`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Horus Sandbox", context.getString(R.string.app_name))
  }

  @Test
  fun `dashboard navigates cleanly to Install Center Virtual Environment and Security Center`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vm = HorusViewModel(HorusContainer(context))

    composeTestRule.setContent {
      HorusSandboxTheme {
        HorusSandboxRoot(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("horus_home_dashboard").assertIsDisplayed()

    // Navigate to Install Center directly via Home primary action
    composeTestRule.onNodeWithTag("horus_home_dashboard")
      .performScrollToNode(hasTestTag("home_action_inspect_apk"))
    composeTestRule.onNodeWithTag("home_action_inspect_apk").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("install_center_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("subscreen_back_btn").performClick()
    composeTestRule.waitForIdle()

    // Navigate to Virtual Environment via Tools Hub
    composeTestRule.onNodeWithTag("nav_tab_tab_tools").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("horus_tools_hub_screen")
      .performScrollToNode(hasTestTag("tools_item_virtual_env"))
    composeTestRule.onNodeWithTag("tools_item_virtual_env").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("virtual_environment_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("virtual_environment_screen")
      .performScrollToNode(hasText("Uneliminable Managed Profile Boundaries"))
    composeTestRule.onNodeWithText("Uneliminable Managed Profile Boundaries").assertIsDisplayed()

    composeTestRule.onNodeWithTag("subscreen_back_btn").performClick()
    composeTestRule.waitForIdle()

    // Navigate to Security Center via Tools Hub
    composeTestRule.onNodeWithTag("horus_tools_hub_screen")
      .performScrollToNode(hasTestTag("tools_item_security"))
    composeTestRule.onNodeWithTag("tools_item_security").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("security_center_screen").assertIsDisplayed()
  }

  @Test
  fun `drawer opens Settings with cryptographic deletion toggle and Google Services 5-tier view`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vm = HorusViewModel(HorusContainer(context))

    composeTestRule.setContent {
      HorusSandboxTheme {
        HorusSandboxRoot(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()

    // Open Settings via Tools Hub
    composeTestRule.onNodeWithTag("nav_tab_tab_tools").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("horus_tools_hub_screen")
      .performScrollToNode(hasTestTag("tools_item_settings"))
    composeTestRule.onNodeWithTag("tools_item_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_screen")
      .performScrollToNode(hasTestTag("settings_crypto_delete_switch"))
    composeTestRule.onNodeWithTag("settings_crypto_delete_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_screen")
      .performScrollToNode(hasTestTag("settings_cross_share_switch"))
    composeTestRule.onNodeWithTag("settings_cross_share_switch").assertIsDisplayed()

    composeTestRule.onNodeWithTag("subscreen_back_btn").performClick()
    composeTestRule.waitForIdle()

    // Open Google Services via Tools Hub -> Advanced section
    composeTestRule.onNodeWithTag("horus_tools_hub_screen")
      .performScrollToNode(hasTestTag("tools_advanced_toggle"))
    composeTestRule.onNodeWithTag("tools_advanced_toggle").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("horus_tools_hub_screen")
      .performScrollToNode(hasTestTag("tools_item_gms"))
    composeTestRule.onNodeWithTag("tools_item_gms").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("google_services_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("google_services_screen")
      .performScrollToNode(hasText("GMS Package Detected"))
    composeTestRule.onNodeWithText("GMS Package Detected").assertIsDisplayed()
    composeTestRule.onNodeWithTag("google_services_screen")
      .performScrollToNode(hasText("Play Integrity Preconditions Met"))
    composeTestRule.onNodeWithText("Play Integrity Preconditions Met").assertIsDisplayed()
  }
}
