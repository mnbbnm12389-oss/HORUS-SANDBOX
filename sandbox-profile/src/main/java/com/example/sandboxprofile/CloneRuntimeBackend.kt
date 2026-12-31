package com.example.sandboxprofile

import android.graphics.Rect
import com.example.core.model.CloneExecutionBackend

data class CloneRuntimeCapabilities(
  val backendName: String,
  val supportsUnmodifiedThirdPartyApks: Boolean,
  val requiresSystemProvisioning: Boolean,
  val playPolicyCompliant: Boolean,
  val limitations: List<String>,
)

data class CloneLaunchResult(
  val launched: Boolean,
  val backend: CloneExecutionBackend,
  val packageName: String,
  val errorCode: String? = null,
  val detail: String,
)

/**
 * Pluggable contract for launching the REAL Android UI of a cloned third-party application.
 *
 * Implementations MUST NEVER pretend a metadata/diagnostics screen is the cloned app's interface,
 * and MUST NEVER silently fall back to launching or installing into the phone's personal profile.
 */
interface CloneRuntimeBackend {
  val backendType: CloneExecutionBackend
  val capabilities: CloneRuntimeCapabilities
  fun canLaunchRealUi(packageName: String): Boolean
  fun launchRealApp(packageName: String, boundsPx: Rect? = null): CloneLaunchResult
}

/**
 * Real OS-level execution backend powered by Android's optional Managed Work Profile
 * (`DevicePolicyManager` + `PackageInstaller` + `LauncherApps.startMainActivity`).
 */
class WorkProfileRuntimeBackend(
  private val workProfileManager: WorkProfileManager,
) : CloneRuntimeBackend {

  override val backendType: CloneExecutionBackend = CloneExecutionBackend.OPTIONAL_WORK_PROFILE

  override val capabilities: CloneRuntimeCapabilities = CloneRuntimeCapabilities(
    backendName = "Android Managed Work Profile (LauncherApps)",
    supportsUnmodifiedThirdPartyApks = true,
    requiresSystemProvisioning = true,
    playPolicyCompliant = true,
    limitations = listOf(
      "Requires optional Managed Work Profile provisioning on the device.",
      "Single secondary OS profile per device (not unlimited parallel clones of the same package).",
      "Does not allow non-system apps to verify whether an external task stayed open after launch dispatch.",
    ),
  )

  override fun canLaunchRealUi(packageName: String): Boolean {
    return runCatching { workProfileManager.verifyInstalledInWorkProfile(packageName) }
      .getOrDefault(false)
  }

  override fun launchRealApp(packageName: String, boundsPx: Rect?): CloneLaunchResult {
    if (!canLaunchRealUi(packageName)) {
      return CloneLaunchResult(
        launched = false,
        backend = backendType,
        packageName = packageName,
        errorCode = "NOT_VERIFIED_IN_WORK_PROFILE",
        detail = "$packageName غير مثبت أو غير موثق داخل HORUS Work Profile؛ لا يمكن تشغيل واجهة التطبيق الفعلية.",
      )
    }
    val outcome = workProfileManager.launchIsolatedPackageWithOptions(packageName, boundsPx)
    return CloneLaunchResult(
      launched = outcome.launched,
      backend = backendType,
      packageName = packageName,
      errorCode = if (outcome.launched) null else "LAUNCHER_APPS_DISPATCH_FAILED",
      detail = outcome.detail,
    )
  }
}

/**
 * Honest representation of the missing userspace virtualization engine boundary.
 *
 * Integrating a native userspace virtualizer (such as NewBlackbox / VirtualApp) requires a
 * dedicated C++/NDK hooking module (`Dobby`/`xDL` + hidden-API bypasses), violates Google Play
 * Dynamic Code Loading (DCL) policy, breaks frequently across Android 14–16 ART updates and
 * 16 KB memory pages, and is rejected by banking/game anti-tamper & Play Integrity checks.
 */
class UnavailableUserspaceRuntimeBackend : CloneRuntimeBackend {

  override val backendType: CloneExecutionBackend = CloneExecutionBackend.ISOLATED_CONTAINER_ONLY

  override val capabilities: CloneRuntimeCapabilities = CloneRuntimeCapabilities(
    backendName = "Userspace Virtualization Engine (Not Integrated)",
    supportsUnmodifiedThirdPartyApks = false,
    requiresSystemProvisioning = false,
    playPolicyCompliant = true,
    limitations = listOf(
      "Executing unmodified third-party APKs in-process without Work Profile requires native NDK hooking (e.g., NewBlackbox/VirtualApp).",
      "Google Play policy prohibits Dynamic Code Loading (DCL) of external .dex/.jar/.so binaries at runtime.",
      "Android 14–16 enforces strict hidden-API restrictions, writable-DEX blocks, and 16 KB page-size alignment.",
      "Play Integrity / DRM / banking apps actively detect and block userspace virtualization hooks.",
    ),
  )

  override fun canLaunchRealUi(packageName: String): Boolean = false

  override fun launchRealApp(packageName: String, boundsPx: Rect?): CloneLaunchResult {
    return CloneLaunchResult(
      launched = false,
      backend = backendType,
      packageName = packageName,
      errorCode = "NO_EXECUTION_BACKEND",
      detail = "لا يوجد محرك تشغيل فعلي متاح لفتح واجهة «$packageName» الحقيقية بدون Work Profile أو محرك افتراضي أصلي (NDK) خارج قيود Play DCL. تم تجهيز الملفات والبيئة التخزينية فقط.",
    )
  }
}

/**
 * Resolves the strongest genuinely available runtime backend for a cloned package.
 * Never falls back silently to the phone's personal profile or to a fake metadata screen.
 */
class HorusRuntimeBackendResolver(
  workProfileManager: WorkProfileManager?,
) {
  private val workProfileBackend: WorkProfileRuntimeBackend? = workProfileManager?.let {
    WorkProfileRuntimeBackend(it)
  }
  private val unavailableUserspaceBackend = UnavailableUserspaceRuntimeBackend()

  val userspaceCapabilities: CloneRuntimeCapabilities = unavailableUserspaceBackend.capabilities

  fun resolveBackendFor(packageName: String): CloneRuntimeBackend {
    val wp = workProfileBackend
    if (wp != null && wp.canLaunchRealUi(packageName)) {
      return wp
    }
    return unavailableUserspaceBackend
  }

  fun canLaunchRealApp(packageName: String): Boolean = resolveBackendFor(packageName).canLaunchRealUi(packageName)

  fun launchClonedApp(packageName: String, boundsPx: Rect? = null): CloneLaunchResult {
    return resolveBackendFor(packageName).launchRealApp(packageName, boundsPx)
  }
}
