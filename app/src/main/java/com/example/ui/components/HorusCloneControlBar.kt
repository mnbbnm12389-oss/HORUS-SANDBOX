package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusCrimson
import com.example.ui.theme.HorusCyan
import com.example.ui.theme.HorusEmerald
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateDeep

data class RecentCloneSession(
  val packageName: String,
  val displayName: String,
  val canLaunchRealApp: Boolean,
  val lastDispatchedAt: Long,
)

/**
 * Compact HORUS execution control surface shown only while managing active/recent real clone
 * sessions or capturing a runtime launch error. Diagnostics remain hidden unless requested
 * or when an actual launch fails.
 */
@Composable
fun HorusCloneControlBar(
  activeSession: RecentCloneSession?,
  recentSessions: List<RecentCloneSession>,
  lastRuntimeError: String?,
  appIcons: Map<String, ImageBitmap>,
  onBack: () -> Unit,
  onHome: () -> Unit,
  onSelectRecent: (RecentCloneSession) -> Unit,
  onCloseSession: () -> Unit,
  onReportError: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (activeSession == null && lastRuntimeError.isNullOrBlank()) return

  var showRecentsDialog by remember { mutableStateOf(false) }
  var showErrorDialog by remember { mutableStateOf(false) }

  if (showRecentsDialog) {
    AlertDialog(
      onDismissRequest = { showRecentsDialog = false },
      containerColor = HorusSlateDeep,
      title = { Text("التطبيقات المستنسخة الأخيرة") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (recentSessions.isEmpty()) {
            Text(
              text = "لا توجد جلسات تشغيل حديثة بعد.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            recentSessions.forEach { session ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, HorusSlateBorder),
                onClick = {
                  showRecentsDialog = false
                  onSelectRecent(session)
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("control_recent_item_${session.packageName}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  HorusBadgedAppIcon(
                    packageName = session.packageName,
                    displayName = session.displayName,
                    appIcon = appIcons[session.packageName],
                    showWorkProfileBadge = session.canLaunchRealApp,
                    iconSize = 36.dp,
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(session.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      text = if (session.canLaunchRealApp) "Work Profile" else "مهيّأ تخزينيًا فقط",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (session.canLaunchRealApp) HorusEmerald else HorusAmber,
                    )
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showRecentsDialog = false }) {
          Text("إغلاق")
        }
      },
    )
  }

  if (showErrorDialog) {
    val errDetail = lastRuntimeError?.ifBlank { "لم يتم تسجيل خطأ تشغيل حتى الآن." }
      ?: "لم يتم تسجيل خطأ تشغيل حتى الآن."
    AlertDialog(
      onDismissRequest = { showErrorDialog = false },
      containerColor = HorusSlateDeep,
      title = { Text("تقرير خطأ التشغيل") },
      text = {
        Text(
          text = errDetail,
          style = MaterialTheme.typography.bodySmall,
          color = if (!lastRuntimeError.isNullOrBlank()) HorusAmber else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showErrorDialog = false
            onReportError(errDetail)
          },
          modifier = Modifier.testTag("control_bar_send_error_btn"),
        ) {
          Text("حفظ في السجل")
        }
      },
      dismissButton = {
        TextButton(onClick = { showErrorDialog = false }) {
          Text("إلغاء")
        }
      },
    )
  }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = HorusSlateDeep.copy(alpha = 0.96f),
    border = BorderStroke(
      width = 1.dp,
      color = if (!lastRuntimeError.isNullOrBlank()) HorusCrimson.copy(alpha = 0.65f) else HorusCyan.copy(alpha = 0.5f),
    ),
    tonalElevation = 6.dp,
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 6.dp)
      .testTag("horus_clone_control_bar"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.testTag("control_bar_back_btn"),
      ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = HorusCyan)
      }
      IconButton(
        onClick = onHome,
        modifier = Modifier.testTag("control_bar_home_btn"),
      ) {
        Icon(Icons.Filled.Home, contentDescription = "العودة إلى HORUS", tint = HorusAmber)
      }

      Column(
        modifier = Modifier
          .weight(1f)
          .padding(horizontal = 4.dp),
      ) {
        Text(
          text = activeSession?.displayName ?: "تنبيه تشغيل",
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = if (!lastRuntimeError.isNullOrBlank() && activeSession == null) HorusCrimson else MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = when {
            !lastRuntimeError.isNullOrBlank() -> lastRuntimeError
            activeSession?.canLaunchRealApp == true -> "تم إرسال طلب التشغيل إلى Work Profile"
            else -> "لا يوجد محرك تشغيل فعلي متاح"
          },
          style = MaterialTheme.typography.labelSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = if (!lastRuntimeError.isNullOrBlank()) HorusAmber else HorusEmerald,
        )
      }

      IconButton(
        onClick = { showRecentsDialog = true },
        modifier = Modifier.testTag("control_bar_recents_btn"),
      ) {
        Icon(Icons.Filled.History, contentDescription = "التطبيقات الحديثة", tint = HorusCyan)
      }
      IconButton(
        onClick = { showErrorDialog = true },
        modifier = Modifier.testTag("control_bar_error_btn"),
      ) {
        Icon(
          Icons.Filled.BugReport,
          contentDescription = "تقرير خطأ التشغيل",
          tint = if (!lastRuntimeError.isNullOrBlank()) HorusCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      IconButton(
        onClick = onCloseSession,
        modifier = Modifier.testTag("control_bar_close_btn"),
      ) {
        Icon(Icons.Filled.Close, contentDescription = "إغلاق الشريط", tint = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      Spacer(Modifier.width(2.dp))
    }
  }
}
