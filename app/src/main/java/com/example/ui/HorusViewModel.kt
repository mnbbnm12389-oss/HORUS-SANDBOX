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
import com.example.core.model.CloneRecordSummary
import com.example.core.model.CloneWorkflowStage
import com.example.core.model.DesktopOrientationPreference
import com.example.core.model.SandboxInstallState
import com.example.core.model.SandboxSettingsState
import com.example.core.model.SecurityCategory
import com.example.core.model.SecuritySeverity
import com.example.core.model.VirtualDisplayProfileState
import com.example.core.model.VirtualRootPolicy
import com.example.core.model.WindowPresentationKind
import com.example.HorusCloneContainerActivity
import com.example.packageengine.PackageInspectionReport
import com.example.sandboxprofile.CloneInstallState
import com.example.sandboxprofile.CloneProgressEvent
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
import com.example.ui.components.RecentCloneSession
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
  val cloneProgress: Map<String, CloneProgressEvent> = emptyMap(),
  val cloneSummaries: Map<String, CloneRecordSummary> = emptyMap(),
  val inFlightPackageOps: Set<String> = emptySet(),
  val canReinspectLatest: Boolean = false,
  val activeCloneSession: RecentCloneSession? = null,
  val recentCloneSessions: List<RecentCloneSession> = emptyList(),
  val lastRuntimeError: String? = null,
  val appLanguage: String = "ar",
) {
  fun isVerifiedInWorkProfile(packageName: String): Boolean = packageName in verifiedWorkProfilePackages
  fun isCloneExecutable(packageName: String): Boolean =
    packageName in verifiedWorkProfilePackages || cloneSummaries[packageName]?.canLaunchRealApp == true
  fun isCloneEnvironmentReady(packageName: String): Boolean =
    cloneSummaries[packageName]?.let {
      it.environmentCreated && (it.stage == CloneWorkflowStage.READY || it.stage == CloneWorkflowStage.STAGED_ONLY)
    } == true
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
  private val _cloneProgress = MutableStateFlow<Map<String, CloneProgressEvent>>(emptyMap())
  private val _cloneSummaries = MutableStateFlow<Map<String, CloneRecordSummary>>(emptyMap())
  private val _inFlightPackageOps = MutableStateFlow<Set<String>>(emptySet())
  private val _canReinspectLatest = MutableStateFlow(false)
  private val _activeCloneSession = MutableStateFlow<RecentCloneSession?>(null)
  private val _recentCloneSessions = MutableStateFlow<List<RecentCloneSession>>(emptyList())
  private val _lastRuntimeError = MutableStateFlow<String?>(null)
  private var lastInspectedArchiveFile: File? = null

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
    _inFlightPackageOps,
    _canReinspectLatest,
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
      inFlightPackageOps = arr[8] as Set<String>,
      canReinspectLatest = arr[9] as Boolean,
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
    _cloneProgress,
    _cloneSummaries,
  ) { arr ->
    @Suppress("UNCHECKED_CAST")
    DesktopIdentityPart(
      displayProfile = arr[0] as VirtualDisplayProfileState,
      desktopState = arr[1] as DesktopWorkspaceState,
      verifiedWorkProfilePackages = arr[2] as Set<String>,
      appIcons = arr[3] as Map<String, ImageBitmap>,
      cloneProgress = arr[4] as Map<String, CloneProgressEvent>,
      cloneSummaries = arr[5] as Map<String, CloneRecordSummary>,
    )
  }

  private val coreDataFlow = combine(
    container.preferencesRepository.settingsFlow.catch { err ->
      HorusStartupDiagnostics.recordSubsystemFailure(container.appContext, "SettingsFlow", err)
      emit(SandboxSettingsState())
    },
    container.preferencesRepository.appLanguageFlow.catch { err ->
      emit("ar")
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
      appLanguage = arr[1] as String,
      apps = arr[2] as List<SandboxAppEntity>,
      events = arr[3] as List<SecurityEventEntity>,
      rules = arr[4] as List<VirtualRootRuleEntity>,
      policies = arr[5] as List<AppSecurityPolicyEntity>,
      backups = arr[6] as List<BackupRecordEntity>,
    )
  }

  private val controlBarFlow = combine(
    _activeCloneSession,
    _recentCloneSessions,
    _lastRuntimeError,
  ) { active, recent, err ->
    Triple(active, recent, err)
  }

  val uiState: StateFlow<HorusUiState> = combine(
    coreDataFlow,
    runtimePartFlow,
    diagnosticsPartFlow,
    desktopPartFlow,
    controlBarFlow,
  ) { core, rt, diag, desktopIdentity, controlBar ->
    HorusUiState(
      settings = core.settings,
      appLanguage = core.appLanguage,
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
      cloneProgress = desktopIdentity.cloneProgress,
      cloneSummaries = desktopIdentity.cloneSummaries,
      inFlightPackageOps = diag.inFlightPackageOps,
      canReinspectLatest = diag.canReinspectLatest,
      activeCloneSession = controlBar.first,
      recentCloneSessions = controlBar.second,
      lastRuntimeError = controlBar.third,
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
            // Only downgrade WORK_PROFILE_INSTALLED when no longer verified in Work Profile; never overwrite INSPECTED
            container.coreRepository.updateInstallState(app.packageName, SandboxInstallState.STAGED.name)
          }
        }
        verified
      }?.also { _verifiedWorkProfilePackages.value = it } ?: _verifiedWorkProfilePackages.value

      runIsolated("CloneEnvironments") {
        val dbApps = container.coreRepository.getAppsSnapshot()
        val summaries = LinkedHashMap<String, CloneRecordSummary>()
        dbApps.forEach { app ->
          val isWp = app.packageName in verifiedSet
          container.cloneEngine.readCloneSummary(app.packageName, verifiedInWorkProfile = isWp)?.let { summary ->
            summaries[app.packageName] = summary
          }
        }
        summaries.toMap()
      }?.let { _cloneSummaries.value = it }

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
      val win = windowManager.state.value.windows.firstOrNull { it.windowId == windowId }
      val verified = withContext(Dispatchers.IO) {
        container.workProfileManager.verifyInstalledInWorkProfile(packageName)
      }
      if (!verified) {
        val msg = "$packageName غير مثبت فعليًا داخل HORUS Work Profile؛ لا يمكن تشغيله قبل التثبيت."
        if (win != null) {
          windowManager.updateInstanceProcessState(
            instanceId = win.instanceId,
            processState = AppProcessState.STAGED_IN_VAULT,
            statusNote = msg,
          )
        }
        windowManager.pushNotification(
          title = "Work Profile Launch Blocked",
          message = msg,
          severity = SecuritySeverity.WARNING,
        )
        _messages.tryEmit(msg)
        return@launch
      }

      val boundsPx = windowManager.computeLaunchBoundsPx(windowId, density)
      val res = container.workProfileManager.launchIsolatedPackageWithOptions(packageName, boundsPx)
      if (win != null) {
        windowManager.updateInstanceProcessState(
          instanceId = win.instanceId,
          // Honest OS boundary: Android does not let non-system apps prove an external Work Profile task stayed running
          processState = if (res.launched) AppProcessState.WORK_PROFILE_LAUNCH_DISPATCHED else AppProcessState.WORK_PROFILE_COMPANION,
          statusNote = res.detail,
        )
      }
      windowManager.pushNotification(
        title = if (res.launched) "Work Profile Launch Requested" else "Work Profile Launch Failed",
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
        val candidateBase = File(report.stagedVaultPath, "base.apk")
        lastInspectedArchiveFile = candidateBase.takeIf { it.exists() && it.isFile }
        _canReinspectLatest.value = lastInspectedArchiveFile != null
        _vaultZones.value = container.storageManager.computeAllZoneUsage()
        _selectedZoneFiles.value = container.storageManager.listZoneFiles(_selectedZone.value)
        windowManager.pushNotification(
          title = "Inspected: ${report.displayName}",
          message = "${report.inspectionVerdict.label} • ${report.signatureStatus.label} • Risk ${report.riskScore}/100",
          severity = if (report.riskScore >= 60) SecuritySeverity.WARNING else SecuritySeverity.INFO,
        )
        _messages.tryEmit("${report.displayName}: ${report.inspectionVerdict.label} (${report.archiveEntryCount} entries)")
      }.onFailure { err ->
        _messages.tryEmit("Import failed: ${err.message ?: "unreadable archive"}")
      }
      _isInspecting.value = false
    }
  }

  fun reinspectLatestPackage() {
    val file = lastInspectedArchiveFile ?: _latestInspection.value?.let {
      val base = File(it.stagedVaultPath, "base.apk")
      if (base.exists() && base.isFile) base else null
    }
    if (file == null || !file.exists()) {
      _messages.tryEmit("لا يوجد أرشيف محفوظ لإعادة فحصه؛ يرجى اختيار الملف من جديد.")
      return
    }
    viewModelScope.launch {
      _isInspecting.value = true
      runCatching {
        container.packageInspector.inspectLocalArchive(file)
      }.onSuccess { report ->
        lastInspectedArchiveFile = file
        _canReinspectLatest.value = true
        _latestInspection.value = report
        _vaultZones.value = container.storageManager.computeAllZoneUsage()
        _selectedZoneFiles.value = container.storageManager.listZoneFiles(_selectedZone.value)
        _messages.tryEmit("تمت إعادة الفحص: ${report.inspectionVerdict.label} (${report.archiveEntryCount} entries)")
      }.onFailure { err ->
        _messages.tryEmit("تعذرت إعادة الفحص: ${err.message ?: "unknown error"}")
      }
      _isInspecting.value = false
    }
  }

  fun installIntoWorkProfile(packageName: String, stagingDirPath: String) {
    if (packageName in _inFlightPackageOps.value) {
      _messages.tryEmit("هناك عملية تثبيت قيد التنفيذ بالفعل للتطبيق $packageName.")
      return
    }
    viewModelScope.launch {
      _inFlightPackageOps.value = _inFlightPackageOps.value + packageName
      try {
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
        refreshAllTelemetry()
      } finally {
        _inFlightPackageOps.value = _inFlightPackageOps.value - packageName
      }
    }
  }

  fun launchSandboxedApp(packageName: String) {
    viewModelScope.launch {
      val verified = withContext(Dispatchers.IO) {
        container.workProfileManager.verifyInstalledInWorkProfile(packageName)
      }
      if (!verified) {
        _messages.tryEmit("$packageName محفوظ في Vault فقط وغير مثبت داخل Work Profile.")
        return@launch
      }
      val res = container.workProfileManager.launchIsolatedPackageWithOptions(packageName)
      if (res.launched) {
        _messages.tryEmit("تم إرسال طلب تشغيل $packageName إلى Work Profile: ${res.detail}")
      } else {
        _messages.tryEmit("تعذر تشغيل $packageName داخل Work Profile: ${res.detail}")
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
      container.cloneEnvironmentStorage.removeCloneEnvironment(packageName)
      _cloneSummaries.value = _cloneSummaries.value - packageName
      _cloneProgress.value = _cloneProgress.value - packageName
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
    if (packageName in _inFlightPackageOps.value) {
      _messages.tryEmit("هناك عملية نسخ أو تثبيت قيد التنفيذ بالفعل للتطبيق $packageName.")
      return
    }
    viewModelScope.launch {
      _inFlightPackageOps.value = _inFlightPackageOps.value + packageName
      try {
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
      } finally {
        _inFlightPackageOps.value = _inFlightPackageOps.value - packageName
      }
    }
  }

  fun cloneAppWithoutWorkProfile(packageName: String) {
    if (packageName in _inFlightPackageOps.value) {
      _messages.tryEmit("هناك عملية استنساخ قيد التنفيذ بالفعل للتطبيق $packageName.")
      return
    }
    viewModelScope.launch(vmExceptionHandler) {
      _inFlightPackageOps.value = _inFlightPackageOps.value + packageName
      try {
        val result = container.cloneEngine.cloneInstalledHostApp(
          packageName = packageName,
          onProgress = { event ->
            val updated = _cloneProgress.value.toMutableMap()
            updated[packageName] = event
            _cloneProgress.value = updated
          },
        )
        result.onSuccess { summary ->
          val updatedSummaries = _cloneSummaries.value.toMutableMap()
          updatedSummaries[packageName] = summary
          _cloneSummaries.value = updatedSummaries
          _vaultZones.value = container.storageManager.computeAllZoneUsage()
          windowManager.pushNotification(
            title = "Clone Ready: ${summary.displayName}",
            message = summary.statusMessage,
            severity = SecuritySeverity.INFO,
          )
          _messages.tryEmit(summary.statusMessage)
          refreshAllTelemetry()
        }.onFailure { err ->
          _messages.tryEmit("فشل الاستنساخ: ${err.message ?: "خطأ غير معروف"}")
        }
      } finally {
        _inFlightPackageOps.value = _inFlightPackageOps.value - packageName
      }
    }
  }

  fun cloneInspectedPackage(report: PackageInspectionReport) {
    val pkg = report.packageName
    if (pkg in _inFlightPackageOps.value) {
      _messages.tryEmit("هناك عملية استنساخ قيد التنفيذ بالفعل للتطبيق $pkg.")
      return
    }
    viewModelScope.launch(vmExceptionHandler) {
      _inFlightPackageOps.value = _inFlightPackageOps.value + pkg
      try {
        val result = container.cloneEngine.cloneFromInspectionReport(
          report = report,
          onProgress = { event ->
            val updated = _cloneProgress.value.toMutableMap()
            updated[pkg] = event
            _cloneProgress.value = updated
          },
        )
        result.onSuccess { summary ->
          val updatedSummaries = _cloneSummaries.value.toMutableMap()
          updatedSummaries[pkg] = summary
          _cloneSummaries.value = updatedSummaries
          _vaultZones.value = container.storageManager.computeAllZoneUsage()
          windowManager.pushNotification(
            title = "Bundle Cloned: ${summary.displayName}",
            message = summary.statusMessage,
            severity = SecuritySeverity.INFO,
          )
          _messages.tryEmit(summary.statusMessage)
          refreshAllTelemetry()
        }.onFailure { err ->
          _messages.tryEmit("فشل استنساخ الحزمة: ${err.message ?: "خطأ غير معروف"}")
        }
      } finally {
        _inFlightPackageOps.value = _inFlightPackageOps.value - pkg
      }
    }
  }

  fun openCloneContainer(context: android.content.Context, packageName: String) {
    openCloneDiagnostics(context, packageName)
  }

  /** Opens internal diagnostics/compartment inspector — NEVER presented as launching the third-party app. */
  fun openCloneDiagnostics(context: android.content.Context, packageName: String) {
    runCatching {
      val intent = HorusCloneContainerActivity.buildIntent(context, packageName)
      if (context !is android.app.Activity) {
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
    }.onFailure { err ->
      _messages.tryEmit("تعذر فتح شاشة التشخيص: ${err.message ?: "unknown error"}")
    }
  }

  fun dismissCloneControlBar() {
    _activeCloneSession.value = null
    _lastRuntimeError.value = null
  }

  fun reportCloneRuntimeError(detail: String) {
    viewModelScope.launch(vmExceptionHandler) {
      val activePkg = _activeCloneSession.value?.packageName ?: "horus.runtime"
      container.coreRepository.logSecurityEvent(
        category = SecurityCategory.PROFILE,
        severity = SecuritySeverity.WARNING,
        packageName = activePkg,
        title = "Clone runtime launch error reported",
        detail = detail.take(400),
      )
      _messages.tryEmit("تم تسجيل تقرير الخطأ في مركز الأمان.")
    }
  }

  fun backupClone(packageName: String) {
    viewModelScope.launch(vmExceptionHandler) {
      runCatching {
        withContext(Dispatchers.IO) {
          container.cloneEnvironmentStorage.backupCloneData(packageName, includeApk = false)
        }
      }.onSuccess { (file, sha) ->
        _vaultZones.value = container.storageManager.computeAllZoneUsage()
        _messages.tryEmit("تم إنشاء نسخة احتياطية للنسخة: ${file.name} (${sha.take(10)}…)")
      }.onFailure { err ->
        _messages.tryEmit("فشل النسخ الاحتياطي للنسخة: ${err.message}")
      }
    }
  }

  fun clearCloneCache(packageName: String) {
    viewModelScope.launch(vmExceptionHandler) {
      val removed = withContext(Dispatchers.IO) {
        container.cloneEnvironmentStorage.clearCloneCache(packageName)
      }
      refreshAllTelemetry()
      _messages.tryEmit("تم مسح Cache للنسخة $packageName ($removed ملف).")
    }
  }

  fun launchWorkProfileApp(packageName: String) {
    viewModelScope.launch {
      val label = _cloneSummaries.value[packageName]?.displayName
        ?: _hostApps.value.firstOrNull { it.packageName == packageName }?.label
        ?: packageName
      val result = withContext(Dispatchers.IO) {
        container.runtimeBackendResolver.launchClonedApp(packageName)
      }
      val session = RecentCloneSession(
        packageName = packageName,
        displayName = label,
        canLaunchRealApp = result.launched,
        lastDispatchedAt = System.currentTimeMillis(),
      )
      _activeCloneSession.value = session
      _recentCloneSessions.value = (listOf(session) + _recentCloneSessions.value.filterNot { it.packageName == packageName }).take(6)

      if (result.launched) {
        _lastRuntimeError.value = null
        _messages.tryEmit("تم إرسال طلب تشغيل واجهة $label الحقيقية إلى Work Profile: ${result.detail}")
      } else {
        _lastRuntimeError.value = result.detail
        _messages.tryEmit(result.detail)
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

  fun setAppLanguage(languageCode: String) {
    viewModelScope.launch {
      container.preferencesRepository.setAppLanguage(languageCode)
      _messages.tryEmit(if (languageCode == "ar") "تم تغيير لغة التطبيق إلى العربية" else "App language changed to English")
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
    val appLanguage: String,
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
    val cloneProgress: Map<String, CloneProgressEvent>,
    val cloneSummaries: Map<String, CloneRecordSummary>,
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
    val inFlightPackageOps: Set<String>,
    val canReinspectLatest: Boolean,
  )

  class Factory(private val container: HorusContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return HorusViewModel(container) as T
    }
  }
}
