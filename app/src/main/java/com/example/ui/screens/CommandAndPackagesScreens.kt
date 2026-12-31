package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.InspectionVerdict
import com.example.core.model.SandboxInstallState
import com.example.core.model.SignatureTrustStatus
import com.example.sandboxprofile.ProfileCapabilityState
import com.example.ui.HorusUiState
import com.example.ui.components.HorusBadgedAppIcon
import com.example.ui.components.HorusEmptyState
import com.example.ui.components.HorusMetricTile
import com.example.ui.components.HorusNoticeBanner
import com.example.ui.components.HorusPanel
import com.example.ui.components.HorusSectionHeader
import com.example.ui.components.HorusStatusBadge
import com.example.ui.components.HorusTone
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp
import com.example.ui.navigation.HorusScreen
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusCrimson
import com.example.ui.theme.HorusObsidian
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateElevated

@Composable
fun HomeDashboardScreen(
  state: HorusUiState,
  onNavigate: (HorusScreen) -> Unit,
  modifier: Modifier = Modifier,
) {
  val totalVaultBytes = state.vaultZones.sumOf { it.totalBytes }
  val profileActive = state.workProfileStatus?.capabilityState == ProfileCapabilityState.PROFILE_OWNER_ACTIVE
  val previewPainter = if (LocalInspectionMode.current) {
    painterResource(R.drawable.img_horus_hero_1798715426446)
  } else {
    null
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("home_dashboard_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 720.dp),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, HorusAmber.copy(alpha = 0.4f)),
        color = HorusSlateElevated,
      ) {
        Box(modifier = Modifier.fillMaxWidth()) {
          AsyncImage(
            model = R.drawable.img_horus_hero_1798715426446,
            contentDescription = stringResource(R.string.cd_horus_hero),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxWidth()
              .aspectRatio(16f / 9f),
          )
          Box(
            modifier = Modifier
              .matchParentSize()
              .background(
                Brush.verticalGradient(
                  colors = listOf(
                    HorusObsidian.copy(alpha = 0.25f),
                    HorusObsidian.copy(alpha = 0.92f),
                  ),
                ),
              ),
          )
          Column(
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            HorusStatusBadge(
              label = if (profileActive) "WORK PROFILE ENFORCED" else "VAULT ISOLATION READY",
              tone = if (profileActive) HorusTone.EMERALD else HorusTone.AMBER,
            )
            Text(
              text = "HORUS SANDBOX",
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = state.workProfileStatus?.summary
                ?: "Inspecting isolation boundaries and HORUS_SANDBOX vault.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    if (state.startupWarnings.isNotEmpty()) {
      item {
        HorusNoticeBanner(
          title = "Startup Subsystem Warnings (${state.startupWarnings.size})",
          message = state.startupWarnings.joinToString("\n") { "• ${it.subsystem}: ${it.summary}" },
          tone = HorusTone.AMBER,
          modifier = Modifier.testTag("startup_warnings_banner"),
        )
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        HorusMetricTile(
          label = "Staged / Apps",
          value = state.apps.size.toString(),
          caption = "${state.apps.count { it.isCloned }} cloned profile(s)",
          icon = Icons.Filled.Apps,
          tone = HorusTone.AMBER,
          modifier = Modifier.weight(1f),
        )
        HorusMetricTile(
          label = "Vault Storage",
          value = formatBytes(totalVaultBytes),
          caption = "9 isolated compartments",
          icon = Icons.Filled.Storage,
          tone = HorusTone.CYAN,
          modifier = Modifier.weight(1f),
        )
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        HorusMetricTile(
          label = "Host File Gate",
          value = if (state.settings.hostFileAccessEnabled) "OPEN" else "LOCKED",
          caption = if (state.settings.hostFileAccessEnabled) "SAF folder active" else "Host storage blocked",
          icon = Icons.Filled.Shield,
          tone = if (state.settings.hostFileAccessEnabled) HorusTone.AMBER else HorusTone.EMERALD,
          modifier = Modifier.weight(1f),
        )
        HorusMetricTile(
          label = "Virtual Root",
          value = if (state.settings.virtualRootMasterEnabled) "ACTIVE" else "OFF",
          caption = "${state.virtualRootRules.size} per-app SU rules",
          icon = Icons.Filled.Security,
          tone = if (state.settings.virtualRootMasterEnabled) HorusTone.AMBER else HorusTone.CYAN,
          modifier = Modifier.weight(1f),
        )
      }
    }

    item {
      HorusSectionHeader(
        title = "All Sandbox Modules",
        subtitle = "Direct access to all 12 Horus operational consoles",
      )
    }

    val modulePairs = HorusScreen.entries.chunked(2)
    items(modulePairs) { pair ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        pair.forEach { screen ->
          Surface(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(14.dp))
              .clickable { onNavigate(screen) }
              .testTag("module_card_${screen.route}"),
            shape = RoundedCornerShape(14.dp),
            color = HorusSlateElevated,
            border = BorderStroke(1.dp, HorusSlateBorder),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = screen.icon,
                contentDescription = screen.title,
                tint = HorusAmber,
                modifier = Modifier.size(22.dp),
              )
              Text(
                text = screen.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = screen.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
        if (pair.size == 1) {
          Spacer(modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
fun ApplicationManagerScreen(
  state: HorusUiState,
  onLaunchApp: (String) -> Unit,
  onInstallToProfile: (String, String) -> Unit,
  onSecureDelete: (String) -> Unit,
  onNavigateInstall: () -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("application_manager_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        HorusSectionHeader(
          title = "Application Inventory",
          subtitle = "Accurate lifecycle separating vault staging from Work Profile execution",
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Button(
          onClick = onNavigateInstall,
          modifier = Modifier.testTag("app_manager_import_btn"),
        ) {
          Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Import")
        }
      }
    }

    if (state.apps.isEmpty()) {
      item {
        HorusEmptyState(
          icon = Icons.Filled.Apps,
          title = "No Staged or Isolated Apps Yet",
          description = "Import an APK, APKS, APKM, or XAPK package in Install Center to inspect signatures, stage it into HORUS_SANDBOX/Applications/, and deploy to a Work Profile.",
        )
      }
    } else {
      items(state.apps, key = { it.packageName }) { app ->
        val isVerifiedInProfile = state.isVerifiedInWorkProfile(app.packageName)
        val installState = if (isVerifiedInProfile) {
          SandboxInstallState.WORK_PROFILE_INSTALLED
        } else {
          runCatching { SandboxInstallState.valueOf(app.installState) }
            .getOrDefault(SandboxInstallState.STAGED)
            .let { if (it == SandboxInstallState.WORK_PROFILE_INSTALLED) SandboxInstallState.STAGED else it }
        }
        val tone = when (installState) {
          SandboxInstallState.WORK_PROFILE_INSTALLED -> HorusTone.EMERALD
          SandboxInstallState.INSPECTED -> HorusTone.CYAN
          SandboxInstallState.PENDING_INSTALL -> HorusTone.CYAN
          SandboxInstallState.SUSPENDED -> HorusTone.CRIMSON
          else -> HorusTone.AMBER
        }
        HorusPanel(modifier = Modifier.testTag("app_card_${app.packageName}")) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            HorusBadgedAppIcon(
              packageName = app.packageName,
              displayName = app.displayName,
              appIcon = state.appIcons[app.packageName],
              showWorkProfileBadge = isVerifiedInProfile,
              iconSize = 48.dp,
              badgeTestTag = "app_manager_badge_${app.packageName}",
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(app.displayName, style = MaterialTheme.typography.titleLarge)
              Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "v${app.versionName} (${app.versionCode}) • ${app.packageFormat} • ${app.splitCount} part(s) • ${formatBytes(app.sizeBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            HorusStatusBadge(label = installState.label, tone = tone)
          }
          Text(
            text = "SHA-256 Signer: ${app.sha256Signature.take(24)}… • Risk Score: ${app.riskScore}/100",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FilledTonalButton(
              onClick = { onInstallToProfile(app.packageName, app.vaultPath) },
              modifier = Modifier.weight(1f),
            ) {
              Text("Deploy Profile", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (isVerifiedInProfile) {
              OutlinedButton(
                onClick = { onLaunchApp(app.packageName) },
                modifier = Modifier
                  .weight(1f)
                  .testTag("app_manager_launch_${app.packageName}"),
              ) {
                Icon(Icons.Filled.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Launch", maxLines = 1)
              }
            }
            IconButton(
              onClick = { onSecureDelete(app.packageName) },
              modifier = Modifier.testTag("wipe_app_${app.packageName}"),
            ) {
              Icon(
                imageVector = Icons.Filled.DeleteForever,
                contentDescription = stringResource(R.string.cd_delete_secure),
                tint = HorusCrimson,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun InstallCenterScreen(
  state: HorusUiState,
  onPickPackageUri: (Uri) -> Unit,
  onInstallToProfile: (String, String) -> Unit,
  onReinspectLatest: () -> Unit = {},
  onCloneInspectedPackage: (com.example.packageengine.PackageInspectionReport) -> Unit = {},
  onOpenCloneContainer: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val picker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      onPickPackageUri(uri)
    }
  }
  val wpStatus = state.workProfileStatus
  val isProfileReady = wpStatus?.capabilityState == ProfileCapabilityState.PROFILE_OWNER_ACTIVE &&
    wpStatus.isRunningInsideManagedProfile

  val report = state.latestInspection
  var advancedExpanded by rememberSaveable(report?.archiveSha256) {
    mutableStateOf(false)
  }
  var showInstallConfirm by remember {
    mutableStateOf(false)
  }

  val isInFlight = report != null && report.packageName in state.inFlightPackageOps
  val isVerifiedInstalled = report != null && state.isVerifiedInWorkProfile(report.packageName)

  val activeStep = when {
    isVerifiedInstalled -> 6
    isInFlight -> 5
    showInstallConfirm -> 4
    report != null -> 3
    state.isInspecting -> 2
    else -> 1
  }

  if (showInstallConfirm && report != null) {
    com.example.ui.components.HorusConfirmDialog(
      title = "تأكيد التثبيت داخل Work Profile",
      message = "سيتم تثبيت «${report.displayName}» (${report.packageName}) داخل HORUS Work Profile.\n" +
        "النتيجة: ${report.inspectionVerdict.label}\n" +
        "التوقيع: ${report.signatureStatus.label}",
      confirmLabel = "تأكيد التثبيت",
      onConfirm = {
        showInstallConfirm = false
        onInstallToProfile(report.packageName, report.stagedVaultPath)
      },
      onDismiss = { showInstallConfirm = false },
    )
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .testTag("install_center_screen"),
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
        HorusSectionHeader(
          title = "مركز فحص وتثبيت الحزم",
          subtitle = "استيراد آمن لملفات APK وAPKS وAPKM وXAPK عبر 6 خطوات واضحة قبل التثبيت في Work Profile.",
        )
      }

      // 6-step horizontal guided progress indicator
      item {
        InstallStepIndicator(
          activeStep = activeStep,
          modifier = Modifier.testTag("install_step_indicator"),
        )
      }

      // Step 1 & 2: Select & Inspect Package
      item {
        com.example.ui.components.HorusGlassPanel {
          Text(
            text = "1. اختيار الملف وفحصه",
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = "يُنسخ الملف إلى خزنة HORUS الخاصة ويُفحص دون تثبيته على نظام الهاتف الأساسي.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Button(
            onClick = {
              picker.launch(
                arrayOf(
                  "application/vnd.android.package-archive",
                  "application/zip",
                  "application/octet-stream",
                  "*/*",
                ),
              )
            },
            enabled = !state.isInspecting,
            colors = ButtonDefaults.buttonColors(containerColor = HorusAmber, contentColor = HorusObsidian),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("import_package_button"),
          ) {
            if (state.isInspecting) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = HorusObsidian)
              Spacer(Modifier.width(8.dp))
              Text("جاري فحص الحزمة…")
            } else {
              Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("اختيار ملف APK / APKS / APKM / XAPK")
            }
          }
        }
      }

      if (report == null) {
        item {
          HorusEmptyState(
            icon = Icons.Filled.VerifiedUser,
            title = "جاهز لفحص الحزمة",
            description = "اختر ملف APK أو حزمة Split APK لعرض نتيجة الفحص والتوقيع والمخاطر قبل تأكيد التثبيت.",
          )
        }
      } else {
        item {
          val verdictTone = when (report.inspectionVerdict) {
            InspectionVerdict.VALID_VERIFIED -> HorusTone.EMERALD
            InspectionVerdict.VALID_NEEDS_REVIEW -> HorusTone.CYAN
            InspectionVerdict.SECURITY_LIMIT_EXCEEDED -> HorusTone.AMBER
            InspectionVerdict.UNSIGNED_OR_INVALID_SIGNATURE -> HorusTone.AMBER
            InspectionVerdict.SPLIT_SIGNATURE_MISMATCH,
            InspectionVerdict.CORRUPTED_OR_TAMPERED,
            -> HorusTone.CRIMSON
          }
          val sigTone = when (report.signatureStatus) {
            SignatureTrustStatus.VERIFIED_SIGNER -> HorusTone.EMERALD
            SignatureTrustStatus.UNSIGNED_OR_INVALID -> HorusTone.AMBER
            SignatureTrustStatus.MISMATCHED_SPLIT_SIGNATURES,
            SignatureTrustStatus.TAMPERED,
            -> HorusTone.CRIMSON
          }
          val installBlockedByVerdict = report.inspectionVerdict == InspectionVerdict.CORRUPTED_OR_TAMPERED ||
            report.inspectionVerdict == InspectionVerdict.SECURITY_LIMIT_EXCEEDED ||
            report.inspectionVerdict == InspectionVerdict.SPLIT_SIGNATURE_MISMATCH

          com.example.ui.components.HorusGlassPanel(
            borderColor = verdictTone.accent.copy(alpha = 0.5f),
            modifier = Modifier.testTag("inspection_report_card"),
          ) {
            // Concise summary header
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(report.displayName, style = MaterialTheme.typography.titleLarge)
                Text(
                  text = "${report.format.label} • ${formatBytes(report.sizeBytes)} • خطورة ${report.riskScore}/100",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(Modifier.width(8.dp))
              HorusStatusBadge(
                label = report.inspectionVerdict.label,
                tone = verdictTone,
                modifier = Modifier.testTag("inspection_verdict_badge"),
              )
            }

            // Signature summary badge
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("التوقيع:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
              HorusStatusBadge(
                label = report.signatureStatus.label,
                tone = sigTone,
                modifier = Modifier.testTag("inspection_signature_badge"),
              )
            }

            // Verified status indicator for step 6
            if (isVerifiedInstalled) {
              HorusNoticeBanner(
                title = "6. تم التحقق داخل Work Profile",
                message = "التطبيق مثبت ومؤكد داخل بيئة HORUS Work Profile وجاهز للتشغيل المعزول.",
                tone = HorusTone.EMERALD,
              )
            }

            // Rejection / quota banner (kept visible so users understand why install is blocked)
            report.rejectionReason?.let { reason ->
              HorusNoticeBanner(
                title = if (report.inspectionVerdict == InspectionVerdict.SECURITY_LIMIT_EXCEEDED) {
                  "تجاوز حد الفحص (ليس دليلًا على التلاعب)"
                } else {
                  "تعذّر قبول الحزمة للتثبيت"
                },
                message = reason,
                tone = if (report.inspectionVerdict == InspectionVerdict.SECURITY_LIMIT_EXCEEDED) HorusTone.AMBER else HorusTone.CRIMSON,
                modifier = Modifier.testTag("inspection_rejection_banner"),
              )
            }

            // Primary risk findings summary
            if (report.riskFindings.isNotEmpty()) {
              HorusNoticeBanner(
                title = "ملاحظات المخاطر (${report.riskFindings.size})",
                message = report.riskFindings.joinToString("\n• ", prefix = "• "),
                tone = when {
                  report.inspectionVerdict == InspectionVerdict.CORRUPTED_OR_TAMPERED -> HorusTone.CRIMSON
                  report.inspectionVerdict == InspectionVerdict.SECURITY_LIMIT_EXCEEDED -> HorusTone.AMBER
                  report.riskScore >= 70 -> HorusTone.CRIMSON
                  else -> HorusTone.AMBER
                },
              )
            }

            // Primary storage-staging action (honestly separated from real execution)
            val isCloneStagedForReport = state.isCloneEnvironmentReady(report.packageName)
            val cloneProgressForReport = state.cloneProgress[report.packageName]
            if (isCloneStagedForReport) {
              OutlinedButton(
                onClick = { onOpenCloneContainer(report.packageName) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("open_inspected_diagnostics_btn"),
              ) {
                Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("عرض التشخيص والملفات المعزولة", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            } else {
              Button(
                onClick = { onCloneInspectedPackage(report) },
                enabled = !installBlockedByVerdict && !isInFlight,
                colors = ButtonDefaults.buttonColors(containerColor = com.example.ui.theme.HorusCyan, contentColor = HorusObsidian),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("clone_inspected_isolated_btn"),
              ) {
                if (isInFlight) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = HorusObsidian)
                  Spacer(Modifier.width(6.dp))
                }
                Text(
                  when {
                    installBlockedByVerdict -> "موقوف بسبب نتيجة الفحص"
                    isInFlight && cloneProgressForReport != null -> "${cloneProgressForReport.stage.labelAr}…"
                    else -> "استخراج وتجهيز مجلدات العزل (تخزين فقط)"
                  },
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            // Secondary actions: Re-inspect + Optional Work Profile deploy
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = onReinspectLatest,
                enabled = !state.isInspecting,
                modifier = Modifier.testTag("reinspect_package_btn"),
              ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("إعادة الفحص", maxLines = 1)
              }
              Button(
                onClick = { showInstallConfirm = true },
                enabled = !installBlockedByVerdict && isProfileReady && !isInFlight,
                modifier = Modifier
                  .weight(1f)
                  .testTag("deploy_inspected_to_profile_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = HorusAmber, contentColor = HorusObsidian),
              ) {
                if (isInFlight) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = HorusObsidian)
                  Spacer(Modifier.width(6.dp))
                }
                Text(
                  when {
                    installBlockedByVerdict -> "موقوف بسبب نتيجة الفحص"
                    !isProfileReady -> "Work Profile (اختياري)"
                    isVerifiedInstalled -> "مثبّت ومؤكد"
                    else -> "تثبيت في Work Profile"
                  },
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            // Expandable Advanced Technical Details (collapsed by default)
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = HorusObsidian.copy(alpha = 0.55f),
              border = BorderStroke(1.dp, HorusSlateBorder),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { advancedExpanded = !advancedExpanded }
                .testTag("inspection_advanced_toggle"),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "التفاصيل التقنية المتقدمة",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                  )
                  Text(
                    text = if (advancedExpanded) "إخفاء ▲" else "عرض ▼",
                    style = MaterialTheme.typography.labelMedium,
                    color = HorusAmber,
                  )
                }
                androidx.compose.animation.AnimatedVisibility(visible = advancedExpanded) {
                  Column(
                    modifier = Modifier.testTag("inspection_advanced_content"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = "الحزمة: ${report.packageName} • الإصدار: ${report.versionName} (${report.versionCode})",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = "الصيغة: ${report.format.label} • Splits: ${report.splitApks.size} • OBB المستخرج: ${report.obbExtractedPaths.size}/${report.obbFiles.size} • Target SDK: ${report.targetSdk} • Min SDK: ${report.minSdk}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (report.nativeAbis.isNotEmpty() || report.splitParts.isNotEmpty()) {
                      Text(
                        text = "المعماريات (ABI): ${report.nativeAbis.ifEmpty { listOf("Pure bytecode") }.joinToString(", ")} • المطابق للجهاز: ${report.matchedHostAbi ?: "N/A"} • Providers: ${report.providersCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = com.example.ui.theme.HorusCyan,
                      )
                    }
                    if (report.splitParts.isNotEmpty()) {
                      Text(
                        text = "تصنيف Splits: " + report.splitParts.joinToString(", ") { "${it.fileName} (${it.kind.label})" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    Text(
                      text = "عناصر الأرشيف: ${report.archiveEntryCount}${if (report.archiveEntryLimit > 0) " / ${report.archiveEntryLimit}" else ""} • الحجم بعد الفك: ${formatBytes(report.archiveTotalUncompressedBytes)}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = "Archive SHA-256: ${report.archiveSha256}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = "الموقّع: ${report.signerSubject}\nCert SHA-256: ${report.signingSha256}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (report.sensitivePermissions.isNotEmpty()) {
                      Text(
                        text = "الصلاحيات الحساسة (${report.sensitivePermissions.size}): ${report.sensitivePermissions.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = HorusAmber,
                      )
                    }
                    Text(
                      text = report.disclaimer,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }

      item { Spacer(Modifier.height(8.dp)) }
    }
  }
}

@Composable
private fun InstallStepIndicator(
  activeStep: Int,
  modifier: Modifier = Modifier,
) {
  val steps = listOf(
    "اختيار",
    "فحص",
    "نتيجة",
    "تأكيد",
    "تثبيت",
    "تحقق",
  )
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = HorusSlateElevated.copy(alpha = 0.78f),
    border = BorderStroke(1.dp, HorusSlateBorder),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      steps.forEachIndexed { index, label ->
        val stepNumber = index + 1
        val done = stepNumber < activeStep
        val active = stepNumber == activeStep
        val accent = when {
          done -> com.example.ui.theme.HorusEmerald
          active -> HorusAmber
          else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        }
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier.weight(1f),
        ) {
          Surface(
            shape = androidx.compose.foundation.shape.CircleShape,
            color = if (active || done) accent.copy(alpha = 0.2f) else Color.Transparent,
            border = BorderStroke(1.dp, accent),
            modifier = Modifier.size(22.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = stepNumber.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = accent,
              )
            }
          }
          Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
fun CloneManagerScreen(
  state: HorusUiState,
  onToggleClone: (String, Boolean) -> Unit,
  onLaunchSandboxed: (String) -> Unit,
  onNavigateEnvironment: () -> Unit,
  onOpenCloneContainer: (String) -> Unit = {},
  onBackupClone: (String) -> Unit = {},
  onClearCloneCache: (String) -> Unit = {},
  onDeleteClone: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val profileActive = state.workProfileStatus?.capabilityState == ProfileCapabilityState.PROFILE_OWNER_ACTIVE
  var pendingDeletePkg by remember { mutableStateOf<Pair<String, String>?>(null) }

  pendingDeletePkg?.let { (pkg, label) ->
    com.example.ui.components.HorusConfirmDialog(
      title = "حذف النسخة المعزولة",
      message = "هل تريد حذف «$label» ($pkg) وجميع مجلداتها ومفاتيح التشفير الخاصة بها نهائيًا؟ لن يتأثر التطبيق الأصلي على الهاتف.",
      confirmLabel = "حذف نهائي",
      isDestructive = true,
      onConfirm = {
        onDeleteClone(pkg)
        pendingDeletePkg = null
      },
      onDismiss = { pendingDeletePkg = null },
    )
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("clone_manager_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      HorusSectionHeader(
        title = "مدير النسخ (Clone Manager)",
        subtitle = "بيئات معزولة مستقلة (APK/Data/Cache/OBB/Config/Logs) بدون الحاجة الإلزامية إلى Work Profile",
      )
    }
    item {
      HorusNoticeBanner(
        title = if (profileActive) {
          "Work Profile مفعّل للتشغيل الفعلي"
        } else {
          "تجهيز تخزيني فقط (لا يوجد محرك تشغيل APK خارجي)"
        },
        message = if (profileActive) {
          "التطبيقات الموثّقة داخل Work Profile قابلة للتشغيل الفعلي بواجهتها الأصلية. شاشة التشخيص مخصصة لإدارة الملفات والسجلات فقط."
        } else {
          "يمكن تجهيز مجلدات APK/Data/Cache/OBB/Config/Logs وفحص التوافق، لكن تشغيل واجهة APK خارجية غير معدلة يتطلب Work Profile أو محرك NDK افتراضي."
        },
        tone = if (profileActive) HorusTone.EMERALD else HorusTone.AMBER,
      )
    }
    if (!profileActive) {
      item {
        OutlinedButton(
          onClick = onNavigateEnvironment,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("إعدادات Work Profile الاختيارية")
        }
      }
    }

    if (state.apps.isEmpty()) {
      item {
        HorusEmptyState(
          icon = Icons.Filled.ContentCopy,
          title = "لا توجد نسخ مسجّلة",
          description = "استنسخ تطبيقًا من تبويب «تطبيقات الهاتف» أو من «فحص وتثبيت APK» لإنشاء بيئة معزولة مستقلة.",
        )
      }
    } else {
      items(state.apps, key = { it.packageName }) { app ->
        val summary = state.cloneSummaries[app.packageName]
        val isCloneReady = state.isCloneEnvironmentReady(app.packageName)
        val isWpVerified = state.isVerifiedInWorkProfile(app.packageName)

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
              showWorkProfileBadge = isWpVerified,
              iconSize = 44.dp,
              badgeTestTag = "clone_manager_badge_${app.packageName}",
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(app.displayName, style = MaterialTheme.typography.titleMedium)
              Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(
                text = if (summary != null) {
                  "APK: ${summary.apkCount} • OBB: ${summary.obbCount} • ${formatBytes(summary.totalBytes)} • ${formatTimestamp(summary.updatedAt)}"
                } else {
                  "Updated ${formatTimestamp(app.updatedAt)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            HorusStatusBadge(
              label = when {
                isWpVerified -> "قابل للتشغيل"
                isCloneReady -> "تخزين فقط"
                app.isCloned -> "CLONE REGISTERED"
                else -> "SINGLE INSTANCE"
              },
              tone = when {
                isWpVerified -> HorusTone.EMERALD
                isCloneReady -> HorusTone.AMBER
                else -> HorusTone.AMBER
              },
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (isWpVerified) {
              Button(
                onClick = { onLaunchSandboxed(app.packageName) },
                colors = ButtonDefaults.buttonColors(containerColor = com.example.ui.theme.HorusEmerald, contentColor = HorusObsidian),
                modifier = Modifier
                  .weight(1f)
                  .testTag("clone_manager_launch_${app.packageName}"),
              ) {
                Text("تشغيل التطبيق الفعلي", maxLines = 1)
              }
            }
            if (isCloneReady) {
              OutlinedButton(
                onClick = { onOpenCloneContainer(app.packageName) },
                modifier = Modifier
                  .weight(1f)
                  .testTag("clone_manager_diagnostics_${app.packageName}"),
              ) {
                Text("التشخيص والملفات", maxLines = 1)
              }
            } else if (!isWpVerified) {
              FilledTonalButton(
                onClick = { onToggleClone(app.packageName, app.isCloned) },
                modifier = Modifier.weight(1f),
              ) {
                Text(if (app.isCloned) "Unmark Clone" else "Register Clone", maxLines = 1)
              }
            }
          }

          if (isCloneReady) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth(),
            ) {
              OutlinedButton(
                onClick = { onBackupClone(app.packageName) },
                modifier = Modifier
                  .weight(1f)
                  .testTag("clone_manager_backup_${app.packageName}"),
              ) {
                Text("نسخ احتياطي", maxLines = 1)
              }
              OutlinedButton(
                onClick = { onClearCloneCache(app.packageName) },
                modifier = Modifier
                  .weight(1f)
                  .testTag("clone_manager_clear_cache_${app.packageName}"),
              ) {
                Text("مسح Cache", maxLines = 1)
              }
              IconButton(
                onClick = { pendingDeletePkg = app.packageName to app.displayName },
                modifier = Modifier.testTag("clone_manager_delete_${app.packageName}"),
              ) {
                Icon(
                  imageVector = Icons.Filled.DeleteForever,
                  contentDescription = "حذف ${app.displayName}",
                  tint = HorusCrimson,
                )
              }
            }
          }
        }
      }
    }
  }
}
