package com.example.storage

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.db.HorusDatabase
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HorusStorageIsolationTest {

  private lateinit var context: Context
  private lateinit var db: HorusDatabase
  private lateinit var prefs: HorusPreferencesRepository
  private lateinit var coreRepo: HorusCoreRepository
  private lateinit var storage: HorusStorageManager

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = HorusDatabase.createInMemory(context)
    prefs = HorusPreferencesRepository(context)
    coreRepo = HorusCoreRepository(db)
    storage = HorusStorageManager(context, prefs, coreRepo)
  }

  @Test
  fun `vault initializes all 9 HORUS_SANDBOX compartments`() = runTest {
    val zones = storage.initializeVaultStructure()
    assertEquals(9, zones.size)
    VaultZone.entries.forEach { zone ->
      assertTrue("Missing ${zone.folderName}", storage.zoneDir(zone).exists())
    }
  }

  @Test
  fun `host file access gate blocks queries and copies when disabled`() = runTest {
    storage.initializeVaultStructure()
    storage.setHostFileAccessEnabled(false)

    val result = storage.queryApprovedHostFiles()
    assertTrue("Expected HostAccessResult.Blocked", result is HostAccessResult.Blocked)

    val copyResult = storage.copyHostDocumentToSharedFiles(Uri.parse("content://host.provider/doc/1"))
    assertTrue("Expected failure when host access is disabled", copyResult.isFailure)
    assertTrue(copyResult.exceptionOrNull() is SecurityException)
  }

  @Test
  fun `toggling host file access off revokes approved tree and re-locks`() = runTest {
    storage.initializeVaultStructure()
    storage.setHostFileAccessEnabled(true)
    val registered = storage.registerApprovedHostTree(Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments"))
    assertTrue(registered)

    storage.setHostFileAccessEnabled(false)
    val postDisable = storage.queryApprovedHostFiles()
    assertTrue(postDisable is HostAccessResult.Blocked)
  }

  @Test
  fun `cryptographic deletion unlinks vault files destroys DEK and blocks outside vault`() = runTest {
    storage.initializeVaultStructure()
    val secretBytes = "horus-confidential-sandbox-state".toByteArray()
    val blob = storage.writeEncryptedVaultBlob(
      zone = VaultZone.APPLICATIONS,
      fileName = "secret_payload.enc",
      keyId = "app_test_dek",
      plaintext = secretBytes,
    )
    assertTrue(blob.exists())
    assertTrue(storage.keyFileForId("app_test_dek").exists())
    assertArrayEquals(secretBytes, storage.readEncryptedVaultBlob(VaultZone.APPLICATIONS, "secret_payload.enc", "app_test_dek"))

    val report = storage.cryptographicDelete(blob, associatedKeyId = "app_test_dek")
    assertEquals(1, report.filesUnlinked)
    assertEquals(1, report.cryptographicKeysDestroyed)
    assertFalse(blob.exists())
    assertFalse(storage.keyFileForId("app_test_dek").exists())
    assertNull(storage.readEncryptedVaultBlob(VaultZone.APPLICATIONS, "secret_payload.enc", "app_test_dek"))
    assertTrue(report.limitationNote.contains("wear-leveling", ignoreCase = true))

    val outsideFile = File(context.cacheDir, "outside_host.txt").apply { writeText("keep") }
    var blockedOutside = false
    try {
      storage.cryptographicDelete(outsideFile)
    } catch (_: IllegalArgumentException) {
      blockedOutside = true
    }
    assertTrue("Should block deleting files outside HORUS_SANDBOX", blockedOutside)
    assertTrue(outsideFile.exists())
  }

  @Test
  fun `zip security guards block zip slip and oversized bomb payloads`() {
    val dest = File(context.cacheDir, "zip_guard_test").apply { mkdirs() }
    var slipBlocked = false
    try {
      ZipSecurityGuards.resolveSafeEntryTarget(dest, "../../system/evil.so")
    } catch (_: IllegalArgumentException) {
      slipBlocked = true
    }
    assertTrue("Zip Slip must be rejected", slipBlocked)

    val limits = ArchiveExtractionLimits(
      maxEntries = 4,
      maxSingleEntryBytes = 512L,
      maxTotalExtractedBytes = 1024L,
    )
    val oversizedPayload = ByteArray(1024) { 0x41 }
    val entry = ZipEntry("bomb.bin")
    var quotaBlocked = false
    try {
      ZipSecurityGuards.copyEntryBounded(
        entry = entry,
        input = ByteArrayInputStream(oversizedPayload),
        output = ByteArrayOutputStream(),
        totalExtractedSoFar = 0L,
        limits = limits,
      )
    } catch (_: SecurityException) {
      quotaBlocked = true
    }
    assertTrue("Oversized ZIP entry must be blocked", quotaBlocked)
  }

  @Test
  fun `backup create and restore validates sha256 integrity and rejects tampering`() = runTest {
    storage.initializeVaultStructure()
    prefs.setVirtualRootMasterEnabled(true)
    prefs.setCryptographicDeletionEnabled(true)
    val backup = storage.createBackupArchive(includeLogs = true)
    assertTrue(File(backup.filePath).exists())
    assertEquals(64, backup.checksumSha256.length)

    // Tampered expected SHA-256 must fail restore
    val badChecksumResult = storage.restoreBackupArchive(File(backup.filePath), expectedSha256 = "0".repeat(64))
    assertTrue(badChecksumResult.isFailure)
    assertTrue(badChecksumResult.exceptionOrNull() is SecurityException)

    // Tampered backup archive missing manifest must fail restore
    val emptyBackup = storage.resolveSafeZoneFile(VaultZone.BACKUPS, "corrupt_backup.zip")
    ZipOutputStream(FileOutputStream(emptyBackup)).use { zip ->
      zip.putNextEntry(ZipEntry("unexpected.txt"))
      zip.write("tampered".toByteArray())
      zip.closeEntry()
    }
    val corruptRestore = storage.restoreBackupArchive(emptyBackup)
    assertTrue(corruptRestore.isFailure)

    prefs.setVirtualRootMasterEnabled(false)
    val restored = storage.restoreBackupArchive(File(backup.filePath), expectedSha256 = backup.checksumSha256)
    assertTrue(restored.isSuccess)
    assertTrue(prefs.getSettingsSnapshot().virtualRootMasterEnabled)
    assertEquals(
      KeystoreVaultCipher.sha256Hex(File(backup.filePath).readBytes()),
      backup.checksumSha256,
    )
  }
}
