package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.SecuritySeverity
import com.example.core.model.VirtualRootPolicy
import com.example.sandboxprofile.IsolationFeasibilityAssessment
import com.example.sandboxprofile.ProfileCapabilityState
import com.example.security.VirtualRootManager
import com.example.security.VirtualSuDecision
import com.example.ui.HorusUiState
import com.example.ui.components.HorusEmptyState
import com.example.ui.components.HorusNoticeBanner
import com.example.ui.components.HorusPanel
import com.example.ui.components.HorusSectionHeader
import com.example.ui.components.HorusStatusBadge
import com.example.ui.components.HorusTone
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusCrimson
import com.example.ui.theme.HorusEmerald

@Composable
fun VirtualEnvironmentScreen(
  state: HorusUiState,
  canLaunchProvisioning: Boolean,
  buildProvisioningIntent: () -> Intent,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val profile = state.workProfileStatus

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("virtual_environment_screen"),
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
          title = "Virtual Environment",
          subtitle = "Genuine Managed Work Profile telemetry & Android architecture boundaries",
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRefresh) {
          Icon(Icons.Filled.Refresh, contentDescription = "Refresh profile status")
        }
      }
    }

    item {
      val tone = when (profile?.capabilityState) {
        ProfileCapabilityState.PROFILE_OWNER_ACTIVE -> HorusTone.EMERALD
        ProfileCapabilityState.UNSUPPORTED_BY_DEVICE -> HorusTone.CRIMSON
        else -> HorusTone.AMBER
      }
      HorusPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("OS Isolation Status", style = MaterialTheme.typography.titleLarge)
          HorusStatusBadge(
            label = profile?.capabilityState?.name ?: "CHECKING",
            tone = tone,
          )
        }
        Text(
          text = profile?.summary ?: "Querying DevicePolicyManager and UserManager…",
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          text = "FEATURE_MANAGED_USERS=${profile?.supportsManagedUsers ?: false} • " +
            "DeviceAdmin=${profile?.isDeviceAdminActive ?: false} • " +
            "ProfileOwner=${profile?.isProfileOwner ?: false} • " +
            "UserProfiles=${profile?.activeUserProfilesCount ?: 1} • " +
            "ProcessUserId=${profile?.currentProcessUserId ?: 0}\n" +
            "CrossProfilePasteBlocked=${profile?.crossProfilePasteBlocked ?: false} • " +
            "ShareIntoProfileBlocked=${profile?.shareIntoProfileBlocked ?: false}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
          onClick = {
            runCatching { context.startActivity(buildProvisioningIntent()) }
          },
          enabled = canLaunchProvisioning && profile?.isProfileOwner != true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("provision_work_profile_btn"),
        ) {
          Text(
            when {
              profile?.isProfileOwner == true -> "Work Profile Already Active"
              canLaunchProvisioning -> "Provision Horus Work Profile"
              else -> "Provisioning Unavailable on This Device"
            },
          )
        }
      }
    }

    item {
      HorusNoticeBanner(
        title = "Uneliminable Managed Profile Boundaries",
        message = IsolationFeasibilityAssessment.uneliminableWorkProfileLimitations.joinToString("\n• ", prefix = "• "),
        tone = HorusTone.AMBER,
      )
    }

    item {
      HorusSectionHeader(
        title = "Isolation Feasibility Matrix",
        subtitle = "Honest comparison of Android security boundaries without overstated VM claims",
      )
    }

    items(IsolationFeasibilityAssessment.matrix) { option ->
      val tone = when {
        option.status.startsWith("ACTIVE") -> HorusTone.EMERALD
        option.status.startsWith("BLOCKED") -> HorusTone.AMBER
        else -> HorusTone.CRIMSON
      }
      HorusPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(option.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
          Spacer(Modifier.width(8.dp))
          HorusStatusBadge(label = option.status, tone = tone)
        }
        Text("Boundary: ${option.securityBoundary}", style = MaterialTheme.typography.bodyMedium)
        Text("Host Files: ${option.hostFileRestriction}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Permissions: ${option.requiredPermissions}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Limitations: ${option.lifecycleLimitation}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
}

@Composable
fun VirtualRootManagerScreen(
  state: HorusUiState,
  onToggleMaster: (Boolean) -> Unit,
  onSetPolicy: (String, String, VirtualRootPolicy) -> Unit,
  onTestVirtualSu: (String, String, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val capabilities = listOf(
    "Per-App Virtual SU Policy Registry" to true,
    "Virtual Environment Admin Audit Logs" to true,
    "Host Kernel Root / Magisk Modules" to false,
    "Systemless /system Partition Mounts" to false,
  )

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("virtual_root_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      HorusSectionHeader(
        title = "Horus Virtual Root (Local Policy Registry)",
        subtitle = "Local Virtual SU permission policy & hash-chained audit logs—NOT host kernel root or Magisk",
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
            Text("Enable Virtual Root Policy Engine", style = MaterialTheme.typography.titleMedium)
            Text(
              text = "Governs per-app Virtual SU capability requests inside HORUS_SANDBOX/VirtualRoot/.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = state.settings.virtualRootMasterEnabled,
            onCheckedChange = onToggleMaster,
            modifier = Modifier.testTag("virtual_root_master_switch"),
          )
        }
        Button(
          onClick = {
            val targetPkg = state.apps.firstOrNull()?.packageName ?: "com.horus.diagnostic.shell"
            val targetName = state.apps.firstOrNull()?.displayName ?: "Horus Diagnostic Probe"
            onTestVirtualSu(targetPkg, targetName, "id --virtual-uid")
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("test_virtual_su_btn"),
        ) {
          Text("Evaluate Sample Virtual SU Request")
        }
        state.lastVirtualSuDecision?.let { decision ->
          val (title, msg, tone) = when (decision) {
            is VirtualSuDecision.Granted ->
              Triple("Virtual SU Granted (vUID ${decision.virtualUid})", "Scope: ${decision.scope} • Cmd: ${decision.command}", HorusTone.EMERALD)
            is VirtualSuDecision.Denied ->
              Triple("Virtual SU Denied", "${decision.reason} • Cmd: ${decision.command}", HorusTone.CRIMSON)
            is VirtualSuDecision.PromptRequired ->
              Triple("Prompt Required", "${decision.packageName} awaits explicit confirmation for '${decision.command}'.", HorusTone.AMBER)
          }
          HorusNoticeBanner(title = title, message = msg, tone = tone)
        }
      }
    }

    item {
      HorusPanel {
        Text("Virtual Root Compatibility Boundaries", style = MaterialTheme.typography.titleMedium)
        capabilities.forEach { (cap, supported) ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(cap, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            HorusStatusBadge(
              label = if (supported) "SUPPORTED" else "UNSUPPORTED",
              tone = if (supported) HorusTone.EMERALD else HorusTone.CRIMSON,
            )
          }
        }
      }
    }

    item {
      HorusSectionHeader(
        title = "Per-Application SU Policies",
        subtitle = "Set Allow, Deny, or Prompt for staged packages",
      )
    }

    val targets = state.apps.map { it.packageName to it.displayName }
      .ifEmpty { listOf("com.horus.diagnostic.shell" to "Horus Diagnostic Probe") }

    items(targets, key = { it.first }) { (pkg, name) ->
      val currentRule = state.virtualRootRules.firstOrNull { it.packageName == pkg }
      val currentPolicy = currentRule?.let {
        runCatching { VirtualRootPolicy.valueOf(it.policy) }.getOrDefault(VirtualRootPolicy.DENY)
      } ?: VirtualRootPolicy.DENY

      HorusPanel {
        Text(name, style = MaterialTheme.typography.titleMedium)
        Text(
          text = "$pkg • Grants: ${currentRule?.grantedCount ?: 0} • Denials: ${currentRule?.deniedCount ?: 0}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          VirtualRootPolicy.entries.forEach { policy ->
            FilterChip(
              selected = currentPolicy == policy,
              onClick = { onSetPolicy(pkg, name, policy) },
              label = { Text(policy.label) },
              modifier = Modifier.testTag("su_policy_${pkg}_${policy.name}"),
            )
          }
        }
      }
    }
  }
}

