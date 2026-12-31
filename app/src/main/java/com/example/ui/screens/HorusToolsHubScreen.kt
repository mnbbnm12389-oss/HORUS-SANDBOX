package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sandboxprofile.ProfileCapabilityState
import com.example.ui.HorusUiState
import com.example.ui.components.HorusGlassPanel
import com.example.ui.components.HorusStatusBadge
import com.example.ui.components.HorusTone
import com.example.ui.navigation.HorusScreen
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusCyan
import com.example.ui.theme.HorusEmerald

@Composable
fun HorusToolsHubScreen(
  state: HorusUiState,
  onOpenScreen: (HorusScreen) -> Unit,
  onOpenDisplaySettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var advancedExpanded by rememberSaveable { mutableStateOf(false) }
  val wpActive = state.workProfileStatus?.capabilityState == ProfileCapabilityState.PROFILE_OWNER_ACTIVE &&
    state.workProfileStatus.isRunningInsideManagedProfile

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp)
        .testTag("horus_tools_hub_screen"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "الأدوات والإعدادات",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "مرتبة بوضوح بين الأدوات الأساسية والصيانة والخيارات المتقدمة.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Primary Tools
      item {
        ToolsGroupHeader("الأدوات الأساسية")
      }
      item {
        HorusGlassPanel {
          ToolRowItem(
            title = "فحص وتثبيت APK / Split",
            subtitle = "معالج خطوة بخطوة قبل التثبيت في Work Profile",
            icon = Icons.Filled.InstallMobile,
            accent = HorusAmber,
            onClick = { onOpenScreen(HorusScreen.INSTALL_CENTER) },
            testTag = "tools_item_install_center",
          )
          ToolRowItem(
            title = "إعداد بيئة Work Profile",
            subtitle = if (wpActive) "مفعّل وجاهز لعزل التطبيقات" else "غير مفعّل — ابدأ التفعيل الرسمي",
            icon = Icons.Filled.Layers,
            accent = if (wpActive) HorusEmerald else HorusAmber,
            badgeText = if (wpActive) "مفعّل" else "مطلوب",
            badgeTone = if (wpActive) HorusTone.EMERALD else HorusTone.AMBER,
            onClick = { onOpenScreen(HorusScreen.VIRTUAL_ENVIRONMENT) },
            testTag = "tools_item_virtual_env",
          )
          ToolRowItem(
            title = "مدير ملفات Vault",
            subtitle = "استعراض الخزنة والتحكم ببوابة ملفات الهاتف",
            icon = Icons.Filled.Folder,
            accent = HorusCyan,
            onClick = { onOpenScreen(HorusScreen.FILE_MANAGER) },
            testTag = "tools_item_file_manager",
          )
        }
      }

      // Management & Settings
      item {
        ToolsGroupHeader("الإدارة والصيانة")
      }
      item {
        HorusGlassPanel {
          ToolRowItem(
            title = "الإعدادات",
            subtitle = "سياسات الأمان والتوقيع والوصول للملفات",
            icon = Icons.Filled.Settings,
            accent = HorusCyan,
            onClick = { onOpenScreen(HorusScreen.SETTINGS) },
            testTag = "tools_item_settings",
          )
          ToolRowItem(
            title = "النسخ الاحتياطي والاستعادة",
            subtitle = "${state.backups.size} نسخة محفوظة",
            icon = Icons.Filled.Backup,
            accent = HorusEmerald,
            onClick = { onOpenScreen(HorusScreen.BACKUP_RESTORE) },
            testTag = "tools_item_backup",
          )
          ToolRowItem(
            title = "مركز الأمان والسجلات",
            subtitle = "تدقيق الحزم وسجل الأحداث الأمنية",
            icon = Icons.Filled.Security,
            accent = HorusAmber,
            onClick = { onOpenScreen(HorusScreen.SECURITY_CENTER) },
            testTag = "tools_item_security",
          )
          ToolRowItem(
            title = "إعدادات العرض وسطح المكتب",
            subtitle = "دقة سطح المكتب وحجم النوافذ والشبكة",
            icon = Icons.Filled.DisplaySettings,
            accent = HorusCyan,
            onClick = onOpenDisplaySettings,
            testTag = "tools_item_display_settings",
          )
        }
      }

      // Expandable Advanced Section (zero clutter for regular users, all features preserved!)
      item {
        HorusGlassPanel(
          modifier = Modifier.testTag("tools_advanced_section"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable { advancedExpanded = !advancedExpanded }
              .padding(vertical = 4.dp)
              .testTag("tools_advanced_toggle"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "خيارات متقدمة",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = "إدارة النسخ، الجذر الافتراضي، وفحص خدمات Google",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(
              imageVector = if (advancedExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
              contentDescription = if (advancedExpanded) "إخفاء" else "عرض",
              tint = HorusAmber,
            )
          }

          AnimatedVisibility(visible = advancedExpanded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Spacer(Modifier.height(4.dp))
              ToolRowItem(
                title = "مدير النسخ (Clone Manager)",
                subtitle = "إدارة تسجيل النسخ المنفصلة داخل Work Profile",
                icon = Icons.Filled.ContentCopy,
                accent = HorusCyan,
                onClick = { onOpenScreen(HorusScreen.CLONE_MANAGER) },
                testTag = "tools_item_clone_manager",
              )
              ToolRowItem(
                title = "الجذر الافتراضي (Virtual Root)",
                subtitle = "سياسات SU محلية داخل العزل فقط",
                icon = Icons.Filled.AdminPanelSettings,
                accent = HorusAmber,
                onClick = { onOpenScreen(HorusScreen.VIRTUAL_ROOT) },
                testTag = "tools_item_virtual_root",
              )
              ToolRowItem(
                title = "تشخيص خدمات Google (GMS)",
                subtitle = "حالة Google Play Services الحقيقية على الجهاز",
                icon = Icons.Filled.VerifiedUser,
                accent = HorusEmerald,
                onClick = { onOpenScreen(HorusScreen.GOOGLE_SERVICES) },
                testTag = "tools_item_gms",
              )
            }
          }
        }
      }

      item { Spacer(Modifier.height(8.dp)) }
    }
  }
}

@Composable
private fun ToolsGroupHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    color = HorusAmber,
    modifier = Modifier.padding(top = 4.dp, start = 2.dp),
  )
}

@Composable
private fun ToolRowItem(
  title: String,
  subtitle: String,
  icon: ImageVector,
  accent: Color,
  onClick: () -> Unit,
  testTag: String,
  badgeText: String? = null,
  badgeTone: HorusTone = HorusTone.AMBER,
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
    shape = RoundedCornerShape(14.dp),
    color = Color.Transparent,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.16f)),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.15f),
        modifier = Modifier.size(40.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (badgeText != null) {
        HorusStatusBadge(label = badgeText, tone = badgeTone)
      }
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}
