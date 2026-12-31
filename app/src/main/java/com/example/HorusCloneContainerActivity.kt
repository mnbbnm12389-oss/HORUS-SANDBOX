package com.example

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.model.CloneExecutionBackend
import com.example.core.model.CloneRecordSummary
import com.example.sandboxprofile.CloneEnvironmentContext
import com.example.sandboxprofile.HorusCloneEngine
import com.example.sandboxprofile.HorusRuntimeBackendResolver
import com.example.sandboxprofile.WorkProfileManager
import com.example.storage.CloneEnvironmentStorage
import com.example.ui.components.HorusAppIconResolver
import com.example.ui.components.HorusBadgedAppIcon
import com.example.ui.components.HorusGlassPanel
import com.example.ui.components.HorusNoticeBanner
import com.example.ui.components.HorusStatusBadge
import com.example.ui.components.HorusTone
import com.example.ui.components.formatBytes
import com.example.ui.theme.HorusAmber
import com.example.ui.theme.HorusCrimson
import com.example.ui.theme.HorusCyan
import com.example.ui.theme.HorusEmerald
import com.example.ui.theme.HorusObsidian
import com.example.ui.theme.HorusSandboxTheme
import com.example.ui.theme.HorusSlateBorder
import com.example.ui.theme.HorusSlateDeep
import kotlinx.coroutines.launch
import org.json.JSONObject

data class CompartmentStat(
  val name: String,
  val fileCount: Int,
  val totalBytes: Long,
)

data class CloneContainerBlockerInfo(
  val code: String,
  val severity: String,
  val title: String,
  val detail: String,
)

data class CloneContainerPermissionInfo(
  val name: String,
  val isGranted: Boolean,
  val isDangerous: Boolean,
)

data class CloneContainerSnapshot(
  val summary: CloneRecordSummary?,
  val compartments: List<CompartmentStat>,
  val blockers: List<CloneContainerBlockerInfo>,
  val permissions: List<CloneContainerPermissionInfo>,
  val crashLogTail: String,
  val lifecycleLogTail: String,
  val nativeAbiSummary: String,
  val isolatedDataDirPath: String,
  val processPid: Int,
  val canLaunchWorkProfile: Boolean,
  val userspaceBackendLimitations: List<String> = emptyList(),
)

/**
 * Dedicated INTERNAL DIAGNOSTICS & COMPARTMENT INSPECTOR Activity (:horus_clone_runtime).
 *
 * IMPORTANT:
 * - This screen is strictly for managing isolated storage, inspecting compatibility/permissions/ABIs,
 *   and viewing crash/lifecycle logs.
 * - It is NEVER presented as "launching the cloned application" and contains NO fake interactive
 *   app screen / note editor.
 * - Actual third-party app UI launch happens exclusively through [HorusRuntimeBackendResolver]
 *   (currently Android's optional Managed Work Profile via `LauncherApps.startMainActivity`).
 */
class HorusCloneContainerActivity : ComponentActivity() {

  companion object {
    const val EXTRA_PACKAGE_NAME = "com.example.extra.CLONE_PACKAGE_NAME"
    const val CRASH_LOG_NAME = "crash.log"

    fun buildIntent(context: Context, packageName: String): Intent {
      return Intent(context, HorusCloneContainerActivity::class.java).apply {
        putExtra(EXTRA_PACKAGE_NAME, packageName)
      }
    }

    fun installCrashIsolationHandler(
      cloneStorage: CloneEnvironmentStorage,
      packageName: String,
      delegateToPrevious: Boolean = false,
    ): Thread.UncaughtExceptionHandler? {
      val previous = Thread.getDefaultUncaughtExceptionHandler()
      Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        recordIsolatedCrash(cloneStorage, packageName, thread.name, throwable)
        if (delegateToPrevious) {
          previous?.uncaughtException(thread, throwable)
        }
      }
      return previous
    }

    fun recordIsolatedCrash(
      cloneStorage: CloneEnvironmentStorage,
      packageName: String,
      threadName: String,
      throwable: Throwable,
    ) {
      val reason = (throwable.message ?: "no message").take(300)
      cloneStorage.appendCloneLog(
        packageName = packageName,
        logFileName = CRASH_LOG_NAME,
        line = "ISOLATED_CRASH pid=${Process.myPid()} thread=$threadName type=${throwable::class.java.simpleName} msg=$reason",
      )
    }

