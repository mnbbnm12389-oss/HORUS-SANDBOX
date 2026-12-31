package com.example.ui.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.db.SandboxAppEntity
import com.example.core.model.AppDisplayPreference
import com.example.core.model.DesktopOrientationPreference
import com.example.core.model.PreferredWindowMode
import com.example.core.model.SandboxInstallState
import com.example.core.model.SecuritySeverity
import com.example.core.model.WindowDisplayState
import com.example.sandboxprofile.ProfileCapabilityState
import com.example.sandboxprofile.desktop.AppInstanceRecord
import com.example.sandboxprofile.desktop.DesktopWorkspaceState
import com.example.ui.HorusUiState
import com.example.ui.components.HorusBadgedAppIcon
import com.example.ui.components.HorusEmptyState
import com.example.ui.components.HorusNoticeBanner
import com.example.ui.components.HorusPanel
import com.example.ui.components.HorusSectionHeader
import com.example.ui.components.HorusStatusBadge
import com.example.ui.components.HorusTone
import com.example.ui.components.formatTimestamp
import com.example.ui.navigation.HorusScreen
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusObsidian
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateDeep
import com.example.ui.theme.HorusSlateElevated

object DesktopToolIds {
  const val RUNNING_APPS = "horus.tool.running_apps"
  const val NOTIFICATIONS = "horus.tool.notifications"
  const val DESKTOP_SETTINGS = "horus.tool.desktop_settings"
  fun consoleAppId(screen: HorusScreen): String = "horus.console.${screen.route}"
  fun screenForAppId(appId: String): HorusScreen? {
    if (!appId.startsWith("horus.console.")) return null
    val route = appId.removePrefix("horus.console.")
    return HorusScreen.entries.firstOrNull { it.route == route }
  }
}

