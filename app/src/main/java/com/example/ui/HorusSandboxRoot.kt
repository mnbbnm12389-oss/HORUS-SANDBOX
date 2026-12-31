package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.WindowDisplayState
import com.example.ui.desktop.DesktopToolIds
import com.example.ui.desktop.HorusDesktopTopBar
import com.example.ui.desktop.HorusDesktopWorkspace
import com.example.ui.desktop.HorusInternalTaskbar
import com.example.ui.navigation.HorusScreen
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusObsidian
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateDeep
import kotlinx.coroutines.launch

@Composable
fun HorusSandboxRoot(
  viewModel: HorusViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val desktopState = uiState.desktopState
  val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current.density
  var launcherOpen by remember { mutableStateOf(false) }

  val focusedWindow = desktopState.windows.firstOrNull { it.windowId == desktopState.focusedWindowId }
  val focusedConsoleScreen = focusedWindow?.let { DesktopToolIds.screenForAppId(it.appId) }
  val canStepBack = focusedWindow != null &&
    focusedWindow.appId != DesktopToolIds.consoleAppId(HorusScreen.HOME_DASHBOARD)

  LaunchedEffect(viewModel) {
    viewModel.messages.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  BackHandler(enabled = launcherOpen || drawerState.isOpen || canStepBack) {
    when {
      launcherOpen -> launcherOpen = false
      drawerState.isOpen -> scope.launch { drawerState.close() }
      canStepBack -> viewModel.openConsoleWindow(HorusScreen.HOME_DASHBOARD, allowNewInstance = false)
    }
  }

  ModalNavigationDrawer(
    drawerState = drawerState,
    drawerContent = {
      ModalDrawerSheet(
        drawerContainerColor = HorusSlateDeep,
        modifier = Modifier.width(290.dp),
      ) {
        Text(
          text = "HORUS VIRTUAL DESKTOP",
          style = MaterialTheme.typography.titleLarge,
          color = HorusAmber,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
        )
        HorizontalDivider(color = HorusSlateBorder)
        ColumnWrapperScroll {
          NavigationDrawerItem(
            label = { Text("Desktop Display Profile") },
            icon = { Icon(Icons.Filled.DisplaySettings, contentDescription = null) },
            selected = focusedWindow?.appId == DesktopToolIds.DESKTOP_SETTINGS,
            onClick = {
              scope.launch { drawerState.close() }
              viewModel.openDesktopToolWindow(DesktopToolIds.DESKTOP_SETTINGS, "Desktop Settings")
            },
            modifier = Modifier
              .padding(horizontal = 12.dp, vertical = 2.dp)
              .testTag("drawer_item_desktop_settings"),
          )
          NavigationDrawerItem(
            label = { Text("Running Applications (${desktopState.instances.size})") },
            icon = { Icon(Icons.Filled.ViewAgenda, contentDescription = null) },
            selected = focusedWindow?.appId == DesktopToolIds.RUNNING_APPS,
            onClick = {
              scope.launch { drawerState.close() }
              viewModel.openDesktopToolWindow(DesktopToolIds.RUNNING_APPS, "Running Applications")
            },
            modifier = Modifier
              .padding(horizontal = 12.dp, vertical = 2.dp)
              .testTag("drawer_item_running_apps"),
          )
          NavigationDrawerItem(
            label = { Text("Notification Center (${desktopState.unreadNotificationsCount})") },
            icon = { Icon(Icons.Filled.Notifications, contentDescription = null) },
            selected = focusedWindow?.appId == DesktopToolIds.NOTIFICATIONS,
            onClick = {
              scope.launch { drawerState.close() }
              viewModel.openDesktopToolWindow(DesktopToolIds.NOTIFICATIONS, "Notification Center")
            },
            modifier = Modifier
              .padding(horizontal = 12.dp, vertical = 2.dp)
              .testTag("drawer_item_notifications"),
          )
          HorizontalDivider(
            color = HorusSlateBorder,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp),
          )
          HorusScreen.entries.forEach { screen ->
            NavigationDrawerItem(
              label = { Text(screen.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              icon = { Icon(screen.icon, contentDescription = null) },
              selected = focusedConsoleScreen == screen,
              onClick = {
                scope.launch { drawerState.close() }
                launcherOpen = false
                viewModel.openConsoleWindow(screen, allowNewInstance = false)
              },
              modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .testTag("drawer_item_${screen.route}"),
            )
          }
        }
      }
    },
  ) {
    Scaffold(
      modifier = modifier.fillMaxSize(),
      containerColor = HorusObsidian,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        HorusDesktopTopBar(
          state = uiState,
          focusedWindow = focusedWindow,
          canStepBack = canStepBack,
          onStepBack = {
            viewModel.openConsoleWindow(HorusScreen.HOME_DASHBOARD, allowNewInstance = false)
          },
          onOpenDrawer = { scope.launch { drawerState.open() } },
          onOpenRunningApps = {
            launcherOpen = false
            viewModel.openDesktopToolWindow(DesktopToolIds.RUNNING_APPS, "Running Applications")
          },
          onOpenNotifications = {
            launcherOpen = false
            viewModel.openDesktopToolWindow(DesktopToolIds.NOTIFICATIONS, "Notification Center")
          },
          onOpenDesktopSettings = {
            launcherOpen = false
            viewModel.openDesktopToolWindow(DesktopToolIds.DESKTOP_SETTINGS, "Desktop Settings")
          },
          onRefresh = { viewModel.refreshAllTelemetry() },
        )
      },
      bottomBar = {
        HorusInternalTaskbar(
          windows = desktopState.windows,
          launcherOpen = launcherOpen,
          focusedConsoleScreen = focusedConsoleScreen,
          verifiedWorkProfilePackages = uiState.verifiedWorkProfilePackages,
          appIcons = uiState.appIcons,
          onToggleLauncher = { launcherOpen = !launcherOpen },
          onTaskbarWindowClick = { win ->
            launcherOpen = false
            if (win.isFocused && win.windowState != WindowDisplayState.MINIMIZED) {
              viewModel.minimizeWindow(win.windowId)
            } else {
              viewModel.focusWindow(win.windowId)
            }
          },
          onQuickConsoleClick = { screen ->
            launcherOpen = false
            viewModel.openConsoleWindow(screen, allowNewInstance = false)
          },
          modifier = Modifier.navigationBarsPadding(),
        )
      },
    ) { innerPadding ->
      HorusDesktopWorkspace(
        state = uiState,
        launcherOpen = launcherOpen,
        onToggleLauncher = { launcherOpen = it },
        onViewportChanged = viewModel::updateDesktopViewport,
        onOpenConsole = viewModel::openConsoleWindow,
        onOpenDesktopTool = viewModel::openDesktopToolWindow,
        onOpenAppCompanion = viewModel::openAppCompanionWindow,
        onFocusWindow = viewModel::focusWindow,
        onMoveWindow = viewModel::moveWindow,
        onResizeWindow = viewModel::resizeWindow,
        onMinimizeWindow = viewModel::minimizeWindow,
        onToggleMaximizeWindow = viewModel::toggleMaximizeWindow,
        onRestoreWindow = viewModel::restoreWindow,
        onCloseWindow = viewModel::closeWindow,
        onAttachExtraWindow = viewModel::attachExtraWindowToInstance,
        onTilePair = viewModel::tileTopTwoWindows,
        onMarkAllNotificationsRead = viewModel::markAllDesktopNotificationsRead,
        onClearNotifications = viewModel::clearDesktopNotifications,
        onUpdateDisplayProfile = viewModel::updateVirtualDisplayProfile,
        onSaveAppDisplayPreference = viewModel::saveAppDisplayPreference,
        onLaunchWorkProfileWindowApp = { pkg, winId ->
          viewModel.launchWorkProfileFromDesktopWindow(pkg, winId, density)
        },
        onImportPackageUri = viewModel::importAndInspectPackage,
        onInstallToProfile = viewModel::installIntoWorkProfile,
        onLaunchSandboxedApp = viewModel::launchSandboxedApp,
        onSecureDeleteApp = viewModel::securelyDeleteApp,
        onToggleClone = viewModel::toggleCloneFlag,
        canLaunchWorkProvisioning = viewModel.canLaunchWorkProvisioning(),
        buildWorkProvisioningIntent = viewModel::buildWorkProvisioningIntent,
        onRefreshTelemetry = viewModel::refreshAllTelemetry,
        onToggleVirtualRootMaster = viewModel::setVirtualRootMaster,
        onSetVirtualRootRule = viewModel::setVirtualRootRule,
        onTestVirtualSu = viewModel::testVirtualSuEvaluation,
        onRunGmsDiagnostics = viewModel::runGmsDiagnostics,
        onSelectVaultZone = viewModel::selectVaultZone,
        onToggleHostFileAccess = viewModel::setHostFileAccessEnabled,
        onRegisterHostTree = viewModel::registerApprovedHostTree,
        onCopyHostDoc = viewModel::copyHostUriToSharedFiles,
        onSecureWipeFile = viewModel::secureWipeFile,
        onUpdateAppPolicy = viewModel::updateAppSecurityPolicy,
        onClearSecurityLogs = viewModel::clearSecurityLogs,
        onLaunchHostApp = viewModel::launchHostApp,
        onCloneHostApp = viewModel::cloneHostAppToWorkProfile,
        onLaunchWorkProfileApp = viewModel::launchWorkProfileApp,
        onToggleRequireSignature = viewModel::setRequireTrustedSignature,
        onToggleAutoAudit = viewModel::setAutoAuditOnImport,
        onToggleCrossShare = viewModel::setAllowWorkProfileCrossShare,
        onToggleCryptographicDeletion = viewModel::setCryptographicDeletionEnabled,
        onCreateBackup = viewModel::createBackup,
        onRestoreBackup = viewModel::restoreBackup,
        onExportBackup = viewModel::exportBackupToUri,
        onDeleteBackup = viewModel::deleteBackup,
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      )
    }
  }
}

@Composable
private fun ColumnWrapperScroll(content: @Composable () -> Unit) {
  Column(
    modifier = Modifier
      .verticalScroll(rememberScrollState())
      .padding(bottom = 24.dp),
  ) {
    content()
  }
}
