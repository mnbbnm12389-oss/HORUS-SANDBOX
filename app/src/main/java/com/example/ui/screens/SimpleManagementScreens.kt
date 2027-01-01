package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.db.SandboxAppEntity
import com.example.core.model.InspectionVerdict
import com.example.core.model.SandboxInstallState
import com.example.packageengine.PackageInspectionReport
import com.example.ui.HorusUiState
import com.example.ui.components.HorusBadgedAppIcon
import com.example.ui.components.HorusConfirmDialog
import com.example.ui.components.HorusEmptyState
import com.example.ui.components.HorusGlassPanel
import com.example.ui.components.HorusNoticeBanner
import com.example.ui.components.HorusStatusBadge
import com.example.ui.components.HorusTone
import com.example.ui.components.formatBytes
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusCrimson
import com.example.ui.theme.HorusCyan
import com.example.ui.theme.HorusEmerald
import com.example.ui.theme.HorusObsidian
import com.example.ui.theme.HorusSlateDeep

enum class SimpleAppsTab(val labelResId: Int) {
  INSTALLED(R.string.apps_tab_installed),
  IMPORTED(R.string.apps_tab_imported),
  HISTORY(R.string.apps_tab_history),
}

@Composable
fun SimpleAppsScreen(
  state: HorusUiState,
  onOpenApp: (String) -> Unit,
  onInstallVaultApp: (String, String) -> Unit,
  onSecureDeleteApp: (String) -> Unit,
  onOpenInstallCenter: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by rememberSaveable { mutableStateOf(SimpleAppsTab.INSTALLED) }
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var pendingDeleteApp by remember { mutableStateOf<SandboxAppEntity?>(null) }

  val installedApps = remember(state.apps, searchQuery) {
    state.apps
      .filter { it.installState == SandboxInstallState.WORK_PROFILE_INSTALLED.name || it.installState == SandboxInstallState.INSPECTED.name }
      .filter {
        searchQuery.isBlank() ||
          it.displayName.contains(searchQuery, ignoreCase = true) ||
          it.packageName.contains(searchQuery, ignoreCase = true)
      }
  }

  val importedApps = remember(state.apps, searchQuery) {
    state.apps
      .filter {
        searchQuery.isBlank() ||
          it.displayName.contains(searchQuery, ignoreCase = true) ||
          it.packageName.contains(searchQuery, ignoreCase = true)
      }
  }

  pendingDeleteApp?.let { target ->
    HorusConfirmDialog(
      title = stringResource(R.string.btn_uninstall),
      message = "هل تريد حذف الحزمة «${target.displayName}» نهائيًا من الخزنة؟",
      confirmLabel = "حذف",
      isDestructive = true,
      onConfirm = {
        onSecureDeleteApp(target.packageName)
        pendingDeleteApp = null
      },
      onDismiss = { pendingDeleteApp = null },
    )
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .testTag("simple_apps_screen"),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.apps_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = stringResource(R.string.apps_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = HorusCyan,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Button(
          onClick = onOpenInstallCenter,
          colors = ButtonDefaults.buttonColors(containerColor = HorusAmber, contentColor = HorusObsidian),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.testTag("simple_apps_install_btn"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(stringResource(R.string.home_action_install), maxLines = 1)
        }
      }

      TabRow(
        selectedTabIndex = selectedTab.ordinal,
        containerColor = HorusSlateDeep.copy(alpha = 0.88f),
        contentColor = HorusAmber,
        modifier = Modifier.fillMaxWidth(),
      ) {
        SimpleAppsTab.entries.forEach { tab ->
          val count = when (tab) {
            SimpleAppsTab.INSTALLED -> installedApps.size
            SimpleAppsTab.IMPORTED -> importedApps.size
            SimpleAppsTab.HISTORY -> state.securityEvents.size
          }
          Tab(
            selected = selectedTab == tab,
            onClick = { selectedTab = tab },
            text = {
              Text(
                text = "${stringResource(tab.labelResId)} ($count)",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
              )
            },
          )
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text(stringResource(R.string.apps_search_hint)) },
          singleLine = true,
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Filled.Clear, contentDescription = null)
              }
            }
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("simple_apps_search_input"),
        )
      }

      when (selectedTab) {
        SimpleAppsTab.INSTALLED -> {
          SimpleAppsList(
            apps = installedApps,
            state = state,
            onPrimaryAction = { onOpenApp(it) },
            actionLabelRes = R.string.btn_open,
            onDelete = { pendingDeleteApp = it },
          )
        }
        SimpleAppsTab.IMPORTED -> {
          SimpleAppsList(
            apps = importedApps,
            state = state,
            onPrimaryAction = { onInstallVaultApp(it, importedApps.firstOrNull { a -> a.packageName == it }?.vaultPath ?: "") },
            actionLabelRes = R.string.btn_install,
            onDelete = { pendingDeleteApp = it },
          )
        }
        SimpleAppsTab.HISTORY -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(state.securityEvents.take(30), key = { it.id }) { event ->
              HorusGlassPanel {
                Text(event.title, style = MaterialTheme.typography.titleSmall)
                Text(event.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SimpleAppsList(
  apps: List<SandboxAppEntity>,
  state: HorusUiState,
  onPrimaryAction: (String) -> Unit,
  actionLabelRes: Int,
  onDelete: (SandboxAppEntity) -> Unit,
) {
  if (apps.isEmpty()) {
    Box(modifier = Modifier.padding(16.dp)) {
      HorusEmptyState(
        icon = Icons.Filled.Apps,
        title = "لا توجد تطبيقات هنا",
        description = "اضغط على «تثبيت تطبيق جديد» لاختيار وتثبيت ملف APK.",
      )
    }
    return
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(apps, key = { it.packageName }) { app ->
      HorusGlassPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          HorusBadgedAppIcon(
            packageName = app.packageName,
            displayName = app.displayName,
            appIcon = state.appIcons[app.packageName],
            showWorkProfileBadge = false,
            iconSize = 46.dp,
          )
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Text(
              text = app.displayName,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${app.packageName} • v${app.versionName} • ${formatBytes(app.sizeBytes)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            HorusStatusBadge(
              label = app.packageFormat,
              tone = HorusTone.CYAN,
            )
          }

          Button(
            onClick = { onPrimaryAction(app.packageName) },
            colors = ButtonDefaults.buttonColors(containerColor = HorusEmerald, contentColor = HorusObsidian),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
          ) {
            Icon(Icons.Filled.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(actionLabelRes), maxLines = 1)
          }

          IconButton(onClick = { onDelete(app) }) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = HorusCrimson)
          }
        }
      }
    }
  }
}

@Composable
fun SimpleInstallScreen(
  state: HorusUiState,
  onPickPackageUri: (Uri) -> Unit,
  onInstallPackage: (String, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val picker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      onPickPackageUri(uri)
    }
  }

  val report = state.latestInspection
  var showConfirm by remember { mutableStateOf(false) }

  if (showConfirm && report != null) {
    HorusConfirmDialog(
      title = stringResource(R.string.install_confirm_title),
      message = stringResource(R.string.install_confirm_msg) + "\n\n«${report.displayName}» (${report.packageName})",
      confirmLabel = stringResource(R.string.btn_install),
      onConfirm = {
        showConfirm = false
        onInstallPackage(report.packageName, report.stagedVaultPath)
      },
      onDismiss = { showConfirm = false },
    )
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .testTag("simple_install_screen"),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(stringResource(R.string.install_title), style = MaterialTheme.typography.headlineSmall)
          Text(stringResource(R.string.install_subtitle), style = MaterialTheme.typography.bodyMedium, color = HorusCyan)
        }
      }

      item {
        HorusGlassPanel {
          Button(
            onClick = {
              picker.launch(arrayOf("application/vnd.android.package-archive", "application/zip", "*/*"))
            },
            enabled = !state.isInspecting,
            colors = ButtonDefaults.buttonColors(containerColor = HorusAmber, contentColor = HorusObsidian),
            modifier = Modifier.fillMaxWidth(),
          ) {
            if (state.isInspecting) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = HorusObsidian)
              Spacer(Modifier.width(8.dp))
              Text("جاري فحص الحزمة…")
            } else {
              Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(stringResource(R.string.install_pick_btn))
            }
          }
        }
      }

      if (report == null) {
        item {
          HorusEmptyState(
            icon = Icons.Filled.VerifiedUser,
            title = "جاهز لاختيار الحزمة",
            description = "اختر ملف APK أو حزمة Split APK لفحصها وتثبيتها مباشرة عبر نظام Android.",
          )
        }
      } else {
        item {
          HorusGlassPanel {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(report.displayName, style = MaterialTheme.typography.titleLarge)
                Text(
                  text = "${report.packageName} • v${report.versionName} • ${formatBytes(report.sizeBytes)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              HorusStatusBadge(
                label = report.format.label,
                tone = HorusTone.EMERALD,
              )
            }

            Spacer(Modifier.height(10.dp))
            HorusNoticeBanner(
              title = stringResource(R.string.install_verdict_valid),
              message = "الحزمة متوافقة مع معمارية الجهاز وجاهزة للتثبيت النظامي عبر PackageInstaller.",
              tone = HorusTone.EMERALD,
            )

            Spacer(Modifier.height(10.dp))
            Button(
              onClick = { showConfirm = true },
              colors = ButtonDefaults.buttonColors(containerColor = HorusEmerald, contentColor = HorusObsidian),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(stringResource(R.string.btn_install))
            }
          }
        }
      }
    }
  }
}

