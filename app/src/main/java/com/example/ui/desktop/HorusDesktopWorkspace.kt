package com.example.ui.desktop

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.db.BackupRecordEntity
import com.example.core.db.SandboxAppEntity
import com.example.core.model.AppDisplayPreference
import com.example.core.model.DesktopOrientationPreference
import com.example.core.model.VirtualRootPolicy
import com.example.core.model.WindowDisplayState
import com.example.core.model.WindowPresentationKind
import com.example.sandboxprofile.desktop.DesktopWindowRecord
import com.example.storage.VaultFileEntry
import com.example.storage.VaultZone
import com.example.ui.HorusUiState
import com.example.ui.components.HorusAnimatedBackground
import com.example.ui.components.HorusBadgedAppIcon
import com.example.ui.navigation.HorusScreen
import com.example.ui.screens.ApplicationManagerScreen
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.CloneManagerScreen
import com.example.ui.screens.FileManagerScreen
import com.example.ui.screens.GoogleServicesScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.HostApplicationsScreen
import com.example.ui.screens.InstallCenterScreen
import com.example.ui.screens.SecurityCenterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VirtualEnvironmentScreen
import com.example.ui.screens.VirtualRootManagerScreen
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusCyan
import com.example.ui.theme.HorusEmerald
import com.example.ui.theme.HorusObsidian
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateDeep
import com.example.ui.theme.HorusSlateElevated

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HorusDesktopTopBar(
  state: HorusUiState,
  focusedWindow: DesktopWindowRecord?,
  canStepBack: Boolean,
  onStepBack: () -> Unit,
  onOpenDrawer: () -> Unit,
  onOpenRunningApps: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenDesktopSettings: () -> Unit,
  onRefresh: () -> Unit,
) {
  val unread = state.desktopState.unreadNotificationsCount
  val vp = state.desktopState.viewport
  TopAppBar(
    colors = TopAppBarDefaults.topAppBarColors(
      containerColor = HorusObsidian,
      titleContentColor = MaterialTheme.colorScheme.onBackground,
    ),
    navigationIcon = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (canStepBack) {
          IconButton(
            onClick = onStepBack,
            modifier = Modifier.testTag("top_bar_back_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.cd_navigate_back),
            )
          }
        }
        IconButton(
          onClick = onOpenDrawer,
          modifier = Modifier.testTag("top_bar_drawer_btn"),
        ) {
          Icon(
            imageVector = Icons.Filled.Menu,
            contentDescription = stringResource(R.string.cd_open_drawer),
          )
        }
      }
    },
    title = {
      Column {
        Text(
          text = focusedWindow?.title ?: "HORUS Virtual Desktop",
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${vp.widthDp.toInt()}x${vp.heightDp.toInt()} • ${vp.formFactor.label}",
          style = MaterialTheme.typography.labelSmall,
          color = HorusAmber,
          maxLines = 1,
        )
      }
    },
    actions = {
      IconButton(
        onClick = onOpenRunningApps,
        modifier = Modifier.testTag("desktop_running_apps_btn"),
      ) {
        Icon(Icons.Filled.ViewAgenda, contentDescription = "Running applications")
      }
      IconButton(
        onClick = onOpenNotifications,
        modifier = Modifier.testTag("desktop_notifications_btn"),
      ) {
        BadgedBox(
          badge = {
            if (unread > 0) {
              Badge { Text(unread.coerceAtMost(99).toString()) }
            }
          },
        ) {
          Icon(Icons.Filled.Notifications, contentDescription = "Desktop notifications")
        }
      }
      IconButton(
        onClick = onOpenDesktopSettings,
        modifier = Modifier.testTag("desktop_settings_btn"),
      ) {
        Icon(Icons.Filled.DisplaySettings, contentDescription = "Desktop display settings")
      }
      IconButton(
        onClick = onRefresh,
        modifier = Modifier.testTag("top_bar_refresh_btn"),
      ) {
        Icon(
          imageVector = Icons.Filled.Refresh,
          contentDescription = stringResource(R.string.cd_refresh),
        )
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HorusDesktopWorkspace(
  state: HorusUiState,
  launcherOpen: Boolean,
  onToggleLauncher: (Boolean) -> Unit,
  onViewportChanged: (Float, Float) -> Unit,
  onOpenConsole: (HorusScreen, Boolean) -> Unit,
  onOpenDesktopTool: (String, String) -> Unit,
  onOpenAppCompanion: (SandboxAppEntity, Boolean) -> Unit,
  onFocusWindow: (String) -> Unit,
  onMoveWindow: (String, Float, Float) -> Unit,
  onResizeWindow: (String, Float, Float) -> Unit,
  onMinimizeWindow: (String) -> Unit,
  onToggleMaximizeWindow: (String) -> Unit,
  onRestoreWindow: (String) -> Unit,
  onCloseWindow: (String) -> Unit,
  onAttachExtraWindow: (String) -> Unit,
  onTilePair: () -> Unit,
  onMarkAllNotificationsRead: () -> Unit,
  onClearNotifications: () -> Unit,
  onUpdateDisplayProfile: (Int?, Int?, Float?, DesktopOrientationPreference?, Boolean?, Boolean?) -> Unit,
  onSaveAppDisplayPreference: (AppDisplayPreference) -> Unit,
  onLaunchWorkProfileWindowApp: (String, String) -> Unit,
  onImportPackageUri: (Uri) -> Unit,
  onInstallToProfile: (String, String) -> Unit,
  onLaunchSandboxedApp: (String) -> Unit,
  onSecureDeleteApp: (String) -> Unit,
  onToggleClone: (String, Boolean) -> Unit,
  canLaunchWorkProvisioning: Boolean,
  buildWorkProvisioningIntent: () -> Intent,
  onRefreshTelemetry: () -> Unit,
  onToggleVirtualRootMaster: (Boolean) -> Unit,
  onSetVirtualRootRule: (String, String, VirtualRootPolicy) -> Unit,
  onTestVirtualSu: (String, String, String) -> Unit,
  onRunGmsDiagnostics: () -> Unit,
  onSelectVaultZone: (VaultZone) -> Unit,
  onToggleHostFileAccess: (Boolean) -> Unit,
  onRegisterHostTree: (Uri) -> Unit,
  onCopyHostDoc: (Uri) -> Unit,
  onSecureWipeFile: (VaultFileEntry) -> Unit,
  onUpdateAppPolicy: (String, Boolean, String, Boolean) -> Unit,
  onClearSecurityLogs: () -> Unit,
  onLaunchHostApp: (String) -> Unit,
  onCloneHostApp: (String) -> Unit = {},
  onLaunchWorkProfileApp: (String) -> Unit = {},
  onReinspectLatest: () -> Unit = {},
  onToggleRequireSignature: (Boolean) -> Unit,
  onToggleAutoAudit: (Boolean) -> Unit,
  onToggleCrossShare: (Boolean) -> Unit,
  onToggleCryptographicDeletion: (Boolean) -> Unit,
  onCreateBackup: () -> Unit,
  onRestoreBackup: (BackupRecordEntity) -> Unit,
  onExportBackup: (BackupRecordEntity, Uri) -> Unit,
  onDeleteBackup: (BackupRecordEntity) -> Unit,
  onCloneInspectedPackage: (com.example.packageengine.PackageInspectionReport) -> Unit = {},
  onOpenCloneContainer: (String) -> Unit = {},
  onBackupClone: (String) -> Unit = {},
  onClearCloneCache: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val desktopState = state.desktopState
  val showGrid = state.displayProfile.showDesktopGrid

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(HorusObsidian)
      .testTag("horus_virtual_desktop"),
  ) {
    // Full-frame seamless animated HORUS SANDBOX background (official attached GIF + ambient energy)
    HorusAnimatedBackground(modifier = Modifier.fillMaxSize())

    if (showGrid) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .drawBehind {
            val stepPx = 32.dp.toPx()
            val gridColor = HorusSlateBorder.copy(alpha = 0.16f)
            var x = 0f
            while (x <= size.width) {
              drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
              x += stepPx
            }
            var y = 0f
            while (y <= size.height) {
              drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
              y += stepPx
            }
          },
      )
    }

    val hostW = maxWidth.value
    val hostH = maxHeight.value
    LaunchedEffect(hostW, hostH, state.displayProfile) {
      onViewportChanged(hostW, hostH)
    }

    // Desktop Canvas Shortcuts Layer (visible behind / when windows are minimized)
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "HORUS VIRTUAL WORKSPACE",
        style = MaterialTheme.typography.labelLarge,
        color = HorusAmber.copy(alpha = 0.85f),
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        DesktopShortcutIcon(
          label = "Command",
          icon = HorusScreen.HOME_DASHBOARD.icon,
          onClick = { onOpenConsole(HorusScreen.HOME_DASHBOARD, false) },
          testTag = "desktop_shortcut_command",
        )
        DesktopShortcutIcon(
          label = "Install APK",
          icon = HorusScreen.INSTALL_CENTER.icon,
          onClick = { onOpenConsole(HorusScreen.INSTALL_CENTER, false) },
          testTag = "desktop_shortcut_install",
        )
        DesktopShortcutIcon(
          label = "File Vault",
          icon = HorusScreen.FILE_MANAGER.icon,
          onClick = { onOpenConsole(HorusScreen.FILE_MANAGER, false) },
          testTag = "desktop_shortcut_files",
        )
        DesktopShortcutIcon(
          label = "Work Profile",
          icon = HorusScreen.VIRTUAL_ENVIRONMENT.icon,
          onClick = { onOpenConsole(HorusScreen.VIRTUAL_ENVIRONMENT, false) },
          testTag = "desktop_shortcut_profile",
        )
        DesktopShortcutIcon(
          label = "Processes",
          icon = Icons.Filled.ViewAgenda,
          onClick = { onOpenDesktopTool(DesktopToolIds.RUNNING_APPS, "Running Applications") },
          testTag = "desktop_shortcut_running",
        )
        DesktopShortcutIcon(
          label = "Display",
          icon = Icons.Filled.DisplaySettings,
          onClick = { onOpenDesktopTool(DesktopToolIds.DESKTOP_SETTINGS, "Desktop Settings") },
          testTag = "desktop_shortcut_display",
        )
        state.apps.take(8).forEach { app ->
          val verifiedInProfile = state.isVerifiedInWorkProfile(app.packageName)
          DesktopAppShortcutIcon(
            app = app,
            appIcon = state.appIcons[app.packageName],
            showWorkProfileBadge = verifiedInProfile,
            onClick = { onOpenAppCompanion(app, false) },
          )
        }
      }
    }

    // Virtual Display constrained inner workspace container
    val vp = desktopState.viewport
    Box(
      modifier = Modifier
        .align(Alignment.TopStart)
        .width(vp.widthDp.dp)
        .height(vp.heightDp.dp)
        .testTag("desktop_viewport_container"),
    ) {
      // Multi-window Z-order stack
      desktopState.visibleWindowsInZOrder.forEachIndexed { idx, win ->
        val perAppScale = state.displayProfile.perAppPreferences[win.appId]?.uiScale ?: 1.0f
        val effectiveScale = (state.displayProfile.densityScale * perAppScale).coerceIn(0.75f, 1.5f)
        val icon = resolveWindowIcon(win)
        val isVerifiedWinApp = win.presentationKind == WindowPresentationKind.WORK_PROFILE_COMPANION &&
          state.isVerifiedInWorkProfile(win.appId)
        HorusWindowFrame(
          window = win,
          icon = icon,
          zIndexValue = (idx + 1).toFloat(),
          contentScale = effectiveScale,
          appIcon = state.appIcons[win.appId],
          showWorkProfileBadge = isVerifiedWinApp,
          onFocus = { onFocusWindow(win.windowId) },
          onMoveByDp = { dx, dy -> onMoveWindow(win.windowId, dx, dy) },
          onResizeByDp = { dw, dh -> onResizeWindow(win.windowId, dw, dh) },
          onMinimize = { onMinimizeWindow(win.windowId) },
          onToggleMaximize = { onToggleMaximizeWindow(win.windowId) },
          onClose = { onCloseWindow(win.windowId) },
        ) {
          WindowBodyRouter(
            window = win,
            state = state,
            onOpenConsole = onOpenConsole,
            onFocusWindow = onFocusWindow,
            onMinimizeWindow = onMinimizeWindow,
            onRestoreWindow = onRestoreWindow,
            onCloseWindow = onCloseWindow,
            onAttachExtraWindow = onAttachExtraWindow,
            onTilePair = onTilePair,
            onMarkAllNotificationsRead = onMarkAllNotificationsRead,
            onClearNotifications = onClearNotifications,
            onUpdateDisplayProfile = onUpdateDisplayProfile,
            onSaveAppDisplayPreference = onSaveAppDisplayPreference,
            onLaunchWorkProfileWindowApp = onLaunchWorkProfileWindowApp,
            onOpenAppCompanion = onOpenAppCompanion,
            onImportPackageUri = onImportPackageUri,
            onInstallToProfile = onInstallToProfile,
            onLaunchSandboxedApp = onLaunchSandboxedApp,
            onSecureDeleteApp = onSecureDeleteApp,
            onToggleClone = onToggleClone,
            canLaunchWorkProvisioning = canLaunchWorkProvisioning,
            buildWorkProvisioningIntent = buildWorkProvisioningIntent,
            onRefreshTelemetry = onRefreshTelemetry,
            onToggleVirtualRootMaster = onToggleVirtualRootMaster,
            onSetVirtualRootRule = onSetVirtualRootRule,
            onTestVirtualSu = onTestVirtualSu,
            onRunGmsDiagnostics = onRunGmsDiagnostics,
            onSelectVaultZone = onSelectVaultZone,
            onToggleHostFileAccess = onToggleHostFileAccess,
            onRegisterHostTree = onRegisterHostTree,
            onCopyHostDoc = onCopyHostDoc,
            onSecureWipeFile = onSecureWipeFile,
            onUpdateAppPolicy = onUpdateAppPolicy,
            onClearSecurityLogs = onClearSecurityLogs,
            onLaunchHostApp = onLaunchHostApp,
            onCloneHostApp = onCloneHostApp,
            onLaunchWorkProfileApp = onLaunchWorkProfileApp,
            onReinspectLatest = onReinspectLatest,
            onToggleRequireSignature = onToggleRequireSignature,
            onToggleAutoAudit = onToggleAutoAudit,
            onToggleCrossShare = onToggleCrossShare,
            onToggleCryptographicDeletion = onToggleCryptographicDeletion,
            onCreateBackup = onCreateBackup,
            onRestoreBackup = onRestoreBackup,
            onExportBackup = onExportBackup,
            onDeleteBackup = onDeleteBackup,
            onCloneInspectedPackage = onCloneInspectedPackage,
            onOpenCloneContainer = onOpenCloneContainer,
            onBackupClone = onBackupClone,
            onClearCloneCache = onClearCloneCache,
          )
        }
      }
    }

    // Floating Application Launcher overlay
    val safeLauncherMaxH = maxHeight.coerceAtLeast(1.dp)
    val safeLauncherMinH = minOf(180.dp, safeLauncherMaxH)
    AnimatedVisibility(
      visible = launcherOpen,
      enter = fadeIn() + slideInVertically { it / 3 },
      exit = fadeOut() + slideOutVertically { it / 3 },
      modifier = Modifier
        .align(Alignment.BottomStart)
        .padding(12.dp)
        .widthIn(max = 520.dp)
        .height((maxHeight * 0.82f).coerceIn(safeLauncherMinH, safeLauncherMaxH)),
    ) {
      ApplicationLauncherOverlay(
        state = state,
        onOpenConsole = onOpenConsole,
        onOpenDesktopTool = onOpenDesktopTool,
        onOpenAppCompanion = onOpenAppCompanion,
        onLaunchHostApp = onLaunchHostApp,
        onDismiss = { onToggleLauncher(false) },
      )
    }
  }
}

