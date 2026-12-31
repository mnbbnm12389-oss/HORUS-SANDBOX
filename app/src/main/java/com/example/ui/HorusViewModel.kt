package com.example.ui

import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.HorusContainer
import com.example.core.crypto.KeystoreStatus
import com.example.core.db.AppSecurityPolicyEntity
import com.example.core.db.BackupRecordEntity
import com.example.core.db.SandboxAppEntity
import com.example.core.db.SecurityEventEntity
import com.example.core.db.VirtualRootRuleEntity
import com.example.core.diagnostics.HorusStartupDiagnostics
import com.example.core.diagnostics.StartupWarningItem
import com.example.core.model.AppDisplayPreference
import com.example.core.model.AppProcessState
import com.example.core.model.DesktopOrientationPreference
import com.example.core.model.SandboxInstallState
import com.example.core.model.SandboxSettingsState
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import com.example.core.model.VirtualDisplayProfileState
import com.example.core.model.VirtualRootPolicy
import com.example.core.model.WindowPresentationKind
import com.example.packageengine.PackageInspectionReport
import com.example.sandboxprofile.CloneInstallState
import com.example.sandboxprofile.HostAppInfo
import com.example.sandboxprofile.IsolatedInstallOutcome
import com.example.sandboxprofile.ProfileCapabilityState
import com.example.sandboxprofile.WorkProfileStatus
import com.example.sandboxprofile.desktop.DesktopWorkspaceState
import com.example.sandboxprofile.desktop.HorusWindowManager
import com.example.security.GmsDiagnosticReport
import com.example.security.VirtualSuDecision
import com.example.storage.HostAccessResult
import com.example.storage.VaultFileEntry
import com.example.storage.VaultZone
import com.example.storage.VaultZoneUsage
import com.example.ui.components.HorusAppIconResolver
import com.example.ui.desktop.DesktopToolIds
import com.example.ui.navigation.HorusScreen
import java.io.File
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HorusUiState(
  val settings: SandboxSettingsState = SandboxSettingsState(),
  val displayProfile: VirtualDisplayProfileState = VirtualDisplayProfileState(),
  val desktopState: DesktopWorkspaceState = DesktopWorkspaceState(),
  val apps: List<SandboxAppEntity> = emptyList(),
  val securityEvents: List<SecurityEventEntity> = emptyList(),
  val virtualRootRules: List<VirtualRootRuleEntity> = emptyList(),
  val appPolicies: List<AppSecurityPolicyEntity> = emptyList(),
  val backups: List<BackupRecordEntity> = emptyList(),
  val vaultZones: List<VaultZoneUsage> = emptyList(),
  val selectedZone: VaultZone = VaultZone.APPLICATIONS,
  val selectedZoneFiles: List<VaultFileEntry> = emptyList(),
  val hostAccessResult: HostAccessResult = HostAccessResult.Blocked("Host File Access is disabled."),
  val latestInspection: PackageInspectionReport? = null,
  val isInspecting: Boolean = false,
  val workProfileStatus: WorkProfileStatus? = null,
  val gmsReport: GmsDiagnosticReport? = null,
  val hostApps: List<HostAppInfo> = emptyList(),
  val keystoreStatus: KeystoreStatus? = null,
  val lastVirtualSuDecision: VirtualSuDecision? = null,
  val startupWarnings: List<StartupWarningItem> = emptyList(),
  val verifiedWorkProfilePackages: Set<String> = emptySet(),
  val appIcons: Map<String, ImageBitmap> = emptyMap(),
  val cloneStates: Map<String, CloneInstallState> = emptyMap(),
) {
  fun isVerifiedInWorkProfile(packageName: String): Boolean = packageName in verifiedWorkProfilePackages
}