@Composable
fun SimpleSettingsScreen(
  currentLanguage: String,
  onSelectLanguage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("simple_settings_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
        Text("تغيير لغة التطبيق وإعدادات العرض العامة", style = MaterialTheme.typography.bodyMedium, color = HorusCyan)
      }
    }

    item {
      HorusGlassPanel {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Filled.Language, contentDescription = null, tint = HorusAmber)
          Text(stringResource(R.string.settings_lang_label), style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(12.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { onSelectLanguage("ar") },
            colors = ButtonDefaults.buttonColors(
              containerColor = if (currentLanguage == "ar") HorusAmber else HorusObsidian,
              contentColor = if (currentLanguage == "ar") HorusObsidian else Color.White,
            ),
            modifier = Modifier.weight(1f),
          ) {
            Text(stringResource(R.string.settings_lang_arabic))
          }
          Button(
            onClick = { onSelectLanguage("en") },
            colors = ButtonDefaults.buttonColors(
              containerColor = if (currentLanguage == "en") HorusAmber else HorusObsidian,
              contentColor = if (currentLanguage == "en") HorusObsidian else Color.White,
            ),
            modifier = Modifier.weight(1f),
          ) {
            Text(stringResource(R.string.settings_lang_english))
          }
        }
      }
    }

    item {
      HorusGlassPanel {
        Text(stringResource(R.string.settings_about), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_about_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
}
