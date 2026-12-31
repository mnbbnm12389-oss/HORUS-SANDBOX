package com.example.core.model

enum class CloneWorkflowStage(val labelAr: String, val labelEn: String) {
  IDLE("جاهز للنسخ", "Idle"),
  PREPARING("جاري التجهيز", "Preparing"),
  EXTRACTING("جاري الاستخراج", "Extracting"),
  INSTALLING("جاري التثبيت", "Installing"),
  CONFIGURING("جاري الإعداد", "Configuring"),
  VERIFYING("جاري التحقق", "Verifying"),
  /** Storage & package inspection completed, but NO execution engine can launch the third-party app UI. */
  STAGED_ONLY("مهيّأ تخزينيًا فقط", "Staged Only (No Runtime)"),
  /** Verified executable inside a real OS execution backend (e.g., optional Managed Work Profile). */
  READY("جاهز للتشغيل الفعلي", "Ready to Launch"),
  FAILED("فشل", "Failed"),
}

enum class CloneExecutionStatus(val labelAr: String, val labelEn: String) {
  WORK_PROFILE_EXECUTABLE("جاهز للتشغيل الفعلي عبر Work Profile", "Executable via Work Profile"),
  STAGED_NO_BACKEND("مهيّأ تخزينيًا فقط — لا يوجد محرك تشغيل", "Staged Only — No Execution Engine"),
  INCOMPATIBLE("غير متوافق مع التشغيل", "Incompatible"),
}

enum class CloneExecutionBackend(val labelAr: String, val labelEn: String) {
  /** Real OS-enforced separate userId launch when optional Work Profile is provisioned. */
  OPTIONAL_WORK_PROFILE(
    "تشغيل فعلي معزول عبر Work Profile (اختياري)",
    "Optional Managed Work Profile OS Task",
  ),
  /** Storage/config compartment staged only; third-party APK bytecode cannot execute without a real runtime backend. */
  ISOLATED_CONTAINER_ONLY(
    "تخزين معزول فقط (يتطلب محرك تشغيل فعلي)",
    "Storage Staged Only (No Third-Party Execution Engine)",
  ),
  /** Explicitly blocked because the package itself is incompatible (ABI, SDK, corrupt, DRM, signature mismatch). */
  INCOMPATIBLE(
    "غير متوافق مع بيئة التشغيل",
    "Incompatible with Runtime",
  ),
}

enum class SplitKind(val label: String) {
  BASE("Base APK"),
  ABI("Native ABI Split"),
  LANGUAGE("Language Split"),
  DENSITY("Density Split"),
  FEATURE("Feature Split"),
  UNKNOWN("Auxiliary Split"),
}

data class SplitPartInfo(
  val fileName: String,
  val kind: SplitKind,
  val qualifier: String,
  val sizeBytes: Long,
  val isCompatibleWithHost: Boolean,
  val nativeAbis: List<String> = emptyList(),
)

data class CloneCompatibilityBlocker(
  val code: String,
  val severity: SecuritySeverity,
  val title: String,
  val detail: String,
)

data class CloneRuntimeCompatibility(
  val packageName: String,
  val canStageEnvironment: Boolean,
  val canLaunchArbitraryCodeInProcess: Boolean,
  val hasLauncherActivity: Boolean,
  val activitiesCount: Int,
  val servicesCount: Int,
  val receiversCount: Int,
  val providersCount: Int,
  val runtimePermissions: List<String>,
  val nativeAbisFound: List<String>,
  val matchedHostAbi: String?,
  val obbFiles: List<String>,
  val requiresGooglePlayServices: Boolean,
  val hasDrmOrIntegritySignals: Boolean,
  val hasPrivilegedPermissions: Boolean,
  val minSdkCompatible: Boolean,
  val backend: CloneExecutionBackend,
  val blockers: List<CloneCompatibilityBlocker>,
  val summary: String,
)

data class CloneEnvironmentPaths(
  val packageName: String,
  val rootPath: String,
  val apkDirPath: String,
  val dataDirPath: String,
  val cacheDirPath: String,
  val obbDirPath: String,
  val nativeLibsDirPath: String,
  val configDirPath: String,
  val logsDirPath: String,
)

data class CloneRecordSummary(
  val packageName: String,
  val displayName: String,
  val versionName: String,
  val versionCode: Long,
  val format: PackageFormat,
  val stage: CloneWorkflowStage,
  val executionBackend: CloneExecutionBackend,
  val environmentCreated: Boolean,
  val apkCount: Int,
  val obbCount: Int,
  val nativeAbiCount: Int,
  val totalBytes: Long,
  val createdAt: Long,
  val updatedAt: Long,
  /** True ONLY when a real runtime backend verified the actual third-party APK UI can launch. */
  val canOpenInContainer: Boolean = false,
  val canLaunchWorkProfileTask: Boolean = false,
  val canLaunchRealApp: Boolean = canLaunchWorkProfileTask,
  val canInspectDiagnostics: Boolean = environmentCreated,
  val executionStatus: CloneExecutionStatus = when {
    canLaunchRealApp -> CloneExecutionStatus.WORK_PROFILE_EXECUTABLE
    executionBackend == CloneExecutionBackend.INCOMPATIBLE -> CloneExecutionStatus.INCOMPATIBLE
    else -> CloneExecutionStatus.STAGED_NO_BACKEND
  },
  val executionBlockerSummary: String = "",
  val statusMessage: String,
)
