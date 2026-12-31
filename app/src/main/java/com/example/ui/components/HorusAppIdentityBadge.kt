package com.example.ui.components

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.sandboxprofile.WorkProfileManager
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusObsidian
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateElevated
import java.io.File

/**
 * Miniature exact copy of the official HORUS SANDBOX launcher icon
 * (reusing R.drawable.ic_horus_emblem_1798715425510 over #0D1218 launcher background
 * inside the circular adaptive icon silhouette).
 * Never designed as a new logo, letter, or generic briefcase.
 */
@Composable
fun HorusWorkProfileBadge(
  badgeSize: Dp,
  modifier: Modifier = Modifier,
  testTag: String? = null,
) {
  val rimWidth = (badgeSize * 0.08f).coerceIn(0.8.dp, 1.5.dp)
  val tagMod = if (testTag != null) modifier.testTag(testTag) else modifier

  Surface(
    modifier = tagMod
      .size(badgeSize)
      .semantics {
        role = Role.Image
        contentDescription = "Installed in HORUS Work Profile"
      },
    shape = CircleShape,
    color = HorusObsidian,
    border = BorderStroke(rimWidth, HorusObsidian),
    shadowElevation = 2.dp,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(rimWidth * 0.4f)
        .clip(CircleShape)
        .border(0.5.dp, HorusSlateBorder.copy(alpha = 0.85f), CircleShape)
        .background(HorusObsidian),
      contentAlignment = Alignment.Center,
    ) {
      Image(
        painter = painterResource(id = R.drawable.ic_horus_emblem_1798715425510),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

/**
 * Reusable Jetpack Compose icon container that keeps the original application icon clearly
 * recognizable and renders the exact miniature HORUS badge centered at the bottom ONLY when
 * [showWorkProfileBadge] is verified true.
 */
@Composable
fun HorusBadgedAppIcon(
  packageName: String,
  displayName: String,
  appIcon: ImageBitmap? = null,
  fallbackIcon: ImageVector = Icons.Filled.Layers,
  showWorkProfileBadge: Boolean = false,
  iconSize: Dp = 44.dp,
  fallbackTint: Color = HorusAmber,
  contentDescription: String? = displayName,
  modifier: Modifier = Modifier,
  badgeTestTag: String? = null,
) {
  val badgeSize = (iconSize * 0.36f).coerceAtLeast(10.dp)
  val badgeOverhang = if (showWorkProfileBadge) (badgeSize * 0.22f) else 0.dp
  val cornerRadius = (iconSize * 0.24f).coerceAtLeast(6.dp)
  val resolvedBadgeTag = badgeTestTag ?: "horus_work_badge_$packageName"

  Box(
    modifier = modifier
      .width(iconSize)
      .height(iconSize + badgeOverhang),
  ) {
    Surface(
      modifier = Modifier
        .align(Alignment.TopCenter)
        .size(iconSize),
      shape = RoundedCornerShape(cornerRadius),
      color = if (appIcon != null) Color.Transparent else HorusSlateElevated,
      border = if (appIcon != null) null else BorderStroke(1.dp, HorusSlateBorder),
    ) {
      if (appIcon != null) {
        Image(
          bitmap = appIcon,
          contentDescription = contentDescription,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(cornerRadius)),
        )
      } else {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = fallbackIcon,
            contentDescription = contentDescription,
            tint = fallbackTint,
            modifier = Modifier.size((iconSize * 0.54f).coerceAtLeast(14.dp)),
          )
        }
      }
    }

    if (showWorkProfileBadge) {
      HorusWorkProfileBadge(
        badgeSize = badgeSize,
        modifier = Modifier.align(Alignment.BottomCenter),
        testTag = resolvedBadgeTag,
      )
    }
  }
}

object HorusAppIconResolver {
  private const val TARGET_ICON_PX = 96

  fun resolveOriginalAppIcon(
    context: Context,
    workProfileManager: WorkProfileManager,
    packageName: String,
    isVerifiedWorkProfile: Boolean,
    vaultPath: String?,
    allowHostLookup: Boolean,
  ): ImageBitmap? {
    val drawable = when {
      isVerifiedWorkProfile -> workProfileManager.loadWorkProfileAppIconDrawable(packageName)
      !vaultPath.isNullOrBlank() -> loadArchiveIconDrawable(context, vaultPath)
      allowHostLookup -> runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
      else -> null
    } ?: return null
    return drawableToImageBitmap(drawable)
  }

  private fun loadArchiveIconDrawable(context: Context, vaultPath: String): Drawable? {
    return runCatching {
      val root = File(vaultPath)
      val apk = when {
        root.isFile && root.extension.equals("apk", ignoreCase = true) -> root
        root.isDirectory -> root.walkTopDown()
          .firstOrNull { it.isFile && it.extension.equals("apk", ignoreCase = true) && it.length() > 0L }
        else -> null
      } ?: return@runCatching null

      val pm = context.packageManager
      val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.PackageInfoFlags.of(0L))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageArchiveInfo(apk.absolutePath, 0)
      } ?: return@runCatching null

      val appInfo = pkgInfo.applicationInfo?.apply {
        sourceDir = apk.absolutePath
        publicSourceDir = apk.absolutePath
      } ?: return@runCatching null
      appInfo.loadIcon(pm)
    }.getOrNull()
  }

  private fun drawableToImageBitmap(drawable: Drawable): ImageBitmap? {
    return runCatching {
      if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
        return@runCatching drawable.bitmap.asImageBitmap()
      }
      val w = drawable.intrinsicWidth.takeIf { it in 16..256 } ?: TARGET_ICON_PX
      val h = drawable.intrinsicHeight.takeIf { it in 16..256 } ?: TARGET_ICON_PX
      val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      drawable.setBounds(0, 0, canvas.width, canvas.height)
      drawable.draw(canvas)
      bitmap.asImageBitmap()
    }.getOrNull()
  }
}
