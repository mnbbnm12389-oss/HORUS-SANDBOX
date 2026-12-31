package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.db.BackupRecordEntity
import com.example.sandboxprofile.CloneInstallState
import com.example.sandboxprofile.HostAppCategory
import com.example.sandboxprofile.ProfileCapabilityState
import com.example.storage.HostAccessResult
import com.example.storage.VaultFileEntry
import com.example.storage.VaultZone
import com.example.ui.HorusUiState
import com.example.ui.components.HorusBadgedAppIcon
import com.example.ui.components.HorusEmptyState
import com.example.ui.components.HorusNoticeBanner
import com.example.ui.components.HorusPanel
import com.example.ui.components.HorusSectionHeader
import com.example.ui.components.HorusStatusBadge
import com.example.ui.components.HorusTone
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusCrimson
import com.example.ui.theme.HorusCyan
import com.example.ui.theme.HorusEmerald
import com.example.ui.theme.HorusObsidian

@Composable
fun FileManagerScreen(
  state: HorusUiState,
  onSelectZone: (VaultZone) -> Unit,
  onToggleHostAccess: (Boolean) -> Unit,
  onRegisterHostTree: (Uri) -> Unit,
  onCopyHostDoc: (Uri) -> Unit,
  onSecureWipeFile: (VaultFileEntry) -> Unit,
  modifier: Modifier = Modifier,
) {
  val treePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree(),
  ) { uri ->
    if (uri != null) onRegisterHostTree(uri)
  }
  val docPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) onCopyHostDoc(uri)
  }

  var pendingWipeFile by androidx.compose.runtime.remember {
    androidx.compose.runtime.mutableStateOf<VaultFileEntry?>(null)
  }

  pendingWipeFile?.let { target ->
    com.example.ui.components.HorusConfirmDialog(
      title = "تأكيد الحذف النهائي",
      message = "هل تريد مسح الملف «${target.name}» من خزنة HORUS نهائيًا؟ لا يمكن التراجع عن هذه العملية.",
      confirmLabel = "مسح نهائي",
      isDestructive = true,
      onConfirm = {
        onSecureWipeFile(target)
        pendingWipeFile = null
      },
      onDismiss = { pendingWipeFile = null },
    )
  }

  val totalBytes = state.vaultZones.sumOf { it.totalBytes }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("file_manager_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      HorusSectionHeader(
        title = "HORUS_SANDBOX File Manager",
        subtitle = "Total vault footprint: ${formatBytes(totalBytes)} across 9 isolated compartments",
      )
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(VaultZone.entries) { zone ->
          val usage = state.vaultZones.firstOrNull { it.zone == zone }
          FilterChip(
            selected = state.selectedZone == zone,
            onClick = { onSelectZone(zone) },
            label = { Text("${zone.displayTitle} (${usage?.fileCount ?: 0})") },
            modifier = Modifier.testTag("vault_zone_${zone.folderName}"),
          )
        }
      }
    }

    item {
      val currentUsage = state.vaultZones.firstOrNull { it.zone == state.selectedZone }
      HorusPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("HORUS_SANDBOX/${state.selectedZone.folderName}/", style = MaterialTheme.typography.titleMedium)
            Text(state.selectedZone.purpose, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          HorusStatusBadge(
            label = formatBytes(currentUsage?.totalBytes ?: 0L),
            tone = if (state.selectedZone.isIsolatedFromHost) HorusTone.EMERALD else HorusTone.AMBER,
          )
        }
      }
    }

    if (state.selectedZoneFiles.isEmpty()) {
      item {
        HorusEmptyState(
          icon = Icons.Filled.Folder,
          title = "${state.selectedZone.displayTitle} Zone Empty",
          description = "Files created or staged in HORUS_SANDBOX/${state.selectedZone.folderName}/ appear here.",
        )
      }
    } else {
      items(state.selectedZoneFiles, key = { it.absolutePath }) { entry ->
        HorusPanel {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(entry.name, style = MaterialTheme.typography.titleMedium)
              Text(
                text = "${entry.relativePath} • ${formatBytes(entry.sizeBytes)} • ${formatTimestamp(entry.lastModified)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = { pendingWipeFile = entry },
              modifier = Modifier.testTag("wipe_file_${entry.name}"),
            ) {
              Icon(Icons.Filled.DeleteForever, contentDescription = "Securely wipe ${entry.name}", tint = HorusCrimson)
            }
          }
        }
      }
    }

    item {
      HorusSectionHeader(
        title = "Host File Access Gate (SAF)",
        subtitle = "When disabled, Horus releases SAF grants and blocks all host storage access",
      )
    }

    item {
      HorusPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Enable Host File Access", style = MaterialTheme.typography.titleMedium)
            Text(
              text = if (state.settings.hostFileAccessEnabled) "SAF bridge unlocked for explicit user picks" else "Locked — host storage access blocked",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = state.settings.hostFileAccessEnabled,
            onCheckedChange = onToggleHostAccess,
            modifier = Modifier.testTag("file_manager_host_switch"),
          )
        }

        when (val hostRes = state.hostAccessResult) {
          is HostAccessResult.Blocked -> {
            HorusNoticeBanner(
              title = "Host Access Locked",
              message = hostRes.reason,
              tone = HorusTone.EMERALD,
            )
          }
          is HostAccessResult.Allowed -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              FilledTonalButton(
                onClick = { treePicker.launch(null) },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Link Host Folder")
              }
              OutlinedButton(
                onClick = { docPicker.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Filled.UploadFile, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Copy to Shared")
              }
            }
            if (hostRes.files.isEmpty()) {
              Text(
                text = hostRes.treeUri?.let { "Linked folder ($it) has 0 visible files." }
                  ?: "No host folder linked yet. Tap Link Host Folder or Copy to Shared.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              hostRes.files.take(15).forEach { hf ->
                Text(
                  text = "• ${hf.displayName} (${formatBytes(hf.sizeBytes)})",
                  style = MaterialTheme.typography.bodySmall,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun HostApplicationsScreen(
  state: HorusUiState,
  onLaunchHostApp: (String) -> Unit,
  onCloneHostApp: (String) -> Unit = {},
  onLaunchWorkProfileApp: (String) -> Unit = {},
  canLaunchWorkProvisioning: Boolean = false,
  buildWorkProvisioningIntent: () -> Intent? = { null },
  onRefreshTelemetry: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var selectedCategory by remember { mutableStateOf<HostAppCategory?>(null) }
  var provisionLaunchError by remember { mutableStateOf<String?>(null) }
  val provisionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
  ) {
    onRefreshTelemetry()
  }

  val wpStatus = state.workProfileStatus
  val isProfileReady = wpStatus?.capabilityState == ProfileCapabilityState.PROFILE_OWNER_ACTIVE &&
    wpStatus.isRunningInsideManagedProfile

  val filteredApps = remember(state.hostApps, selectedCategory) {
    val cat = selectedCategory
    if (cat == null) state.hostApps else state.hostApps.filter { it.category == cat }
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("host_applications_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      HorusSectionHeader(
        title = "Host Applications (تطبيقات الهاتف)",
        subtitle = "اكتشاف تطبيقات الهاتف ونسخها/تثبيتها بأمان داخل HORUS Work Profile مع الحفاظ التام على التطبيقات الأصلية",
      )
    }

    if (!isProfileReady) {
      item {
        HorusPanel(
          borderColor = HorusAmber.copy(alpha = 0.65f),
          modifier = Modifier.testTag("host_work_profile_required_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = HorusAmber)
              Text("بيئة Work Profile غير جاهزة للنسخ", style = MaterialTheme.typography.titleMedium)
            }
            HorusStatusBadge(
              label = wpStatus?.capabilityState?.name ?: "CHECKING",
              tone = if (wpStatus?.capabilityState == ProfileCapabilityState.UNSUPPORTED_BY_DEVICE) {
                HorusTone.CRIMSON
              } else {
                HorusTone.AMBER
              },
            )
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text = when (wpStatus?.capabilityState) {
              ProfileCapabilityState.PROFILE_OWNER_ACTIVE ->
                "التطبيق يعمل بصلاحية Profile Owner ولكن هذه النسخة لا تعمل داخل المستخدم المُدار (Managed Profile). افتح نسخة HORUS داخل ملف العمل لتثبيت التطبيقات داخل العزل."
              ProfileCapabilityState.UNSUPPORTED_BY_DEVICE ->
                "هذا الجهاز لا يدعم Managed Work Profile (FEATURE_MANAGED_USERS غير متوفرة). يمكنك فتح التطبيقات على الهاتف أو استعراض ملفاتها فقط."
              else ->
                "HORUS Work Profile غير مفعلة بصلاحية Profile Owner على هذا الجهاز.\n" +
                  "يمنع نظام Android أي تطبيق عادي من منح نفسه صلاحية Profile Owner تلقائيًا.\n\n" +
                  "خطوات التفعيل الصحيحة:\n" +
                  "1. اضغط على زر «تفعيل Work Profile» أدناه لبدء معالج Android الرسمي.\n" +
                  "2. أكمل إنشاء ملف العمل (Work Profile) على الجهاز.\n" +
                  "3. افتح نسخة HORUS داخل ملف العمل ثم اضغط «تحديث الحالة»."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          provisionLaunchError?.let { err ->
            Spacer(Modifier.height(6.dp))
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = HorusCrimson.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, HorusCrimson.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
          }
          Spacer(Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = {
                val intent = buildWorkProvisioningIntent()
                if (intent != null) {
                  provisionLaunchError = null
                  runCatching { provisionLauncher.launch(intent) }
                    .onFailure {
                      provisionLaunchError = "تعذر فتح معالج Work Profile على هذا الجهاز: ${it.message ?: "غير مدعوم"}"
                    }
                } else {
                  provisionLaunchError = "لا يمكن بدء معالج ACTION_PROVISION_MANAGED_PROFILE على هذا الجهاز."
                }
              },
              enabled = canLaunchWorkProvisioning && wpStatus?.isProfileOwner != true,
              colors = ButtonDefaults.buttonColors(containerColor = HorusAmber, contentColor = HorusObsidian),
              modifier = Modifier
                .weight(1f)
                .testTag("host_provision_work_profile_btn"),
            ) {
              Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(if (wpStatus?.isProfileOwner == true) "مفعّل بالفعل" else "تفعيل Work Profile")
            }
            OutlinedButton(
              onClick = onRefreshTelemetry,
              modifier = Modifier.testTag("host_refresh_profile_btn"),
            ) {
              Icon(Icons.Filled.Refresh, contentDescription = "تحديث الحالة", modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("تحديث الحالة")
            }
          }
        }
      }
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          FilterChip(
            selected = selectedCategory == null,
            onClick = { selectedCategory = null },
            label = { Text("الكل (${state.hostApps.size})") },
          )
        }
        items(HostAppCategory.entries) { cat ->
          val count = state.hostApps.count { it.category == cat }
          if (count > 0) {
            FilterChip(
              selected = selectedCategory == cat,
              onClick = { selectedCategory = cat },
              label = { Text("${cat.label} ($count)") },
            )
          }
        }
      }
    }

    if (filteredApps.isEmpty()) {
      item {
        HorusEmptyState(
          icon = Icons.Filled.Launch,
          title = "لا توجد تطبيقات معروضة",
          description = "يتم فحص تطبيقات النظام والمستخدم المثبتة على الهاتف باستخدام واجهات حزم نظام Android.",
        )
      }
    } else {
      items(filteredApps, key = { it.packageName }) { app ->
        val isVerifiedInWorkProfile = state.isVerifiedInWorkProfile(app.packageName)
        val cloneState = state.cloneStates[app.packageName] ?: CloneInstallState.Idle
        val isProcessing = app.packageName in state.inFlightPackageOps ||
          cloneState is CloneInstallState.Extracting ||
          cloneState is CloneInstallState.Installing

        HorusPanel {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            HorusBadgedAppIcon(
              packageName = app.packageName,
              displayName = app.label,
              appIcon = state.appIcons[app.packageName],
              fallbackIcon = Icons.Filled.Apps,
              showWorkProfileBadge = isVerifiedInWorkProfile,
              iconSize = 44.dp,
              badgeTestTag = "host_screen_badge_${app.packageName}",
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(app.label, style = MaterialTheme.typography.titleMedium)
              Text(
                app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "${app.category.label} • ${if (app.isSystemApp) "نظام" else "مستخدم"}${if (app.splitCount > 1) " • ${app.splitCount} Splits" else ""}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            // Real State Indicator
            when {
              cloneState is CloneInstallState.Extracting -> {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = HorusCyan)
                  HorusStatusBadge(label = "جاري النسخ", tone = HorusTone.CYAN)
                }
              }
              cloneState is CloneInstallState.Installing -> {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = HorusAmber)
                  HorusStatusBadge(label = "جاري التثبيت", tone = HorusTone.AMBER)
                }
              }
              cloneState is CloneInstallState.Installed && isVerifiedInWorkProfile -> {
                HorusStatusBadge(label = "تم التثبيت", tone = HorusTone.EMERALD)
              }
              isVerifiedInWorkProfile -> {
                HorusStatusBadge(label = "تم التثبيت", tone = HorusTone.EMERALD)
              }
              cloneState is CloneInstallState.Installed && !isVerifiedInWorkProfile -> {
                HorusStatusBadge(label = "غير متحقق", tone = HorusTone.CRIMSON)
              }
              cloneState is CloneInstallState.Failed -> {
                HorusStatusBadge(label = "فشل التثبيت", tone = HorusTone.CRIMSON)
              }
              !isProfileReady -> {
                HorusStatusBadge(label = "يتطلب تفعيل", tone = HorusTone.AMBER)
              }
              else -> Unit
            }
          }

          if (cloneState is CloneInstallState.Failed) {
            Spacer(Modifier.height(8.dp))
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = HorusCrimson.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, HorusCrimson.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = cloneState.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              )
            }
          }

          Spacer(Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilledTonalButton(
              onClick = { onLaunchHostApp(app.packageName) },
              modifier = Modifier
                .weight(1f)
                .testTag("launch_host_${app.packageName}"),
            ) {
              Icon(Icons.Filled.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("فتح على الهاتف")
            }

            if (isVerifiedInWorkProfile) {
              Button(
                onClick = { onLaunchWorkProfileApp(app.packageName) },
                colors = ButtonDefaults.buttonColors(containerColor = HorusEmerald),
                modifier = Modifier
                  .weight(1f)
                  .testTag("launch_work_profile_${app.packageName}"),
              ) {
                Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("تشغيل في HORUS")
              }
            } else {
              Button(
                onClick = { onCloneHostApp(app.packageName) },
                enabled = isProfileReady && !isProcessing,
                modifier = Modifier
                  .weight(1f)
                  .testTag("clone_host_${app.packageName}"),
              ) {
                if (isProcessing) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                  )
                  Spacer(Modifier.width(6.dp))
                } else {
                  Icon(
                    if (isProfileReady) Icons.Filled.ContentCopy else Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                }
                Text(
                  when {
                    !isProfileReady -> "يتطلب Work Profile"
                    cloneState is CloneInstallState.Failed -> "إعادة المحاولة"
                    else -> "نسخ إلى HORUS"
                  },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun SettingsScreen(
  state: HorusUiState,
  onToggleHostFileAccess: (Boolean) -> Unit,
  onToggleRequireSignature: (Boolean) -> Unit,
  onToggleAutoAudit: (Boolean) -> Unit,
  onToggleCrossShare: (Boolean) -> Unit,
  onToggleCryptographicDeletion: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val s = state.settings
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("settings_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      HorusSectionHeader(
        title = "Sandbox Settings",
        subtitle = "Persisted in Jetpack DataStore with strict isolation defaults",
      )
    }

    item {
      HorusPanel {
        SettingToggleRow(
          title = "Allow Host File Access (SAF Bridge)",
          subtitle = "When OFF, Horus blocks all host file queries and releases cached SAF directory grants.",
          checked = s.hostFileAccessEnabled,
          onCheckedChange = onToggleHostFileAccess,
          testTag = "settings_host_file_switch",
        )
      }
    }

    item {
      HorusPanel {
        SettingToggleRow(
          title = "Require Cryptographic Signature on Deploy",
          subtitle = "Blocks unsigned, tampered, or split-mismatched packages before Work Profile PackageInstaller.",
          checked = s.requireTrustedSignatureForInstall,
          onCheckedChange = onToggleRequireSignature,
          testTag = "settings_sig_switch",
        )
        SettingToggleRow(
          title = "Auto-Audit Static Metadata on Import",
          subtitle = "Automatically inspect manifest permissions and signing certificate SHA-256 on SAF import.",
          checked = s.autoAuditOnImport,
          onCheckedChange = onToggleAutoAudit,
          testTag = "settings_audit_switch",
        )
        SettingToggleRow(
          title = "Allow Work Profile Cross-Share Policy",
          subtitle = "Controls DISALLOW_SHARE_INTO_MANAGED_PROFILE when Profile Owner; clipboard cross-paste stays blocked.",
          checked = s.allowWorkProfileCrossShare,
          onCheckedChange = onToggleCrossShare,
          testTag = "settings_cross_share_switch",
        )
      }
    }

    item {
      HorusPanel {
        SettingToggleRow(
          title = "Cryptographic Key Destruction on Delete",
          subtitle = "Destroys independent AES-256 DEK keys before unlinking vault artifacts. Unprivileged apps cannot guarantee physical NAND erasure due to flash wear-leveling.",
          checked = s.cryptographicDeletionEnabled,
          onCheckedChange = onToggleCryptographicDeletion,
          testTag = "settings_crypto_delete_switch",
        )
      }
    }
  }
}

@Composable
private fun SettingToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.width(12.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
fun BackupRestoreScreen(
  state: HorusUiState,
  onCreateBackup: () -> Unit,
  onRestoreBackup: (BackupRecordEntity) -> Unit,
  onExportBackup: (BackupRecordEntity, Uri) -> Unit,
  onDeleteBackup: (BackupRecordEntity) -> Unit,
  modifier: Modifier = Modifier,
) {
  var pendingExportRecord by remember { mutableStateOf<BackupRecordEntity?>(null) }
  val exportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/zip"),
  ) { uri ->
    val target = pendingExportRecord
    if (uri != null && target != null) {
      onExportBackup(target, uri)
    }
    pendingExportRecord = null
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("backup_restore_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      HorusSectionHeader(
        title = "Backup & Restore",
        subtitle = "Creates SHA-256 verified ZIP snapshots inside HORUS_SANDBOX/Backups/",
      )
    }

    item {
      Button(
        onClick = onCreateBackup,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("create_backup_button"),
      ) {
        Icon(Icons.Filled.Backup, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Create Sandbox Vault Backup")
      }
    }

    if (state.backups.isEmpty()) {
      item {
        HorusEmptyState(
          icon = Icons.Filled.Lock,
          title = "No Vault Backups Created",
          description = "Create a verified ZIP snapshot of your Virtual Root policies, app security settings, and vault audit manifests.",
        )
      }
    } else {
      items(state.backups, key = { it.id }) { record ->
        HorusPanel {
          Text(record.fileName, style = MaterialTheme.typography.titleMedium)
          Text(
            text = "${formatTimestamp(record.createdAt)} • ${record.itemCount} entries • ${formatBytes(record.sizeBytes)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "SHA-256: ${record.checksumSha256}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
              onClick = { onRestoreBackup(record) },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Filled.Restore, contentDescription = null)
              Spacer(Modifier.width(4.dp))
              Text("Restore")
            }
            OutlinedButton(
              onClick = {
                pendingExportRecord = record
                exportLauncher.launch(record.fileName)
              },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Filled.Download, contentDescription = null)
              Spacer(Modifier.width(4.dp))
              Text("Export")
            }
            IconButton(onClick = { onDeleteBackup(record) }) {
              Icon(Icons.Filled.DeleteForever, contentDescription = "Shred backup", tint = HorusCrimson)
            }
          }
        }
      }
    }
  }
}