@Composable
fun ApplicationLauncherOverlay(
  state: HorusUiState,
  onOpenConsole: (HorusScreen, Boolean) -> Unit,
  onOpenDesktopTool: (String, String) -> Unit,
  onOpenAppCompanion: (SandboxAppEntity, Boolean) -> Unit,
  onLaunchHostApp: (String) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("desktop_app_launcher"),
    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
    color = HorusSlateDeep.copy(alpha = 0.98f),
    border = BorderStroke(1.dp, HorusAmber.copy(alpha = 0.45f)),
    tonalElevation = 8.dp,
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("HORUS Application Launcher", style = MaterialTheme.typography.titleLarge, color = HorusAmber)
          Text(
            text = "Open consoles, multi-instance windows, staged APKs & Work Profile apps",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_launcher_btn")) {
          Icon(Icons.Filled.Close, contentDescription = "Close launcher")
        }
      }
      HorizontalDivider(color = HorusSlateBorder)

      LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item {
          Text("Desktop Utilities", style = MaterialTheme.typography.titleMedium, color = HorusAmber)
        }
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
              onClick = {
                onOpenDesktopTool(DesktopToolIds.DESKTOP_SETTINGS, "Desktop Settings")
                onDismiss()
              },
              modifier = Modifier
                .weight(1f)
                .testTag("launcher_open_desktop_settings"),
            ) {
              Icon(Icons.Filled.DisplaySettings, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Display Profile", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
              onClick = {
                onOpenDesktopTool(DesktopToolIds.RUNNING_APPS, "Running Applications")
                onDismiss()
              },
              modifier = Modifier
                .weight(1f)
                .testTag("launcher_open_running_apps"),
            ) {
              Icon(Icons.Filled.ViewAgenda, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Processes (${state.desktopState.instances.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }

        if (state.apps.isNotEmpty()) {
          item {
            Spacer(Modifier.height(4.dp))
            Text("Work Profile & Vault Applications", style = MaterialTheme.typography.titleMedium, color = HorusAmber)
          }
          item {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("launcher_app_grid"),
            ) {
              state.apps.forEach { app ->
                val isVerified = state.isVerifiedInWorkProfile(app.packageName)
                Surface(
                  modifier = Modifier
                    .width(96.dp)
                    .clickable {
                      onOpenAppCompanion(app, false)
                      onDismiss()
                    }
                    .testTag("launcher_grid_tile_${app.packageName}"),
                  shape = RoundedCornerShape(14.dp),
                  color = HorusSlateElevated,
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
                      appIcon = state.appIcons[app.packageName],
                      showWorkProfileBadge = isVerified,
                      iconSize = 44.dp,
                      badgeTestTag = "launcher_app_badge_${app.packageName}",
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
            }
          }
          items(state.apps, key = { "launcher_${it.packageName}" }) { app ->
            val isVerified = state.isVerifiedInWorkProfile(app.packageName)
            HorusPanel {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                HorusBadgedAppIcon(
                  packageName = app.packageName,
                  displayName = app.displayName,
                  appIcon = state.appIcons[app.packageName],
                  showWorkProfileBadge = isVerified,
                  iconSize = 44.dp,
                  badgeTestTag = "launcher_list_badge_${app.packageName}",
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(app.displayName, style = MaterialTheme.typography.titleMedium)
                  Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorusStatusBadge(
                  label = if (isVerified) SandboxInstallState.WORK_PROFILE_INSTALLED.name else app.installState,
                  tone = if (isVerified) HorusTone.EMERALD else HorusTone.AMBER,
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                  onClick = {
                    onOpenAppCompanion(app, false)
                    onDismiss()
                  },
                  modifier = Modifier
                    .weight(1f)
                    .testTag("launcher_open_app_${app.packageName}"),
                ) {
                  Text("Open Window", maxLines = 1)
                }
                OutlinedButton(
                  onClick = {
                    onOpenAppCompanion(app, true)
                    onDismiss()
                  },
                  modifier = Modifier.testTag("launcher_new_instance_${app.packageName}"),
                ) {
                  Icon(Icons.Filled.Add, contentDescription = "New instance", modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("New Inst", maxLines = 1)
                }
              }
            }
          }
        }

        item {
          Spacer(Modifier.height(4.dp))
          Text("Horus Operational Consoles (Multi-Instance Ready)", style = MaterialTheme.typography.titleMedium, color = HorusAmber)
        }
        items(HorusScreen.entries, key = { "launcher_console_${it.route}" }) { screen ->
          HorusPanel(containerColor = HorusSlateElevated) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(screen.icon, contentDescription = screen.title, tint = HorusAmber)
                Column {
                  Text(screen.title, style = MaterialTheme.typography.titleMedium)
                  Text(screen.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              FilledTonalButton(
                onClick = {
                  onOpenConsole(screen, false)
                  onDismiss()
                },
                modifier = Modifier
                  .weight(1f)
                  .testTag("launcher_console_open_${screen.route}"),
              ) {
                Text("Open / Focus", maxLines = 1)
              }
              OutlinedButton(
                onClick = {
                  onOpenConsole(screen, true)
                  onDismiss()
                },
                modifier = Modifier.testTag("launcher_console_new_${screen.route}"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = "New instance", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New Instance", maxLines = 1)
              }
            }
          }
        }

        if (state.hostApps.isNotEmpty()) {
          item {
            Spacer(Modifier.height(4.dp))
            Text("Host Device Apps (Direct Intent)", style = MaterialTheme.typography.titleMedium)
          }
          items(state.hostApps.take(8), key = { "launcher_host_${it.packageName}" }) { hostApp ->
            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  onLaunchHostApp(hostApp.packageName)
                  onDismiss()
                },
              shape = RoundedCornerShape(12.dp),
              color = HorusSlateElevated,
              border = BorderStroke(1.dp, HorusSlateBorder),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                HorusBadgedAppIcon(
                  packageName = hostApp.packageName,
                  displayName = hostApp.label,
                  appIcon = state.appIcons[hostApp.packageName],
                  fallbackIcon = Icons.Filled.Apps,
                  showWorkProfileBadge = false,
                  iconSize = 36.dp,
                  badgeTestTag = "host_launcher_badge_${hostApp.packageName}",
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(hostApp.label, style = MaterialTheme.typography.bodyLarge)
                  Text(hostApp.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Filled.OpenInNew, contentDescription = "Launch ${hostApp.label}", tint = HorusAmber)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun RunningAppsPanelContent(
  desktopState: DesktopWorkspaceState,
  onFocusWindow: (String) -> Unit,
  onMinimizeWindow: (String) -> Unit,
  onRestoreWindow: (String) -> Unit,
  onCloseWindow: (String) -> Unit,
  onAttachExtraWindow: (String) -> Unit,
  onTilePair: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val instances = desktopState.instances.values.sortedByDescending { it.lastFocusedAt }
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("running_apps_panel"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        HorusSectionHeader(
          title = "Running Applications & Windows",
          subtitle = "${instances.size} tracked instance(s) • ${desktopState.windows.size} active window(s)",
          modifier = Modifier.weight(1f),
        )
        OutlinedButton(onClick = onTilePair, enabled = desktopState.visibleWindowsInZOrder.size >= 2) {
          Text("Tile 2")
        }
      }
    }

    item {
      HorusNoticeBanner(
        title = "Process vs Visual Window Separation",
        message = "Minimizing a window pauses visual presentation without killing the underlying instance state. Multiple visual windows attached to one instance share its process/instance ID.",
        tone = HorusTone.CYAN,
      )
    }

    if (instances.isEmpty()) {
      item {
        HorusEmptyState(
          icon = Icons.Filled.DesktopWindows,
          title = "No Running Instances",
          description = "Launch any console or sandbox package from the Application Launcher.",
        )
      }
    } else {
      items(instances, key = { it.instanceId }) { inst ->
        val attachedWindows = desktopState.windows.filter { it.instanceId == inst.instanceId }
        RunningInstanceCard(
          instance = inst,
          attachedWindows = attachedWindows,
          onFocusWindow = onFocusWindow,
          onMinimizeWindow = onMinimizeWindow,
          onRestoreWindow = onRestoreWindow,
          onCloseWindow = onCloseWindow,
          onAttachExtraWindow = { onAttachExtraWindow(inst.instanceId) },
        )
      }
    }
  }
}

@Composable
private fun RunningInstanceCard(
  instance: AppInstanceRecord,
  attachedWindows: List<com.example.sandboxprofile.desktop.DesktopWindowRecord>,
  onFocusWindow: (String) -> Unit,
  onMinimizeWindow: (String) -> Unit,
  onRestoreWindow: (String) -> Unit,
  onCloseWindow: (String) -> Unit,
  onAttachExtraWindow: () -> Unit,
) {
  HorusPanel {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(instance.displayName, style = MaterialTheme.typography.titleMedium)
        Text(
          text = "App: ${instance.appId} • Instance: ${instance.instanceId} (#${instance.instanceNumber})",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      HorusStatusBadge(
        label = instance.lifecycleState.name,
        tone = when (instance.lifecycleState) {
          com.example.core.model.AppLifecycleState.ACTIVE_FOREGROUND -> HorusTone.EMERALD
          com.example.core.model.AppLifecycleState.BACKGROUND_PAUSED -> HorusTone.AMBER
          else -> HorusTone.CRIMSON
        },
      )
    }
    Text(
      text = "Profile: ${instance.profileId} • Process: ${instance.processState.label}",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = instance.statusNote,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (attachedWindows.isNotEmpty()) {
      attachedWindows.forEach { win ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = HorusSlateElevated,
          border = BorderStroke(1.dp, if (win.isFocused) HorusAmber else HorusSlateBorder),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("${win.windowId} (${win.windowState.name})", style = MaterialTheme.typography.labelLarge)
              Text(
                text = "${win.bounds.widthDp.toInt()}x${win.bounds.heightDp.toInt()} dp @ (${win.bounds.xDp.toInt()}, ${win.bounds.yDp.toInt()}) • Z=${win.zOrder}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              if (win.windowState == WindowDisplayState.MINIMIZED) {
                FilledTonalButton(onClick = { onRestoreWindow(win.windowId) }) { Text("Restore") }
              } else {
                FilledTonalButton(onClick = { onFocusWindow(win.windowId) }) { Text("Focus") }
                OutlinedButton(onClick = { onMinimizeWindow(win.windowId) }) { Text("Min") }
              }
              IconButton(onClick = { onCloseWindow(win.windowId) }) {
                Icon(Icons.Filled.Close, contentDescription = "Close ${win.title}")
              }
            }
          }
        }
      }
      OutlinedButton(
        onClick = onAttachExtraWindow,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Attach Secondary Window to ${instance.instanceId}")
      }
    }
  }
}

@Composable
fun NotificationCenterContent(
  desktopState: DesktopWorkspaceState,
  onMarkAllRead: () -> Unit,
  onClearAll: () -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("desktop_notification_center"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        HorusSectionHeader(
          title = "Desktop Notification Center",
          subtitle = "${desktopState.unreadNotificationsCount} unread • ${desktopState.notifications.size} total",
          modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          IconButton(onClick = onMarkAllRead, modifier = Modifier.testTag("notif_mark_read_btn")) {
            Icon(Icons.Filled.DoneAll, contentDescription = "Mark all read")
          }
          IconButton(onClick = onClearAll, modifier = Modifier.testTag("notif_clear_btn")) {
            Icon(Icons.Filled.Close, contentDescription = "Clear notifications")
          }
        }
      }
    }

    if (desktopState.notifications.isEmpty()) {
      item {
        HorusEmptyState(
          icon = Icons.Filled.Notifications,
          title = "Notification Center Clear",
          description = "Workspace lifecycle, Work Profile launches, and package security alerts appear here.",
        )
      }
    } else {
      items(desktopState.notifications, key = { it.id }) { notif ->
        val tone = when (notif.severity) {
          SecuritySeverity.CRITICAL -> HorusTone.CRIMSON
          SecuritySeverity.WARNING -> HorusTone.AMBER
          SecuritySeverity.INFO -> HorusTone.CYAN
        }
        HorusPanel(
          borderColor = if (!notif.isRead) tone.accent.copy(alpha = 0.7f) else HorusSlateBorder,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(notif.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            HorusStatusBadge(label = if (notif.isRead) "READ" else "NEW", tone = tone)
          }
          Text(notif.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(formatTimestamp(notif.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  }
}

@Composable
fun DesktopSettingsContent(
  state: HorusUiState,
  onUpdateDisplayProfile: (Int?, Int?, Float?, DesktopOrientationPreference?, Boolean?, Boolean?) -> Unit,
  onSaveAppPreference: (AppDisplayPreference) -> Unit,
  modifier: Modifier = Modifier,
) {
  val profile = state.displayProfile
  val vp = state.desktopState.viewport
  val widthPresets = listOf(
    "Native" to (0 to 0),
    "Phone 360x640" to (360 to 640),
    "Large 412x780" to (412 to 780),
    "Tablet 760x540" to (760 to 540),
  )
  val densityPresets = listOf(0.85f, 1.0f, 1.15f, 1.3f)

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("desktop_settings_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      HorusSectionHeader(
        title = "Desktop & Virtual Display Profile",
        subtitle = "Active Viewport: ${vp.widthDp.toInt()}x${vp.heightDp.toInt()} dp (${vp.formFactor.label}) • Scale ${profile.densityScale}x",
      )
    }

    item {
      HorusNoticeBanner(
        title = "Virtual Display Profile Boundary",
        message = "Virtual width, height, orientation, and DPI scale govern HORUS's internal workspace and Compose windows. Standard Android apps cannot override DisplayMetrics/Configuration received by external Work Profile APK processes.",
        tone = HorusTone.AMBER,
      )
    }

    item {
      HorusPanel {
        Text("Virtual Workspace Resolution", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(widthPresets) { (label, dims) ->
            val selected = profile.virtualWidthDp == dims.first && profile.virtualHeightDp == dims.second
            FilterChip(
              selected = selected,
              onClick = { onUpdateDisplayProfile(dims.first, dims.second, null, null, null, null) },
              label = { Text(label) },
              modifier = Modifier.testTag("display_preset_${dims.first}_${dims.second}"),
            )
          }
        }

        Spacer(Modifier.height(6.dp))
        Text("Internal Density Scale", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(densityPresets) { scale ->
            FilterChip(
              selected = kotlin.math.abs(profile.densityScale - scale) < 0.02f,
              onClick = { onUpdateDisplayProfile(null, null, scale, null, null, null) },
              label = { Text("${scale}x") },
              modifier = Modifier.testTag("display_scale_$scale"),
            )
          }
        }

        Spacer(Modifier.height(6.dp))
        Text("Workspace Orientation", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(DesktopOrientationPreference.entries) { pref ->
            FilterChip(
              selected = profile.orientationPreference == pref,
              onClick = { onUpdateDisplayProfile(null, null, null, pref, null, null) },
              label = { Text(pref.label) },
              modifier = Modifier.testTag("display_orient_${pref.name}"),
            )
          }
        }
      }
    }

    item {
      HorusPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Auto-Maximize on Compact Phone", style = MaterialTheme.typography.titleMedium)
            Text("Opens new windows maximized on screens narrower than 380 dp.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Switch(
            checked = profile.autoMaximizeOnCompactPhone,
            onCheckedChange = { onUpdateDisplayProfile(null, null, null, null, it, null) },
            modifier = Modifier.testTag("desktop_auto_max_switch"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Show Blueprint Desktop Grid", style = MaterialTheme.typography.titleMedium)
            Text("Renders subtle coordinate matrix behind desktop windows.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Switch(
            checked = profile.showDesktopGrid,
            onCheckedChange = { onUpdateDisplayProfile(null, null, null, null, null, it) },
            modifier = Modifier.testTag("desktop_grid_switch"),
          )
        }
      }
    }

    if (state.apps.isNotEmpty()) {
      item {
        HorusSectionHeader(
          title = "Per-Application Window Preferences",
          subtitle = "Saved per package ID in DataStore",
        )
      }
      items(state.apps, key = { "app_disp_${it.packageName}" }) { app ->
        val currentPref = profile.perAppPreferences[app.packageName]
          ?: AppDisplayPreference(appId = app.packageName)
        HorusPanel {
          Text("${app.displayName} (${app.packageName})", style = MaterialTheme.typography.titleMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PreferredWindowMode.entries) { mode ->
              FilterChip(
                selected = currentPref.preferredMode == mode,
                onClick = { onSaveAppPreference(currentPref.copy(preferredMode = mode)) },
                label = { Text(mode.label) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun WorkProfileCompanionContent(
  app: SandboxAppEntity?,
  windowId: String,
  instance: AppInstanceRecord?,
  state: HorusUiState,
  onLaunchInWorkProfile: (String, String) -> Unit,
  onDeployToWorkProfile: (String, String) -> Unit,
  onOpenNewInstance: (SandboxAppEntity) -> Unit,
  onOpenSecurityCenter: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val profileActive = state.workProfileStatus?.capabilityState == ProfileCapabilityState.PROFILE_OWNER_ACTIVE
  val freeformSupported = state.desktopState.nativeFreeformSupported

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("work_profile_companion_${app?.packageName ?: windowId}"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      HorusPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val isVerifiedCompanion = app != null && state.isVerifiedInWorkProfile(app.packageName)
          if (app != null) {
            HorusBadgedAppIcon(
              packageName = app.packageName,
              displayName = app.displayName,
              appIcon = state.appIcons[app.packageName],
              showWorkProfileBadge = isVerifiedCompanion,
              iconSize = 44.dp,
              badgeTestTag = "companion_app_badge_${app.packageName}",
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(app?.displayName ?: "Sandboxed Package", style = MaterialTheme.typography.titleLarge)
            Text(app?.packageName ?: "Unknown package", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          HorusStatusBadge(
            label = if (isVerifiedCompanion) SandboxInstallState.WORK_PROFILE_INSTALLED.name else (app?.installState ?: "STAGED"),
            tone = if (isVerifiedCompanion) HorusTone.EMERALD else HorusTone.AMBER,
          )
        }
        Text(
          text = "Window: $windowId • Instance: ${instance?.instanceId ?: "-"} (#${instance?.instanceNumber ?: 1})\n" +
            "Profile: ${instance?.profileId ?: "WORK_PROFILE"} • Lifecycle: ${instance?.lifecycleState?.name ?: "ACTIVE_FOREGROUND"}\n" +
            "Process: ${instance?.processState?.label ?: "Work Profile Companion"}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    item {
      HorusNoticeBanner(
        title = if (freeformSupported) "Work Profile Companion (Freeform Launch Supported)" else "Work Profile Companion Presentation",
        message = if (freeformSupported) {
          "This device advertises FEATURE_FREEFORM_WINDOW_MANAGEMENT. Launching sends window bounds via ActivityOptions.setLaunchBounds() without weakening Work Profile isolation."
        } else {
          "Android prohibits ordinary apps from embedding external Work Profile Activities directly inside Compose views (TaskView requires privileged system permissions). Launching opens the isolated Work Profile task via LauncherApps while preserving desktop tracking."
        },
        tone = if (profileActive) HorusTone.CYAN else HorusTone.AMBER,
      )
    }

    if (app != null) {
      val isVerifiedCompanion = state.isVerifiedInWorkProfile(app.packageName)
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (isVerifiedCompanion) {
            Button(
              onClick = { onLaunchInWorkProfile(app.packageName, windowId) },
              colors = ButtonDefaults.buttonColors(containerColor = HorusAmber, contentColor = HorusObsidian),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("companion_launch_work_profile_${app.packageName}"),
            ) {
              Icon(Icons.Filled.Launch, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Launch Inside Managed Work Profile")
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
              onClick = { onDeployToWorkProfile(app.packageName, app.vaultPath) },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Deploy Profile", maxLines = 1)
            }
            OutlinedButton(
              onClick = { onOpenNewInstance(app) },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("New Tracker", maxLines = 1)
            }
          }
          OutlinedButton(
            onClick = onOpenSecurityCenter,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Inspect Security Policy")
          }
        }
      }
    }
  }
}
