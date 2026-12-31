package com.example.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.db.HorusDatabase
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloneEnvironmentStorageTest {

  private lateinit var context: Context
  private lateinit var storage: HorusStorageManager
  private lateinit var cloneStorage: CloneEnvironmentStorage
  private lateinit var cipher: KeystoreVaultCipher

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val db = HorusDatabase.createInMemory(context)
    val prefs = HorusPreferencesRepository(context)
    val repo = HorusCoreRepository(db)
    cipher = KeystoreVaultCipher()
    storage = HorusStorageManager(context, prefs, repo, cipher)
    kotlinx.coroutines.runBlocking { storage.initializeVaultStructure() }
    cloneStorage = CloneEnvironmentStorage(storage, cipher)
  }

  @Test
  fun `createOrGetEnvironment builds all 7 isolated clone compartments`() {
    val env = cloneStorage.createOrGetEnvironment("com.alpha.clone")
    assertTrue(cloneStorage.hasCompleteStructure("com.alpha.clone"))
    listOf(
      env.apkDirPath,
      env.dataDirPath,
      env.cacheDirPath,
      env.obbDirPath,
      env.nativeLibsDirPath,
      env.configDirPath,
      env.logsDirPath,
    ).forEach { path ->
      val dir = File(path)
      assertTrue("Missing compartment: $path", dir.exists() && dir.isDirectory)
    }
  }

  @Test
  fun `cross-clone and path traversal access are strictly blocked`() {
    cloneStorage.createOrGetEnvironment("com.alpha.clone")
    cloneStorage.createOrGetEnvironment("com.beta.clone")

    var invalidPkgRejected = false
    try {
      cloneStorage.cloneRoot("../com.beta.clone")
    } catch (_: IllegalArgumentException) {
      invalidPkgRejected = true
    }
    assertTrue("Traversal package name must be rejected", invalidPkgRejected)

    var crossCloneRejected = false
    try {
      cloneStorage.resolveSafeCloneFile("com.alpha.clone", "Data", "../com.beta.clone/Data/secret.bin")
    } catch (_: IllegalArgumentException) {
      crossCloneRejected = true
    } catch (_: SecurityException) {
      crossCloneRejected = true
    }
    assertTrue("Cross-clone relative traversal must be rejected", crossCloneRejected)

    val betaFile = cloneStorage.resolveSafeCloneFile("com.beta.clone", "Data", "beta.bin")
    assertFalse(cloneStorage.isFileInsideClone("com.alpha.clone", betaFile))
    assertTrue(cloneStorage.isFileInsideClone("com.beta.clone", betaFile))
  }

  @Test
  fun `independent per-clone AES-256 DEKs isolate Clone A data from Clone B`() {
    val secretA = "clone-A-private-state".toByteArray()
    val secretB = "clone-B-private-state".toByteArray()

    val fileA = cloneStorage.writeClonePrivateData("com.alpha.clone", "state.dat", secretA)
    val fileB = cloneStorage.writeClonePrivateData("com.beta.clone", "state.dat", secretB)

    // Ciphertext must not contain plaintext
    assertFalse(fileA.readBytes().toString(Charsets.UTF_8).contains("clone-A-private-state"))
    assertFalse(fileB.readBytes().toString(Charsets.UTF_8).contains("clone-B-private-state"))

    // Each clone reads only its own data
    assertArrayEquals(secretA, cloneStorage.readClonePrivateData("com.alpha.clone", "state.dat"))
    assertArrayEquals(secretB, cloneStorage.readClonePrivateData("com.beta.clone", "state.dat"))

    // Attempting to decrypt Clone A's file with Clone B's DEK must fail
    val dekB = cipher.loadDekFromStorage(storage.keyFileForId("clone_com.beta.clone"))!!
    val crossDecrypt = runCatching { cipher.decryptWithKey(dekB, fileA.readBytes()) }
    assertTrue("Clone B DEK must NOT decrypt Clone A encrypted data", crossDecrypt.isFailure)
  }

  @Test
  fun `clone persistence survives new storage instance and cache clear preserves Data`() {
    val pkg = "com.persist.app"
    cloneStorage.writeClonePrivateData(pkg, "profile.json", """{"user":"alice"}""".toByteArray())
    cloneStorage.writeCloneConfig(pkg, "clone_manifest.json", """{"stage":"READY"}""")
    val cacheFile = cloneStorage.resolveSafeCloneFile(pkg, "Cache", "thumb.tmp")
    cacheFile.writeText("temp cache")

    val removed = cloneStorage.clearCloneCache(pkg)
    assertEquals(1, removed)
    assertFalse(cacheFile.exists())

    // Simulate process restart with fresh CloneEnvironmentStorage instance
    val fresh = CloneEnvironmentStorage(storage, cipher)
    val data = fresh.readClonePrivateData(pkg, "profile.json")
    assertNotNull(data)
    assertEquals("""{"user":"alice"}""", data!!.toString(Charsets.UTF_8))
    assertEquals("""{"stage":"READY"}""", fresh.readCloneConfig(pkg, "clone_manifest.json"))
  }

  @Test
  fun `logs redact sensitive tokens and backup restore enforces sha256 verification`() = runTest {
    val pkg = "com.backup.clone"
    cloneStorage.appendCloneLog(pkg, line = "AUTH token=supersecret123 password=hunter2 jwt=eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.sig123")
    val log = cloneStorage.readCloneLog(pkg)
    assertFalse("Raw token must be redacted", log.contains("supersecret123"))
    assertFalse("Raw password must be redacted", log.contains("hunter2"))
    assertFalse("Raw JWT must be redacted", log.contains("eyJhbGciOiJIUzI1NiJ9"))
    assertTrue(log.contains("[REDACTED]"))

    cloneStorage.writeClonePrivateData(pkg, "savegame.bin", "level=99".toByteArray())
    cloneStorage.resolveSafeCloneFile(pkg, "OBB", "main.1.com.backup.clone.obb").writeBytes(byteArrayOf(7, 8, 9))

    val (backupZip, sha) = cloneStorage.backupCloneData(pkg, includeApk = false)
    assertTrue(backupZip.exists())
    assertEquals(64, sha.length)

    // Wrong SHA must fail restore
    val bad = cloneStorage.restoreCloneData(pkg, backupZip, expectedSha256 = "f".repeat(64))
    assertTrue(bad.isFailure)

    // Unexpected compartment inside backup zip must fail restore
    val evilZip = storage.resolveSafeZoneFile(VaultZone.BACKUPS, "evil_clone_backup.zip")
    ZipOutputStream(FileOutputStream(evilZip)).use { zos ->
      zos.putNextEntry(ZipEntry("OtherApp/evil.bin"))
      zos.write(byteArrayOf(1, 2, 3))
      zos.closeEntry()
    }
    assertTrue(cloneStorage.restoreCloneData(pkg, evilZip).isFailure)

    // Wipe and restore cleanly
    File(cloneStorage.createOrGetEnvironment(pkg).dataDirPath, "savegame.bin").delete()
    val ok = cloneStorage.restoreCloneData(pkg, backupZip, expectedSha256 = sha)
    assertTrue(ok.isSuccess)
    assertEquals("level=99", cloneStorage.readClonePrivateData(pkg, "savegame.bin")!!.toString(Charsets.UTF_8))
  }

  @Test
  fun `removeCloneEnvironment cleans up folder and destroys independent DEK`() {
    val pkg = "com.rollback.clone"
    cloneStorage.writeClonePrivateData(pkg, "secret.bin", "wipe-me".toByteArray())
    assertTrue(cloneStorage.hasCompleteStructure(pkg))
    assertTrue(storage.keyFileForId("clone_$pkg").exists())

    assertTrue(cloneStorage.removeCloneEnvironment(pkg))
    assertFalse(cloneStorage.hasCompleteStructure(pkg))
    assertFalse(storage.keyFileForId("clone_$pkg").exists())
    assertNull(cloneStorage.readClonePrivateData(pkg, "secret.bin"))
  }
}
