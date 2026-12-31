package com.example.sandboxprofile

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import com.example.core.repo.HorusCoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class HostAppCategory(val label: String) {
  CAMERA("Camera"),
  GALLERY("Gallery & Photos"),
  PHONE("Phone"),
  MESSAGES("Messages"),
  CALCULATOR("Calculator"),
  BROWSER("Browser"),
  SETTINGS("Settings"),
  OTHER("Installed Apps"),
}

data class HostAppInfo(
  val packageName: String,
  val label: String,
  val category: HostAppCategory,
  val isSystemApp: Boolean,
)

class HostAppIntegrationManager(
  private val context: Context,
  private val coreRepository: HorusCoreRepository,
) {
  suspend fun queryLauncherHostApps(): List<HostAppInfo> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
      addCategory(Intent.CATEGORY_LAUNCHER)
    }
    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
    } else {
      @Suppress("DEPRECATION")
      pm.queryIntentActivities(launcherIntent, 0)
    }

    resolved
      .asSequence()
      .mapNotNull { info ->
        val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
        if (pkg == context.packageName) return@mapNotNull null
        val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
        val isSys = (info.activityInfo.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
        HostAppInfo(
          packageName = pkg,
          label = label,
          category = classify(pkg, label),
          isSystemApp = isSys,
        )
      }
      .distinctBy { it.packageName }
      .sortedWith(compareBy<HostAppInfo> { it.category.ordinal }.thenBy { it.label.lowercase() })
      .toList()
  }

  suspend fun launchHostApp(packageName: String): Boolean = withContext(Dispatchers.Main) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } ?: return@withContext false

    val started = runCatching {
      context.startActivity(intent)
      true
    }.getOrDefault(false)

    if (started) {
      coreRepository.logSecurityEvent(
        category = SecurityCategory.HOST_LAUNCH,
        severity = SecuritySeverity.INFO,
        packageName = packageName,
        title = "Launched host application",
        detail = "Started $packageName via standard Android launcher Intent without cloning or copying APK.",
      )
    }
    started
  }

  private fun classify(pkg: String, label: String): HostAppCategory {
    val combined = "${pkg.lowercase()} ${label.lowercase()}"
    return when {
      "camera" in combined -> HostAppCategory.CAMERA
      "gallery" in combined || "photos" in combined -> HostAppCategory.GALLERY
      "dialer" in combined || "phone" in combined || "telecom" in combined -> HostAppCategory.PHONE
      "messaging" in combined || "messages" in combined || "sms" in combined -> HostAppCategory.MESSAGES
      "calculator" in combined -> HostAppCategory.CALCULATOR
      "browser" in combined || "chrome" in combined || "firefox" in combined -> HostAppCategory.BROWSER
      "settings" in combined -> HostAppCategory.SETTINGS
      else -> HostAppCategory.OTHER
    }
  }
}