    fun loadSnapshot(
      context: Context,
      cloneStorage: CloneEnvironmentStorage,
      cloneEngine: HorusCloneEngine,
      workProfileManager: WorkProfileManager?,
      packageName: String,
    ): CloneContainerSnapshot {
      val verifiedWp = runCatching { workProfileManager?.verifyInstalledInWorkProfile(packageName) == true }
        .getOrDefault(false)
      val summary = cloneEngine.readCloneSummary(packageName, verifiedInWorkProfile = verifiedWp)
      val env = cloneStorage.createOrGetEnvironment(packageName)
      val backendResolver = HorusRuntimeBackendResolver(workProfileManager)

      val compartments = CloneEnvironmentStorage.SUBFOLDERS.map { sub ->
        val files = cloneStorage.listCompartmentFiles(packageName, sub)
        CompartmentStat(
          name = sub,
          fileCount = files.size,
          totalBytes = files.sumOf { it.length() },
        )
      }

      val blockers = runCatching {
        val raw = cloneStorage.readCloneConfig(packageName, "runtime_compat.json") ?: return@runCatching emptyList()
        val arr = JSONObject(raw).optJSONArray("blockers") ?: return@runCatching emptyList()
        buildList {
          for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            add(
              CloneContainerBlockerInfo(
                code = obj.optString("code"),
                severity = obj.optString("severity", "INFO"),
                title = obj.optString("title"),
                detail = obj.optString("detail"),
              ),
            )
          }
        }
      }.getOrDefault(emptyList())

      val permissions = runCatching {
        val raw = cloneStorage.readCloneConfig(packageName, "permissions.json") ?: return@runCatching emptyList()
        val json = JSONObject(raw)
        val dangerous = mutableSetOf<String>()
        val dangerousArr = json.optJSONArray("runtimeDangerous")
        if (dangerousArr != null) {
          for (i in 0 until dangerousArr.length()) {
            dangerous += dangerousArr.optString(i)
          }
        }
        val reqArr = json.optJSONArray("requested")
        buildList {
          if (reqArr != null) {
            for (i in 0 until reqArr.length()) {
              val perm = reqArr.optString(i)
              if (perm.isNotBlank()) {
                val granted = ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
                add(
                  CloneContainerPermissionInfo(
                    name = perm,
                    isGranted = granted,
                    isDangerous = perm in dangerous,
                  ),
                )
              }
            }
          }
        }
      }.getOrDefault(emptyList())

      val nativeAbiSummary = runCatching {
        val file = cloneStorage.resolveSafeCloneFile(packageName, "NativeLibraries", "native_abi_manifest.json")
        if (!file.exists()) return@runCatching "No native libraries detected"
        val json = JSONObject(file.readText(Charsets.UTF_8))
        val abisArr = json.optJSONArray("detectedAbis")
        val abis = buildList {
          if (abisArr != null) {
            for (i in 0 until abisArr.length()) add(abisArr.optString(i))
          }
        }
        val matched = json.optString("matchedHostAbi").ifBlank { "Pure bytecode / none" }
        if (abis.isEmpty()) "Pure bytecode (no .so)" else "ABIs: ${abis.joinToString(", ")} • Match: $matched"
      }.getOrDefault("Unavailable")

      val crashLog = cloneStorage.readCloneLog(packageName, CRASH_LOG_NAME).lines().takeLast(6).joinToString("\n")
      val lifecycleLog = cloneStorage.readCloneLog(packageName, "lifecycle.log").lines().takeLast(6).joinToString("\n")

