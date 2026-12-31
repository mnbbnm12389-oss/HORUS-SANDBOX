package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.WindowDisplayState
import com.example.ui.components.HorusAnimatedBackground
import com.example.ui.components.HorusCloneControlBar
import com.example.ui.desktop.DesktopSettingsContent
import com.example.ui.desktop.DesktopToolIds
import com.example.ui.desktop.HorusDesktopTopBar
import com.example.ui.desktop.HorusDesktopWorkspace
import com.example.ui.desktop.HorusInternalTaskbar
import com.example.ui.navigation.HorusMainTab
import com.example.ui.navigation.HorusScreen
import com.example.ui.screens.AppsHubTab
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.CloneManagerScreen
import com.example.ui.screens.FileManagerScreen
import com.example.ui.screens.GoogleServicesScreen
import com.example.ui.screens.HorusAppsHubScreen
import com.example.ui.screens.HorusHomeDashboard
import com.example.ui.screens.HorusToolsHubScreen
import com.example.ui.screens.InstallCenterScreen
import com.example.ui.screens.SecurityCenterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VirtualEnvironmentScreen
import com.example.ui.screens.VirtualRootManagerScreen
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusObsidian
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateDeep
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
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
  val context = androidx.compose.ui.platform.LocalContext.current

  var currentTabName by rememberSaveable { mutableStateOf(HorusMainTab.HOME.name) }
  var activeToolRoute by rememberSaveable { mutableStateOf<String?>(null) }
  var showDisplaySettings by rememberSaveable { mutableStateOf(false) }
  var requestedAppsTabName by rememberSaveable { mutableStateOf(AppsHubTab.HOST.name) }
  var launcherOpen by remember { mutableStateOf(false) }

  val currentTab = remember(currentTabName) {
    HorusMainTab.entries.firstOrNull { it.name == currentTabName } ?: HorusMainTab.HOME
  }
  val activeToolScreen = remember(activeToolRoute) {
    activeToolRoute?.let { HorusScreen.fromRoute(it) }
  }
  val requestedAppsTab = remember(requestedAppsTabName) {
    AppsHubTab.entries.firstOrNull { it.name == requestedAppsTabName } ?: AppsHubTab.HOST
  }

  val isInSubScreen = activeToolScreen != null || showDisplaySettings
  val focusedWindow = desktopState.windows.firstOrNull { it.windowId == desktopState.focusedWindowId }
  val focusedConsoleScreen = focusedWindow?.let { DesktopToolIds.screenForAppId(it.appId) }
  val canStepBackDesktop = currentTab == HorusMainTab.DESKTOP &&
    focusedWindow != null &&
    focusedWindow.appId != DesktopToolIds.consoleAppId(HorusScreen.HOME_DASHBOARD)

  fun navigateToTab(tab: HorusMainTab) {
    activeToolRoute = null
    showDisplaySettings = false
    launcherOpen = false
    currentTabName = tab.name
  }

  fun openTool(screen: HorusScreen) {
    showDisplaySettings = false
    launcherOpen = false
    activeToolRoute = screen.route
  }

  LaunchedEffect(viewModel) {
    viewModel.messages.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  BackHandler(enabled = launcherOpen || drawerState.isOpen || isInSubScreen || canStepBackDesktop || currentTab != HorusMainTab.HOME) {
    when {
      launcherOpen -> launcherOpen = false
      drawerState.isOpen -> scope.launch { drawerState.close() }
      showDisplaySettings -> showDisplaySettings = false
      activeToolScreen != null -> activeToolRoute = null
      canStepBackDesktop -> viewModel.openConsoleWindow(HorusScreen.HOME_DASHBOARD, allowNewInstance = false)
      currentTab != HorusMainTab.HOME -> currentTabName = HorusMainTab.HOME.name
    }
  }

  ModalNavigationDrawer(
    drawerState = drawerState,
    gesturesEnabled = currentTab == HorusMainTab.DESKTOP && !isInSubScreen,
    drawerContent = {
      ModalDrawerSheet(
        drawerContainerColor = HorusSlateDeep,
        modifier = Modifier.width(284.dp),
      ) {
        Text(
          text = "سطح مكتب HORUS",
          style = MaterialTheme.typography.titleLarge,
          color = HorusAmber,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
        )
        HorizontalDivider(color = HorusSlateBorder)
        ColumnWrapperScroll {
          NavigationDrawerItem(
            label = { Text("إعدادات العرض") },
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
            label = { Text("التطبيقات المفتوحة (${desktopState.instances.size})") },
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
            label = { Text("التنبيهات (${desktopState.unreadNotificationsCount})") },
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
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
      val useNavRail = maxWidth >= 600.dp

      Row(modifier = Modifier.fillMaxSize()) {
        if (useNavRail) {
          HorusMainNavigationRail(
            currentTab = currentTab,
            onSelectTab = ::navigateToTab,
          )
        }

        Scaffold(
          modifier = Modifier.weight(1f).fillMaxHeight(),
          containerColor = HorusObsidian,
          contentWindowInsets = WindowInsets.safeDrawing,
          snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
          topBar = {
            when {
              isInSubScreen -> {
                val title = if (showDisplaySettings) {
                  "إعدادات العرض وسطح المكتب"
                } else {
                  arabicTitleForScreen(activeToolScreen ?: HorusScreen.HOME_DASHBOARD)
                }
                TopAppBar(
                  colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = HorusSlateDeep.copy(alpha = 0.94f),
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                  ),
                  navigationIcon = {
                    IconButton(
                      onClick = {
                        showDisplaySettings = false
                        activeToolRoute = null
                      },
                      modifier = Modifier.testTag("subscreen_back_btn"),
                    ) {
                      Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "رجوع",
                      )
                    }
                  },
                  title = {
                    Text(
                      text = title,
                      style = MaterialTheme.typography.titleLarge,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                )
              }
              currentTab == HorusMainTab.DESKTOP -> {
                HorusDesktopTopBar(
                  state = uiState,
                  focusedWindow = focusedWindow,
                  canStepBack = canStepBackDesktop,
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
              }
            }
          },
          bottomBar = {
            Column(modifier = Modifier.navigationBarsPadding()) {
              if (!isInSubScreen && currentTab == HorusMainTab.DESKTOP) {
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
                )
              }
              HorusCloneControlBar(
                activeSession = uiState.activeCloneSession,
                recentSessions = uiState.recentCloneSessions,
                lastRuntimeError = uiState.lastRuntimeError,
                appIcons = uiState.appIcons,
                onBack = {
                  if (isInSubScreen) {
                    showDisplaySettings = false
                    activeToolRoute = null
                  } else {
                    viewModel.dismissCloneControlBar()
                  }
                },
                onHome = { navigateToTab(HorusMainTab.HOME) },
                onSelectRecent = { session ->
                  if (session.canLaunchRealApp) {
                    viewModel.launchWorkProfileApp(session.packageName)
                  } else {
                    viewModel.openCloneDiagnostics(context, session.packageName)
                  }
                },
                onCloseSession = { viewModel.dismissCloneControlBar() },
                onReportError = { detail -> viewModel.reportCloneRuntimeError(detail) },
              )
              if (!useNavRail) {
                HorusMainNavigationBar(
                  currentTab = currentTab,
                  onSelectTab = ::navigateToTab,
                )
              }
            }
          },
        ) { innerPadding ->
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding),
          ) {
            if (currentTab != HorusMainTab.DESKTOP || isInSubScreen) {
              HorusAnimatedBackground(modifier = Modifier.fillMaxSize())
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .background(
                    Brush.verticalGradient(
                      colors = listOf(
                        HorusObsidian.copy(alpha = 0.62f),
                        HorusObsidian.copy(alpha = 0.78f),
                      ),
                    ),
                  ),
              )
            }

            val navKey = when {
              showDisplaySettings -> "sub_display_settings"
              activeToolScreen != null -> "sub_${activeToolScreen.route}"
              else -> currentTab.route
            }

            AnimatedContent(
              targetState = navKey,
              transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
              label = "horus_root_nav_transition",
              modifier = Modifier.fillMaxSize(),
            ) { key ->
              when {
                key == "sub_display_settings" -> {
                  DesktopSettingsContent(
                    state = uiState,
                    onUpdateDisplayProfile = viewModel::updateVirtualDisplayProfile,
                    onSaveAppPreference = viewModel::saveAppDisplayPreference,
                  )
                }
                key.startsWith("sub_") -> {
                  val target = HorusScreen.fromRoute(key.removePrefix("sub_"))
                  HorusToolSubScreenRouter(
                    screen = target,
                    state = uiState,
                    viewModel = viewModel,
                    onOpenTool = ::openTool,
                  )
                }
                key == HorusMainTab.HOME.route -> {
                  HorusHomeDashboard(
                    state = uiState,
                    onOpenApps = {
                      requestedAppsTabName = AppsHubTab.INSTALLED.name
                      navigateToTab(HorusMainTab.APPS)
                    },
                    onOpenAddApp = {
                      requestedAppsTabName = AppsHubTab.HOST.name
                      navigateToTab(HorusMainTab.APPS)
                    },
                    onOpenDesktop = { navigateToTab(HorusMainTab.DESKTOP) },
                    onOpenInspectApk = { openTool(HorusScreen.INSTALL_CENTER) },
                    canLaunchWorkProvisioning = viewModel.canLaunchWorkProvisioning(),
                    buildWorkProvisioningIntent = viewModel::buildWorkProvisioningIntent,
                    onRefreshTelemetry = viewModel::refreshAllTelemetry,
                  )
                }
                key == HorusMainTab.APPS.route -> {
                  HorusAppsHubScreen(
                    state = uiState,
                    initialTab = requestedAppsTab,
                    onCloneHostApp = viewModel::cloneAppWithoutWorkProfile,
                    onLaunchWorkProfileApp = viewModel::launchWorkProfileApp,
                    onInstallFromVault = viewModel::installIntoWorkProfile,
                    onSecureDeleteApp = viewModel::securelyDeleteApp,
                    onOpenInstallCenter = { openTool(HorusScreen.INSTALL_CENTER) },
                    onOpenCloneContainer = { pkg -> viewModel.openCloneContainer(context, pkg) },
                    canLaunchWorkProvisioning = viewModel.canLaunchWorkProvisioning(),
                    buildWorkProvisioningIntent = viewModel::buildWorkProvisioningIntent,
                    onRefreshTelemetry = viewModel::refreshAllTelemetry,
                  )
                }
                key == HorusMainTab.TOOLS.route -> {
                  HorusToolsHubScreen(
                    state = uiState,
                    onOpenScreen = ::openTool,
                    onOpenDisplaySettings = {
                      activeToolRoute = null
                      showDisplaySettings = true
                    },
                  )
                }
                else -> {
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
                    onReinspectLatest = viewModel::reinspectLatestPackage,
                    onToggleRequireSignature = viewModel::setRequireTrustedSignature,
                    onToggleAutoAudit = viewModel::setAutoAuditOnImport,
                    onToggleCrossShare = viewModel::setAllowWorkProfileCrossShare,
                    onToggleCryptographicDeletion = viewModel::setCryptographicDeletionEnabled,
                    onCreateBackup = viewModel::createBackup,
                    onRestoreBackup = viewModel::restoreBackup,
                    onExportBackup = viewModel::exportBackupToUri,
                    onDeleteBackup = viewModel::deleteBackup,
                    onCloneInspectedPackage = viewModel::cloneInspectedPackage,
                    onOpenCloneContainer = { pkg -> viewModel.openCloneContainer(context, pkg) },
                    onBackupClone = viewModel::backupClone,
                    onClearCloneCache = viewModel::clearCloneCache,
                    modifier = Modifier.fillMaxSize(),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HorusMainNavigationBar(
  currentTab: HorusMainTab,
  onSelectTab: (HorusMainTab) -> Unit,
) {
  Column {
    HorizontalDivider(color = HorusSlateBorder.copy(alpha = 0.7f))
    NavigationBar(
      containerColor = HorusSlateDeep.copy(alpha = 0.96f),
      tonalElevation = 4.dp,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("horus_bottom_nav"),
    ) {
      HorusMainTab.entries.forEach { tab ->
        val selected = currentTab == tab
        NavigationBarItem(
          selected = selected,
          onClick = { onSelectTab(tab) },
          icon = {
            Icon(
              imageVector = tab.icon,
              contentDescription = tab.label,
            )
          },
          label = {
            Text(
              text = tab.label,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              style = MaterialTheme.typography.labelMedium,
            )
          },
          colors = NavigationBarItemDefaults.colors(
            selectedIconColor = HorusObsidian,
            selectedTextColor = HorusAmber,
            indicatorColor = HorusAmber,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
          modifier = Modifier.testTag("nav_tab_${tab.route}"),
        )
      }
    }
  }
}

@Composable
private fun HorusMainNavigationRail(
  currentTab: HorusMainTab,
  onSelectTab: (HorusMainTab) -> Unit,
) {
  NavigationRail(
    containerColor = HorusSlateDeep.copy(alpha = 0.96f),
    header = {
      Spacer(Modifier.height(12.dp))
    },
    modifier = Modifier
      .fillMaxHeight()
      .testTag("horus_nav_rail"),
  ) {
    HorusMainTab.entries.forEach { tab ->
      val selected = currentTab == tab
      NavigationRailItem(
        selected = selected,
        onClick = { onSelectTab(tab) },
        icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) },
        label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        colors = NavigationRailItemDefaults.colors(
          selectedIconColor = HorusObsidian,
          selectedTextColor = HorusAmber,
          indicatorColor = HorusAmber,
          unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
          unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier.testTag("nav_tab_${tab.route}"),
      )
    }
  }
}

@Composable
private fun HorusToolSubScreenRouter(
  screen: HorusScreen,
  state: HorusUiState,
  viewModel: HorusViewModel,
  onOpenTool: (HorusScreen) -> Unit,
) {
  val context = androidx.compose.ui.platform.LocalContext.current
  when (screen) {
    HorusScreen.INSTALL_CENTER -> InstallCenterScreen(
      state = state,
      onPickPackageUri = viewModel::importAndInspectPackage,
      onInstallToProfile = viewModel::installIntoWorkProfile,
      onReinspectLatest = viewModel::reinspectLatestPackage,
      onCloneInspectedPackage = viewModel::cloneInspectedPackage,
      onOpenCloneContainer = { pkg -> viewModel.openCloneContainer(context, pkg) },
    )
    HorusScreen.CLONE_MANAGER -> CloneManagerScreen(
      state = state,
      onToggleClone = viewModel::toggleCloneFlag,
      onLaunchSandboxed = viewModel::launchSandboxedApp,
      onNavigateEnvironment = { onOpenTool(HorusScreen.VIRTUAL_ENVIRONMENT) },
      onOpenCloneContainer = { pkg -> viewModel.openCloneContainer(context, pkg) },
      onBackupClone = viewModel::backupClone,
      onClearCloneCache = viewModel::clearCloneCache,
      onDeleteClone = viewModel::securelyDeleteApp,
    )
    HorusScreen.VIRTUAL_ENVIRONMENT -> VirtualEnvironmentScreen(
      state = state,
      canLaunchProvisioning = viewModel.canLaunchWorkProvisioning(),
      buildProvisioningIntent = viewModel::buildWorkProvisioningIntent,
      onRefresh = viewModel::refreshAllTelemetry,
    )
    HorusScreen.VIRTUAL_ROOT -> VirtualRootManagerScreen(
      state = state,
      onToggleMaster = viewModel::setVirtualRootMaster,
      onSetPolicy = viewModel::setVirtualRootRule,
      onTestVirtualSu = viewModel::testVirtualSuEvaluation,
    )
    HorusScreen.GOOGLE_SERVICES -> GoogleServicesScreen(
      state = state,
      onRunDiagnostics = viewModel::runGmsDiagnostics,
    )
    HorusScreen.FILE_MANAGER -> FileManagerScreen(
      state = state,
      onSelectZone = viewModel::selectVaultZone,
      onToggleHostAccess = viewModel::setHostFileAccessEnabled,
      onRegisterHostTree = viewModel::registerApprovedHostTree,
      onCopyHostDoc = viewModel::copyHostUriToSharedFiles,
      onSecureWipeFile = viewModel::secureWipeFile,
    )
    HorusScreen.SECURITY_CENTER -> SecurityCenterScreen(
      state = state,
      onUpdateAppPolicy = viewModel::updateAppSecurityPolicy,
      onSecureDeleteApp = viewModel::securelyDeleteApp,
      onClearLogs = viewModel::clearSecurityLogs,
    )
    HorusScreen.SETTINGS -> SettingsScreen(
      state = state,
      onToggleHostFileAccess = viewModel::setHostFileAccessEnabled,
      onToggleRequireSignature = viewModel::setRequireTrustedSignature,
      onToggleAutoAudit = viewModel::setAutoAuditOnImport,
      onToggleCrossShare = viewModel::setAllowWorkProfileCrossShare,
      onToggleCryptographicDeletion = viewModel::setCryptographicDeletionEnabled,
    )
    HorusScreen.BACKUP_RESTORE -> BackupRestoreScreen(
      state = state,
      onCreateBackup = viewModel::createBackup,
      onRestoreBackup = viewModel::restoreBackup,
      onExportBackup = viewModel::exportBackupToUri,
      onDeleteBackup = viewModel::deleteBackup,
    )
    else -> HorusHomeDashboard(
      state = state,
      onOpenApps = {},
      onOpenAddApp = {},
      onOpenDesktop = {},
      onOpenInspectApk = { onOpenTool(HorusScreen.INSTALL_CENTER) },
    )
  }
}

private fun arabicTitleForScreen(screen: HorusScreen): String = when (screen) {
  HorusScreen.INSTALL_CENTER -> "فحص وتثبيت APK"
  HorusScreen.CLONE_MANAGER -> "مدير النسخ (Clone Manager)"
  HorusScreen.VIRTUAL_ENVIRONMENT -> "بيئة Work Profile"
  HorusScreen.VIRTUAL_ROOT -> "الجذر الافتراضي (Virtual Root)"
  HorusScreen.GOOGLE_SERVICES -> "تشخيص خدمات Google"
  HorusScreen.FILE_MANAGER -> "مدير ملفات Vault"
  HorusScreen.SECURITY_CENTER -> "مركز الأمان والسجلات"
  HorusScreen.SETTINGS -> "الإعدادات"
  HorusScreen.BACKUP_RESTORE -> "النسخ الاحتياطي والاستعادة"
  HorusScreen.APPLICATION_MANAGER -> "إدارة التطبيقات"
  HorusScreen.HOST_APPLICATIONS -> "تطبيقات الهاتف"
  HorusScreen.HOME_DASHBOARD -> "الرئيسية"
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