class HorusViewModel(
  private val container: HorusContainer,
) : ViewModel() {

  private val windowManager: HorusWindowManager = container.windowManager

  private val _vaultZones = MutableStateFlow<List<VaultZoneUsage>>(emptyList())
  private val _selectedZone = MutableStateFlow(VaultZone.APPLICATIONS)
  private val _selectedZoneFiles = MutableStateFlow<List<VaultFileEntry>>(emptyList())
  private val _hostAccessResult = MutableStateFlow<HostAccessResult>(
    HostAccessResult.Blocked("Host File Access is disabled."),
  )
  private val _latestInspection = MutableStateFlow<PackageInspectionReport?>(null)
  private val _isInspecting = MutableStateFlow(false)
  private val _workProfileStatus = MutableStateFlow<WorkProfileStatus?>(null)
  private val _gmsReport = MutableStateFlow<GmsDiagnosticReport?>(null)
  private val _hostApps = MutableStateFlow<List<HostAppInfo>>(emptyList())
  private val _keystoreStatus = MutableStateFlow<KeystoreStatus?>(null)
  private val _lastVirtualSuDecision = MutableStateFlow<VirtualSuDecision?>(null)
  private val _startupWarnings = MutableStateFlow<List<StartupWarningItem>>(emptyList())
  private val _verifiedWorkProfilePackages = MutableStateFlow<Set<String>>(emptySet())
  private val _appIcons = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
  private val _cloneStates = MutableStateFlow<Map<String, CloneInstallState>>(emptyMap())

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val vmExceptionHandler = CoroutineExceptionHandler { _, throwable ->
    HorusStartupDiagnostics.recordSubsystemFailure(container.appContext, "ViewModelCoroutine", throwable)
    val summary = HorusStartupDiagnostics.formatRedactedError(throwable)
    _startupWarnings.value = (_startupWarnings.value + StartupWarningItem("Workspace", summary)).takeLast(10)
    windowManager.pushNotification(
      title = "Subsystem Warning Captured",
      message = summary,
      severity = SecuritySeverity.WARNING,
    )
    _messages.tryEmit("Subsystem warning: $summary")
  }

  private var lastPhysicalWidthDp: Float = 412f
  private var lastPhysicalHeightDp: Float = 740f

  private val runtimePartFlow = combine(
    _vaultZones,
    _selectedZone,
    _selectedZoneFiles,
    _hostAccessResult,
    _latestInspection,
  ) { zones, selZone, files, hostRes, inspection ->
    RuntimePart(zones, selZone, files, hostRes, inspection)
  }

  private val diagnosticsPartFlow = combine(
    _isInspecting,
    _workProfileStatus,
    _gmsReport,
    _hostApps,
    _keystoreStatus,
    _lastVirtualSuDecision,
    _startupWarnings,
    _cloneStates,
  ) { arr ->
    @Suppress("UNCHECKED_CAST")
    DiagnosticsPart(
      isInspecting = arr[0] as Boolean,
      workProfileStatus = arr[1] as WorkProfileStatus?,
      gmsReport = arr[2] as GmsDiagnosticReport?,
      hostApps = arr[3] as List<HostAppInfo>,
      keystoreStatus = arr[4] as KeystoreStatus?,
      lastSu = arr[5] as VirtualSuDecision?,
      startupWarnings = arr[6] as List<StartupWarningItem>,
      cloneStates = arr[7] as Map<String, CloneInstallState>,
    )
  }

  private val desktopPartFlow = combine(
    container.preferencesRepository.virtualDisplayProfileFlow.catch { err ->
      HorusStartupDiagnostics.recordSubsystemFailure(container.appContext, "DisplayProfileFlow", err)
      emit(VirtualDisplayProfileState())
    },
    windowManager.state,
    _verifiedWorkProfilePackages,
    _appIcons,
  ) { displayProfile, desktopState, verifiedPkgs, icons ->
    DesktopIdentityPart(displayProfile, desktopState, verifiedPkgs, icons)
  }

  private val coreDataFlow = combine(
    container.preferencesRepository.settingsFlow.catch { err ->
      HorusStartupDiagnostics.recordSubsystemFailure(container.appContext, "SettingsFlow", err)
      emit(SandboxSettingsState())
    },
    container.coreRepository.appsFlow.catch { err ->
      HorusStartupDiagnostics.recordSubsystemFailure(container.appContext, "RoomAppsFlow", err)
      emit(emptyList())
    },
    container.coreRepository.eventsFlow.catch { err ->
      HorusStartupDiagnostics.recordSubsystemFailure(container.appContext, "RoomEventsFlow", err)
      emit(emptyList())
    },
    container.coreRepository.rootRulesFlow.catch { err ->
      HorusStartupDiagnostics.recordSubsystemFailure(container.appContext, "RoomRootRulesFlow", err)
      emit(emptyList())
    },
    container.coreRepository.appPoliciesFlow.catch { err ->
      HorusStartupDiagnostics.recordSubsystemFailure(container.appContext, "RoomPoliciesFlow", err)
      emit(emptyList())
    },
    container.coreRepository.backupsFlow.catch { err ->
      HorusStartupDiagnostics.recordSubsystemFailure(container.appContext, "RoomBackupsFlow", err)
      emit(emptyList())
    },
  ) { arr ->
    @Suppress("UNCHECKED_CAST")
    CoreDataPart(
      settings = arr[0] as SandboxSettingsState,
      apps = arr[1] as List<SandboxAppEntity>,
      events = arr[2] as List<SecurityEventEntity>,
      rules = arr[3] as List<VirtualRootRuleEntity>,
      policies = arr[4] as List<AppSecurityPolicyEntity>,
      backups = arr[5] as List<BackupRecordEntity>,
    )
  }

  val uiState: StateFlow<HorusUiState> = combine(
    coreDataFlow,
    runtimePartFlow,
    diagnosticsPartFlow,
    desktopPartFlow,
  ) { core, rt, diag, desktopIdentity ->
    HorusUiState(
      settings = core.settings,
      displayProfile = desktopIdentity.displayProfile,
      desktopState = desktopIdentity.desktopState,
      apps = core.apps,
      securityEvents = core.events,
      virtualRootRules = core.rules,
      appPolicies = core.policies,
      backups = core.backups,
      vaultZones = rt.zones,
      selectedZone = rt.selectedZone,
      selectedZoneFiles = rt.files,
      hostAccessResult = rt.hostAccessResult,
      latestInspection = rt.inspection,
      isInspecting = diag.isInspecting,
      workProfileStatus = diag.workProfileStatus,
      gmsReport = diag.gmsReport,
      hostApps = diag.hostApps,
      keystoreStatus = diag.keystoreStatus,
      lastVirtualSuDecision = diag.lastSu,
      startupWarnings = diag.startupWarnings,
      verifiedWorkProfilePackages = desktopIdentity.verifiedWorkProfilePackages,
      appIcons = desktopIdentity.appIcons,
      cloneStates = diag.cloneStates,
    )
  }.catch { err ->
    HorusStartupDiagnostics.recordSubsystemFailure(container.appContext, "UiStateCombine", err)
    emit(HorusUiState(desktopState = windowManager.state.value))
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = HorusUiState(desktopState = windowManager.state.value),
  )

  init {
    HorusStartupDiagnostics.recordMilestone(container.appContext, "VIEWMODEL_INIT_START")
    runCatching {
      if (windowManager.state.value.windows.isEmpty()) {
        openConsoleWindow(HorusScreen.HOME_DASHBOARD, allowNewInstance = false)
        windowManager.pushNotification(
          title = "HORUS Virtual Desktop Ready",
          message = if (windowManager.state.value.nativeFreeformSupported) {
            "Native Android freeform windowing detected; Work Profile launches pass window bounds."
          } else {
            "Using adaptive Compose multi-window engine; external Work Profile apps launch via Managed Profile OS tasks."
          },
          severity = SecuritySeverity.INFO,
        )
      }
    }.onFailure { err ->
      HorusStartupDiagnostics.recordSubsystemFailure(container.appContext, "InitialDesktopWindow", err)
    }
    refreshAllTelemetry()
  }

  fun refreshAllTelemetry() {
    viewModelScope.launch(vmExceptionHandler) {
      val appCtx = container.appContext
      HorusStartupDiagnostics.recordMilestone(appCtx, "TELEMETRY_REFRESH_START")
      val warnings = mutableListOf<StartupWarningItem>()

      suspend fun <T> runIsolated(subsystem: String, block: suspend () -> T): T? {
        return runCatching {
          withContext(Dispatchers.IO) { block() }
        }.onFailure { err ->
          HorusStartupDiagnostics.recordSubsystemFailure(appCtx, subsystem, err)
          val redacted = HorusStartupDiagnostics.formatRedactedError(err)
          warnings += StartupWarningItem(subsystem = subsystem, summary = redacted)
          windowManager.pushNotification(
            title = "$subsystem Telemetry Degraded",
            message = redacted,
            severity = SecuritySeverity.WARNING,
          )
        }.getOrNull()
      }

      runIsolated("VaultStorage") {
        container.storageManager.initializeVaultStructure()
      }?.let { _vaultZones.value = it }

      runIsolated("VaultZoneFiles") {
        container.storageManager.listZoneFiles(_selectedZone.value)
      }?.let { _selectedZoneFiles.value = it }

      runIsolated("HostSafBridge") {
        container.storageManager.queryApprovedHostFiles()
      }?.let { _hostAccessResult.value = it }

      runIsolated("WorkProfile") {
        container.workProfileManager.inspectProfileStatus()
      }?.let { _workProfileStatus.value = it } ?: run {
        if (_workProfileStatus.value == null) {
          _workProfileStatus.value = WorkProfileStatus(
            capabilityState = ProfileCapabilityState.UNSUPPORTED_BY_DEVICE,
            supportsManagedUsers = false,
            isDeviceAdminActive = false,
            isProfileOwner = false,
            activeUserProfilesCount = 1,
            currentProcessUserId = 0,
            crossProfilePasteBlocked = false,
            shareIntoProfileBlocked = false,
            summary = "Work Profile status check degraded; running safely in local vault mode.",
          )
        }
      }

      runIsolated("KeystoreVault") {
        container.securityAuditor.inspectKeystore()
      }?.let { _keystoreStatus.value = it }

      val resolvedHostApps = runIsolated("HostApps") {
        container.hostAppIntegrationManager.queryLauncherHostApps()
      }?.also { _hostApps.value = it } ?: _hostApps.value

      runIsolated("GmsDiagnostics") {
        container.gmsDiagnosticManager.runLiveDiagnostics()
      }?.let { _gmsReport.value = it }

      val verifiedSet = runIsolated("WorkProfilePackages") {
        val dbApps = container.coreRepository.getAppsSnapshot()
        val verified = container.workProfileManager.listVerifiedWorkProfilePackages(
          trackedPackages = dbApps.map { it.packageName },
        )
        dbApps.forEach { app ->
          val isVerified = app.packageName in verified
          if (isVerified && app.installState != SandboxInstallState.WORK_PROFILE_INSTALLED.name) {
            container.coreRepository.updateInstallState(app.packageName, SandboxInstallState.WORK_PROFILE_INSTALLED.name)
          } else if (!isVerified && app.installState == SandboxInstallState.WORK_PROFILE_INSTALLED.name) {
            container.coreRepository.updateInstallState(app.packageName, SandboxInstallState.STAGED.name)
          }
        }
        verified
      }?.also { _verifiedWorkProfilePackages.value = it } ?: _verifiedWorkProfilePackages.value

      runIsolated("AppIcons") {
        val dbApps = container.coreRepository.getAppsSnapshot()
        val existing = _appIcons.value
        val updated = LinkedHashMap<String, ImageBitmap>(existing)
        dbApps.forEach { app ->
          val isVerified = app.packageName in verifiedSet
          HorusAppIconResolver.resolveOriginalAppIcon(
            context = appCtx,
            workProfileManager = container.workProfileManager,
            packageName = app.packageName,
            isVerifiedWorkProfile = isVerified,
            vaultPath = app.vaultPath,
            allowHostLookup = false,
          )?.let { bmp -> updated[app.packageName] = bmp }
        }
        resolvedHostApps.forEach { hostApp ->
          if (hostApp.packageName !in updated) {
            HorusAppIconResolver.resolveOriginalAppIcon(
              context = appCtx,
              workProfileManager = container.workProfileManager,
              packageName = hostApp.packageName,
              isVerifiedWorkProfile = false,
              vaultPath = null,
              allowHostLookup = true,
            )?.let { bmp -> updated[hostApp.packageName] = bmp }
          }
        }
        updated.toMap()
      }?.let { _appIcons.value = it }

      _startupWarnings.value = warnings
      HorusStartupDiagnostics.recordMilestone(
        appCtx,
        "TELEMETRY_REFRESH_DONE",
        "warnings=${warnings.size}",
      )
    }
  }

  // ---- Virtual Desktop & Window Manager Actions ----

  fun updateDesktopViewport(widthDp: Float, heightDp: Float) {
    lastPhysicalWidthDp = widthDp
    lastPhysicalHeightDp = heightDp
    viewModelScope.launch {
      val profile = container.preferencesRepository.getVirtualDisplayProfileSnapshot()
      windowManager.updateViewport(widthDp, heightDp, profile)
    }
  }

  fun openConsoleWindow(screen: HorusScreen, allowNewInstance: Boolean = false) {
    windowManager.openWindow(
      appId = DesktopToolIds.consoleAppId(screen),
      title = screen.title,
      subtitle = "Horus Console",
      presentationKind = WindowPresentationKind.HORUS_CONSOLE,
      profileId = "HORUS_HOST_VAULT",
      processState = AppProcessState.IN_PROCESS_COMPOSE,
      allowNewInstance = allowNewInstance,
      statusNote = "Running inside Horus internal Compose multi-window workspace.",
    )
  }

  fun openDesktopToolWindow(toolId: String, title: String) {
    windowManager.openWindow(
      appId = toolId,
      title = title,
      subtitle = "Desktop Utility",
      presentationKind = WindowPresentationKind.DESKTOP_UTILITY,
      profileId = "HORUS_DESKTOP",
      processState = AppProcessState.IN_PROCESS_COMPOSE,
      allowNewInstance = false,
      statusNote = "Internal Horus Virtual Desktop management tool.",
    )
  }

  fun openAppCompanionWindow(app: SandboxAppEntity, allowNewInstance: Boolean = false) {
    val isInstalled = container.workProfileManager.verifyInstalledInWorkProfile(app.packageName)
    val processState = if (isInstalled) {
      AppProcessState.WORK_PROFILE_COMPANION
    } else {
      AppProcessState.STAGED_IN_VAULT
    }
    windowManager.openWindow(
      appId = app.packageName,
      title = app.displayName,
      subtitle = if (isInstalled) "Work Profile" else "Staged Vault",
      presentationKind = WindowPresentationKind.WORK_PROFILE_COMPANION,
      profileId = if (isInstalled) "WORK_PROFILE_USER" else "VAULT_STAGED",
      processState = processState,
      allowNewInstance = allowNewInstance,
      statusNote = if (isInstalled) {
        "Work Profile package ready for LauncherApps launch."
      } else {
        "Package staged in Vault; install into Managed Work Profile before runtime launch."
      },
    )
  }

  fun focusWindow(windowId: String) = windowManager.focusWindow(windowId)
  fun moveWindow(windowId: String, dxDp: Float, dyDp: Float) = windowManager.moveWindow(windowId, dxDp, dyDp)
  fun resizeWindow(windowId: String, dwDp: Float, dhDp: Float) = windowManager.resizeWindow(windowId, dwDp, dhDp)
  fun minimizeWindow(windowId: String) = windowManager.minimizeWindow(windowId)
  fun toggleMaximizeWindow(windowId: String) = windowManager.toggleMaximizeOrRestore(windowId)
  fun restoreWindow(windowId: String) = windowManager.restoreWindow(windowId)
  fun closeWindow(windowId: String) = windowManager.closeWindow(windowId)
  fun attachExtraWindowToInstance(instanceId: String) {
    windowManager.attachAdditionalWindowToInstance(instanceId, windowTitleSuffix = "View")
  }
  fun tileTopTwoWindows() = windowManager.tileTopTwoWindows()
  fun markAllDesktopNotificationsRead() = windowManager.markAllNotificationsRead()
  fun clearDesktopNotifications() = windowManager.clearNotifications()

  fun updateVirtualDisplayProfile(
    virtualWidthDp: Int? = null,
    virtualHeightDp: Int? = null,
    densityScale: Float? = null,
    orientationPreference: DesktopOrientationPreference? = null,
    autoMaximizeOnCompactPhone: Boolean? = null,
    showDesktopGrid: Boolean? = null,
  ) {
    viewModelScope.launch {
      container.preferencesRepository.updateVirtualDisplayProfile(
        virtualWidthDp = virtualWidthDp,
        virtualHeightDp = virtualHeightDp,
        densityScale = densityScale,
        orientationPreference = orientationPreference,
        autoMaximizeOnCompactPhone = autoMaximizeOnCompactPhone,
        showDesktopGrid = showDesktopGrid,
      )
      val updated = container.preferencesRepository.getVirtualDisplayProfileSnapshot()
      windowManager.updateViewport(lastPhysicalWidthDp, lastPhysicalHeightDp, updated)
      windowManager.pushNotification(
        title = "Virtual Display Profile Updated",
        message = "Horus workspace scaled to ${updated.densityScale}x (${updated.orientationPreference.label}). External Work Profile APKs retain OS display configuration.",
        severity = SecuritySeverity.INFO,
      )
    }
  }

  fun saveAppDisplayPreference(pref: AppDisplayPreference) {
    viewModelScope.launch {
      container.preferencesRepository.setAppDisplayPreference(pref)
      val updated = container.preferencesRepository.getVirtualDisplayProfileSnapshot()
      windowManager.updateViewport(lastPhysicalWidthDp, lastPhysicalHeightDp, updated)
      _messages.tryEmit("Saved display preference for ${pref.appId}")
    }
  }

  fun launchWorkProfileFromDesktopWindow(packageName: String, windowId: String, density: Float) {
    viewModelScope.launch {
      val boundsPx = windowManager.computeLaunchBoundsPx(windowId, density)
      val res = container.workProfileManager.launchIsolatedPackageWithOptions(packageName, boundsPx)
      val win = windowManager.state.value.windows.firstOrNull { it.windowId == windowId }
      if (win != null) {
        windowManager.updateInstanceProcessState(
          instanceId = win.instanceId,
          processState = if (res.launched) AppProcessState.WORK_PROFILE_TASK_ACTIVE else AppProcessState.STAGED_IN_VAULT,
          statusNote = res.detail,
        )
      }
      windowManager.pushNotification(
        title = if (res.launched) "Work Profile Task Launched" else "Work Profile Launch Blocked",
        message = res.detail,
        severity = if (res.launched) SecuritySeverity.INFO else SecuritySeverity.WARNING,
      )
      _messages.tryEmit(res.detail)
    }
  }

  // ---- Existing Sandbox Actions ----

  fun selectVaultZone(zone: VaultZone) {
    _selectedZone.value = zone
    viewModelScope.launch {
      _selectedZoneFiles.value = container.storageManager.listZoneFiles(zone)
      _vaultZones.value = container.storageManager.computeAllZoneUsage()
    }
  }

  fun importAndInspectPackage(uri: Uri) {
    viewModelScope.launch {
      _isInspecting.value = true
      val result = container.packageInspector.importAndInspectFromUri(uri)
      result.onSuccess { report ->
        _latestInspection.value = report
        _vaultZones.value = container.storageManager.computeAllZoneUsage()
        _selectedZoneFiles.value = container.storageManager.listZoneFiles(_selectedZone.value)
        windowManager.pushNotification(
          title = "Package Staged: ${report.displayName}",
          message = "${report.format.name} • ${report.signatureStatus.label} • Risk ${report.riskScore}/100",
          severity = if (report.riskScore >= 60) SecuritySeverity.WARNING else SecuritySeverity.INFO,
        )
        _messages.tryEmit("Inspected & staged ${report.displayName} (${report.format.name})")
      }.onFailure { err ->
        _messages.tryEmit("Import failed: ${err.message ?: "unreadable archive"}")
      }
      _isInspecting.value = false
    }
  }

  fun installIntoWorkProfile(packageName: String, stagingDirPath: String) {
    viewModelScope.launch {
      when (val outcome = container.workProfileManager.installIntoIsolatedProfile(packageName, stagingDirPath)) {
        is IsolatedInstallOutcome.SessionCommitted -> {
          windowManager.pushNotification("Work Profile Install Dispatched", "Session #${outcome.sessionId} for $packageName")
          _messages.tryEmit("PackageInstaller session #${outcome.sessionId} dispatched to Work Profile.")
        }
        is IsolatedInstallOutcome.ProvisioningRequired -> {
          windowManager.pushNotification("Work Profile Required", outcome.reason, SecuritySeverity.WARNING)
          _messages.tryEmit(outcome.reason)
        }
        is IsolatedInstallOutcome.VerificationFailed -> {
          windowManager.pushNotification("Package Verification Blocked", outcome.reason, SecuritySeverity.CRITICAL)
          _messages.tryEmit(outcome.reason)
        }
        is IsolatedInstallOutcome.Failed -> {
          _messages.tryEmit("Install failed: ${outcome.reason}")
        }
      }
      _workProfileStatus.value = container.workProfileManager.inspectProfileStatus()
    }
  }

  fun launchSandboxedApp(packageName: String) {
    viewModelScope.launch {
      val launched = container.workProfileManager.launchIsolatedPackage(packageName)
      if (launched) {
        _messages.tryEmit("Launched $packageName inside Managed Work Profile.")
      } else {
        _messages.tryEmit("$packageName is staged in Vault; install it inside an active Work Profile to launch.")
      }
    }
  }

  fun toggleCloneFlag(packageName: String, currentCloned: Boolean) {
    viewModelScope.launch {
      val next = !currentCloned
      container.coreRepository.updateCloneFlag(packageName, next)
      container.coreRepository.logSecurityEvent(
        category = SecurityCategory.PROFILE,
        severity = SecuritySeverity.INFO,
        packageName = packageName,
        title = if (next) "Registered secondary profile clone" else "Removed clone registration",
        detail = "$packageName clone flag set to $next for Work Profile separation.",
      )
      _messages.tryEmit(if (next) "Marked for Work Profile clone separation." else "Clone registration cleared.")
    }
  }

  fun securelyDeleteApp(packageName: String) {
    viewModelScope.launch {
      val report = container.securityAuditor.securelyDeleteAppAndData(packageName)
      _vaultZones.value = container.storageManager.computeAllZoneUsage()
      _selectedZoneFiles.value = container.storageManager.listZoneFiles(_selectedZone.value)
      if (_latestInspection.value?.packageName == packageName) {
        _latestInspection.value = null
      }
      windowManager.state.value.windows.filter { it.appId == packageName }.forEach {
        windowManager.closeWindow(it.windowId)
      }
      _messages.tryEmit("Unlinked ${report.filesUnlinked} file(s), destroyed ${report.cryptographicKeysDestroyed} DEK key(s), and removed $packageName.")
    }
  }

  fun secureWipeFile(entry: VaultFileEntry) {
    viewModelScope.launch {
      val report = container.storageManager.cryptographicDelete(File(entry.absolutePath))
      _vaultZones.value = container.storageManager.computeAllZoneUsage()
      _selectedZoneFiles.value = container.storageManager.listZoneFiles(_selectedZone.value)
      _messages.tryEmit("Cryptographically unlinked ${entry.name} (${report.cryptographicKeysDestroyed} key(s) destroyed).")
    }
  }

  fun setHostFileAccessEnabled(enabled: Boolean) {
    viewModelScope.launch {
      container.storageManager.setHostFileAccessEnabled(enabled)
      _hostAccessResult.value = container.storageManager.queryApprovedHostFiles()
      _messages.tryEmit(
        if (enabled) "Host File Access unlocked for user-approved SAF folders."
        else "Host File Access locked. Host file queries blocked.",
      )
    }
  }

  fun registerApprovedHostTree(uri: Uri) {
    viewModelScope.launch {
      val ok = container.storageManager.registerApprovedHostTree(uri)
      _hostAccessResult.value = container.storageManager.queryApprovedHostFiles()
      _messages.tryEmit(if (ok) "Approved host SAF directory linked." else "Enable Host File Access first.")
    }
  }

  fun copyHostUriToSharedFiles(uri: Uri) {
    viewModelScope.launch {
      container.storageManager.copyHostDocumentToSharedFiles(uri)
        .onSuccess { file ->
          _vaultZones.value = container.storageManager.computeAllZoneUsage()
          _selectedZoneFiles.value = container.storageManager.listZoneFiles(_selectedZone.value)
          _messages.tryEmit("Copied ${file.name} to HORUS_SANDBOX/SharedFiles/")
        }
        .onFailure { err ->
          _messages.tryEmit(err.message ?: "Host file import blocked")
        }
    }
  }

  fun setVirtualRootMaster(enabled: Boolean) {
    viewModelScope.launch {
      container.virtualRootManager.setMasterEnabled(enabled)
      _vaultZones.value = container.storageManager.computeAllZoneUsage()
      _messages.tryEmit(if (enabled) "Horus Virtual Root policy active." else "Horus Virtual Root disabled.")
    }
  }

  fun setVirtualRootRule(packageName: String, appName: String, policy: VirtualRootPolicy) {
    viewModelScope.launch {
      container.virtualRootManager.setAppPolicy(packageName, appName, policy)
      _vaultZones.value = container.storageManager.computeAllZoneUsage()
    }
  }

  fun testVirtualSuEvaluation(packageName: String, appName: String, command: String) {
    viewModelScope.launch {
      val decision = container.virtualRootManager.evaluateVirtualSuRequest(packageName, appName, command)
      _lastVirtualSuDecision.value = decision
      _vaultZones.value = container.storageManager.computeAllZoneUsage()
    }
  }

  fun updateAppSecurityPolicy(
    packageName: String,
    allowSharedFiles: Boolean,
    networkPolicyHint: String,
    blockBackgroundLaunch: Boolean,
  ) {
    viewModelScope.launch {
      container.securityAuditor.updateAppPolicy(
        packageName = packageName,
        allowSharedFiles = allowSharedFiles,
        networkPolicyHint = networkPolicyHint,
        blockBackgroundLaunch = blockBackgroundLaunch,
      )
    }
  }

  fun runGmsDiagnostics() {
    viewModelScope.launch {
      _gmsReport.value = container.gmsDiagnosticManager.runLiveDiagnostics()
      _vaultZones.value = container.storageManager.computeAllZoneUsage()
      _messages.tryEmit("Google Services live diagnostics updated.")
    }
  }

  fun launchHostApp(packageName: String) {
    viewModelScope.launch {
      val ok = container.hostAppIntegrationManager.launchHostApp(packageName)
      if (!ok) {
        _messages.tryEmit("Unable to launch $packageName via system launcher intent.")
      }
    }
  }

  fun cloneHostAppToWorkProfile(packageName: String) {
    viewModelScope.launch {
      val map = _cloneStates.value.toMutableMap()
      map[packageName] = CloneInstallState.Extracting
      _cloneStates.value = map

      container.hostAppIntegrationManager.cloneHostAppToWorkProfile(
        packageName = packageName,
        workProfileManager = container.workProfileManager,
        onStateChange = { st ->
          val cur = _cloneStates.value.toMutableMap()
          cur[packageName] = st
          _cloneStates.value = cur
          when (st) {
            is CloneInstallState.Installed -> {
              _messages.tryEmit(st.message)
              refreshAllTelemetry()
            }
            is CloneInstallState.Failed -> {
              _messages.tryEmit(st.reason)
            }
            is CloneInstallState.Extracting -> {
              _messages.tryEmit("جاري استخراج ملفات APK للتطبيق $packageName...")
            }
            is CloneInstallState.Installing -> {
              _messages.tryEmit("جاري تثبيت $packageName في بيئة HORUS Work Profile...")
            }
            CloneInstallState.Idle -> Unit
          }
        },
      )
    }
  }

  fun launchWorkProfileApp(packageName: String) {
    viewModelScope.launch {
      val res = container.workProfileManager.launchIsolatedPackageWithOptions(packageName)
      if (res.launched) {
        _messages.tryEmit(res.detail)
      } else {
        _messages.tryEmit("تعذر تشغيل التطبيق في Work Profile: ${res.detail}")
      }
    }
  }

  fun setRequireTrustedSignature(required: Boolean) {
    viewModelScope.launch { container.preferencesRepository.setRequireTrustedSignature(required) }
  }

  fun setCryptographicDeletionEnabled(enabled: Boolean) {
    viewModelScope.launch { container.preferencesRepository.setCryptographicDeletionEnabled(enabled) }
  }

  fun setAutoAuditOnImport(enabled: Boolean) {
    viewModelScope.launch { container.preferencesRepository.setAutoAuditOnImport(enabled) }
  }

  fun setAllowWorkProfileCrossShare(enabled: Boolean) {
    viewModelScope.launch {
      container.preferencesRepository.setAllowWorkProfileCrossShare(enabled)
      container.workProfileManager.enforceIsolationPolicies(allowCrossShare = enabled)
      _workProfileStatus.value = container.workProfileManager.inspectProfileStatus()
    }
  }

  fun createBackup() {
    viewModelScope.launch {
      val record = container.storageManager.createBackupArchive(includeLogs = true)
      _vaultZones.value = container.storageManager.computeAllZoneUsage()
      _messages.tryEmit("Created verified backup: ${record.fileName}")
    }
  }

  fun restoreBackup(record: BackupRecordEntity) {
    viewModelScope.launch {
      container.storageManager.restoreBackupArchive(
        zipFile = File(record.filePath),
        expectedSha256 = record.checksumSha256,
      )
        .onSuccess { count ->
          _vaultZones.value = container.storageManager.computeAllZoneUsage()
          _messages.tryEmit("Verified & restored $count item(s) from ${record.fileName}")
        }
        .onFailure { err ->
          _messages.tryEmit("Restore failed: ${err.message}")
        }
    }
  }

  fun exportBackupToUri(record: BackupRecordEntity, destUri: Uri) {
    viewModelScope.launch {
      container.storageManager.exportBackupToUri(File(record.filePath), destUri)
        .onSuccess { _messages.tryEmit("Exported ${record.fileName} via SAF.") }
        .onFailure { err -> _messages.tryEmit("Export failed: ${err.message}") }
    }
  }

  fun deleteBackup(record: BackupRecordEntity) {
    viewModelScope.launch {
      container.storageManager.cryptographicDelete(File(record.filePath))
      container.coreRepository.deleteBackupRecord(record.id)
      _vaultZones.value = container.storageManager.computeAllZoneUsage()
      _messages.tryEmit("Unlinked ${record.fileName}")
    }
  }

  fun clearSecurityLogs() {
    viewModelScope.launch {
      container.coreRepository.clearEvents()
      _messages.tryEmit("Cleared Room security event feed.")
    }
  }

  fun canLaunchWorkProvisioning(): Boolean = container.workProfileManager.canLaunchProvisioningFlow()

  fun buildWorkProvisioningIntent() = container.workProfileManager.buildProvisionManagedProfileIntent()

  private data class CoreDataPart(
    val settings: SandboxSettingsState,
    val apps: List<SandboxAppEntity>,
    val events: List<SecurityEventEntity>,
    val rules: List<VirtualRootRuleEntity>,
    val policies: List<AppSecurityPolicyEntity>,
    val backups: List<BackupRecordEntity>,
  )

  private data class RuntimePart(
    val zones: List<VaultZoneUsage>,
    val selectedZone: VaultZone,
    val files: List<VaultFileEntry>,
    val hostAccessResult: HostAccessResult,
    val inspection: PackageInspectionReport?,
  )

  private data class DesktopIdentityPart(
    val displayProfile: VirtualDisplayProfileState,
    val desktopState: DesktopWorkspaceState,
    val verifiedWorkProfilePackages: Set<String>,
    val appIcons: Map<String, ImageBitmap>,
  )

  private data class DiagnosticsPart(
    val isInspecting: Boolean,
    val workProfileStatus: WorkProfileStatus?,
    val gmsReport: GmsDiagnosticReport?,
    val hostApps: List<HostAppInfo>,
    val keystoreStatus: KeystoreStatus?,
    val lastSu: VirtualSuDecision?,
    val startupWarnings: List<StartupWarningItem>,
    val cloneStates: Map<String, CloneInstallState>,
  )

  class Factory(private val container: HorusContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return HorusViewModel(container) as T
    }
  }
}