@Composable
private fun DesktopShortcutIcon(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  testTag: String,
) {
  Surface(
    modifier = Modifier
      .width(88.dp)
      .clickable(onClick = onClick)
      .testTag(testTag),
    shape = RoundedCornerShape(14.dp),
    color = HorusSlateDeep.copy(alpha = 0.78f),
    border = BorderStroke(1.dp, HorusSlateBorder),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(icon, contentDescription = label, tint = HorusAmber, modifier = Modifier.size(24.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun DesktopAppShortcutIcon(
  app: SandboxAppEntity,
  appIcon: ImageBitmap?,
  showWorkProfileBadge: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    modifier = Modifier
      .width(88.dp)
      .clickable(onClick = onClick)
      .testTag("desktop_app_shortcut_${app.packageName}"),
    shape = RoundedCornerShape(14.dp),
    color = HorusSlateDeep.copy(alpha = 0.78f),
    border = BorderStroke(1.dp, HorusSlateBorder),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      HorusBadgedAppIcon(
        packageName = app.packageName,
        displayName = app.displayName,
        appIcon = appIcon,
        showWorkProfileBadge = showWorkProfileBadge,
        iconSize = 44.dp,
        badgeTestTag = "desktop_shortcut_badge_${app.packageName}",
      )
      Text(
        text = app.displayName,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun HorusInternalTaskbar(
  windows: List<DesktopWindowRecord>,
  launcherOpen: Boolean,
  focusedConsoleScreen: HorusScreen?,
  onToggleLauncher: () -> Unit,
  onTaskbarWindowClick: (DesktopWindowRecord) -> Unit,
  onQuickConsoleClick: (HorusScreen) -> Unit,
  modifier: Modifier = Modifier,
  verifiedWorkProfilePackages: Set<String> = emptySet(),
  appIcons: Map<String, ImageBitmap> = emptyMap(),
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("desktop_internal_taskbar"),
    color = HorusSlateDeep,
    tonalElevation = 6.dp,
  ) {
    Column {
      HorizontalDivider(color = HorusSlateBorder)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // Start / App Launcher button (48dp touch target)
        Surface(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onToggleLauncher)
            .testTag("desktop_launcher_btn"),
          shape = RoundedCornerShape(12.dp),
          color = if (launcherOpen) HorusAmber else HorusSlateElevated,
          border = BorderStroke(1.dp, if (launcherOpen) HorusAmber else HorusSlateBorder),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Apps,
              contentDescription = "Open application launcher",
              tint = if (launcherOpen) HorusObsidian else HorusAmber,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Apps",
              style = MaterialTheme.typography.labelLarge,
              color = if (launcherOpen) HorusObsidian else MaterialTheme.colorScheme.onBackground,
            )
          }
        }

        // Active & minimized window task pills
        Row(
          modifier = Modifier
            .weight(1f)
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          windows.forEach { win ->
            val isMinimized = win.windowState == WindowDisplayState.MINIMIZED
            val dotColor = when {
              win.isFocused -> HorusEmerald
              isMinimized -> HorusCyan.copy(alpha = 0.6f)
              else -> HorusAmber
            }
            Surface(
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable { onTaskbarWindowClick(win) }
                .testTag("taskbar_win_${win.windowId}"),
              shape = RoundedCornerShape(10.dp),
              color = if (win.isFocused) HorusSlateElevated else HorusObsidian.copy(alpha = 0.7f),
              border = BorderStroke(
                1.dp,
                when {
                  win.isFocused -> HorusAmber
                  isMinimized -> HorusSlateBorder.copy(alpha = 0.5f)
                  else -> HorusSlateBorder
                },
              ),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                val isVerifiedWorkApp = win.presentationKind == WindowPresentationKind.WORK_PROFILE_COMPANION &&
                  win.appId in verifiedWorkProfilePackages
                HorusBadgedAppIcon(
                  packageName = win.appId,
                  displayName = win.title,
                  appIcon = appIcons[win.appId],
                  fallbackIcon = resolveWindowIcon(win),
                  showWorkProfileBadge = isVerifiedWorkApp,
                  iconSize = 24.dp,
                  fallbackTint = if (win.isFocused) HorusAmber else dotColor,
                  badgeTestTag = "taskbar_badge_${win.appId}",
                )
                Box(
                  modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, CircleShape),
                )
                Text(
                  text = if (isMinimized) "[${win.title}]" else win.title,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (isMinimized) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.widthIn(max = 110.dp),
                )
              }
            }
          }
        }

        // Pinned quick-dock icons (preserving bottom_nav_* testTags for rapid 1-tap console access)
        val quickConsoles = listOf(
          HorusScreen.INSTALL_CENTER,
          HorusScreen.VIRTUAL_ENVIRONMENT,
          HorusScreen.SECURITY_CENTER,
        )
        quickConsoles.forEach { screen ->
          val active = focusedConsoleScreen == screen
          IconButton(
            onClick = { onQuickConsoleClick(screen) },
            modifier = Modifier.testTag("bottom_nav_${screen.route}"),
          ) {
            Icon(
              imageVector = screen.icon,
              contentDescription = screen.title,
              tint = if (active) HorusAmber else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun WindowBodyRouter(
  window: DesktopWindowRecord,
  state: HorusUiState,
  onOpenConsole: (HorusScreen, Boolean) -> Unit,
  onFocusWindow: (String) -> Unit,
  onMinimizeWindow: (String) -> Unit,
  onRestoreWindow: (String) -> Unit,
  onCloseWindow: (String) -> Unit,
  onAttachExtraWindow: (String) -> Unit,
  onTilePair: () -> Unit,
  onMarkAllNotificationsRead: () -> Unit,
  onClearNotifications: () -> Unit,
  onUpdateDisplayProfile: (Int?, Int?, Float?, DesktopOrientationPreference?, Boolean?, Boolean?) -> Unit,
  onSaveAppDisplayPreference: (AppDisplayPreference) -> Unit,
  onLaunchWorkProfileWindowApp: (String, String) -> Unit,
  onOpenAppCompanion: (SandboxAppEntity, Boolean) -> Unit,
  onImportPackageUri: (Uri) -> Unit,
  onInstallToProfile: (String, String) -> Unit,
  onLaunchSandboxedApp: (String) -> Unit,
  onSecureDeleteApp: (String) -> Unit,
  onToggleClone: (String, Boolean) -> Unit,
  canLaunchWorkProvisioning: Boolean,
  buildWorkProvisioningIntent: () -> Intent,
  onRefreshTelemetry: () -> Unit,
  onToggleVirtualRootMaster: (Boolean) -> Unit,
  onSetVirtualRootRule: (String, String, VirtualRootPolicy) -> Unit,
  onTestVirtualSu: (String, String, String) -> Unit,
  onRunGmsDiagnostics: () -> Unit,
  onSelectVaultZone: (VaultZone) -> Unit,
  onToggleHostFileAccess: (Boolean) -> Unit,
  onRegisterHostTree: (Uri) -> Unit,
  onCopyHostDoc: (Uri) -> Unit,
  onSecureWipeFile: (VaultFileEntry) -> Unit,
  onUpdateAppPolicy: (String, Boolean, String, Boolean) -> Unit,
  onClearSecurityLogs: () -> Unit,
  onLaunchHostApp: (String) -> Unit,
  onCloneHostApp: (String) -> Unit,
  onLaunchWorkProfileApp: (String) -> Unit,
  onReinspectLatest: () -> Unit,
  onToggleRequireSignature: (Boolean) -> Unit,
  onToggleAutoAudit: (Boolean) -> Unit,
  onToggleCrossShare: (Boolean) -> Unit,
  onToggleCryptographicDeletion: (Boolean) -> Unit,
  onCreateBackup: () -> Unit,
  onRestoreBackup: (BackupRecordEntity) -> Unit,
  onExportBackup: (BackupRecordEntity, Uri) -> Unit,
  onDeleteBackup: (BackupRecordEntity) -> Unit,
  onCloneInspectedPackage: (com.example.packageengine.PackageInspectionReport) -> Unit,
  onOpenCloneContainer: (String) -> Unit,
  onBackupClone: (String) -> Unit,
  onClearCloneCache: (String) -> Unit,
) {
  when (window.appId) {
    DesktopToolIds.RUNNING_APPS -> {
      RunningAppsPanelContent(
        desktopState = state.desktopState,
        onFocusWindow = onFocusWindow,
        onMinimizeWindow = onMinimizeWindow,
        onRestoreWindow = onRestoreWindow,
        onCloseWindow = onCloseWindow,
        onAttachExtraWindow = onAttachExtraWindow,
        onTilePair = onTilePair,
      )
    }
    DesktopToolIds.NOTIFICATIONS -> {
      NotificationCenterContent(
        desktopState = state.desktopState,
        onMarkAllRead = onMarkAllNotificationsRead,
        onClearAll = onClearNotifications,
      )
    }
    DesktopToolIds.DESKTOP_SETTINGS -> {
      DesktopSettingsContent(
        state = state,
        onUpdateDisplayProfile = onUpdateDisplayProfile,
        onSaveAppPreference = onSaveAppDisplayPreference,
      )
    }
    else -> {
      val consoleScreen = DesktopToolIds.screenForAppId(window.appId)
      if (consoleScreen != null) {
        when (consoleScreen) {
          HorusScreen.HOME_DASHBOARD -> HomeDashboardScreen(
            state = state,
            onNavigate = { target -> onOpenConsole(target, false) },
          )
          HorusScreen.APPLICATION_MANAGER -> ApplicationManagerScreen(
            state = state,
            onLaunchApp = onLaunchSandboxedApp,
            onInstallToProfile = onInstallToProfile,
            onSecureDelete = onSecureDeleteApp,
            onNavigateInstall = { onOpenConsole(HorusScreen.INSTALL_CENTER, false) },
          )
          HorusScreen.INSTALL_CENTER -> InstallCenterScreen(
            state = state,
            onPickPackageUri = onImportPackageUri,
            onInstallToProfile = onInstallToProfile,
            onReinspectLatest = onReinspectLatest,
            onCloneInspectedPackage = onCloneInspectedPackage,
            onOpenCloneContainer = onOpenCloneContainer,
          )
          HorusScreen.CLONE_MANAGER -> CloneManagerScreen(
            state = state,
            onToggleClone = onToggleClone,
            onLaunchSandboxed = onLaunchSandboxedApp,
            onNavigateEnvironment = { onOpenConsole(HorusScreen.VIRTUAL_ENVIRONMENT, false) },
            onOpenCloneContainer = onOpenCloneContainer,
            onBackupClone = onBackupClone,
            onClearCloneCache = onClearCloneCache,
            onDeleteClone = onSecureDeleteApp,
          )
          HorusScreen.VIRTUAL_ENVIRONMENT -> VirtualEnvironmentScreen(
            state = state,
            canLaunchProvisioning = canLaunchWorkProvisioning,
            buildProvisioningIntent = buildWorkProvisioningIntent,
            onRefresh = onRefreshTelemetry,
          )
          HorusScreen.VIRTUAL_ROOT -> VirtualRootManagerScreen(
            state = state,
            onToggleMaster = onToggleVirtualRootMaster,
            onSetPolicy = onSetVirtualRootRule,
            onTestVirtualSu = onTestVirtualSu,
          )
          HorusScreen.GOOGLE_SERVICES -> GoogleServicesScreen(
            state = state,
            onRunDiagnostics = onRunGmsDiagnostics,
          )
          HorusScreen.FILE_MANAGER -> FileManagerScreen(
            state = state,
            onSelectZone = onSelectVaultZone,
            onToggleHostAccess = onToggleHostFileAccess,
            onRegisterHostTree = onRegisterHostTree,
            onCopyHostDoc = onCopyHostDoc,
            onSecureWipeFile = onSecureWipeFile,
          )
          HorusScreen.SECURITY_CENTER -> SecurityCenterScreen(
            state = state,
            onUpdateAppPolicy = onUpdateAppPolicy,
            onSecureDeleteApp = onSecureDeleteApp,
            onClearLogs = onClearSecurityLogs,
          )
          HorusScreen.HOST_APPLICATIONS -> HostApplicationsScreen(
            state = state,
            onLaunchHostApp = onLaunchHostApp,
            onCloneHostApp = onCloneHostApp,
            onLaunchWorkProfileApp = onLaunchWorkProfileApp,
            canLaunchWorkProvisioning = canLaunchWorkProvisioning,
            buildWorkProvisioningIntent = buildWorkProvisioningIntent,
            onRefreshTelemetry = onRefreshTelemetry,
          )
          HorusScreen.SETTINGS -> SettingsScreen(
            state = state,
            onToggleHostFileAccess = onToggleHostFileAccess,
            onToggleRequireSignature = onToggleRequireSignature,
            onToggleAutoAudit = onToggleAutoAudit,
            onToggleCrossShare = onToggleCrossShare,
            onToggleCryptographicDeletion = onToggleCryptographicDeletion,
          )
          HorusScreen.BACKUP_RESTORE -> BackupRestoreScreen(
            state = state,
            onCreateBackup = onCreateBackup,
            onRestoreBackup = onRestoreBackup,
            onExportBackup = onExportBackup,
            onDeleteBackup = onDeleteBackup,
          )
        }
      } else {
        val targetApp = state.apps.firstOrNull { it.packageName == window.appId }
        val instance = state.desktopState.instances[window.instanceId]
        WorkProfileCompanionContent(
          app = targetApp,
          windowId = window.windowId,
          instance = instance,
          state = state,
          onLaunchInWorkProfile = onLaunchWorkProfileWindowApp,
          onDeployToWorkProfile = onInstallToProfile,
          onOpenNewInstance = { app -> onOpenAppCompanion(app, true) },
          onOpenSecurityCenter = { onOpenConsole(HorusScreen.SECURITY_CENTER, false) },
          canLaunchWorkProvisioning = canLaunchWorkProvisioning,
          buildWorkProvisioningIntent = buildWorkProvisioningIntent,
          onOpenVirtualEnvironment = { onOpenConsole(HorusScreen.VIRTUAL_ENVIRONMENT, false) },
        )
      }
    }
  }
}

private fun resolveWindowIcon(window: DesktopWindowRecord): ImageVector {
  return when (window.appId) {
    DesktopToolIds.RUNNING_APPS -> Icons.Filled.ViewAgenda
    DesktopToolIds.NOTIFICATIONS -> Icons.Filled.Notifications
    DesktopToolIds.DESKTOP_SETTINGS -> Icons.Filled.DisplaySettings
    else -> DesktopToolIds.screenForAppId(window.appId)?.icon ?: when (window.presentationKind) {
      WindowPresentationKind.WORK_PROFILE_COMPANION -> Icons.Filled.Layers
      else -> Icons.Filled.DesktopWindows
    }
  }
}
