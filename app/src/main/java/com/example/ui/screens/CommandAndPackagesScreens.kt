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
  modifier: Modifier = Modifier,
) {
  val picker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      onPickPackageUri(uri)
    }
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("install_center_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      HorusSectionHeader(
        title = "Install & Inspection Center",
        subtitle = "Streams APK, APKS, APKM, and XAPK bundles via SAF into HORUS_SANDBOX/Packages/ before execution",
      )
    }

    item {
      HorusPanel {
        Text(
          text = "Zero-Permission SAF Package Importer",
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          text = "Importing copies and parses the package archive inside Horus's private vault. Nothing is installed on your host profile.",
          style = MaterialTheme.typography.bodyMedium,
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
          modifier = Modifier
            .fillMaxWidth()
            .testTag("import_package_button"),
        ) {
          if (state.isInspecting) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Inspecting Archive…")
          } else {
            Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Select APK / APKS / APKM / XAPK")
          }
        }
      }
    }

    val report = state.latestInspection
    if (report == null) {
      item {
        HorusEmptyState(
          icon = Icons.Filled.VerifiedUser,
          title = "Ready for Package Inspection",
          description = "Select any package archive to extract split APKs, verify X.509 signing certificates, and inspect manifest permissions.",
        )
      }
    } else {
      item {
        val sigTone = if (report.signatureStatus == SignatureTrustStatus.VERIFIED_SIGNER) {
          HorusTone.EMERALD
        } else {
          HorusTone.CRIMSON
        }
        HorusPanel(modifier = Modifier.testTag("inspection_report_card")) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(report.displayName, style = MaterialTheme.typography.titleLarge)
              Text(report.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorusStatusBadge(label = report.signatureStatus.label, tone = sigTone)
          }

          Text(
            text = "Format: ${report.format.label} • Splits: ${report.splitApks.size} • OBB: ${report.obbFiles.size} • Target SDK: ${report.targetSdk}",
            style = MaterialTheme.typography.bodyMedium,
          )
          Text(
            text = "Archive SHA-256: ${report.archiveSha256}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "Signer: ${report.signerSubject}\nCert SHA-256: ${report.signingSha256}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          if (report.riskFindings.isNotEmpty()) {
            HorusNoticeBanner(
              title = "Static Metadata Findings (Risk ${report.riskScore}/100)",
              message = report.riskFindings.joinToString("\n• ", prefix = "• "),
              tone = if (report.riskScore >= 50) HorusTone.CRIMSON else HorusTone.AMBER,
            )
          }

          Text(
            text = report.disclaimer,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Button(
            onClick = { onInstallToProfile(report.packageName, report.stagedVaultPath) },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("deploy_inspected_to_profile_btn"),
            colors = ButtonDefaults.buttonColors(containerColor = HorusAmber, contentColor = HorusObsidian),
          ) {
            Text("Install Inside Managed Work Profile")
          }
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
  modifier: Modifier = Modifier,
) {
  val profileActive = state.workProfileStatus?.capabilityState == ProfileCapabilityState.PROFILE_OWNER_ACTIVE
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("clone_manager_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      HorusSectionHeader(
        title = "Clone Manager",
        subtitle = "Independent secondary instances via OS Managed Work Profile user separation",
      )
    }
    item {
      HorusNoticeBanner(
        title = if (profileActive) "Managed Work Profile Active" else "Work Profile Required for Independent Runtime",
        message = if (profileActive) {
          "Apps marked as clones run under a separate OS userId with isolated /data/user/ storage."
        } else {
          "Horus never fakes in-process app cloning. Provision a Managed Work Profile in Virtual Environment to run isolated secondary instances."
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
          Text("Open Virtual Environment Setup")
        }
      }
    }

    if (state.apps.isEmpty()) {
      item {
        HorusEmptyState(
          icon = Icons.Filled.ContentCopy,
          title = "No Packages Registered",
          description = "Stage packages in Install Center to register and track independent Work Profile instances.",
        )
      }
    } else {
      items(state.apps, key = { it.packageName }) { app ->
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
              showWorkProfileBadge = state.isVerifiedInWorkProfile(app.packageName),
              iconSize = 44.dp,
              badgeTestTag = "clone_manager_badge_${app.packageName}",
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(app.displayName, style = MaterialTheme.typography.titleMedium)
              Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text("Updated ${formatTimestamp(app.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorusStatusBadge(
              label = if (app.isCloned) "CLONE REGISTERED" else "SINGLE INSTANCE",
              tone = if (app.isCloned) HorusTone.CYAN else HorusTone.AMBER,
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
              onClick = { onToggleClone(app.packageName, app.isCloned) },
              modifier = Modifier.weight(1f),
            ) {
              Text(if (app.isCloned) "Unmark Clone" else "Register Clone")
            }
            if (state.isVerifiedInWorkProfile(app.packageName)) {
              OutlinedButton(
                onClick = { onLaunchSandboxed(app.packageName) },
                modifier = Modifier
                  .weight(1f)
                  .testTag("clone_manager_launch_${app.packageName}"),
              ) {
                Text("Launch Isolated")
              }
            }
          }
        }
      }
    }
  }
}
