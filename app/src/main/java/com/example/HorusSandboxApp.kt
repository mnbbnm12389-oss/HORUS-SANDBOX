package com.example

import android.app.Application
import android.content.Context
import com.example.core.crypto.KeystoreVaultCipher
import com.example.core.db.HorusDatabase
import com.example.core.diagnostics.HorusStartupDiagnostics
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import com.example.packageengine.PackageInspector
import com.example.sandboxprofile.HorusCloneEngine
import com.example.sandboxprofile.HorusRuntimeBackendResolver
import com.example.sandboxprofile.HostAppIntegrationManager
import com.example.sandboxprofile.WorkProfileManager
import com.example.sandboxprofile.desktop.HorusWindowManager
import com.example.security.GmsDiagnosticManager
import com.example.security.SecurityCenterAuditor
import com.example.security.VirtualRootManager
import com.example.storage.CloneEnvironmentStorage
import com.example.storage.HorusStorageManager

class HorusContainer(context: Context) {
  val appContext: Context = context.applicationContext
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
  val cloneEnvironmentStorage: CloneEnvironmentStorage = CloneEnvironmentStorage(
    storageManager = storageManager,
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
  val runtimeBackendResolver: HorusRuntimeBackendResolver = HorusRuntimeBackendResolver(
    workProfileManager = workProfileManager,
  )
  val cloneEngine: HorusCloneEngine = HorusCloneEngine(
    context = appContext,
    storageManager = storageManager,
    cloneStorage = cloneEnvironmentStorage,
    coreRepository = coreRepository,
    workProfileManager = workProfileManager,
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
  @Volatile
  var containerOrNull: HorusContainer? = null
    private set

  @Volatile
  var startupFailureSummary: String? = null
    private set

  internal var containerFactory: (Context) -> HorusContainer = ::HorusContainer

  override fun onCreate() {
    super.onCreate()
    HorusStartupDiagnostics.installUncaughtExceptionHandler(this)
    HorusStartupDiagnostics.recordMilestone(this, "APP_ON_CREATE_START")
    ensureContainerInitialized()
  }

  fun ensureContainerInitialized(): HorusContainer? {
    containerOrNull?.let { return it }
    return synchronized(this) {
      containerOrNull?.let { return@synchronized it }
      HorusStartupDiagnostics.recordMilestone(this, "CONTAINER_INIT_START")
      runCatching {
        containerFactory(this)
      }.onSuccess { created ->
        containerOrNull = created
        startupFailureSummary = null
        HorusStartupDiagnostics.recordMilestone(this, "CONTAINER_INIT_READY")
      }.onFailure { err ->
        startupFailureSummary = HorusStartupDiagnostics.formatRedactedError(err)
        HorusStartupDiagnostics.recordSubsystemFailure(this, "HorusContainer", err)
      }.getOrNull()
    }
  }
}
