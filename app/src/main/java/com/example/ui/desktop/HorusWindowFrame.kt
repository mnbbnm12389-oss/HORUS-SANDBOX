package com.example.ui.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.core.model.WindowDisplayState
import com.example.sandboxprofile.desktop.DesktopWindowRecord
import com.example.ui.components.HorusBadgedAppIcon
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusCrimson
import com.example.ui.theme.HorusObsidian
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateDeep
import com.example.ui.theme.HorusSlateElevated
import kotlin.math.roundToInt

@Composable
fun HorusWindowFrame(
  window: DesktopWindowRecord,
  icon: ImageVector,
  zIndexValue: Float,
  contentScale: Float,
  onFocus: () -> Unit,
  onMoveByDp: (Float, Float) -> Unit,
  onResizeByDp: (Float, Float) -> Unit,
  onMinimize: () -> Unit,
  onToggleMaximize: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  appIcon: ImageBitmap? = null,
  showWorkProfileBadge: Boolean = false,
  content: @Composable () -> Unit,
) {
  val baseDensity = LocalDensity.current
  val isMaximized = window.windowState == WindowDisplayState.MAXIMIZED
  val borderColor by androidx.compose.animation.animateColorAsState(
    targetValue = if (window.isFocused) HorusAmber.copy(alpha = 0.85f) else HorusSlateBorder.copy(alpha = 0.78f),
    label = "horus_window_border_color",
  )
  val titleBarBg by androidx.compose.animation.animateColorAsState(
    targetValue = if (window.isFocused) HorusSlateElevated.copy(alpha = 0.96f) else HorusSlateDeep.copy(alpha = 0.90f),
    label = "horus_window_title_bg",
  )
  val elevationDp by androidx.compose.animation.core.animateDpAsState(
    targetValue = if (window.isFocused) 16.dp else 4.dp,
    label = "horus_window_elevation",
  )
  val frameShape = if (isMaximized) RoundedCornerShape(10.dp) else RoundedCornerShape(16.dp)

  val positioningModifier = if (isMaximized) {
    modifier
      .fillMaxSize()
      .zIndex(zIndexValue)
  } else {
    modifier
      .offset {
        IntOffset(
          x = (window.bounds.xDp * baseDensity.density).roundToInt(),
          y = (window.bounds.yDp * baseDensity.density).roundToInt(),
        )
      }
      .width(window.bounds.widthDp.dp)
      .height(window.bounds.heightDp.dp)
      .zIndex(zIndexValue)
  }

  Surface(
    modifier = positioningModifier
      .shadow(elevationDp, shape = frameShape)
      .pointerInput(window.windowId) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
          onFocus()
        }
      }
      .testTag("desktop_window_${window.windowId}"),
    shape = frameShape,
    color = HorusObsidian.copy(alpha = 0.90f),
    border = BorderStroke(if (window.isFocused) 1.5.dp else 1.dp, borderColor),
    tonalElevation = if (window.isFocused) 6.dp else 1.dp,
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Window Title Bar (draggable when NORMAL)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(titleBarBg)
            .then(
              if (!isMaximized) {
                Modifier.pointerInput(window.windowId, baseDensity.density) {
                  detectDragGestures(
                    onDragStart = { onFocus() },
                  ) { change, dragAmount ->
                    change.consume()
                    onMoveByDp(dragAmount.x / baseDensity.density, dragAmount.y / baseDensity.density)
                  }
                }
              } else {
                Modifier
              },
            )
            .padding(start = 10.dp, end = 4.dp)
            .testTag("window_titlebar_${window.windowId}"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          HorusBadgedAppIcon(
            packageName = window.appId,
            displayName = window.title,
            appIcon = appIcon,
            fallbackIcon = icon,
            showWorkProfileBadge = showWorkProfileBadge,
            iconSize = 24.dp,
            fallbackTint = if (window.isFocused) HorusAmber else MaterialTheme.colorScheme.onSurfaceVariant,
            badgeTestTag = "window_title_badge_${window.windowId}",
          )
          Spacer(Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = window.title,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${window.instanceId} • ${window.subtitle}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          WindowCaptionButton(
            icon = Icons.Filled.Minimize,
            contentDescription = "Minimize ${window.title}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            testTag = "window_minimize_${window.windowId}",
            onClick = onMinimize,
          )
          WindowCaptionButton(
            icon = if (isMaximized) Icons.Filled.FilterNone else Icons.Filled.CropSquare,
            contentDescription = if (isMaximized) "Restore ${window.title}" else "Maximize ${window.title}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            testTag = "window_maximize_${window.windowId}",
            onClick = onToggleMaximize,
          )
          WindowCaptionButton(
            icon = Icons.Filled.Close,
            contentDescription = "Close ${window.title}",
            tint = HorusCrimson,
            testTag = "window_close_${window.windowId}",
            onClick = onClose,
          )
        }

        HorizontalDivider(color = if (window.isFocused) HorusAmber.copy(alpha = 0.45f) else HorusSlateBorder)

        // Internal scaled window viewport
        CompositionLocalProvider(
          LocalDensity provides Density(
            density = (baseDensity.density * contentScale).coerceAtLeast(0.75f),
            fontScale = baseDensity.fontScale,
          ),
        ) {
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .background(HorusObsidian),
          ) {
            content()
          }
        }
      }

      // Corner Resize Grip when in NORMAL floating mode
      if (!isMaximized) {
        Box(
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .pointerInput(window.windowId, baseDensity.density) {
              detectDragGestures(
                onDragStart = { onFocus() },
              ) { change, dragAmount ->
                change.consume()
                onResizeByDp(dragAmount.x / baseDensity.density, dragAmount.y / baseDensity.density)
              }
            }
            .testTag("window_resize_${window.windowId}"),
          contentAlignment = Alignment.BottomEnd,
        ) {
          Surface(
            modifier = Modifier
              .padding(6.dp)
              .size(20.dp),
            shape = RoundedCornerShape(6.dp),
            color = HorusSlateElevated.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, HorusAmber.copy(alpha = 0.5f)),
          ) {
            Icon(
              imageVector = Icons.Filled.OpenInFull,
              contentDescription = "Resize ${window.title}",
              tint = HorusAmber,
              modifier = Modifier.padding(3.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun WindowCaptionButton(
  icon: ImageVector,
  contentDescription: String,
  tint: androidx.compose.ui.graphics.Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .size(48.dp)
      .clickable(onClick = onClick)
      .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = tint,
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
fun WindowDragHandlePill(
  text: String,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(Icons.Filled.DragHandle, contentDescription = null, tint = HorusAmber, modifier = Modifier.size(14.dp))
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
