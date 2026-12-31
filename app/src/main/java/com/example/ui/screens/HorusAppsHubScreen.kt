package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.db.SandboxAppEntity
import com.example.core.model.CloneWorkflowStage
import com.example.core.model.SandboxInstallState
import com.example.sandboxprofile.CloneInstallState
import com.example.sandboxprofile.ProfileCapabilityState
import com.example.ui.HorusUiState
import com.example.ui.components.HorusBadgedAppIcon
import com.example.ui.components.HorusConfirmDialog
import com.example.ui.components.HorusEmptyState
import com.example.ui.components.HorusGlassPanel
import com.example.ui.components.HorusStatusBadge
import com.example.ui.components.HorusTone
import com.example.ui.components.formatBytes
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusCrimson
import com.example.ui.theme.HorusCyan
import com.example.ui.theme.HorusEmerald
import com.example.ui.theme.HorusObsidian
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateDeep

enum class AppsHubTab(val label: String) {
  INSTALLED("مثبتة في HORUS"),
  HOST("تطبيقات الهاتف"),
  VAULT("في Vault"),
}

@Composable
fun HorusAppsHubScreen(
  state: HorusUiState,
  initialTab: AppsHubTab = AppsHubTab.HOST,
  onCloneHostApp: (String) -> Unit,
  onLaunchWorkProfileApp: (String) -> Unit,
  onInstallFromVault: (String, String) -> Unit,
  onSecureDeleteApp: (String) -> Unit,
  onOpenInstallCenter: () -> Unit,
  onOpenCloneContainer: (String) -> Unit = {},
  canLaunchWorkProvisioning: Boolean = false,
  buildWorkProvisioningIntent: () -> Intent? = { null },
  onRefreshTelemetry: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var selectedTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var showSystemApps by rememberSaveable { mutableStateOf(false) }
  var pendingDeleteApp by remember { mutableStateOf<SandboxAppEntity?>(null) }

  val provisionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
  ) {
    onRefreshTelemetry()
  }

  val wpStatus = state.workProfileStatus
  val isProfileReady = wpStatus?.capabilityState == ProfileCapabilityState.PROFILE_OWNER_ACTIVE &&
    wpStatus.isRunningInsideManagedProfile

  val stagedClonePackages = remember(state.cloneSummaries) {
    state.cloneSummaries
      .filter {
        it.value.environmentCreated &&
          (it.value.stage == CloneWorkflowStage.READY || it.value.stage == CloneWorkflowStage.STAGED_ONLY)
      }
      .keys
  }

  val installedApps = remember(state.apps, state.verifiedWorkProfilePackages, stagedClonePackages, searchQuery) {
    state.apps
      .filter { it.packageName in state.verifiedWorkProfilePackages || it.packageName in stagedClonePackages }
      .filter {
        searchQuery.isBlank() ||
          it.displayName.contains(searchQuery, ignoreCase = true) ||
          it.packageName.contains(searchQuery, ignoreCase = true)
      }
  }

  val vaultApps = remember(state.apps, state.verifiedWorkProfilePackages, stagedClonePackages, searchQuery) {
    state.apps
      .filter { it.packageName !in state.verifiedWorkProfilePackages && it.packageName !in stagedClonePackages }
      .filter {
        searchQuery.isBlank() ||
          it.displayName.contains(searchQuery, ignoreCase = true) ||
          it.packageName.contains(searchQuery, ignoreCase = true)
      }
  }

  val filteredHostApps = remember(state.hostApps, searchQuery, showSystemApps) {
    state.hostApps
      .filter { showSystemApps || !it.isSystemApp }
      .filter {
        searchQuery.isBlank() ||
          it.label.contains(searchQuery, ignoreCase = true) ||
          it.packageName.contains(searchQuery, ignoreCase = true)
      }
  }

  pendingDeleteApp?.let { target ->
    HorusConfirmDialog(
      title = "حذف التطبيق من الخزنة",
      message = "هل تريد حذف «${target.displayName}» ومفاتيحه من HORUS Vault نهائيًا؟ لن يتأثر التطبيق المثبت على الهاتف.",
      confirmLabel = "حذف نهائي",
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
      .testTag("horus_apps_hub_screen"),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp),
    ) {
      // Compact Header + Add APK shortcut
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "التطبيقات",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = if (isProfileReady) {
              "Work Profile مفعّل لتشغيل التطبيقات المستنسخة فعليًا"
            } else {
              "تجهيز حزم وتخزين معزول • التشغيل الفعلي يتطلب Work Profile"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (isProfileReady) HorusEmerald else HorusAmber,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Button(
          onClick = onOpenInstallCenter,
          colors = ButtonDefaults.buttonColors(containerColor = HorusAmber, contentColor = HorusObsidian),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.testTag("apps_hub_add_apk_btn"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("فحص APK", maxLines = 1)
        }
      }

      // Clean 3-tab selector
      TabRow(
        selectedTabIndex = selectedTab.ordinal,
        containerColor = HorusSlateDeep.copy(alpha = 0.88f),
        contentColor = HorusAmber,
        modifier = Modifier.fillMaxWidth(),
      ) {
        AppsHubTab.entries.forEach { tab ->
          val count = when (tab) {
            AppsHubTab.INSTALLED -> installedApps.size
            AppsHubTab.HOST -> filteredHostApps.size
            AppsHubTab.VAULT -> vaultApps.size
          }
          Tab(
            selected = selectedTab == tab,
            onClick = { selectedTab = tab },
            text = {
              Text(
                text = "${tab.label} ($count)",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
              )
            },
            modifier = Modifier.testTag("apps_tab_${tab.name}"),
          )
        }
      }

      // Search & lightweight filter row
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("ابحث بالاسم أو الحزمة…") },
          singleLine = true,
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Filled.Clear, contentDescription = "مسح البحث")
              }
            }
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .weight(1f)
            .testTag("apps_hub_search_input"),
        )
        if (selectedTab == AppsHubTab.HOST) {
          FilterChip(
            selected = showSystemApps,
            onClick = { showSystemApps = !showSystemApps },
            label = { Text("النظام") },
            modifier = Modifier.testTag("apps_hub_system_filter"),
          )
        }
      }

      // Animated Tab Content
      AnimatedContent(
        targetState = selectedTab,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "apps_hub_tab_transition",
        modifier = Modifier.weight(1f),
      ) { tab ->
        when (tab) {
          AppsHubTab.HOST -> {
            HostAppsSimpleList(
              apps = filteredHostApps,
              state = state,
              onCloneHostApp = onCloneHostApp,
              onLaunchWorkProfileApp = onLaunchWorkProfileApp,
              onOpenCloneContainer = onOpenCloneContainer,
            )
          }
          AppsHubTab.INSTALLED -> {
            InstalledAppsSimpleList(
              apps = installedApps,
              state = state,
              onLaunchWorkProfileApp = onLaunchWorkProfileApp,
              onOpenCloneContainer = onOpenCloneContainer,
            )
          }
          AppsHubTab.VAULT -> {
            VaultAppsSimpleList(
              apps = vaultApps,
              state = state,
              isProfileReady = isProfileReady,
              onInstallFromVault = onInstallFromVault,
              onDeleteRequest = { pendingDeleteApp = it },
              onOpenInstallCenter = onOpenInstallCenter,
              onOpenCloneContainer = onOpenCloneContainer,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HostAppsSimpleList(
  apps: List<com.example.sandboxprofile.HostAppInfo>,
  state: HorusUiState,
  onCloneHostApp: (String) -> Unit,
  onLaunchWorkProfileApp: (String) -> Unit,
  onOpenCloneContainer: (String) -> Unit,
) {
  if (apps.isEmpty()) {
    Box(modifier = Modifier.padding(16.dp)) {
      HorusEmptyState(
        icon = Icons.Filled.Apps,
        title = "لا توجد تطبيقات مطابقة",
        description = "جرّب تعديل البحث أو تفعيل تصفية «النظام» لعرض تطبيقات الهاتف.",
      )
    }
    return
  }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("apps_hub_host_list"),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(apps, key = { "host_${it.packageName}" }) { app ->
      val isVerified = state.isVerifiedInWorkProfile(app.packageName)
      val isStagedOnly = state.isCloneEnvironmentReady(app.packageName) && !isVerified
      val progress = state.cloneProgress[app.packageName]
      val cloneState = state.cloneStates[app.packageName] ?: CloneInstallState.Idle
      val isProcessing = app.packageName in state.inFlightPackageOps ||
        cloneState is CloneInstallState.Extracting ||
        cloneState is CloneInstallState.Installing ||
        (progress != null && progress.stage in setOf(
          CloneWorkflowStage.PREPARING,
          CloneWorkflowStage.EXTRACTING,
          CloneWorkflowStage.INSTALLING,
          CloneWorkflowStage.CONFIGURING,
          CloneWorkflowStage.VERIFYING,
        ))
      val hasFailed = progress?.stage == CloneWorkflowStage.FAILED || cloneState is CloneInstallState.Failed
      val failureMsg = when {
        progress?.stage == CloneWorkflowStage.FAILED -> progress.message
        cloneState is CloneInstallState.Failed -> cloneState.reason
        else -> null
      }

      HorusGlassPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          HorusBadgedAppIcon(
            packageName = app.packageName,
            displayName = app.label,
            appIcon = state.appIcons[app.packageName],
            fallbackIcon = Icons.Filled.Apps,
            showWorkProfileBadge = isVerified,
            iconSize = 46.dp,
            badgeTestTag = "apps_hub_badge_${app.packageName}",
          )
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Text(
              text = app.label,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            when {
              isVerified -> HorusStatusBadge(label = "جاهز للتشغيل (Work Profile)", tone = HorusTone.EMERALD)
              isStagedOnly -> HorusStatusBadge(
                label = "مهيّأ تخزينيًا فقط",
                tone = HorusTone.AMBER,
                modifier = Modifier.testTag("apps_hub_staged_badge_${app.packageName}"),
              )
              isProcessing && progress != null -> HorusStatusBadge(label = progress.stage.labelAr, tone = HorusTone.AMBER)
              cloneState is CloneInstallState.Extracting -> HorusStatusBadge(label = "جاري الاستخراج…", tone = HorusTone.CYAN)
              cloneState is CloneInstallState.Installing -> HorusStatusBadge(label = "جاري التثبيت…", tone = HorusTone.AMBER)
              hasFailed -> HorusStatusBadge(label = "فشل الاستنساخ", tone = HorusTone.CRIMSON)
              else -> Text(
                text = if (app.isSystemApp) "تطبيق نظام" else "تطبيق هاتف",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          when {
            isVerified -> {
              Button(
                onClick = { onLaunchWorkProfileApp(app.packageName) },
                colors = ButtonDefaults.buttonColors(containerColor = HorusEmerald, contentColor = HorusObsidian),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.testTag("apps_hub_launch_${app.packageName}"),
              ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("تشغيل", maxLines = 1)
              }
            }
            isStagedOnly -> {
              OutlinedButton(
                onClick = { onOpenCloneContainer(app.packageName) },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.testTag("apps_hub_diagnostics_${app.packageName}"),
              ) {
                Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("التشخيص", maxLines = 1)
              }
            }
            isProcessing -> {
              CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp, color = HorusAmber)
            }
            else -> {
              Button(
                onClick = { onCloneHostApp(app.packageName) },
                colors = ButtonDefaults.buttonColors(
                  containerColor = if (hasFailed) HorusAmber else HorusCyan,
                  contentColor = HorusObsidian,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.testTag("apps_hub_add_${app.packageName}"),
              ) {
                Icon(
                  if (hasFailed) Icons.Filled.Refresh else Icons.Filled.Add,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (hasFailed) "إعادة" else "تجهيز", maxLines = 1)
              }
            }
          }
        }

        if (isStagedOnly) {
          Text(
            text = "تم استخراج الملفات وتهيئة المجلدات فقط. لا يوجد محرك تشغيل فعلي متاح بدون Work Profile أو محرك NDK.",
            style = MaterialTheme.typography.bodySmall,
            color = HorusAmber,
          )
        } else if (!failureMsg.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = HorusCrimson.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, HorusCrimson.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = failureMsg,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
          }
        } else if (isProcessing && progress != null && progress.message.isNotBlank()) {
          Text(
            text = progress.message,
            style = MaterialTheme.typography.bodySmall,
            color = HorusAmber,
          )
        }
      }
    }
    item { Spacer(Modifier.height(10.dp)) }
  }
}

@Composable
private fun InstalledAppsSimpleList(
  apps: List<SandboxAppEntity>,
  state: HorusUiState,
  onLaunchWorkProfileApp: (String) -> Unit,
  onOpenCloneContainer: (String) -> Unit,
) {
  if (apps.isEmpty()) {
    Box(modifier = Modifier.padding(16.dp)) {
      HorusEmptyState(
        icon = Icons.Filled.VerifiedUser,
        title = "لا توجد تطبيقات مستنسخة داخل HORUS",
        description = "انتقل إلى تبويب «تطبيقات الهاتف» واضغط «نسخ» أو اضغط «فحص APK» لإنشاء بيئة معزولة.",
      )
    }
    return
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(apps, key = { "inst_${it.packageName}" }) { app ->
      val isWpVerified = state.isVerifiedInWorkProfile(app.packageName)
      val summary = state.cloneSummaries[app.packageName]
      HorusGlassPanel(
        borderColor = if (isWpVerified) HorusEmerald.copy(alpha = 0.4f) else HorusAmber.copy(alpha = 0.35f),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          HorusBadgedAppIcon(
            packageName = app.packageName,
            displayName = app.displayName,
            appIcon = state.appIcons[app.packageName],
            showWorkProfileBadge = isWpVerified,
            iconSize = 48.dp,
            badgeTestTag = "apps_installed_badge_${app.packageName}",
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
            HorusStatusBadge(
              label = if (isWpVerified) "جاهز للتشغيل (Work Profile)" else "مهيّأ تخزينيًا فقط",
              tone = if (isWpVerified) HorusTone.EMERALD else HorusTone.AMBER,
            )
            if (summary != null) {
              Text(
                text = "APK: ${summary.apkCount} • OBB: ${summary.obbCount} • ${formatBytes(summary.totalBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          if (isWpVerified) {
            Button(
              onClick = { onLaunchWorkProfileApp(app.packageName) },
              colors = ButtonDefaults.buttonColors(containerColor = HorusEmerald, contentColor = HorusObsidian),
              modifier = Modifier.testTag("apps_installed_launch_${app.packageName}"),
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("تشغيل", maxLines = 1)
            }
          } else {
            OutlinedButton(
              onClick = { onOpenCloneContainer(app.packageName) },
              modifier = Modifier.testTag("apps_installed_diagnostics_${app.packageName}"),
            ) {
              Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("التشخيص", maxLines = 1)
            }
          }
        }
        if (!isWpVerified) {
          Text(
            text = "التشغيل الفعلي لواجهة التطبيق يتطلب تثبيته داخل Work Profile أو محرك NDK افتراضي.",
            style = MaterialTheme.typography.bodySmall,
            color = HorusAmber,
          )
        }
      }
    }
    item { Spacer(Modifier.height(10.dp)) }
  }
}

@Composable
private fun VaultAppsSimpleList(
  apps: List<SandboxAppEntity>,
  state: HorusUiState,
  isProfileReady: Boolean,
  onInstallFromVault: (String, String) -> Unit,
  onDeleteRequest: (SandboxAppEntity) -> Unit,
  onOpenInstallCenter: () -> Unit,
  onOpenCloneContainer: (String) -> Unit,
) {
  if (apps.isEmpty()) {
    Box(modifier = Modifier.padding(16.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorusEmptyState(
          icon = Icons.Filled.Inventory2,
          title = "خزنة Vault فارغة",
          description = "عندما تفحص ملف APK أو حزمة Split APK ستظهر هنا جاهزة للاستنساخ أو التثبيت الاختياري.",
        )
        Button(
          onClick = onOpenInstallCenter,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("فحص وإضافة ملف APK")
        }
      }
    }
    return
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(apps, key = { "vault_${it.packageName}" }) { app ->
      val isInFlight = app.packageName in state.inFlightPackageOps
      val isInspected = app.installState == SandboxInstallState.INSPECTED.name
      HorusGlassPanel(borderColor = HorusSlateBorder) {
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
              text = "${app.packageFormat} • ${formatBytes(app.sizeBytes)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorusStatusBadge(
              label = if (isInspected) "مفحوص — في Vault" else "محفوظ في Vault فقط",
              tone = if (isInspected) HorusTone.CYAN else HorusTone.AMBER,
            )
          }
          if (isInFlight) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp, color = HorusAmber)
          } else if (isProfileReady) {
            Button(
              onClick = { onInstallFromVault(app.packageName, app.vaultPath) },
              colors = ButtonDefaults.buttonColors(containerColor = HorusAmber, contentColor = HorusObsidian),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              modifier = Modifier.testTag("apps_vault_install_${app.packageName}"),
            ) {
              Text("تثبيت", maxLines = 1)
            }
          } else if (state.isCloneEnvironmentReady(app.packageName)) {
            OutlinedButton(
              onClick = { onOpenCloneContainer(app.packageName) },
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
              Text("التشخيص", maxLines = 1)
            }
          }
          IconButton(
            onClick = { onDeleteRequest(app) },
            modifier = Modifier.testTag("apps_vault_delete_${app.packageName}"),
          ) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف ${app.displayName}", tint = HorusCrimson)
          }
        }
      }
    }
    item { Spacer(Modifier.height(10.dp)) }
  }
}
