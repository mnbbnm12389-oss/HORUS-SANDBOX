package com.example.ui.components

import android.graphics.Canvas as AndroidCanvas
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.ImageView
import androidx.annotation.RawRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusAmberBright
import com.example.ui.theme.HorusCyan
import com.example.ui.theme.HorusObsidian
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class AmbientParticle(
  val xFraction: Float,
  val baseYFraction: Float,
  val speedMultiplier: Float,
  val radiusPx: Float,
  val isGold: Boolean,
  val phase: Float,
)

/**
 * Seamless animated background for HORUS SANDBOX.
 *
 * Uses the official attached animated GIF (`R.raw.horus_animated_bg`) verbatim as the primary
 * full-frame visual layer (golden futuristic falcon, HORUS SANDBOX logo, circular blue/gold
 * platform, and the six system symbols), enhanced with restrained low-opacity ambient lighting
 * (soft platform glow pulse, gentle golden/cyan orbital arcs, drifting micro-particles, and
 * subtle metallic sweep) plus a balanced dark blue-obsidian readability scrim so foreground
 * windows, text, and controls remain sharp and legible.
 */
@Composable
fun HorusAnimatedBackground(
  modifier: Modifier = Modifier,
  @RawRes gifResId: Int = R.raw.horus_animated_bg,
) {
  val infinite = rememberInfiniteTransition(label = "horus_bg_ambient")

  // Smooth slow seamless cycles (zero harsh jumps or strobing)
  val orbitPhase by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 18000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "horus_bg_orbit",
  )
  val reverseOrbitPhase by infinite.animateFloat(
    initialValue = 360f,
    targetValue = 0f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 24000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "horus_bg_orbit_rev",
  )
  val pulsePhase by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 4200, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "horus_bg_pulse",
  )
  val particlePhase by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 14000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "horus_bg_particles",
  )
  val sheenPhase by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 11000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "horus_bg_sheen",
  )

  val particles = remember {
    listOf(
      AmbientParticle(0.14f, 0.85f, 1.0f, 2.2f, false, 0.0f),
      AmbientParticle(0.24f, 0.72f, 0.8f, 1.8f, true, 0.18f),
      AmbientParticle(0.32f, 0.90f, 1.15f, 2.4f, false, 0.34f),
      AmbientParticle(0.41f, 0.78f, 0.9f, 1.6f, true, 0.51f),
      AmbientParticle(0.49f, 0.88f, 1.05f, 2.5f, false, 0.67f),
      AmbientParticle(0.58f, 0.74f, 0.85f, 1.9f, true, 0.82f),
      AmbientParticle(0.67f, 0.86f, 1.1f, 2.3f, false, 0.12f),
      AmbientParticle(0.76f, 0.70f, 0.95f, 1.7f, true, 0.43f),
      AmbientParticle(0.84f, 0.82f, 1.0f, 2.2f, false, 0.59f),
      AmbientParticle(0.20f, 0.52f, 0.7f, 1.5f, false, 0.73f),
      AmbientParticle(0.80f, 0.48f, 0.75f, 1.6f, false, 0.28f),
      AmbientParticle(0.52f, 0.60f, 0.65f, 1.4f, true, 0.91f),
    )
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(
            Color(0xFF061020),
            Color(0xFF091B34),
            Color(0xFF061020),
          ),
        ),
      )
      .testTag("horus_animated_background"),
  ) {
    // Layer 1: Exact attached animated GIF playing seamlessly full-frame
    AndroidView(
      factory = { context ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = null
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            val drawable = decodeAnimatedGifDrawable(context.resources, gifResId)
            if (drawable != null) {
              setImageDrawable(drawable)
              if (drawable is AnimatedImageDrawable) {
                drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                drawable.start()
              }
            }
          }
        } else {
          LegacyGifLoopView(context, gifResId).apply {
            contentDescription = null
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
          }
        }
      },
      onRelease = { view ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && view is ImageView) {
          (view.drawable as? AnimatedImageDrawable)?.stop()
        }
      },
      modifier = Modifier.fillMaxSize(),
    )

    // Layer 2: Subtle deep blue/gold atmospheric shimmer & living energy trails
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      val center = Offset(w * 0.5f, h * 0.5f)
      val platformCenter = Offset(w * 0.5f, h * 0.84f)
      val pulseAlpha = 0.08f + (pulsePhase * 0.10f)

      // Soft blue energy pulse rising gently beneath the falcon / platform
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            HorusCyan.copy(alpha = pulseAlpha * 1.35f),
            Color(0xFF0EA5E9).copy(alpha = pulseAlpha * 0.55f),
            Color.Transparent,
          ),
          center = platformCenter,
          radius = w.coerceAtLeast(h) * 0.36f,
        ),
        center = platformCenter,
        radius = w.coerceAtLeast(h) * 0.36f,
      )

      // Subtle golden light trail sweeping slowly around the circular platform rim
      val ringW = w * 0.62f
      val ringH = h * 0.11f
      val ringTopLeft = Offset(platformCenter.x - ringW / 2f, platformCenter.y - ringH / 2f)
      drawArc(
        color = HorusAmberBright.copy(alpha = 0.22f),
        startAngle = orbitPhase,
        sweepAngle = 52f,
        useCenter = false,
        topLeft = ringTopLeft,
        size = Size(ringW, ringH),
        style = Stroke(width = 2.6f),
      )
      drawArc(
        color = HorusCyan.copy(alpha = 0.20f),
        startAngle = reverseOrbitPhase,
        sweepAngle = 68f,
        useCenter = false,
        topLeft = Offset(ringTopLeft.x + w * 0.05f, ringTopLeft.y + h * 0.01f),
        size = Size(ringW - w * 0.10f, ringH - h * 0.02f),
        style = Stroke(width = 1.8f),
      )

      // Gentle holographic outer ring aura around the falcon crest (keeps logo sharp & still)
      val crestRadius = minOf(w, h) * 0.33f
      val crestCenter = Offset(center.x, h * 0.43f)
      rotate(degrees = orbitPhase, pivot = crestCenter) {
        drawArc(
          color = HorusCyan.copy(alpha = 0.13f),
          startAngle = 0f,
          sweepAngle = 46f,
          useCenter = false,
          topLeft = Offset(crestCenter.x - crestRadius, crestCenter.y - crestRadius),
          size = Size(crestRadius * 2f, crestRadius * 2f),
          style = Stroke(width = 2.2f),
        )
        drawArc(
          color = HorusAmber.copy(alpha = 0.13f),
          startAngle = 180f,
          sweepAngle = 42f,
          useCenter = false,
          topLeft = Offset(crestCenter.x - crestRadius, crestCenter.y - crestRadius),
          size = Size(crestRadius * 2f, crestRadius * 2f),
          style = Stroke(width = 2.2f),
        )
      }

      // Very subtle metallic light reflection gliding diagonally across the upper center
      val sheenX = -w * 0.4f + (sheenPhase * w * 1.8f)
      drawRect(
        brush = Brush.linearGradient(
          colors = listOf(
            Color.Transparent,
            HorusAmberBright.copy(alpha = 0.045f),
            HorusCyan.copy(alpha = 0.055f),
            Color.Transparent,
          ),
          start = Offset(sheenX - w * 0.14f, 0f),
          end = Offset(sheenX + w * 0.14f, h * 0.65f),
        ),
        size = size,
      )

      // Gentle holographic shimmer at left and right system-icon rails
      val railGlow = 0.05f + (pulsePhase * 0.06f)
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(HorusCyan.copy(alpha = railGlow), Color.Transparent),
          center = Offset(w * 0.10f, h * 0.45f),
          radius = w * 0.25f,
        ),
        center = Offset(w * 0.10f, h * 0.45f),
        radius = w * 0.25f,
      )
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(HorusCyan.copy(alpha = railGlow), Color.Transparent),
          center = Offset(w * 0.90f, h * 0.45f),
          radius = w * 0.25f,
        ),
        center = Offset(w * 0.90f, h * 0.45f),
        radius = w * 0.25f,
      )

      // Floating glowing micro-particles rising seamlessly
      for (p in particles) {
        val progress = (particlePhase * p.speedMultiplier + p.phase) % 1f
        val y = h * (1.02f - progress * 0.95f)
        val sway = sin((progress * 2f * PI).toDouble()).toFloat() * (w * 0.015f)
        val x = w * p.xFraction + sway
        val fade = sin((progress * PI).toDouble()).toFloat().coerceIn(0f, 1f)
        val color = if (p.isGold) HorusAmberBright else HorusCyan
        drawCircle(
          color = color.copy(alpha = 0.42f * fade),
          radius = p.radiusPx * 2.2f,
          center = Offset(x, y),
        )
        drawCircle(
          color = Color.White.copy(alpha = 0.55f * fade),
          radius = p.radiusPx * 0.75f,
          center = Offset(x, y),
        )
      }

      // Soft ambient edge blue arc sway on the sides (subtle cosine breathing)
      val breathe = (cos((particlePhase * 2f * PI).toDouble()).toFloat() * 0.5f + 0.5f)
      drawRect(
        brush = Brush.verticalGradient(
          colors = listOf(
            HorusObsidian.copy(alpha = 0.34f),
            HorusObsidian.copy(alpha = 0.16f + breathe * 0.04f),
            HorusObsidian.copy(alpha = 0.38f),
          ),
        ),
        size = size,
      )
    }
  }
}

