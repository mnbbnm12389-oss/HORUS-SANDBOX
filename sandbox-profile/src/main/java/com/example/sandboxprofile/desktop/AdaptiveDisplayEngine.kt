package com.example.sandboxprofile.desktop

import com.example.core.model.DesktopOrientationPreference
import com.example.core.model.VirtualDisplayProfileState
import kotlin.math.max
import kotlin.math.min

enum class DeviceFormFactor(val label: String) {
  SMALL_PHONE("Compact Phone"),
  LARGE_PHONE("Large Phone"),
  TABLET_OR_LANDSCAPE("Tablet / Desktop"),
}

data class WindowBoundsDp(
  val xDp: Float,
  val yDp: Float,
  val widthDp: Float,
  val heightDp: Float,
)

data class WorkspaceViewport(
  val widthDp: Float,
  val heightDp: Float,
  val physicalWidthDp: Float,
  val physicalHeightDp: Float,
  val isLandscape: Boolean,
  val formFactor: DeviceFormFactor,
  val minWindowWidthDp: Float,
  val minWindowHeightDp: Float,
  val defaultWindowWidthDp: Float,
  val defaultWindowHeightDp: Float,
  val densityScale: Float,
)

object AdaptiveDisplayEngine {

  fun computeViewport(
    physicalWidthDp: Float,
    physicalHeightDp: Float,
    displayProfile: VirtualDisplayProfileState = VirtualDisplayProfileState(),
  ): WorkspaceViewport {
    val safePhysW = physicalWidthDp.coerceAtLeast(240f)
    val safePhysH = physicalHeightDp.coerceAtLeast(260f)

    // Apply Virtual Display Profile width/height if set, bounded safely inside physical host viewport
    var effectiveW = if (displayProfile.virtualWidthDp > 0) {
      displayProfile.virtualWidthDp.toFloat().coerceIn(240f, safePhysW)
    } else {
      safePhysW
    }
    var effectiveH = if (displayProfile.virtualHeightDp > 0) {
      displayProfile.virtualHeightDp.toFloat().coerceIn(260f, safePhysH)
    } else {
      safePhysH
    }

    // Honor desktop workspace orientation preference inside the workspace container
    when (displayProfile.orientationPreference) {
      DesktopOrientationPreference.PORTRAIT -> {
        if (effectiveW > effectiveH) {
          effectiveW = (effectiveH * 0.75f).coerceIn(240f, safePhysW)
        }
      }
      DesktopOrientationPreference.LANDSCAPE -> {
        if (effectiveH > effectiveW) {
          effectiveH = (effectiveW * 0.75f).coerceIn(240f, safePhysH)
        }
      }
      DesktopOrientationPreference.AUTO -> Unit
    }

    val isLandscape = effectiveW >= effectiveH
    val formFactor = when {
      effectiveW < 380f -> DeviceFormFactor.SMALL_PHONE
      effectiveW < 600f -> DeviceFormFactor.LARGE_PHONE
      else -> DeviceFormFactor.TABLET_OR_LANDSCAPE
    }

    val (minW, minH) = when (formFactor) {
      DeviceFormFactor.SMALL_PHONE -> 210f to 180f
      DeviceFormFactor.LARGE_PHONE -> 240f to 200f
      DeviceFormFactor.TABLET_OR_LANDSCAPE -> 280f to 220f
    }

    val clampedMinW = min(minW, effectiveW)
    val clampedMinH = min(minH, effectiveH)

    val defaultW = when (formFactor) {
      DeviceFormFactor.SMALL_PHONE -> (effectiveW - 12f).coerceIn(clampedMinW, effectiveW)
      DeviceFormFactor.LARGE_PHONE -> (effectiveW - 28f).coerceIn(clampedMinW, min(390f, effectiveW))
      DeviceFormFactor.TABLET_OR_LANDSCAPE -> (effectiveW * 0.56f).coerceIn(clampedMinW, min(560f, effectiveW))
    }

    val defaultH = when (formFactor) {
      DeviceFormFactor.SMALL_PHONE -> (effectiveH * 0.78f).coerceIn(clampedMinH, effectiveH)
      DeviceFormFactor.LARGE_PHONE -> (effectiveH * 0.72f).coerceIn(clampedMinH, effectiveH)
      DeviceFormFactor.TABLET_OR_LANDSCAPE -> (effectiveH * 0.76f).coerceIn(clampedMinH, effectiveH)
    }

    return WorkspaceViewport(
      widthDp = effectiveW,
      heightDp = effectiveH,
      physicalWidthDp = safePhysW,
      physicalHeightDp = safePhysH,
      isLandscape = isLandscape,
      formFactor = formFactor,
      minWindowWidthDp = clampedMinW,
      minWindowHeightDp = clampedMinH,
      defaultWindowWidthDp = defaultW,
      defaultWindowHeightDp = defaultH,
      densityScale = displayProfile.densityScale,
    )
  }

