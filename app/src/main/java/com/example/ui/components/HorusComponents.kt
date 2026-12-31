package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusAmberContainer
import com.example.ui.theme.HorusCyan
import com.example.ui.theme.HorusCyanContainer
import com.example.ui.theme.HorusEmerald
import com.example.ui.theme.HorusEmeraldContainer
import com.example.ui.theme.HorusCrimson
import com.example.ui.theme.HorusCrimsonContainer
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateDeep
import com.example.ui.theme.HorusSlateElevated
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HorusTone(val accent: Color, val container: Color) {
  AMBER(HorusAmber, HorusAmberContainer),
  CYAN(HorusCyan, HorusCyanContainer),
  EMERALD(HorusEmerald, HorusEmeraldContainer),
  CRIMSON(HorusCrimson, HorusCrimsonContainer),
}

@Composable
fun HorusPanel(
  modifier: Modifier = Modifier,
  borderColor: Color = HorusSlateBorder,
  containerColor: Color = HorusSlateDeep,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      content = content,
    )
  }
}

@Composable
fun HorusSectionHeader(
  title: String,
  subtitle: String? = null,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onBackground,
    )
    if (!subtitle.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun HorusStatusBadge(
  label: String,
  tone: HorusTone,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = tone.container,
    border = BorderStroke(1.dp, tone.accent.copy(alpha = 0.45f)),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = tone.accent,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
fun HorusMetricTile(
  label: String,
  value: String,
  caption: String,
  icon: ImageVector,
  tone: HorusTone,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = HorusSlateElevated,
    border = BorderStroke(1.dp, HorusSlateBorder),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = tone.accent,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        color = tone.accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = caption,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun HorusNoticeBanner(
  title: String,
  message: String,
  tone: HorusTone = HorusTone.AMBER,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = tone.container,
    border = BorderStroke(1.dp, tone.accent.copy(alpha = 0.4f)),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = Icons.Outlined.Info,
        contentDescription = null,
        tint = tone.accent,
        modifier = Modifier.size(20.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = tone.accent,
        )
        Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }
    }
  }
}

@Composable
fun HorusEmptyState(
  icon: ImageVector,
  title: String,
  description: String,
  modifier: Modifier = Modifier,
) {
  HorusPanel(modifier = modifier) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = HorusAmber,
        modifier = Modifier.size(36.dp),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

fun formatBytes(bytes: Long): String {
  if (bytes < 1024L) return "$bytes B"
  val kb = bytes / 1024.0
  if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
  val mb = kb / 1024.0
  if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
  val gb = mb / 1024.0
  return String.format(Locale.US, "%.2f GB", gb)
}

fun formatTimestamp(epochMs: Long): String {
  if (epochMs <= 0L) return "Never"
  return SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US).format(Date(epochMs))
}

@Composable
fun HorusGlassPanel(
  modifier: Modifier = Modifier,
  borderColor: Color = HorusSlateBorder.copy(alpha = 0.85f),
  containerColor: Color = HorusSlateDeep.copy(alpha = 0.84f),
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
    tonalElevation = 1.dp,
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      content = content,
    )
  }
}

@Composable
fun HorusConfirmDialog(
  title: String,
  message: String,
  confirmLabel: String,
  dismissLabel: String = "إلغاء",
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  isDestructive: Boolean = false,
) {
  androidx.compose.material3.AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = HorusSlateElevated,
    title = { Text(title, style = MaterialTheme.typography.titleLarge) },
    text = { Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
    confirmButton = {
      androidx.compose.material3.Button(
        onClick = onConfirm,
        colors = if (isDestructive) {
          androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = HorusCrimson, contentColor = Color.White)
        } else {
          androidx.compose.material3.ButtonDefaults.buttonColors()
        },
      ) {
        Text(confirmLabel)
      }
    },
    dismissButton = {
      androidx.compose.material3.TextButton(onClick = onDismiss) {
        Text(dismissLabel)
      }
    },
  )
}

