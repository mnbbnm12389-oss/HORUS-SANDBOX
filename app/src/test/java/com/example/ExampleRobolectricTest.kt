package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
    composeTestRule.onNodeWithTag("home_dashboard_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("bottom_nav_install_center").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("install_center_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("bottom_nav_virtual_environment").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("virtual_environment_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("virtual_environment_screen")
      .performScrollToNode(hasText("Uneliminable Managed Profile Boundaries"))
    composeTestRule.onNodeWithText("Uneliminable Managed Profile Boundaries").assertIsDisplayed()

    composeTestRule.onNodeWithTag("bottom_nav_security_center").performClick()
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

    composeTestRule.onNodeWithTag("top_bar_drawer_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("drawer_item_settings").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_screen")
      .performScrollToNode(hasTestTag("settings_crypto_delete_switch"))
    composeTestRule.onNodeWithTag("settings_crypto_delete_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_screen")
      .performScrollToNode(hasTestTag("settings_cross_share_switch"))
    composeTestRule.onNodeWithTag("settings_cross_share_switch").assertIsDisplayed()

    composeTestRule.onNodeWithTag("top_bar_back_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("top_bar_drawer_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("drawer_item_google_services").performScrollTo().performClick()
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
