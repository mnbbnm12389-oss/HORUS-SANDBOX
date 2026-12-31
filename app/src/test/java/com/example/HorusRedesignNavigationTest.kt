package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.SandboxAppEntity
import com.example.core.model.InspectionVerdict
import com.example.core.model.PackageFormat
import com.example.core.model.SandboxInstallState
import com.example.core.model.SignatureTrustStatus
import com.example.packageengine.PackageInspectionReport
import com.example.sandboxprofile.HostAppCategory
import com.example.sandboxprofile.HostAppInfo
import com.example.sandboxprofile.ProfileCapabilityState
import com.example.sandboxprofile.WorkProfileStatus
import com.example.ui.HorusSandboxRoot
import com.example.ui.HorusUiState
import com.example.ui.HorusViewModel
import com.example.ui.screens.AppsHubTab
import com.example.ui.screens.HorusAppsHubScreen
import com.example.ui.screens.HorusToolsHubScreen
import com.example.ui.screens.InstallCenterScreen
import com.example.ui.theme.HorusSandboxTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HorusRedesignNavigationTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `app starts on clean Home Dashboard with 4 primary actions and 4 bottom tabs`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vm = HorusViewModel(HorusContainer(context))

    composeTestRule.setContent {
      HorusSandboxTheme {
        HorusSandboxRoot(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("horus_home_dashboard").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_work_profile_status_badge").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_stat_installed").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_stat_vault").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_storage_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("horus_home_dashboard").performScrollToNode(hasTestTag("home_action_apps"))
    composeTestRule.onNodeWithTag("home_action_apps").assertIsDisplayed()
    composeTestRule.onNodeWithTag("horus_home_dashboard").performScrollToNode(hasTestTag("home_action_add_app"))
    composeTestRule.onNodeWithTag("home_action_add_app").assertIsDisplayed()
    composeTestRule.onNodeWithTag("horus_home_dashboard").performScrollToNode(hasTestTag("home_action_desktop"))
    composeTestRule.onNodeWithTag("home_action_desktop").assertIsDisplayed()
    composeTestRule.onNodeWithTag("horus_home_dashboard").performScrollToNode(hasTestTag("home_action_inspect_apk"))
    composeTestRule.onNodeWithTag("home_action_inspect_apk").assertIsDisplayed()
    composeTestRule.onNodeWithTag("horus_bottom_nav").assertIsDisplayed()

    // Switch through all 4 unified tabs
    composeTestRule.onNodeWithTag("nav_tab_tab_apps").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("horus_apps_hub_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_tab_tools").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("horus_tools_hub_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_tab_desktop").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("horus_virtual_desktop").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_tab_home").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("horus_home_dashboard").assertIsDisplayed()
  }

  @Test
  fun `AppsHubScreen switches 3 tabs filters by search and gates HORUS badge on verified apps`() {
    val now = System.currentTimeMillis()
    val hostApps = listOf(
      HostAppInfo("com.verified.app", "Verified App", HostAppCategory.OTHER, false),
      HostAppInfo("com.unverified.app", "Unverified App", HostAppCategory.OTHER, false),
    )
    val dbApps = listOf(
      SandboxAppEntity(
        packageName = "com.verified.app",
        displayName = "Verified App",
        versionName = "1.0",
        versionCode = 1L,
        packageFormat = "APK",
        installState = SandboxInstallState.WORK_PROFILE_INSTALLED.name,
        isCloned = true,
        sha256Signature = "aaa",
        signerSubject = "CN=Dev",
        signatureStatus = "VERIFIED_SIGNER",
        minSdk = 24,
        targetSdk = 35,
        requestedPermissionsJson = "[]",
        riskScore = 5,
        splitCount = 1,
        vaultPath = "/tmp/v.apk",
        sizeBytes = 2048L,
        installedAt = now,
        updatedAt = now,
      ),
      SandboxAppEntity(
        packageName = "com.vaultonly.app",
        displayName = "Vault Only App",
        versionName = "1.0",
        versionCode = 1L,
        packageFormat = "APK",
        installState = SandboxInstallState.INSPECTED.name,
        isCloned = false,
        sha256Signature = "bbb",
        signerSubject = "CN=Dev",
        signatureStatus = "VERIFIED_SIGNER",
        minSdk = 24,
        targetSdk = 35,
        requestedPermissionsJson = "[]",
        riskScore = 10,
        splitCount = 1,
        vaultPath = "/tmp/o.apk",
        sizeBytes = 4096L,
        installedAt = now,
        updatedAt = now,
      ),
    )
    val readyStatus = WorkProfileStatus(
      capabilityState = ProfileCapabilityState.PROFILE_OWNER_ACTIVE,
      supportsManagedUsers = true,
      isDeviceAdminActive = true,
      isProfileOwner = true,
      activeUserProfilesCount = 2,
      currentProcessUserId = 10,
      crossProfilePasteBlocked = true,
      shareIntoProfileBlocked = true,
      summary = "Active",
      isRunningInsideManagedProfile = true,
    )

    composeTestRule.setContent {
      HorusSandboxTheme {
        HorusAppsHubScreen(
          state = HorusUiState(
            apps = dbApps,
            hostApps = hostApps,
            verifiedWorkProfilePackages = setOf("com.verified.app"),
            workProfileStatus = readyStatus,
          ),
          initialTab = AppsHubTab.HOST,
          onCloneHostApp = {},
          onLaunchWorkProfileApp = {},
          onInstallFromVault = { _, _ -> },
          onSecureDeleteApp = {},
          onOpenInstallCenter = {},
        )
      }
    }

    // Verified app gets official badge; unverified app must NOT get it
    composeTestRule.onNodeWithTag("apps_hub_badge_com.verified.app").assertIsDisplayed()
    composeTestRule.onNodeWithTag("apps_hub_badge_com.unverified.app").assertDoesNotExist()

    // Search filters list
    composeTestRule.onNodeWithTag("apps_hub_search_input").performTextInput("Unverified")
    composeTestRule.onNodeWithText("Unverified App").assertIsDisplayed()
    composeTestRule.onNodeWithText("Verified App").assertDoesNotExist()

    // Switch to Installed and Vault tabs
    composeTestRule.onNodeWithTag("apps_tab_INSTALLED").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("apps_tab_VAULT").performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun `ToolsHubScreen keeps advanced features tucked behind expandable section`() {
    composeTestRule.setContent {
      HorusSandboxTheme {
        HorusToolsHubScreen(
          state = HorusUiState(),
          onOpenScreen = {},
          onOpenDisplaySettings = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("tools_item_install_center").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tools_item_virtual_env").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tools_item_file_manager").assertIsDisplayed()

    // Advanced tools hidden initially
    composeTestRule.onNodeWithTag("tools_item_clone_manager").assertDoesNotExist()
    composeTestRule.onNodeWithTag("tools_item_virtual_root").assertDoesNotExist()
    composeTestRule.onNodeWithTag("tools_item_gms").assertDoesNotExist()

    // Expand advanced section
    composeTestRule.onNodeWithTag("horus_tools_hub_screen").performScrollToNode(hasTestTag("tools_advanced_toggle"))
    composeTestRule.onNodeWithTag("tools_advanced_toggle").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("horus_tools_hub_screen").performScrollToNode(hasTestTag("tools_item_clone_manager"))
    composeTestRule.onNodeWithTag("tools_item_clone_manager").assertIsDisplayed()
    composeTestRule.onNodeWithTag("horus_tools_hub_screen").performScrollToNode(hasTestTag("tools_item_virtual_root"))
    composeTestRule.onNodeWithTag("tools_item_virtual_root").assertIsDisplayed()
    composeTestRule.onNodeWithTag("horus_tools_hub_screen").performScrollToNode(hasTestTag("tools_item_gms"))
    composeTestRule.onNodeWithTag("tools_item_gms").assertIsDisplayed()
  }

  @Test
  fun `InstallCenterScreen shows 6-step progress and toggles advanced technical details`() {
    val report = PackageInspectionReport(
      fileName = "sample.apk",
      format = PackageFormat.APK,
      packageName = "com.example.sample",
      displayName = "Sample App",
      versionName = "1.2",
      versionCode = 12L,
      minSdk = 24,
      targetSdk = 35,
      requestedPermissions = emptyList(),
      sensitivePermissions = emptyList(),
      activitiesCount = 2,
      servicesCount = 0,
      receiversCount = 0,
      splitApks = listOf("base.apk"),
      obbFiles = emptyList(),
      archiveSha256 = "deadbeef1234",
      signingSha256 = "cafebabe5678",
      signerSubject = "CN=Sample Dev",
      signatureStatus = SignatureTrustStatus.VERIFIED_SIGNER,
      riskScore = 15,
      riskFindings = emptyList(),
      stagedVaultPath = "/tmp/sample.apk",
      sizeBytes = 10_000_000L,
      inspectionVerdict = InspectionVerdict.VALID_VERIFIED,
    )

    composeTestRule.setContent {
      HorusSandboxTheme {
        InstallCenterScreen(
          state = HorusUiState(latestInspection = report),
          onPickPackageUri = {},
          onInstallToProfile = { _, _ -> },
        )
      }
    }

    composeTestRule.onNodeWithTag("install_step_indicator").assertIsDisplayed()
    composeTestRule.onNodeWithTag("inspection_advanced_content", useUnmergedTree = true).assertDoesNotExist()
    composeTestRule.onNodeWithTag("inspection_advanced_toggle").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("inspection_advanced_content", useUnmergedTree = true).assertExists()
    composeTestRule.onNodeWithText("deadbeef1234", substring = true, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w800dp-h900dp-mdpi")
  fun `tablet layout uses side NavigationRail instead of bottom NavigationBar`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vm = HorusViewModel(HorusContainer(context))

    composeTestRule.setContent {
      HorusSandboxTheme {
        HorusSandboxRoot(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("horus_nav_rail").assertIsDisplayed()
    composeTestRule.onNodeWithTag("horus_bottom_nav").assertDoesNotExist()
    composeTestRule.onNodeWithTag("horus_home_dashboard").assertIsDisplayed()
  }
}
