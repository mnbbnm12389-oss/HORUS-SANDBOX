package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Home

enum class HorusMainTab(
  val route: String,
  val label: String,
  val icon: ImageVector,
) {
  HOME("tab_home", "الرئيسية", Icons.Filled.Home),
  APPS("tab_apps", "التطبيقات", Icons.Filled.Apps),
  DESKTOP("tab_desktop", "سطح المكتب", Icons.Filled.DesktopWindows),
  TOOLS("tab_tools", "الأدوات", Icons.Filled.Build),
}

enum class HorusScreen(
  val route: String,
  val title: String,
  val shortLabel: String,
  val subtitle: String,
  val icon: ImageVector,
) {
  HOME_DASHBOARD(
    route = "home_dashboard",
    title = "Command Center",
    shortLabel = "Command",
    subtitle = "Isolation posture & vault overview",
    icon = Icons.Filled.Dashboard,
  ),
  APPLICATION_MANAGER(
    route = "application_manager",
    title = "Application Manager",
    shortLabel = "Apps",
    subtitle = "Vault & Work Profile inventory",
    icon = Icons.Filled.Apps,
  ),
  INSTALL_CENTER(
    route = "install_center",
    title = "Install Center",
    shortLabel = "Install",
    subtitle = "Import APK, APKS, APKM & XAPK",
    icon = Icons.Filled.InstallMobile,
  ),
  CLONE_MANAGER(
    route = "clone_manager",
    title = "Clone Manager",
    shortLabel = "Clones",
    subtitle = "Secondary Work Profile instances",
    icon = Icons.Filled.ContentCopy,
  ),
  VIRTUAL_ENVIRONMENT(
    route = "virtual_environment",
    title = "Virtual Environment",
    shortLabel = "Sandbox",
    subtitle = "Managed Work Profile & boundaries",
    icon = Icons.Filled.Layers,
  ),
  VIRTUAL_ROOT(
    route = "virtual_root",
    title = "Virtual Root Manager",
    shortLabel = "V-Root",
    subtitle = "Local Virtual SU policy & logs",
    icon = Icons.Filled.AdminPanelSettings,
  ),
  GOOGLE_SERVICES(
    route = "google_services",
    title = "Google Services",
    shortLabel = "GMS",
    subtitle = "Live GMS & Play Services diagnostics",
    icon = Icons.Filled.VerifiedUser,
  ),
  FILE_MANAGER(
    route = "file_manager",
    title = "File Manager",
    shortLabel = "Files",
    subtitle = "HORUS_SANDBOX vault & SAF gate",
    icon = Icons.Filled.Folder,
  ),
  SECURITY_CENTER(
    route = "security_center",
    title = "Security Center",
    shortLabel = "Security",
    subtitle = "Audits, policies & secure shred",
    icon = Icons.Filled.Security,
  ),
  HOST_APPLICATIONS(
    route = "host_applications",
    title = "Host Applications",
    shortLabel = "Host",
    subtitle = "Direct launch without cloning",
    icon = Icons.Filled.Launch,
  ),
  SETTINGS(
    route = "settings",
    title = "Settings",
    shortLabel = "Settings",
    subtitle = "Host gate & security defaults",
    icon = Icons.Filled.Settings,
  ),
  BACKUP_RESTORE(
    route = "backup_restore",
    title = "Backup & Restore",
    shortLabel = "Backup",
    subtitle = "SHA-256 verified vault snapshots",
    icon = Icons.Filled.Backup,
  ),
  ;

  companion object {
    val primaryNavTabs = listOf(
      HOME_DASHBOARD,
      INSTALL_CENTER,
      VIRTUAL_ENVIRONMENT,
      SECURITY_CENTER,
    )

    fun fromRoute(route: String?): HorusScreen {
      return entries.firstOrNull { it.route == route } ?: HOME_DASHBOARD
    }
  }
}
