package com.example.packageengine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.HorusDatabase
import com.example.core.model.PackageFormat
import com.example.core.model.SplitKind
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import com.example.storage.HorusStorageManager
import com.example.storage.VaultZone
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SplitBundleAnalyzerTest {

  private lateinit var context: Context
  private lateinit var storage: HorusStorageManager
  private lateinit var inspector: PackageInspector

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val db = HorusDatabase.createInMemory(context)
    val prefs = HorusPreferencesRepository(context)
    val repo = HorusCoreRepository(db)
    storage = HorusStorageManager(context, prefs, repo)
    kotlinx.coroutines.runBlocking { storage.initializeVaultStructure() }
    inspector = PackageInspector(context, storage, repo)
  }

  private fun writeApkWithEntries(dest: File, entries: Map<String, ByteArray>): File {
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
  fun `classifies base abi language density and feature splits accurately`() {
    val dir = File(context.cacheDir, "split_classify").apply { deleteRecursively(); mkdirs() }
    val base = writeApkWithEntries(File(dir, "base.apk"), mapOf("AndroidManifest.xml" to byteArrayOf(1)))
    val abi = writeApkWithEntries(
      File(dir, "split_config.arm64_v8a.apk"),
      mapOf("lib/arm64-v8a/libnative.so" to byteArrayOf(0x7F, 0x45, 0x4C, 0x46)),
    )
    val lang = writeApkWithEntries(File(dir, "split_config.ar.apk"), mapOf("resources.arsc" to byteArrayOf(2)))
    val density = writeApkWithEntries(File(dir, "split_config.xxhdpi.apk"), mapOf("res/drawable/a.png" to byteArrayOf(3)))
    val feature = writeApkWithEntries(File(dir, "split_dynamic_feature.apk"), mapOf("classes.dex" to byteArrayOf(4)))

    val analysis = SplitBundleAnalyzer.analyze(
      apkFiles = listOf(base, abi, lang, density, feature),
      hostSupportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
    )

    assertFalse(analysis.hasMissingBaseApk)
    assertTrue(analysis.isAbiCompatible)
    assertEquals("arm64-v8a", analysis.matchedHostAbi)
    assertEquals(SplitKind.BASE, analysis.parts.first { it.fileName == "base.apk" }.kind)
    assertEquals(SplitKind.ABI, analysis.parts.first { it.fileName == "split_config.arm64_v8a.apk" }.kind)
    assertEquals(SplitKind.LANGUAGE, analysis.parts.first { it.fileName == "split_config.ar.apk" }.kind)
    assertEquals(SplitKind.DENSITY, analysis.parts.first { it.fileName == "split_config.xxhdpi.apk" }.kind)
    assertEquals(SplitKind.FEATURE, analysis.parts.first { it.fileName == "split_dynamic_feature.apk" }.kind)
  }

  @Test
  fun `rejects incompatible ABI-only bundle and missing base apk`() {
    val dir = File(context.cacheDir, "split_reject").apply { deleteRecursively(); mkdirs() }
    val x86Only = writeApkWithEntries(
      File(dir, "split_config.x86.apk"),
      mapOf("lib/x86/libgame.so" to byteArrayOf(0x7F, 0x45, 0x4C, 0x46)),
    )

    val analysis = SplitBundleAnalyzer.analyze(
      apkFiles = listOf(x86Only),
      hostSupportedAbis = listOf("arm64-v8a"),
    )

    assertTrue("Missing base.apk must be flagged", analysis.hasMissingBaseApk)
    assertFalse("x86-only native lib must fail on arm64-v8a host", analysis.isAbiCompatible)
    assertTrue(analysis.rejectionReasons.size >= 2)
  }

  @Test
  fun `inspecting xapk actually extracts OBB files and reports native ABIs`() = runTest {
    val xapk = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "game_with_obb.xapk")
    val innerBase = File(context.cacheDir, "temp_inner_base.apk")
    writeApkWithEntries(
      innerBase,
      mapOf(
        "AndroidManifest.xml" to byteArrayOf(0x03, 0x00, 0x08, 0x00),
        "lib/arm64-v8a/libunity.so" to byteArrayOf(0x7F, 0x45, 0x4C, 0x46),
      ),
    )

    ZipOutputStream(FileOutputStream(xapk)).use { zip ->
      zip.putNextEntry(ZipEntry("manifest.json"))
      zip.write(
        """{"package_name":"com.game.withobb","name":"Game OBB","version_name":"1.5","version_code":15}"""
          .toByteArray(),
      )
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("base.apk"))
      zip.write(innerBase.readBytes())
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("Android/obb/com.game.withobb/main.15.com.game.withobb.obb"))
      zip.write(byteArrayOf(10, 20, 30, 40))
      zip.closeEntry()
    }

    val report = inspector.inspectLocalArchive(xapk)
    assertEquals(PackageFormat.XAPK, report.format)
    assertEquals(1, report.obbFiles.size)
    assertEquals(1, report.obbExtractedPaths.size)
    val extractedObb = File(report.obbExtractedPaths.first())
    assertTrue("OBB file must actually be extracted to staging/OBB/", extractedObb.exists())
    assertEquals(4L, extractedObb.length())
    assertTrue("Native ABI must be detected from base.apk", "arm64-v8a" in report.nativeAbis)
    assertTrue(report.splitParts.any { it.kind == SplitKind.BASE })
  }
}