  fun clampBounds(
    bounds: WindowBoundsDp,
    viewport: WorkspaceViewport,
  ): WindowBoundsDp {
    val maxW = viewport.widthDp.coerceAtLeast(120f)
    val maxH = viewport.heightDp.coerceAtLeast(120f)
    val minW = min(viewport.minWindowWidthDp, maxW)
    val minH = min(viewport.minWindowHeightDp, maxH)

    val clampedW = bounds.widthDp.coerceIn(minW, maxW)
    val clampedH = bounds.heightDp.coerceIn(minH, maxH)
    val maxX = max(0f, maxW - clampedW)
    val maxY = max(0f, maxH - clampedH)

    return WindowBoundsDp(
      xDp = bounds.xDp.coerceIn(0f, maxX),
      yDp = bounds.yDp.coerceIn(0f, maxY),
      widthDp = clampedW,
      heightDp = clampedH,
    )
  }

  fun createCascadedBounds(
    viewport: WorkspaceViewport,
    cascadeIndex: Int,
    preferredWidthDp: Float? = null,
    preferredHeightDp: Float? = null,
  ): WindowBoundsDp {
    val w = preferredWidthDp?.takeIf { it > 0f } ?: viewport.defaultWindowWidthDp
    val h = preferredHeightDp?.takeIf { it > 0f } ?: viewport.defaultWindowHeightDp
    val step = 22f * (cascadeIndex % 5)
    val startX = if (viewport.formFactor == DeviceFormFactor.SMALL_PHONE) 6f else 14f + step
    val startY = if (viewport.formFactor == DeviceFormFactor.SMALL_PHONE) 6f else 14f + step
    return clampBounds(
      bounds = WindowBoundsDp(xDp = startX, yDp = startY, widthDp = w, heightDp = h),
      viewport = viewport,
    )
  }

  fun createTiledPairBounds(viewport: WorkspaceViewport): Pair<WindowBoundsDp, WindowBoundsDp> {
    return if (viewport.widthDp >= 560f) {
      val gap = 8f
      val halfW = ((viewport.widthDp - gap * 3f) / 2f).coerceAtLeast(viewport.minWindowWidthDp)
      val fullH = (viewport.heightDp - gap * 2f).coerceAtLeast(viewport.minWindowHeightDp)
      val left = clampBounds(WindowBoundsDp(gap, gap, halfW, fullH), viewport)
      val right = clampBounds(WindowBoundsDp(gap * 2f + halfW, gap, halfW, fullH), viewport)
      left to right
    } else {
      val gap = 6f
      val fullW = (viewport.widthDp - gap * 2f).coerceAtLeast(viewport.minWindowWidthDp)
      val halfH = ((viewport.heightDp - gap * 3f) / 2f).coerceAtLeast(viewport.minWindowHeightDp)
      val top = clampBounds(WindowBoundsDp(gap, gap, fullW, halfH), viewport)
      val bottom = clampBounds(WindowBoundsDp(gap, gap * 2f + halfH, fullW, halfH), viewport)
      top to bottom
    }
  }
}
