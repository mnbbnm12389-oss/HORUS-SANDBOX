package com.example.sandboxprofile

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.db.HorusDatabase
import com.example.core.model.CloneExecutionBackend
import com.example.core.model.CloneExecutionStatus
import com.example.core.model.CloneWorkflowStage
import com.example.core.model.PackageFormat
import com.example.core.model.SignatureTrustStatus
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import com.example.packageengine.PackageInspectionReport
import com.example.packageengine.SplitBundleAnalyzer
import com.example.storage.CloneEnvironmentStorage
import com.example.storage.HorusStorageManager
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HorusCloneEngineTest {

  private lateinit var context: Context
  private lateinit var coreRepo: HorusCoreRepository
  private lateinit var storage: HorusStorageManager
  private lateinit var cloneStorage: CloneEnvironmentStorage
  private lateinit var engine: HorusCloneEngine

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val db = HorusDatabase.createInMemory(context)
    val prefs = HorusPreferencesRepository(context)
    coreRepo = HorusCoreRepository(db)
    val cipher = KeystoreVaultCipher()
    storage = HorusStorageManager(context, prefs, coreRepo, cipher)
    kotlinx.coroutines.runBlocking { storage.initializeVaultStructure() }
    cloneStorage = CloneEnvironmentStorage(storage, cipher)
    val wpManager = WorkProfileManager(context, coreRepo, prefs)
    engine = HorusCloneEngine(context, storage, cloneStorage, coreRepo, wpManager)
  }

  private fun writeTestApk(dest: File, entries: Map<String, ByteArray>): File {
    dest.parentFile?.mkdirs()
    ZipOutputStream(FileOutputStream(dest)).use { zos ->
      entries.forEach { (name, bytes) ->
        zos.putNextEntry(ZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
      }
    }
    return dest
  }

  @Test
  fun `cloneFromInspectionReport executes full 7-stage lifecycle without Work Profile`() = runTest {
    val pkg = "com.example.simpleclone"
    val staging = File(context.cacheDir, "stage_simple").apply { deleteRecursively(); mkdirs() }
    val baseApk = writeTestApk(File(staging, "base.apk"), mapOf("AndroidManifest.xml" to byteArrayOf(1, 2, 3)))
    val obb = File(staging, "main.1.$pkg.obb").apply { writeBytes(byteArrayOf(9, 8, 7, 6)) }

    engine.archiveInfoProvider = {
      PackageInfo().apply {
        packageName = pkg
        versionName = "1.0.0"
        longVersionCode = 10L
        applicationInfo = ApplicationInfo().apply {
          packageName = pkg
          minSdkVersion = 24
          targetSdkVersion = 35
        }
        activities = arrayOf(ActivityInfo().apply { name = "MainActivity" })
        requestedPermissions = arrayOf("android.permission.CAMERA")
      }
    }

    val report = PackageInspectionReport(
      fileName = "simple.xapk",
      format = PackageFormat.XAPK,
      packageName = pkg,
      displayName = "Simple Clone",
      versionName = "1.0.0",
      versionCode = 10L,
      minSdk = 24,
      targetSdk = 35,
      requestedPermissions = listOf("android.permission.CAMERA"),
      sensitivePermissions = listOf("android.permission.CAMERA"),
      activitiesCount = 1,
      servicesCount = 0,
      receiversCount = 0,
      splitApks = listOf("base.apk"),
      obbFiles = listOf(obb.name),
      obbExtractedPaths = listOf(obb.absolutePath),
      archiveSha256 = "abc123",
      signingSha256 = "def456",
      signerSubject = "CN=Test",
      signatureStatus = SignatureTrustStatus.VERIFIED_SIGNER,
      riskScore = 10,
      riskFindings = emptyList(),
      stagedVaultPath = staging.absolutePath,
      sizeBytes = baseApk.length() + obb.length(),
    )

    val observedStages = mutableListOf<CloneWorkflowStage>()
    val result = engine.cloneFromInspectionReport(report) { evt ->
      observedStages += evt.stage
    }

    assertTrue("Staging should succeed without Work Profile", result.isSuccess)
    val summary = result.getOrThrow()
    assertEquals(CloneWorkflowStage.STAGED_ONLY, summary.stage)
    assertEquals(CloneExecutionBackend.ISOLATED_CONTAINER_ONLY, summary.executionBackend)
    assertEquals(CloneExecutionStatus.STAGED_NO_BACKEND, summary.executionStatus)
    assertTrue(summary.environmentCreated)
    assertFalse("Must NEVER claim staged-only clone is openable as an executed app", summary.canOpenInContainer)
    assertFalse("Must honestly report third-party UI cannot launch without backend", summary.canLaunchRealApp)
    assertFalse("Must honestly report Work Profile task is not installed", summary.canLaunchWorkProfileTask)
    assertTrue(summary.canInspectDiagnostics)
    assertEquals(1, summary.obbCount)
    assertEquals(
      listOf(
        CloneWorkflowStage.PREPARING,
        CloneWorkflowStage.EXTRACTING,
        CloneWorkflowStage.INSTALLING,
        CloneWorkflowStage.CONFIGURING,
        CloneWorkflowStage.VERIFYING,
        CloneWorkflowStage.STAGED_ONLY,
      ),
      observedStages,
    )

    // Verify all isolated files exist and host private data was NOT copied
    assertTrue(cloneStorage.hasCompleteStructure(pkg))
    assertTrue(cloneStorage.resolveSafeCloneFile(pkg, "APK", "base.apk").exists())
    assertTrue(cloneStorage.resolveSafeCloneFile(pkg, "OBB", obb.name).exists())
    val initJson = cloneStorage.readClonePrivateData(pkg, "clone_init.json")!!.toString(Charsets.UTF_8)
    assertTrue(initJson.contains("\"hostPrivateDataCopied\":false"))

    // Verify persistence across engine read
    val persisted = engine.readCloneSummary(pkg, verifiedInWorkProfile = false)
    assertNotNull(persisted)
    assertEquals(CloneWorkflowStage.STAGED_ONLY, persisted!!.stage)
    assertFalse(persisted.canLaunchRealApp)
  }

  @Test
  fun `readCloneSummary downgrades legacy READY manifest to STAGED_ONLY when not in Work Profile`() {
    val pkg = "com.example.legacyready"
    cloneStorage.createOrGetEnvironment(pkg)
    cloneStorage.writeCloneConfig(
      pkg,
      "clone_manifest.json",
      """{"packageName":"$pkg","displayName":"Legacy","stage":"READY","backend":"ISOLATED_CONTAINER_ONLY"}""",
    )

    val summary = engine.readCloneSummary(pkg, verifiedInWorkProfile = false)
    assertNotNull(summary)
    assertEquals(CloneWorkflowStage.STAGED_ONLY, summary!!.stage)
    assertFalse(summary.canLaunchRealApp)
    assertFalse(summary.canOpenInContainer)
    assertEquals(CloneExecutionStatus.STAGED_NO_BACKEND, summary.executionStatus)
  }

  @Test
  fun `HorusRuntimeBackendResolver returns honest NO_EXECUTION_BACKEND failure without Work Profile`() {
    val wpManager = WorkProfileManager(context, coreRepo, HorusPreferencesRepository(context))
    val resolver = HorusRuntimeBackendResolver(wpManager)

    assertFalse(resolver.canLaunchRealApp("com.example.stagedonly"))
    assertFalse(resolver.userspaceCapabilities.supportsUnmodifiedThirdPartyApks)
    assertTrue(resolver.userspaceCapabilities.playPolicyCompliant)

    val launch = resolver.launchClonedApp("com.example.stagedonly")
    assertFalse(launch.launched)
    assertEquals("NO_EXECUTION_BACKEND", launch.errorCode)
    assertEquals(CloneExecutionBackend.ISOLATED_CONTAINER_ONLY, launch.backend)
    assertTrue(launch.detail.isNotBlank())
  }

  @Test
  fun `failed clone rolls back incomplete environment automatically`() = runTest {
    val pkg = "com.example.badabi"
    val staging = File(context.cacheDir, "stage_badabi").apply { deleteRecursively(); mkdirs() }
    val x86Split = writeTestApk(
      File(staging, "split_config.mips.apk"),
      mapOf("lib/mips/liblegacy.so" to byteArrayOf(0x7F, 0x45, 0x4C, 0x46)),
    )

    val report = PackageInspectionReport(
      fileName = "bad.apks",
      format = PackageFormat.APKS,
      packageName = pkg,
      displayName = "Bad ABI App",
      versionName = "1.0",
      versionCode = 1L,
      minSdk = 21,
      targetSdk = 30,
      requestedPermissions = emptyList(),
      sensitivePermissions = emptyList(),
      activitiesCount = 1,
      servicesCount = 0,
      receiversCount = 0,
      splitApks = listOf(x86Split.name),
      obbFiles = emptyList(),
      archiveSha256 = "000",
      signingSha256 = "000",
      signerSubject = "CN=Bad",
      signatureStatus = SignatureTrustStatus.VERIFIED_SIGNER,
      riskScore = 20,
      riskFindings = emptyList(),
      stagedVaultPath = staging.absolutePath,
      sizeBytes = x86Split.length(),
    )

    val observedStages = mutableListOf<CloneWorkflowStage>()
    val result = engine.cloneFromInspectionReport(report) { evt ->
      observedStages += evt.stage
    }

    assertTrue("Incompatible bundle must fail", result.isFailure)
    assertEquals(CloneWorkflowStage.FAILED, observedStages.last())
    assertFalse("Failed clone must roll back and clean incomplete folder", cloneStorage.hasCompleteStructure(pkg))
  }

  @Test
  fun `compatibility analyzer flags GMS DRM privileged permissions and high minSdk honestly`() {
    val dir = File(context.cacheDir, "compat_apk").apply { deleteRecursively(); mkdirs() }
    val base = writeTestApk(File(dir, "base.apk"), mapOf("AndroidManifest.xml" to byteArrayOf(1)))
    val splitAnalysis = SplitBundleAnalyzer.analyze(listOf(base), hostSupportedAbis = listOf("arm64-v8a"))

    val pkgInfo = PackageInfo().apply {
      packageName = "com.example.heavy"
      applicationInfo = ApplicationInfo().apply {
        packageName = "com.example.heavy"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
          minSdkVersion = 99
        }
      }
      requestedPermissions = arrayOf(
        "com.google.android.c2dm.permission.RECEIVE",
        "com.android.vending.CHECK_LICENSE",
        "android.permission.BIND_DEVICE_ADMIN",
        "android.permission.CAMERA",
      )
    }

    val compat = CloneRuntimeCompatibilityAnalyzer.analyze(
      packageName = "com.example.heavy",
      pkgInfo = pkgInfo,
      splitAnalysis = splitAnalysis,
      obbFiles = emptyList(),
      hasLauncherActivity = true,
      workProfileVerified = false,
      hostSdkInt = 35,
      hostSupportedAbis = listOf("arm64-v8a"),
    )

    assertTrue(compat.requiresGooglePlayServices)
    assertTrue(compat.hasDrmOrIntegritySignals)
    assertTrue(compat.hasPrivilegedPermissions)
    assertTrue("android.permission.CAMERA" in compat.runtimePermissions)
    assertFalse("Must never claim in-process arbitrary APK execution", compat.canLaunchArbitraryCodeInProcess)
    assertFalse("High minSdk must block staging", compat.minSdkCompatible)
    assertEquals(CloneExecutionBackend.INCOMPATIBLE, compat.backend)
  }

  @Test
  fun `CloneEnvironmentContext isolates filesDir cacheDir obbDir and blocks cross-clone traversal`() {
    val envA = cloneStorage.createOrGetEnvironment("com.iso.alpha")
    val envB = cloneStorage.createOrGetEnvironment("com.iso.beta")
    val ctxA = CloneEnvironmentContext(context, "com.iso.alpha", envA)
    val ctxB = CloneEnvironmentContext(context, "com.iso.beta", envB)

    assertEquals(File(envA.dataDirPath).canonicalPath, ctxA.filesDir.canonicalPath)
    assertEquals(File(envA.cacheDirPath).canonicalPath, ctxA.cacheDir.canonicalPath)
    assertEquals(File(envA.obbDirPath).canonicalPath, ctxA.obbDir.canonicalPath)

    ctxA.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("k", "A").commit()
    ctxB.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("k", "B").commit()
    assertEquals("A", ctxA.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("k", null))
    assertEquals("B", ctxB.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("k", null))

    var blocked = false
    try {
      ctxA.resolveIsolatedDataFile("../com.iso.beta/Data/leak.txt")
    } catch (_: IllegalArgumentException) {
      blocked = true
    }
    assertTrue("CloneEnvironmentContext must block escaping to another clone", blocked)
  }
}