      return CloneContainerSnapshot(
        summary = summary,
        compartments = compartments,
        blockers = blockers,
        permissions = permissions,
        crashLogTail = crashLog,
        lifecycleLogTail = lifecycleLog,
        nativeAbiSummary = nativeAbiSummary,
        isolatedDataDirPath = env.dataDirPath,
        processPid = Process.myPid(),
        canLaunchWorkProfile = verifiedWp,
        userspaceBackendLimitations = backendResolver.userspaceCapabilities.limitations,
      )
    }
  }

  private var cloneContext: CloneEnvironmentContext? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)

    val packageNameExtra = intent?.getStringExtra(EXTRA_PACKAGE_NAME)?.trim().orEmpty()
    val app = application as? HorusSandboxApp
    val container = app?.ensureContainerInitialized()

    if (packageNameExtra.isBlank() || container == null) {
      setContent {
        HorusSandboxTheme {
          CloneDiagnosticsErrorScreen(
            message = "تعذر فتح شاشة التشخيص: بيانات الحزمة غير متوفرة.",
            onClose = { finish() },
          )
        }
      }
      return
    }

    val cloneStorage = container.cloneEnvironmentStorage
    val envPaths = runCatching { cloneStorage.createOrGetEnvironment(packageNameExtra) }.getOrNull()
    if (envPaths == null) {
      setContent {
        HorusSandboxTheme {
          CloneDiagnosticsErrorScreen(
            message = "معرّف الحزمة غير صالح: $packageNameExtra",
            onClose = { finish() },
          )
        }
      }
      return
    }

    installCrashIsolationHandler(cloneStorage, packageNameExtra, delegateToPrevious = false)
    cloneContext = CloneEnvironmentContext(this, packageNameExtra, envPaths)
    cloneStorage.appendCloneLog(
      packageNameExtra,
      line = "DIAGNOSTICS_OPENED pid=${Process.myPid()} dataDir=${envPaths.dataDirPath}",
    )

    val initialSnapshot = loadSnapshot(
      context = cloneContext ?: this,
      cloneStorage = cloneStorage,
      cloneEngine = container.cloneEngine,
      workProfileManager = container.workProfileManager,
      packageName = packageNameExtra,
    )

    val iconBitmap: ImageBitmap? = runCatching {
      HorusAppIconResolver.resolveOriginalAppIcon(
        context = this,
        workProfileManager = container.workProfileManager,
        packageName = packageNameExtra,
        isVerifiedWorkProfile = initialSnapshot.canLaunchWorkProfile,
        vaultPath = envPaths.apkDirPath,
        allowHostLookup = true,
      )
    }.getOrNull()

    setContent {
      HorusSandboxTheme {
        var snapshot by remember { mutableStateOf(initialSnapshot) }
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()

        fun refreshSnapshot() {
          snapshot = loadSnapshot(
            context = cloneContext ?: this@HorusCloneContainerActivity,
            cloneStorage = cloneStorage,
            cloneEngine = container.cloneEngine,
            workProfileManager = container.workProfileManager,
            packageName = packageNameExtra,
          )
        }

        CloneDiagnosticsScreen(
          packageName = packageNameExtra,
          appIcon = iconBitmap,
          snapshot = snapshot,
          snackbarHostState = snackbarHostState,
          onBack = { finish() },
          onClearCache = {
            val removed = cloneStorage.clearCloneCache(packageNameExtra)
            refreshSnapshot()
            scope.launch { snackbarHostState.showSnackbar("تم مسح Cache المعزول ($removed ملف).") }
          },
          onLaunchWorkProfile = {
            val outcome = container.runtimeBackendResolver.launchClonedApp(packageNameExtra)
            scope.launch { snackbarHostState.showSnackbar(outcome.detail) }
          },
          onCrashIsolationTest = {
            val synthetic = IllegalStateException("Synthetic diagnostics crash test inside :horus_clone_runtime")
            recordIsolatedCrash(cloneStorage, packageNameExtra, Thread.currentThread().name, synthetic)
            refreshSnapshot()
            scope.launch { snackbarHostState.showSnackbar("تم احتواء الخطأ وتسجيله في Logs/crash.log دون التأثير على HORUS.") }
          },
        )
      }
    }
  }

  override fun onDestroy() {
    val pkg = intent?.getStringExtra(EXTRA_PACKAGE_NAME)?.trim()
    val app = application as? HorusSandboxApp
    val storage = app?.containerOrNull?.cloneEnvironmentStorage
    if (!pkg.isNullOrBlank() && storage != null) {
      storage.appendCloneLog(pkg, line = "DIAGNOSTICS_CLOSED pid=${Process.myPid()}")
    }
    super.onDestroy()
  }
}