@Composable
fun GoogleServicesScreen(
  state: HorusUiState,
  onRunDiagnostics: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val report = state.gmsReport
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("google_services_screen"),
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
          title = "Google Services",
          subtitle = "Real GMS, Play Store & GSF verification—no certification or Play Integrity spoofing",
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRunDiagnostics, modifier = Modifier.testTag("refresh_gms_btn")) {
          Icon(Icons.Filled.Refresh, contentDescription = "Re-run GMS diagnostics")
        }
      }
    }

    if (report != null) {
      item {
        HorusNoticeBanner(
          title = "Licensing & Integrity Compliance",
          message = "${report.playIntegrityNote}\n\n${report.licensingPolicyNote}",
          tone = HorusTone.CYAN,
        )
      }

      item {
        HorusPanel {
          Text("Five-Tier GMS & Integrity Readiness", style = MaterialTheme.typography.titleMedium)
          GmsReadinessRow("GMS Package Detected", report.gmsDetected)
          GmsReadinessRow("GMS Package Operational", report.gmsOperational)
          GmsReadinessRow("Google Account Auth Available", report.googleAuthAvailable)
          GmsReadinessRow("Google Play Store Available", report.playStoreAvailable)
          GmsReadinessRow("Play Integrity Preconditions Met", report.playIntegrityPreconditionsMet)
          Text(
            text = "Push Notifications Enabled: ${report.notificationsEnabled} • Active OS User Profiles: ${report.userProfilesCount} • Checked ${formatTimestamp(report.checkedAt)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      items(report.components, key = { it.packageName }) { comp ->
        HorusPanel {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(comp.displayName, style = MaterialTheme.typography.titleMedium)
              Text(comp.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorusStatusBadge(
              label = if (comp.installed) "INSTALLED" else "ABSENT",
              tone = if (comp.installed) HorusTone.EMERALD else HorusTone.AMBER,
            )
          }
          Text(
            text = "Version: ${comp.versionName} (${comp.versionCode}) • Installer: ${comp.installerPackage ?: "system/unknown"}",
            style = MaterialTheme.typography.bodyMedium,
          )
          Text(
            text = "Cert SHA-256: ${comp.signerSha256}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
fun SecurityCenterScreen(
  state: HorusUiState,
  onUpdateAppPolicy: (String, Boolean, String, Boolean) -> Unit,
  onSecureDeleteApp: (String) -> Unit,
  onClearLogs: () -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("security_center_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      HorusSectionHeader(
        title = "Security Center",
        subtitle = "Keystore status, per-app resource isolation, static metadata audit & immutable event feed",
      )
    }

    item {
      val ks = state.keystoreStatus
      HorusPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Hardware / Keystore Vault", style = MaterialTheme.typography.titleMedium)
          HorusStatusBadge(
            label = if (ks?.available == true) "ACTIVE" else "UNAVAILABLE",
            tone = if (ks?.available == true) HorusTone.EMERALD else HorusTone.AMBER,
          )
        }
        Text(
          text = ks?.detail ?: "Inspecting AndroidKeyStore…",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    item {
      HorusNoticeBanner(
        title = "Static Inspection Scope",
        message = "Signature verification and manifest permission risk scoring inspect static package metadata only and cannot guarantee detection of dynamic or zero-day threats.",
        tone = HorusTone.AMBER,
      )
    }

    if (state.apps.isNotEmpty()) {
      item {
        HorusSectionHeader(
          title = "Per-App Resource & Network Policies",
          subtitle = "Control SharedFiles/ bridge eligibility and Work Profile recommendations",
        )
      }
      items(state.apps, key = { "sec_${it.packageName}" }) { app ->
        val policy = state.appPolicies.firstOrNull { it.packageName == app.packageName }
        val allowShared = policy?.allowSharedFiles ?: false
        val blockBg = policy?.blockBackgroundLaunch ?: true
        val netHint = policy?.networkPolicyHint ?: "Work Profile VPN / Firewall Recommended"

        HorusPanel {
          Text("${app.displayName} (${app.packageName})", style = MaterialTheme.typography.titleMedium)
          if (allowShared) {
            HorusNoticeBanner(
              title = "Shared Host Resource Warning",
              message = "This app is marked eligible to read files placed in HORUS_SANDBOX/SharedFiles/.",
              tone = HorusTone.CRIMSON,
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Allow SharedFiles/ Bridge", style = MaterialTheme.typography.bodyMedium)
            Switch(
              checked = allowShared,
              onCheckedChange = { checked ->
                onUpdateAppPolicy(app.packageName, checked, netHint, blockBg)
              },
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Block Background Launch", style = MaterialTheme.typography.bodyMedium)
            Switch(
              checked = blockBg,
              onCheckedChange = { checked ->
                onUpdateAppPolicy(app.packageName, allowShared, netHint, checked)
              },
            )
          }
          OutlinedButton(
            onClick = { onSecureDeleteApp(app.packageName) },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Cryptographically Delete App & Destroy DEK")
          }
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        HorusSectionHeader(
          title = "Security Event Logs",
          subtitle = "${state.securityEvents.size} recorded audit events",
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onClearLogs) {
          Icon(Icons.Filled.ClearAll, contentDescription = "Clear security event feed")
        }
      }
    }

    if (state.securityEvents.isEmpty()) {
      item {
        HorusEmptyState(
          icon = Icons.Filled.Security,
          title = "Audit Log Clean",
          description = "Security events from package imports, host file gate switches, Virtual SU checks, and secure wipes appear here.",
        )
      }
    } else {
      items(state.securityEvents, key = { it.id }) { event ->
        val tone = when (event.severity) {
          SecuritySeverity.CRITICAL.name -> HorusTone.CRIMSON
          SecuritySeverity.WARNING.name -> HorusTone.AMBER
          else -> HorusTone.CYAN
        }
        HorusPanel {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(event.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            HorusStatusBadge(label = event.category, tone = tone)
          }
          Text(event.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(
            text = "${formatTimestamp(event.timestamp)}${event.packageName?.let { " • $it" } ?: ""}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun GmsReadinessRow(
  label: String,
  ready: Boolean,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
    HorusStatusBadge(
      label = if (ready) "YES" else "NO",
      tone = if (ready) HorusTone.EMERALD else HorusTone.AMBER,
    )
  }
}
