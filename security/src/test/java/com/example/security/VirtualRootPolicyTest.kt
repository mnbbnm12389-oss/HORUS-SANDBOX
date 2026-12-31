package com.example.security

import android.accounts.AccountManager
import android.accounts.AuthenticatorDescription
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.HorusDatabase
import com.example.core.model.VirtualRootPolicy
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import com.example.storage.HorusStorageManager
import com.example.storage.VaultZone
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VirtualRootPolicyTest {

  private lateinit var context: Context
  private lateinit var storage: HorusStorageManager
  private lateinit var manager: VirtualRootManager
  private lateinit var coreRepo: HorusCoreRepository
  private lateinit var gmsManager: GmsDiagnosticManager

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val db = HorusDatabase.createInMemory(context)
    val prefs = HorusPreferencesRepository(context)
    coreRepo = HorusCoreRepository(db)
    storage = HorusStorageManager(context, prefs, coreRepo)
    manager = VirtualRootManager(prefs, coreRepo, storage)
    gmsManager = GmsDiagnosticManager(context, storage, coreRepo)
  }

  @Test
  fun `master switch disabled blocks virtual su even for allow rule`() = runTest {
    manager.setMasterEnabled(false)
    manager.setAppPolicy("com.test.tool", "Test Tool", VirtualRootPolicy.ALLOW)

    val decision = manager.evaluateVirtualSuRequest("com.test.tool", "Test Tool", "id")
    assertTrue(decision is VirtualSuDecision.Denied)
  }

  @Test
  fun `master switch enabled enforces allow deny prompt and maintains immutable hash chain`() = runTest {
    manager.setMasterEnabled(true)
    manager.setAppPolicy("com.test.allowed", "Allowed Tool", VirtualRootPolicy.ALLOW)
    manager.setAppPolicy("com.test.prompt", "Prompt Tool", VirtualRootPolicy.PROMPT)
    manager.setAppPolicy("com.test.denied", "Denied Tool", VirtualRootPolicy.DENY)

    val allowed = manager.evaluateVirtualSuRequest("com.test.allowed", "Allowed Tool", "whoami")
    assertTrue(allowed is VirtualSuDecision.Granted)
    assertEquals(0, (allowed as VirtualSuDecision.Granted).virtualUid)

    val prompt = manager.evaluateVirtualSuRequest("com.test.prompt", "Prompt Tool", "id")
    assertTrue(prompt is VirtualSuDecision.PromptRequired)

    val denied = manager.evaluateVirtualSuRequest("com.test.denied", "Denied Tool", "whoami")
    assertTrue(denied is VirtualSuDecision.Denied)
    assertEquals(1, coreRepo.getVirtualRootRule("com.test.allowed")?.grantedCount)
    assertEquals(1, coreRepo.getVirtualRootRule("com.test.denied")?.deniedCount)

    assertTrue("Valid audit chain must verify", manager.verifyAuditChainIntegrity())

    // Simulate tampering of the JSONL audit log
    val auditFile = storage.resolveSafeZoneFile(VaultZone.VIRTUAL_ROOT, "virtual_su_audit.jsonl")
    val tampered = auditFile.readText().replace("SU_GRANTED", "TAMPERED_ACTION")
    auditFile.writeText(tampered)
    assertFalse("Tampered audit chain must be detected", manager.verifyAuditChainIntegrity())
  }

  @Test
  fun `gms diagnostics distinguishes detection operational status auth play store and integrity preconditions`() = runTest {
    storage.initializeVaultStructure()

    // Baseline: nothing installed in Robolectric test environment
    val baseline = gmsManager.runLiveDiagnostics()
    assertFalse(baseline.gmsDetected)
    assertFalse(baseline.gmsOperational)
    assertFalse(baseline.playStoreAvailable)
    assertFalse(baseline.playIntegrityPreconditionsMet)

    // Install GMS + Play Store + Google authenticator
    val shadowPm = Shadows.shadowOf(context.packageManager)
    @Suppress("DEPRECATION")
    shadowPm.installPackage(
      PackageInfo().apply {
        packageName = "com.google.android.gms"
        versionName = "25.0.0"
        longVersionCode = 250000L
        applicationInfo = ApplicationInfo().apply {
          packageName = "com.google.android.gms"
          enabled = true
        }
        signatures = arrayOf(Signature(ByteArray(32) { 0x3A }))
      },
    )
    @Suppress("DEPRECATION")
    shadowPm.installPackage(
      PackageInfo().apply {
        packageName = "com.android.vending"
        versionName = "44.1.0"
        longVersionCode = 440100L
        applicationInfo = ApplicationInfo().apply {
          packageName = "com.android.vending"
          enabled = true
        }
        signatures = arrayOf(Signature(ByteArray(32) { 0x3B }))
      },
    )
    Shadows.shadowOf(AccountManager.get(context)).addAuthenticator(
      AuthenticatorDescription("com.google", "com.google.android.gms", 0, 0, 0, 0),
    )

    val live = gmsManager.runLiveDiagnostics()
    assertTrue(live.gmsDetected)
    assertTrue(live.gmsOperational)
    assertTrue(live.googleAuthAvailable)
    assertTrue(live.playStoreAvailable)
    assertTrue(live.playIntegrityPreconditionsMet)
  }
}