@Composable
private fun CloneDiagnosticsErrorScreen(
  message: String,
  onClose: () -> Unit,
) {
  Scaffold(
    containerColor = HorusObsidian,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      HorusGlassPanel {
        Text("خطأ في شاشة التشخيص", style = MaterialTheme.typography.titleLarge, color = HorusCrimson)
        Text(message, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
          Text("إغلاق")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloneDiagnosticsScreen(
  packageName: String,
  appIcon: ImageBitmap?,
  snapshot: CloneContainerSnapshot,
  snackbarHostState: SnackbarHostState,
  onBack: () -> Unit,
  onClearCache: () -> Unit,
  onLaunchWorkProfile: () -> Unit,
  onCrashIsolationTest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val summary = snapshot.summary
  val displayName = summary?.displayName ?: packageName
  val isWpBacked = snapshot.canLaunchWorkProfile

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("clone_diagnostics_screen"),
    containerColor = HorusObsidian,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = HorusSlateDeep,
          titleContentColor = MaterialTheme.colorScheme.onBackground,
        ),
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("clone_diagnostics_back_btn"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
          }
        },
        title = {
          Column {
            Text(
              text = "تشخيص: $displayName",
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "إدارة وفحص داخلي فقط • :horus_clone_runtime (PID ${snapshot.processPid})",
              style = MaterialTheme.typography.labelSmall,
              color = HorusCyan,
              maxLines = 1,
            )
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 760.dp)
          .testTag("clone_diagnostics_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Explicit separation notice: this is NOT the cloned app's UI
        item {
          HorusNoticeBanner(
            title = "شاشة إدارة وتشخيص — ليست واجهة التطبيق",
            message = if (isWpBacked) {
              "هذه الشاشة لفحص الملفات والتوافق والسجلات فقط. لفتح واجهة التطبيق الحقيقية استخدم زر التشغيل عبر Work Profile أدناه."
            } else {
              "هذه الشاشة تعرض الملفات المستخرجة وتقرير التوافق فقط ولا تشغّل التطبيق الخارجي. تشغيل APK خارجي غير معدل بدون Work Profile غير متاح حاليًا في هذا البناء."
            },
            tone = if (isWpBacked) HorusTone.CYAN else HorusTone.AMBER,
            modifier = Modifier.testTag("clone_diagnostics_honesty_banner"),
          )
        }

        // Header Identity Card
        item {
          HorusGlassPanel(
            borderColor = if (isWpBacked) HorusEmerald.copy(alpha = 0.55f) else HorusAmber.copy(alpha = 0.45f),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              HorusBadgedAppIcon(
                packageName = packageName,
                displayName = displayName,
                appIcon = appIcon,
                showWorkProfileBadge = isWpBacked,
                iconSize = 56.dp,
                badgeTestTag = "clone_diagnostics_badge_$packageName",
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = displayName,
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = packageName,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                HorusStatusBadge(
                  label = if (isWpBacked) {
                    CloneExecutionBackend.OPTIONAL_WORK_PROFILE.labelAr
                  } else {
                    CloneExecutionBackend.ISOLATED_CONTAINER_ONLY.labelAr
                  },
                  tone = if (isWpBacked) HorusTone.EMERALD else HorusTone.AMBER,
                  modifier = Modifier.testTag("clone_diagnostics_backend_badge"),
                )
              }
            }

            if (summary != null) {
              Text(
                text = "v${summary.versionName} (${summary.versionCode}) • ${summary.format.label} • APK: ${summary.apkCount} • OBB: ${summary.obbCount} • ${formatBytes(summary.totalBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              text = snapshot.nativeAbiSummary,
              style = MaterialTheme.typography.bodySmall,
              color = HorusCyan,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (isWpBacked) {
                Button(
                  onClick = onLaunchWorkProfile,
                  colors = ButtonDefaults.buttonColors(containerColor = HorusEmerald, contentColor = HorusObsidian),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("clone_diagnostics_launch_wp_btn"),
                ) {
                  Icon(Icons.Filled.Launch, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("تشغيل التطبيق الفعلي")
                }
              }
              OutlinedButton(
                onClick = onClearCache,
                modifier = Modifier
                  .then(if (!isWpBacked) Modifier.fillMaxWidth() else Modifier)
                  .testTag("clone_diagnostics_clear_cache_btn"),
              ) {
                Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("مسح Cache المعزول")
              }
            }
          }
        }

        // Userspace Runtime Backend Technical Limitations
        if (!isWpBacked && snapshot.userspaceBackendLimitations.isNotEmpty()) {
          item {
            HorusGlassPanel(borderColor = HorusAmber.copy(alpha = 0.35f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Filled.Shield, contentDescription = null, tint = HorusAmber, modifier = Modifier.size(18.dp))
                Text("لماذا لا يعمل التطبيق بدون محرك تشغيل؟", style = MaterialTheme.typography.titleMedium)
              }
              snapshot.userspaceBackendLimitations.forEach { line ->
                Text(
                  text = "• $line",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        // Compartment Structure Overview
        item {
          HorusGlassPanel {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Filled.Folder, contentDescription = null, tint = HorusCyan, modifier = Modifier.size(18.dp))
              Text("بنية المجلدات التخزينية المعزولة", style = MaterialTheme.typography.titleMedium)
            }
            snapshot.compartments.forEach { stat ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = HorusObsidian.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, HorusSlateBorder.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(stat.name, style = MaterialTheme.typography.labelLarge, color = HorusCyan)
                  Text(
                    text = "${stat.fileCount} ملف • ${formatBytes(stat.totalBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }

        // Compatibility & Blockers
        if (snapshot.blockers.isNotEmpty()) {
          item {
            HorusGlassPanel(borderColor = HorusAmber.copy(alpha = 0.35f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Filled.Shield, contentDescription = null, tint = HorusAmber, modifier = Modifier.size(18.dp))
                Text("تقرير التوافق (${snapshot.blockers.size})", style = MaterialTheme.typography.titleMedium)
              }
              snapshot.blockers.forEach { blocker ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "• ${blocker.title} [${blocker.severity}]",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (blocker.severity == "CRITICAL") HorusCrimson else HorusAmber,
                  )
                  Text(
                    text = blocker.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }

        // Permissions Inspection
        if (snapshot.permissions.isNotEmpty()) {
          item {
            HorusGlassPanel {
              Text("الصلاحيات المطلوبة (${snapshot.permissions.size})", style = MaterialTheme.typography.titleMedium)
              snapshot.permissions.take(15).forEach { perm ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = perm.name.substringAfterLast('.'),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (perm.isDangerous) HorusAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  HorusStatusBadge(
                    label = if (perm.isGranted) "ممنوحة" else "غير ممنوحة",
                    tone = if (perm.isGranted) HorusTone.EMERALD else HorusTone.AMBER,
                  )
                }
              }
            }
          }
        }

        // Crash Isolation Verification & Logs
        item {
          HorusGlassPanel(borderColor = HorusSlateBorder) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Filled.BugReport, contentDescription = null, tint = HorusCyan, modifier = Modifier.size(18.dp))
                Text("عزل الأعطال والسجلات", style = MaterialTheme.typography.titleMedium)
              }
              OutlinedButton(
                onClick = onCrashIsolationTest,
                modifier = Modifier.testTag("clone_diagnostics_crash_test_btn"),
              ) {
                Text("اختبار السجل", maxLines = 1)
              }
            }
            if (snapshot.crashLogTail.isNotBlank()) {
              Text(
                text = "crash.log:\n${snapshot.crashLogTail}",
                style = MaterialTheme.typography.labelSmall,
                color = HorusAmber,
                modifier = Modifier.testTag("clone_diagnostics_crash_log"),
              )
            }
            if (snapshot.lifecycleLogTail.isNotBlank()) {
              Text(
                text = "lifecycle.log:\n${snapshot.lifecycleLogTail}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        item { Spacer(Modifier.height(12.dp)) }
      }
    }
  }
}
