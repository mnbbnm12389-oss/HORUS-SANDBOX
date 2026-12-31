package com.example.packageengine

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.HorusDatabase
import com.example.core.model.InspectionVerdict
import com.example.core.model.PackageFormat
import com.example.core.model.SignatureTrustStatus
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import com.example.storage.ArchiveExtractionLimits
import com.example.storage.HorusStorageManager
import com.example.storage.VaultZone
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PackageInspectorTest {

  private lateinit var context: Context
  private lateinit var storage: HorusStorageManager
  private lateinit var coreRepo: HorusCoreRepository
  private lateinit var inspector: PackageInspector

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val db = HorusDatabase.createInMemory(context)
    val prefs = HorusPreferencesRepository(context)
    coreRepo = HorusCoreRepository(db)
    storage = HorusStorageManager(context, prefs, coreRepo)
    inspector = PackageInspector(context, storage, coreRepo)
  }

  @Test
  fun `inspecting xapk extracts split apks obb and manifest metadata into vault`() = runTest {
    storage.initializeVaultStructure()
    val xapk = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "sample_bundle.xapk")
    ZipOutputStream(FileOutputStream(xapk)).use { zip ->
      zip.putNextEntry(ZipEntry("manifest.json"))
      zip.write(
        """{"package_name":"com.sample.isolated","name":"Sample Bundle","version_name":"2.1.0","version_code":21}"""
          .toByteArray(),
      )
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("base.apk"))
      zip.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("split_config.arm64_v8a.apk"))
      zip.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("Android/obb/com.sample.isolated/main.obb"))
      zip.write(byteArrayOf(1, 2, 3))
      zip.closeEntry()
    }

    val report = inspector.inspectLocalArchive(xapk)
    assertEquals(PackageFormat.XAPK, report.format)
    assertEquals("com.sample.isolated", report.packageName)
    assertEquals("Sample Bundle", report.displayName)
    assertEquals(2, report.splitApks.size)
    assertEquals(1, report.obbFiles.size)
    assertTrue(File(report.stagedVaultPath, "inspection_report.json").exists())
    assertEquals("com.sample.isolated", coreRepo.getApp("com.sample.isolated")?.packageName)
  }

  @Test
  fun `inspecting apks and apkm detects multiple split apks`() = runTest {
    storage.initializeVaultStructure()
    val apks = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "multi_split.apks")
    ZipOutputStream(FileOutputStream(apks)).use { zip ->
      zip.putNextEntry(ZipEntry("base.apk"))
      zip.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("split_config.en.apk"))
      zip.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("split_config.xxhdpi.apk"))
      zip.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
      zip.closeEntry()
    }
    val apksReport = inspector.inspectLocalArchive(apks)
    assertEquals(PackageFormat.APKS, apksReport.format)
    assertEquals(3, apksReport.splitApks.size)

    val apkm = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "bundle.apkm")
    ZipOutputStream(FileOutputStream(apkm)).use { zip ->
      zip.putNextEntry(ZipEntry("info.json"))
      zip.write("""{"pname":"com.apkm.bundle","name":"APKM Bundle","version_code":5}""".toByteArray())
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("base.apk"))
      zip.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("split_config.arm64_v8a.apk"))
      zip.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
      zip.closeEntry()
    }
    val apkmReport = inspector.inspectLocalArchive(apkm)
    assertEquals(PackageFormat.APKM, apkmReport.format)
    assertEquals("com.apkm.bundle", apkmReport.packageName)
    assertEquals(2, apkmReport.splitApks.size)
  }

  @Test
  fun `zip slip entry inside bundle is blocked`() = runTest {
    storage.initializeVaultStructure()
    val evilApks = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "malicious.apks")
    ZipOutputStream(FileOutputStream(evilApks)).use { zip ->
      zip.putNextEntry(ZipEntry("../../escaped.apk"))
      zip.write(byteArrayOf(1, 2, 3))
      zip.closeEntry()
    }

    val report = inspector.inspectLocalArchive(evilApks)
    assertEquals(InspectionVerdict.CORRUPTED_OR_TAMPERED, report.inspectionVerdict)
    assertEquals(SignatureTrustStatus.TAMPERED, report.signatureStatus)
    assertTrue("Zip slip path traversal must be flagged", report.rejectionReason != null)
  }

  @Test
  fun `corrupted non-zip apk and empty apks are flagged as tampered`() = runTest {
    storage.initializeVaultStructure()
    val corruptApk = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "corrupt.apk")
    corruptApk.writeBytes("NOT_A_VALID_ZIP_OR_APK_BYTES".toByteArray())

    val apkReport = inspector.inspectLocalArchive(corruptApk)
    assertEquals(SignatureTrustStatus.TAMPERED, apkReport.signatureStatus)
    assertTrue(apkReport.riskFindings.any { it.contains("Corrupted or invalid archive", ignoreCase = true) })
  }

  @Test
  fun `oversized archive and excessive split entry count are rejected`() = runTest {
    storage.initializeVaultStructure()
    val boundedInspector = PackageInspector(
      context = context,
      storageManager = storage,
      coreRepository = coreRepo,
      extractionLimits = ArchiveExtractionLimits(
        maxEntries = 3,
        maxSingleEntryBytes = 1024L,
        maxTotalExtractedBytes = 2048L,
      ),
    )

    val oversized = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "oversized.apk")
    oversized.writeBytes(ByteArray(3000) { 0x11 })
    var sizeRejected = false
    try {
      boundedInspector.inspectLocalArchive(oversized)
    } catch (_: SecurityException) {
      sizeRejected = true
    }
    assertTrue("Oversized archive must throw SecurityException", sizeRejected)

    val manyEntries = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "too_many.apks")
    ZipOutputStream(FileOutputStream(manyEntries)).use { zip ->
      repeat(5) { idx ->
        zip.putNextEntry(ZipEntry("part_$idx.apk"))
        zip.write(byteArrayOf(1, 2))
        zip.closeEntry()
      }
    }
    val report = boundedInspector.inspectLocalArchive(manyEntries)
    assertEquals(InspectionVerdict.SECURITY_LIMIT_EXCEEDED, report.inspectionVerdict)
    assertNotEquals(SignatureTrustStatus.TAMPERED, report.signatureStatus)
    assertTrue("Limit exceeded must not auto-score 100/100", report.riskScore < 100)
    assertTrue("Rejection reason must mention ZIP entries", report.rejectionReason?.contains("entries", ignoreCase = true) == true)
  }

  @Test
  fun `valid apk with more than 512 entries passes inspection without false tampered verdict`() = runTest {
    storage.initializeVaultStructure()
    val realScaleApk = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "large_valid_app.apk")
    ZipOutputStream(FileOutputStream(realScaleApk)).use { zip ->
      zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
      zip.write(byteArrayOf(0x03, 0x00, 0x08, 0x00))
      zip.closeEntry()
      repeat(750) { idx ->
        zip.putNextEntry(ZipEntry("res/drawable/ic_item_$idx.png"))
        zip.write(byteArrayOf(1, 2, 3))
        zip.closeEntry()
      }
    }
    inspector.testArchiveInfoOverride = {
      @Suppress("DEPRECATION")
      PackageInfo().apply {
        packageName = "com.example.largevalid"
        versionName = "3.4.0"
        longVersionCode = 34L
        applicationInfo = ApplicationInfo().apply {
          packageName = "com.example.largevalid"
          targetSdkVersion = 35
          minSdkVersion = 24
        }
        signatures = arrayOf(Signature(ByteArray(64) { 0x33 }))
      }
    }

    val report = inspector.inspectLocalArchive(realScaleApk)
    assertEquals(InspectionVerdict.VALID_VERIFIED, report.inspectionVerdict)
    assertEquals(SignatureTrustStatus.VERIFIED_SIGNER, report.signatureStatus)
    assertEquals(751, report.archiveEntryCount)
    assertTrue("Valid large APK must have low risk score", report.riskScore < 30)
  }

  @Test
  fun `duplicate zip entry inside apk is rejected as tampered`() = runTest {
    storage.initializeVaultStructure()
    val dupApk = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "duplicate_entry.apk")
    ZipOutputStream(FileOutputStream(dupApk)).use { zip ->
      zip.putNextEntry(ZipEntry("classes.dex"))
      zip.write(byteArrayOf(1, 2, 3))
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
      zip.write(byteArrayOf(4, 5, 6))
      zip.closeEntry()
    }
    // Verify normal zip check fails on duplicate names by testing ZipSecurityGuards directly via crafted raw stream
    val zipBytes = java.io.ByteArrayOutputStream()
    ZipOutputStream(zipBytes).use { zip ->
      val e1 = ZipEntry("classes.dex")
      zip.putNextEntry(e1)
      zip.write(byteArrayOf(1))
      zip.closeEntry()
      // Force duplicate name through ZipSecurityGuards.validateSafeEntryName + custom test with Apache-free check
      val e2 = ZipEntry("./classes.dex")
      zip.putNextEntry(e2)
      zip.write(byteArrayOf(2))
      zip.closeEntry()
    }
    val craftedDup = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "shadowed_dup.apk")
    craftedDup.writeBytes(zipBytes.toByteArray())

    val report = inspector.inspectLocalArchive(craftedDup)
    assertEquals(InspectionVerdict.CORRUPTED_OR_TAMPERED, report.inspectionVerdict)
    assertEquals(SignatureTrustStatus.TAMPERED, report.signatureStatus)
    assertTrue(
      "Duplicate/conflicting entry must be flagged",
      report.rejectionReason?.contains("Duplicate", ignoreCase = true) == true,
    )
  }

  @Test
  fun `apk exceeding single entry byte limit triggers security limit exceeded not tampered`() = runTest {
    storage.initializeVaultStructure()
    val tightInspector = PackageInspector(
      context = context,
      storageManager = storage,
      coreRepository = coreRepo,
      apkInspectionLimits = ArchiveExtractionLimits(
        maxEntries = 100,
        maxSingleEntryBytes = 1024L,
        maxTotalExtractedBytes = 64 * 1024L,
        maxCompressionRatio = 100.0,
      ),
    )
    val bigEntryApk = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "big_entry.apk")
    ZipOutputStream(FileOutputStream(bigEntryApk)).use { zip ->
      zip.putNextEntry(ZipEntry("assets/data.bin"))
      zip.write(ByteArray(4096) { 0x42 })
      zip.closeEntry()
    }

    val report = tightInspector.inspectLocalArchive(bigEntryApk)
    assertEquals(InspectionVerdict.SECURITY_LIMIT_EXCEEDED, report.inspectionVerdict)
    assertNotEquals(SignatureTrustStatus.TAMPERED, report.signatureStatus)
    assertTrue(report.riskScore < 100)
  }

  @Test
  fun `malformed package metadata is rejected and flagged tampered`() = runTest {
    storage.initializeVaultStructure()
    val malformed = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "bad_meta.xapk")
    ZipOutputStream(FileOutputStream(malformed)).use { zip ->
      zip.putNextEntry(ZipEntry("manifest.json"))
      zip.write("""{"package_name":"../invalid package!","name":"BadMeta"}""".toByteArray())
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("base.apk"))
      zip.write(byteArrayOf(1, 2, 3, 4))
      zip.closeEntry()
    }

    val report = inspector.inspectLocalArchive(malformed)
    assertEquals(SignatureTrustStatus.TAMPERED, report.signatureStatus)
    assertTrue(report.packageName.startsWith("invalid."))
    assertTrue(report.riskFindings.any { it.contains("Malformed package identifier", ignoreCase = true) })
  }

  @Test
  fun `mismatched split apk signature is detected and flagged`() = runTest {
    storage.initializeVaultStructure()
    val bundle = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "mismatch_splits.apks")
    ZipOutputStream(FileOutputStream(bundle)).use { zip ->
      zip.putNextEntry(ZipEntry("base.apk"))
      zip.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1))
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("split_config.arm64_v8a.apk"))
      zip.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 2))
      zip.closeEntry()
    }

    inspector.testArchiveInfoOverride = { file ->
      val certByte: Byte = if (file.name.contains("split_config")) 0x22 else 0x11
      @Suppress("DEPRECATION")
      PackageInfo().apply {
        packageName = "com.example.splitcheck"
        versionName = "1.0"
        longVersionCode = 1L
        applicationInfo = ApplicationInfo().apply {
          packageName = "com.example.splitcheck"
          targetSdkVersion = 34
          minSdkVersion = 24
        }
        signatures = arrayOf(Signature(ByteArray(64) { certByte }))
      }
    }

    val report = inspector.inspectLocalArchive(bundle)
    assertEquals(SignatureTrustStatus.MISMATCHED_SPLIT_SIGNATURES, report.signatureStatus)
    assertTrue(report.riskFindings.any { it.contains("signature mismatch", ignoreCase = true) })
  }

  @Test
  fun `unsigned apk reports unsigned status and elevated risk`() = runTest {
    storage.initializeVaultStructure()
    val apk = storage.resolveSafeZoneFile(VaultZone.PACKAGES, "unsigned_valid_zip.apk")
    ZipOutputStream(FileOutputStream(apk)).use { zip ->
      zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
      zip.write(byteArrayOf(1, 2, 3, 4))
      zip.closeEntry()
    }
    inspector.testArchiveInfoOverride = {
      PackageInfo().apply {
        packageName = "com.example.unsigned"
        versionName = "1.0"
        longVersionCode = 1L
        applicationInfo = ApplicationInfo().apply {
          packageName = "com.example.unsigned"
          targetSdkVersion = 34
          minSdkVersion = 24
        }
      }
    }

    val report = inspector.inspectLocalArchive(apk)
    assertEquals(SignatureTrustStatus.UNSIGNED_OR_INVALID, report.signatureStatus)
    assertTrue(report.riskScore >= 45)
  }
}
