package com.example

import android.app.Application
import android.content.Context
import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.db.HorusDatabase
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import com.example.packageengine.PackageInspector
import com.example.sandboxprofile.HostAppIntegrationManager
import com.example.sandboxprofile.WorkProfileManager
import com.example.sandboxprofile.desktop.HorusWindowManager
import com.example.security.GmsDiagnosticManager
import com.example.security.SecurityCenterAuditor
import com.example.security.VirtualRootManager
import com.example.storage.HorusStorageManager

class HorusContainer(context: Context) {
  private val appContext = context.applicationContext
  val database: HorusDatabase = HorusDatabase.getInstance(appContext)
  val coreRepository: HorusCoreRepository = HorusCoreRepository(database)
  val preferencesRepository: HorusPreferencesRepository = HorusPreferencesRepository(appContext)
  val keystoreCipher: KeystoreVaultCipher = KeystoreVaultCipher()
  val storageManager: HorusStorageManager = HorusStorageManager(
    context = appContext,
    preferences = preferencesRepository,
    coreRepository = coreRepository,
    keystoreCipher = keystoreCipher,
  )
  val packageInspector: PackageInspector = PackageInspector(
    context = appContext,
    storageManager = storageManager,
    coreRepository = coreRepository,
  )
  val workProfileManager: WorkProfileManager = WorkProfileManager(
    context = appContext,
    coreRepository = coreRepository,
    preferences = preferencesRepository,
  )
  val windowManager: HorusWindowManager = HorusWindowManager(
    nativeFreeformSupported = workProfileManager.isFreeformWindowingSupported(),
  )
  val hostAppIntegrationManager: HostAppIntegrationManager = HostAppIntegrationManager(
    context = appContext,
    coreRepository = coreRepository,
  )
  val virtualRootManager: VirtualRootManager = VirtualRootManager(
    preferences = preferencesRepository,
    coreRepository = coreRepository,
    storageManager = storageManager,
  )
  val gmsDiagnosticManager: GmsDiagnosticManager = GmsDiagnosticManager(
    context = appContext,
    storageManager = storageManager,
    coreRepository = coreRepository,
  )
  val securityAuditor: SecurityCenterAuditor = SecurityCenterAuditor(
    coreRepository = coreRepository,
    storageManager = storageManager,
    keystoreCipher = keystoreCipher,
  )
}

class HorusSandboxApp : Application() {
  lateinit var container: HorusContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = HorusContainer(this)
  }
}