private fun decodeAnimatedGifDrawable(
  resources: android.content.res.Resources,
  @RawRes gifResId: Int,
): Drawable? {
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    return runCatching {
      val source = ImageDecoder.createSource(resources, gifResId)
      ImageDecoder.decodeDrawable(source)
    }.getOrNull()
  }
  return null
}

/**
 * Lightweight seamless looping GIF fallback for Android 7.0–8.1 (API 24–27).
 */
@Suppress("DEPRECATION")
private class LegacyGifLoopView(
  context: android.content.Context,
  @RawRes gifResId: Int,
) : View(context) {
  private val movie: Movie? = runCatching {
    context.resources.openRawResource(gifResId).use { Movie.decodeStream(it) }
  }.getOrNull()
  private var startMs: Long = SystemClock.uptimeMillis()

  override fun onDraw(canvas: AndroidCanvas) {
    super.onDraw(canvas)
    val m = movie ?: return
    val duration = m.duration().takeIf { it > 0 } ?: 1200
    val relTime = ((SystemClock.uptimeMillis() - startMs) % duration).toInt()
    m.setTime(relTime)

    val viewW = width.toFloat()
    val viewH = height.toFloat()
    val movieW = m.width().toFloat().coerceAtLeast(1f)
    val movieH = m.height().toFloat().coerceAtLeast(1f)
    val scale = maxOf(viewW / movieW, viewH / movieH)
    val dx = (viewW - movieW * scale) / 2f
    val dy = (viewH - movieH * scale) / 2f

    canvas.save()
    canvas.translate(dx, dy)
    canvas.scale(scale, scale)
    m.draw(canvas, 0f, 0f)
    canvas.restore()
    postInvalidateOnAnimation()
  }
}
