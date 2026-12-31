package com.example.ui.screens

import android.content.Intent
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.sandboxprofile.ProfileCapabilityState
import com.example.ui.HorusUiState
import com.example.ui.components.HorusGlassPanel
import com.example.ui.components.HorusStatusBadge
import com.example.ui.components.HorusTone
import com.example.ui.components.formatBytes
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusCyan
import com.example.ui.theme.HorusEmerald
import com.example.ui.theme.HorusObsidian
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateElevated

@Composable
fun HorusHomeDashboard(
  state: HorusUiState,
  onOpenApps: () -> Unit,
  onOpenAddApp: () -> Unit,
  onOpenDesktop: () -> Unit,
  onOpenInspectApk: () -> Unit,
  canLaunchWorkProvisioning: Boolean = false,
  buildWorkProvisioningIntent: () -> Intent? = { null },
  onRefreshTelemetry: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val provisionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
  ) {
    onRefreshTelemetry()
  }

  val wpStatus = state.workProfileStatus
  val isProfileActive = wpStatus?.capabilityState == ProfileCapabilityState.PROFILE_OWNER_ACTIVE &&
    wpStatus.isRunningInsideManagedProfile

  val stagedClonePackages = remember(state.cloneSummaries) {
    state.cloneSummaries
      .filter {
        it.value.environmentCreated &&
          (it.value.stage == com.example.core.model.CloneWorkflowStage.READY ||
            it.value.stage == com.example.core.model.CloneWorkflowStage.STAGED_ONLY)
      }
      .keys
  }
  val executableCount = state.verifiedWorkProfilePackages.size
  val stagedOrVaultCount = remember(state.apps, state.verifiedWorkProfilePackages, stagedClonePackages) {
    val nonExecutable = (state.apps.map { it.packageName } + stagedClonePackages).toSet() - state.verifiedWorkProfilePackages
    nonExecutable.size
  }
  val vaultUsedBytes = remember(state.vaultZones) {
    state.vaultZones.sumOf { it.totalBytes }
  }
  val storageStats = remember(context.filesDir.absolutePath, vaultUsedBytes) {
    runCatching {
      val stat = StatFs(context.filesDir.absolutePath)
      val avail = stat.availableBytes
      val total = stat.totalBytes
      avail to total
    }.getOrNull()
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp)
        .testTag("horus_home_dashboard"),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // 1) Clean Brand Identity + Greeting + Work Profile Status
      item {
        HorusGlassPanel(
          borderColor = if (isProfileActive) HorusEmerald.copy(alpha = 0.55f) else HorusCyan.copy(alpha = 0.45f),
          containerColor = HorusObsidian.copy(alpha = 0.72f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Surface(
              shape = CircleShape,
              color = HorusObsidian,
              border = BorderStroke(1.5.dp, HorusAmber.copy(alpha = 0.75f)),
              modifier = Modifier.size(56.dp),
            ) {
              Image(
                painter = painterResource(id = R.drawable.ic_horus_emblem_1798715425510),
                contentDescription = "HORUS SANDBOX",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxSize()
                  .clip(CircleShape),
              )
            }
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "HORUS SANDBOX",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "مرحبًا بك — استنساخ معزول وتنظيم تطبيقاتك دون الحاجة الإلزامية إلى Work Profile.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          Spacer(Modifier.height(4.dp))

          // Real Work Profile status row (optional backend)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                imageVector = if (isProfileActive) Icons.Filled.VerifiedUser else Icons.Filled.AdminPanelSettings,
                contentDescription = null,
                tint = if (isProfileActive) HorusEmerald else HorusCyan,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Work Profile (اختياري)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
              )
            }
            HorusStatusBadge(
              label = if (isProfileActive) "مفعّل" else "اختياري • غير مفعّل",
              tone = if (isProfileActive) HorusTone.EMERALD else HorusTone.CYAN,
              modifier = Modifier.testTag("home_work_profile_status_badge"),
            )
          }
        }
      }

      // 2) Essential Real Counters (Cloned/Installed vs Vault + Storage)
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          HomeStatCard(
            title = "قابل للتشغيل الفعلي",
            value = executableCount.toString(),
            subtitle = if (executableCount > 0) "مثبّت في Work Profile" else "لا توجد تطبيقات مفعّلة",
            icon = Icons.Filled.VerifiedUser,
            accent = HorusEmerald,
            onClick = onOpenApps,
            testTag = "home_stat_installed",
            modifier = Modifier.weight(1f),
          )
          HomeStatCard(
            title = "مهيّأ تخزينيًا / Vault",
            value = stagedOrVaultCount.toString(),
            subtitle = if (stagedOrVaultCount > 0) "ملفات معزولة بدون تشغيل" else "الخزنة فارغة",
            icon = Icons.Filled.Inventory2,
            accent = HorusAmber,
            onClick = onOpenApps,
            testTag = "home_stat_vault",
            modifier = Modifier.weight(1f),
          )
        }
      }

      // 3) Real Storage Summary
      item {
        HorusGlassPanel(
          containerColor = HorusSlateElevated.copy(alpha = 0.78f),
          modifier = Modifier.testTag("home_storage_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Filled.Storage, contentDescription = null, tint = HorusCyan, modifier = Modifier.size(18.dp))
              Text("مساحة التخزين", style = MaterialTheme.typography.titleMedium)
            }
            Text(
              text = "Vault: ${formatBytes(vaultUsedBytes)}",
              style = MaterialTheme.typography.labelLarge,
              color = HorusCyan,
            )
          }
          if (storageStats != null) {
            val (availableBytes, totalBytes) = storageStats
            val usedBytes = (totalBytes - availableBytes).coerceAtLeast(0L)
            val fraction = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(
              progress = { fraction },
              color = if (fraction > 0.88f) HorusAmber else HorusCyan,
              trackColor = HorusSlateBorder.copy(alpha = 0.55f),
              modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "المتاح على الجهاز: ${formatBytes(availableBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "الإجمالي: ${formatBytes(totalBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            Text(
              text = "مساحة الجهاز المتاحة غير متوفرة حاليًا.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // 4) Exactly 4 Clear Primary Actions
      item {
        Text(
          text = "ماذا تريد أن تفعل؟",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.padding(top = 4.dp),
        )
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          HomePrimaryActionCard(
            title = "التطبيقات",
            subtitle = "تطبيقات الهاتف، المثبتة، وVault",
            icon = Icons.Filled.Apps,
            accent = HorusCyan,
            onClick = onOpenApps,
            testTag = "home_action_apps",
            modifier = Modifier.weight(1f),
          )
          HomePrimaryActionCard(
            title = "إضافة تطبيق",
            subtitle = "نسخ تطبيق أو استيراد حزمة",
            icon = Icons.Filled.AddCircleOutline,
            accent = HorusAmber,
            onClick = onOpenAddApp,
            testTag = "home_action_add_app",
            modifier = Modifier.weight(1f),
          )
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          HomePrimaryActionCard(
            title = "سطح المكتب",
            subtitle = "بيئة النوافذ والأيقونات",
            icon = Icons.Filled.DesktopWindows,
            accent = HorusEmerald,
            onClick = onOpenDesktop,
            testTag = "home_action_desktop",
            modifier = Modifier.weight(1f),
          )
          HomePrimaryActionCard(
            title = "فحص APK",
            subtitle = "فحص ملف APK أو Split قبل التثبيت",
            icon = Icons.Filled.Security,
            accent = HorusAmber,
            onClick = onOpenInspectApk,
            testTag = "home_action_inspect_apk",
            modifier = Modifier.weight(1f),
          )
        }
      }

      if (state.startupWarnings.isNotEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = HorusAmber.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, HorusAmber.copy(alpha = 0.45f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("startup_warnings_banner"),
          ) {
            Text(
              text = "يوجد ${state.startupWarnings.size} تنبيه تشخيصي — راجع قسم الأدوات > الأمان للتفاصيل.",
              style = MaterialTheme.typography.bodySmall,
              color = HorusAmber,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      }

      item { Spacer(Modifier.height(8.dp)) }
    }
  }
}

@Composable
private fun HomeStatCard(
  title: String,
  value: String,
  subtitle: String,
  icon: ImageVector,
  accent: Color,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .clip(RoundedCornerShape(18.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
    shape = RoundedCornerShape(18.dp),
    color = HorusSlateElevated.copy(alpha = 0.84f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        color = accent,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun HomePrimaryActionCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  accent: Color,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .height(126.dp)
      .clip(RoundedCornerShape(18.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
    shape = RoundedCornerShape(18.dp),
    color = Color.Transparent,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.linearGradient(
            colors = listOf(
              HorusSlateElevated.copy(alpha = 0.90f),
              HorusObsidian.copy(alpha = 0.88f),
            ),
          ),
        )
        .padding(14.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = accent.copy(alpha = 0.16f),
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = icon,
              contentDescription = title,
              tint = accent,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}
