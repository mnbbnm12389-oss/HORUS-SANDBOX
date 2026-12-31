package com.example

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.core.db.SandboxAppEntity
import com.example.core.model.AppProcessState
import com.example.core.model.PackageFormat
import com.example.core.model.SandboxInstallState
import com.example.core.model.SignatureTrustStatus
import com.example.core.model.WindowPresentationKind
import com.example.sandboxprofile.HostAppCategory
import com.example.sandboxprofile.HostAppInfo
import com.example.sandboxprofile.desktop.HorusWindowManager
import com.example.ui.HorusUiState
import com.example.ui.components.HorusBadgedAppIcon
import com.example.ui.desktop.ApplicationLauncherOverlay
import com.example.ui.desktop.HorusDesktopWorkspace
import com.example.ui.desktop.HorusInternalTaskbar
import com.example.ui.navigation.HorusScreen
import com.example.ui.screens.ApplicationManagerScreen
import com.example.ui.theme.HorusSandboxTheme
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HorusAppIdentityBadgeTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private fun sampleApp(
    pkg: String,
    name: String,
    installState: SandboxInstallState,
  ) = SandboxAppEntity(
    packageName = pkg,
    displayName = name,
    versionName = "2.1",
    versionCode = 21L,
    packageFormat = PackageFormat.APK.name,
    installState = installState.name,
    isCloned = false,
    sha256Signature = "abc123def456",
    signerSubject = "CN=Sample",
    signatureStatus = SignatureTrustStatus.VERIFIED_SIGNER.name,
    minSdk = 24,
    targetSdk = 35,
    requestedPermissionsJson = "[]",
    riskScore = 10,
    splitCount = 1,
    vaultPath = "/tmp/sample/$pkg",
    sizeBytes = 2048L,
    installedAt = 100L,
    updatedAt = 200L,
  )

  private fun sampleState(): HorusUiState {
    val workApp = sampleApp("com.verified.workapp", "Work Mail", SandboxInstallState.WORK_PROFILE_INSTALLED)
    val stagedApp = sampleApp("com.staged.vaultapp", "Staged Notes", SandboxInstallState.STAGED)
    val hostApp = HostAppInfo("com.host.camera", "Host Camera", HostAppCategory.CAMERA, true)

    val wm = HorusWindowManager()
    wm.openWindow(
      appId = workApp.packageName,
      title = workApp.displayName,
      subtitle = "Work Profile",
      presentationKind = WindowPresentationKind.WORK_PROFILE_COMPANION,
      profileId = "WORK_PROFILE_USER",
      processState = AppProcessState.WORK_PROFILE_COMPANION,
    )
    wm.openWindow(
      appId = stagedApp.packageName,
      title = stagedApp.displayName,
      subtitle = "Staged Vault",
      presentationKind = WindowPresentationKind.WORK_PROFILE_COMPANION,
      profileId = "VAULT_STAGED",
      processState = AppProcessState.STAGED_IN_VAULT,
    )
    wm.openWindow(
      appId = "horus.console.${HorusScreen.HOME_DASHBOARD.route}",
      title = HorusScreen.HOME_DASHBOARD.title,
      subtitle = "Horus Console",
      presentationKind = WindowPresentationKind.HORUS_CONSOLE,
      profileId = "HORUS_HOST_VAULT",
      processState = AppProcessState.IN_PROCESS_COMPOSE,
    )

    val dummyBitmap = android.graphics.Bitmap.createBitmap(48, 48, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    return HorusUiState(
      desktopState = wm.state.value,
      apps = listOf(workApp, stagedApp),
      hostApps = listOf(hostApp),
      verifiedWorkProfilePackages = setOf(workApp.packageName),
      appIcons = mapOf(
        workApp.packageName to dummyBitmap,
        stagedApp.packageName to dummyBitmap,
        hostApp.packageName to dummyBitmap,
      ),
    )
  }

  @Test
  fun `badged icon displays badge only when showWorkProfileBadge is true`() {
    val iconBitmap = android.graphics.Bitmap.createBitmap(48, 48, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    composeTestRule.setContent {
      HorusSandboxTheme {
        Column {
          HorusBadgedAppIcon(
            packageName = "com.verified.workapp",
            displayName = "Work Mail",
            appIcon = iconBitmap,
            showWorkProfileBadge = true,
            iconSize = 48.dp,
            badgeTestTag = "verified_badge",
          )
          HorusBadgedAppIcon(
            packageName = "com.staged.vaultapp",
            displayName = "Staged Notes",
            appIcon = iconBitmap,
            showWorkProfileBadge = false,
            iconSize = 48.dp,
            badgeTestTag = "staged_badge",
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("verified_badge").assertIsDisplayed()
    composeTestRule.onNodeWithTag("staged_badge").assertDoesNotExist()
  }

}
