package com.example.sandboxprofile.desktop

import android.graphics.Rect
import com.example.core.model.AppLifecycleState
import com.example.core.model.AppProcessState
import com.example.core.model.PreferredWindowMode
import com.example.core.model.SecuritySeverity
import com.example.core.model.VirtualDisplayProfileState
import com.example.core.model.WindowDisplayState
import com.example.core.model.WindowPresentationKind
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DesktopWindowRecord(
  val windowId: String,
  val instanceId: String,
  val appId: String,
  val title: String,
  val subtitle: String,
  val presentationKind: WindowPresentationKind,
  val profileId: String,
  val windowState: WindowDisplayState,
  val preMinimizeState: WindowDisplayState,
  val bounds: WindowBoundsDp,
  val restoreBounds: WindowBoundsDp,
  val zOrder: Int,
  val isFocused: Boolean,
  val createdAt: Long,
)

data class AppInstanceRecord(
  val instanceId: String,
  val appId: String,
  val instanceNumber: Int,
  val displayName: String,
  val profileId: String,
  val presentationKind: WindowPresentationKind,
  val lifecycleState: AppLifecycleState,
  val processState: AppProcessState,
  val windowIds: Set<String>,
  val createdAt: Long,
  val lastFocusedAt: Long,
  val statusNote: String,
)

data class DesktopNotificationItem(
  val id: String,
  val title: String,
  val message: String,
  val severity: SecuritySeverity,
  val timestamp: Long,
  val isRead: Boolean = false,
)

data class DesktopWorkspaceState(
  val viewport: WorkspaceViewport = AdaptiveDisplayEngine.computeViewport(412f, 740f),
  val displayProfile: VirtualDisplayProfileState = VirtualDisplayProfileState(),
  val windows: List<DesktopWindowRecord> = emptyList(),
  val instances: Map<String, AppInstanceRecord> = emptyMap(),
  val focusedWindowId: String? = null,
  val nativeFreeformSupported: Boolean = false,
  val notifications: List<DesktopNotificationItem> = emptyList(),
) {
  val unreadNotificationsCount: Int
    get() = notifications.count { !it.isRead }

  val visibleWindowsInZOrder: List<DesktopWindowRecord>
    get() = windows
      .filter { it.windowState != WindowDisplayState.MINIMIZED }
      .sortedBy { it.zOrder }
}

class HorusWindowManager(
  nativeFreeformSupported: Boolean = false,
) {
  private val windowSeq = AtomicInteger(0)
  private val instanceSeq = AtomicInteger(0)
  private val zSeq = AtomicInteger(0)
  private val notifSeq = AtomicInteger(0)

  private val _state = MutableStateFlow(
    DesktopWorkspaceState(nativeFreeformSupported = nativeFreeformSupported),
  )
  val state: StateFlow<DesktopWorkspaceState> = _state.asStateFlow()

  fun updateViewport(
    physicalWidthDp: Float,
    physicalHeightDp: Float,
    displayProfile: VirtualDisplayProfileState = _state.value.displayProfile,
  ) {
    _state.update { current ->
      val newViewport = AdaptiveDisplayEngine.computeViewport(
        physicalWidthDp = physicalWidthDp,
        physicalHeightDp = physicalHeightDp,
        displayProfile = displayProfile,
      )
      val clampedWindows = current.windows.map { win ->
        win.copy(
          bounds = AdaptiveDisplayEngine.clampBounds(win.bounds, newViewport),
          restoreBounds = AdaptiveDisplayEngine.clampBounds(win.restoreBounds, newViewport),
        )
      }
      current.copy(
        viewport = newViewport,
        displayProfile = displayProfile,
        windows = clampedWindows,
      )
    }
  }

  fun openWindow(
    appId: String,
    title: String,
    subtitle: String,
    presentationKind: WindowPresentationKind,
    profileId: String,
    processState: AppProcessState,
    allowNewInstance: Boolean = false,
    forceMaximized: Boolean? = null,
    statusNote: String = "",
  ): DesktopWindowRecord {
    lateinit var createdOrFocused: DesktopWindowRecord
    _state.update { current ->
      if (!allowNewInstance) {
        val existing = current.windows.firstOrNull { it.appId == appId && it.profileId == profileId }
        if (existing != null) {
          val focused = focusWindowInternal(current, existing.windowId)
          createdOrFocused = focused.windows.first { it.windowId == existing.windowId }
          return@update focused
        }
      }

      val now = System.currentTimeMillis()
      val existingCountForApp = current.instances.values.count { it.appId == appId && it.profileId == profileId }
      val instanceNum = existingCountForApp + 1
      val instanceId = "inst_${instanceSeq.incrementAndGet()}"
      val windowId = "win_${windowSeq.incrementAndGet()}"
      val perAppPref = current.displayProfile.perAppPreferences[appId]

      val prefWidth = perAppPref?.customWidthDp?.takeIf { it > 0 }?.toFloat()
      val prefHeight = perAppPref?.customHeightDp?.takeIf { it > 0 }?.toFloat()
      val baseBounds = AdaptiveDisplayEngine.createCascadedBounds(
        viewport = current.viewport,
        cascadeIndex = current.windows.size,
        preferredWidthDp = prefWidth,
        preferredHeightDp = prefHeight,
      )

      val shouldMaximize = forceMaximized ?: when {
        perAppPref?.preferredMode == PreferredWindowMode.MAXIMIZED -> true
        current.displayProfile.autoMaximizeOnCompactPhone &&
          current.viewport.formFactor == DeviceFormFactor.SMALL_PHONE -> true
        else -> false
      }

      val displayTitle = if (instanceNum > 1) "$title #$instanceNum" else title
      val nextZ = zSeq.incrementAndGet()
      val newWindow = DesktopWindowRecord(
        windowId = windowId,
        instanceId = instanceId,
        appId = appId,
        title = displayTitle,
        subtitle = subtitle,
        presentationKind = presentationKind,
        profileId = profileId,
        windowState = if (shouldMaximize) WindowDisplayState.MAXIMIZED else WindowDisplayState.NORMAL,
        preMinimizeState = if (shouldMaximize) WindowDisplayState.MAXIMIZED else WindowDisplayState.NORMAL,
        bounds = baseBounds,
        restoreBounds = baseBounds,
        zOrder = nextZ,
        isFocused = true,
        createdAt = now,
      )

      val newInstance = AppInstanceRecord(
        instanceId = instanceId,
        appId = appId,
        instanceNumber = instanceNum,
        displayName = displayTitle,
        profileId = profileId,
        presentationKind = presentationKind,
        lifecycleState = AppLifecycleState.ACTIVE_FOREGROUND,
        processState = processState,
        windowIds = setOf(windowId),
        createdAt = now,
        lastFocusedAt = now,
        statusNote = statusNote.ifBlank { processState.label },
      )

      val updatedInstances = current.instances.mapValues { (_, inst) ->
        if (inst.lifecycleState == AppLifecycleState.ACTIVE_FOREGROUND) {
          inst.copy(lifecycleState = AppLifecycleState.BACKGROUND_PAUSED)
        } else {
          inst
        }
      }.toMutableMap().apply {
        put(instanceId, newInstance)
      }

      val updatedWindows = current.windows.map { it.copy(isFocused = false) } + newWindow
      createdOrFocused = newWindow
      current.copy(
        windows = updatedWindows,
        instances = updatedInstances,
        focusedWindowId = windowId,
      )
    }
    return createdOrFocused
  }

  fun attachAdditionalWindowToInstance(
    instanceId: String,
    windowTitleSuffix: String = "Aux",
  ): DesktopWindowRecord? {
    var created: DesktopWindowRecord? = null
    _state.update { current ->
      val instance = current.instances[instanceId] ?: return@update current
      val windowId = "win_${windowSeq.incrementAndGet()}"
      val bounds = AdaptiveDisplayEngine.createCascadedBounds(
        viewport = current.viewport,
        cascadeIndex = current.windows.size,
      )
      val nextZ = zSeq.incrementAndGet()
      val newWin = DesktopWindowRecord(
        windowId = windowId,
        instanceId = instanceId,
        appId = instance.appId,
        title = "${instance.displayName} ($windowTitleSuffix)",
        subtitle = instance.profileId,
        presentationKind = instance.presentationKind,
        profileId = instance.profileId,
        windowState = WindowDisplayState.NORMAL,
        preMinimizeState = WindowDisplayState.NORMAL,
        bounds = bounds,
        restoreBounds = bounds,
        zOrder = nextZ,
        isFocused = true,
        createdAt = System.currentTimeMillis(),
      )
      val updatedInst = instance.copy(
        lifecycleState = AppLifecycleState.ACTIVE_FOREGROUND,
        windowIds = instance.windowIds + windowId,
        lastFocusedAt = System.currentTimeMillis(),
      )
      created = newWin
      current.copy(
        windows = current.windows.map { it.copy(isFocused = false) } + newWin,
        instances = current.instances + (instanceId to updatedInst),
        focusedWindowId = windowId,
      )
    }
    return created
  }

  fun focusWindow(windowId: String) {
    _state.update { current ->
      focusWindowInternal(current, windowId)
    }
  }

  private fun focusWindowInternal(
    current: DesktopWorkspaceState,
    windowId: String,
  ): DesktopWorkspaceState {
    val target = current.windows.firstOrNull { it.windowId == windowId } ?: return current
    val nextZ = zSeq.incrementAndGet()
    val now = System.currentTimeMillis()
    val updatedWindows = current.windows.map { win ->
      if (win.windowId == windowId) {
        val restoredState = if (win.windowState == WindowDisplayState.MINIMIZED) {
          win.preMinimizeState
        } else {
          win.windowState
        }
        win.copy(
          windowState = restoredState,
          bounds = AdaptiveDisplayEngine.clampBounds(win.bounds, current.viewport),
          zOrder = nextZ,
          isFocused = true,
        )
      } else {
        win.copy(isFocused = false)
      }
    }
    val updatedInstances = current.instances.mapValues { (_, inst) ->
      when {
        inst.instanceId == target.instanceId ->
          inst.copy(lifecycleState = AppLifecycleState.ACTIVE_FOREGROUND, lastFocusedAt = now)
        inst.lifecycleState == AppLifecycleState.ACTIVE_FOREGROUND ->
          inst.copy(lifecycleState = AppLifecycleState.BACKGROUND_PAUSED)
        else -> inst
      }
    }
    return current.copy(
      windows = updatedWindows,
      instances = updatedInstances,
      focusedWindowId = windowId,
    )
  }

  fun moveWindow(windowId: String, deltaXDp: Float, deltaYDp: Float) {
    _state.update { current ->
      val focused = focusWindowInternal(current, windowId)
      val updatedWindows = focused.windows.map { win ->
        if (win.windowId == windowId && win.windowState == WindowDisplayState.NORMAL) {
          val moved = win.bounds.copy(
            xDp = win.bounds.xDp + deltaXDp,
            yDp = win.bounds.yDp + deltaYDp,
          )
          val clamped = AdaptiveDisplayEngine.clampBounds(moved, focused.viewport)
          win.copy(bounds = clamped, restoreBounds = clamped)
        } else {
          win
        }
      }
      focused.copy(windows = updatedWindows)
    }
  }

  fun resizeWindow(windowId: String, deltaWidthDp: Float, deltaHeightDp: Float) {
    _state.update { current ->
      val focused = focusWindowInternal(current, windowId)
      val updatedWindows = focused.windows.map { win ->
        if (win.windowId == windowId && win.windowState == WindowDisplayState.NORMAL) {
          val resized = win.bounds.copy(
            widthDp = win.bounds.widthDp + deltaWidthDp,
            heightDp = win.bounds.heightDp + deltaHeightDp,
          )
          val clamped = AdaptiveDisplayEngine.clampBounds(resized, focused.viewport)
          win.copy(bounds = clamped, restoreBounds = clamped)
        } else {
          win
        }
      }
      focused.copy(windows = updatedWindows)
    }
  }

  fun minimizeWindow(windowId: String) {
    _state.update { current ->
      val target = current.windows.firstOrNull { it.windowId == windowId } ?: return@update current
      val savedState = if (target.windowState == WindowDisplayState.MINIMIZED) {
        target.preMinimizeState
      } else {
        target.windowState
      }
      val tempWindows = current.windows.map { win ->
        if (win.windowId == windowId) {
          win.copy(
            windowState = WindowDisplayState.MINIMIZED,
            preMinimizeState = savedState,
            isFocused = false,
          )
        } else {
          win
        }
      }
      val nextTop = tempWindows
        .filter { it.windowState != WindowDisplayState.MINIMIZED }
        .maxByOrNull { it.zOrder }
      val finalWindows = tempWindows.map { win ->
        win.copy(isFocused = win.windowId == nextTop?.windowId)
      }

      // Minimize NEVER kills/terminates underlying process; pause lifecycle only if all instance windows are minimized
      val instanceHasVisibleWindow = finalWindows.any {
        it.instanceId == target.instanceId && it.windowState != WindowDisplayState.MINIMIZED
      }
      val updatedInstances = current.instances.mapValues { (_, inst) ->
        when {
          inst.instanceId == target.instanceId && !instanceHasVisibleWindow ->
            inst.copy(lifecycleState = AppLifecycleState.BACKGROUND_PAUSED)
          nextTop != null && inst.instanceId == nextTop.instanceId ->
            inst.copy(lifecycleState = AppLifecycleState.ACTIVE_FOREGROUND)
          else -> inst
        }
      }
      current.copy(
        windows = finalWindows,
        instances = updatedInstances,
        focusedWindowId = nextTop?.windowId,
      )
    }
  }

  fun toggleMaximizeOrRestore(windowId: String) {
    _state.update { current ->
      val target = current.windows.firstOrNull { it.windowId == windowId } ?: return@update current
      val focused = focusWindowInternal(current, windowId)
      val updatedWindows = focused.windows.map { win ->
        if (win.windowId == windowId) {
          if (target.windowState == WindowDisplayState.MAXIMIZED) {
            val restored = AdaptiveDisplayEngine.clampBounds(win.restoreBounds, focused.viewport)
            win.copy(
              windowState = WindowDisplayState.NORMAL,
              preMinimizeState = WindowDisplayState.NORMAL,
              bounds = restored,
            )
          } else {
            win.copy(
              restoreBounds = win.bounds,
              windowState = WindowDisplayState.MAXIMIZED,
              preMinimizeState = WindowDisplayState.MAXIMIZED,
            )
          }
        } else {
          win
        }
      }
      focused.copy(windows = updatedWindows)
    }
  }

  fun restoreWindow(windowId: String) {
    _state.update { current ->
      val focused = focusWindowInternal(current, windowId)
      val updatedWindows = focused.windows.map { win ->
        if (win.windowId == windowId) {
          val restored = AdaptiveDisplayEngine.clampBounds(win.restoreBounds, focused.viewport)
          win.copy(
            windowState = WindowDisplayState.NORMAL,
            preMinimizeState = WindowDisplayState.NORMAL,
            bounds = restored,
          )
        } else {
          win
        }
      }
      focused.copy(windows = updatedWindows)
    }
  }

  fun tileTopTwoWindows() {
    _state.update { current ->
      val visible = current.visibleWindowsInZOrder.takeLast(2)
      if (visible.size < 2) return@update current
      val (firstBounds, secondBounds) = AdaptiveDisplayEngine.createTiledPairBounds(current.viewport)
      val w1 = visible[0].windowId
      val w2 = visible[1].windowId
      val updated = current.windows.map { win ->
        when (win.windowId) {
          w1 -> win.copy(windowState = WindowDisplayState.NORMAL, bounds = firstBounds, restoreBounds = firstBounds)
          w2 -> win.copy(windowState = WindowDisplayState.NORMAL, bounds = secondBounds, restoreBounds = secondBounds)
          else -> win
        }
      }
      current.copy(windows = updated)
    }
  }

  fun closeWindow(windowId: String) {
    _state.update { current ->
      val target = current.windows.firstOrNull { it.windowId == windowId } ?: return@update current
      val remainingWindows = current.windows.filterNot { it.windowId == windowId }
      val nextTop = remainingWindows
        .filter { it.windowState != WindowDisplayState.MINIMIZED }
        .maxByOrNull { it.zOrder }
      val finalWindows = remainingWindows.map { it.copy(isFocused = it.windowId == nextTop?.windowId) }

      val updatedInstances = current.instances.toMutableMap()
      val inst = updatedInstances[target.instanceId]
      if (inst != null) {
        val remainingIds = inst.windowIds - windowId
        if (remainingIds.isEmpty()) {
          updatedInstances[target.instanceId] = inst.copy(
            windowIds = emptySet(),
            lifecycleState = AppLifecycleState.STOPPED,
            statusNote = if (inst.processState == AppProcessState.WORK_PROFILE_TASK_ACTIVE) {
              "Horus companion closed cleanly; external Work Profile task lifecycle remains OS-managed."
            } else {
              "Window closed cleanly; state preserved."
            },
          )
        } else {
          val stillVisible = finalWindows.any {
            it.instanceId == inst.instanceId && it.windowState != WindowDisplayState.MINIMIZED
          }
          updatedInstances[target.instanceId] = inst.copy(
            windowIds = remainingIds,
            lifecycleState = if (stillVisible) AppLifecycleState.ACTIVE_FOREGROUND else AppLifecycleState.BACKGROUND_PAUSED,
          )
        }
      }
      if (nextTop != null) {
        updatedInstances[nextTop.instanceId]?.let { nextInst ->
          updatedInstances[nextTop.instanceId] = nextInst.copy(lifecycleState = AppLifecycleState.ACTIVE_FOREGROUND)
        }
      }

      current.copy(
        windows = finalWindows,
        instances = updatedInstances,
        focusedWindowId = nextTop?.windowId,
      )
    }
  }

  fun updateInstanceProcessState(
    instanceId: String,
    processState: AppProcessState,
    statusNote: String,
  ) {
    _state.update { current ->
      val inst = current.instances[instanceId] ?: return@update current
      current.copy(
        instances = current.instances + (
          instanceId to inst.copy(processState = processState, statusNote = statusNote)
          ),
      )
    }
  }

  fun computeLaunchBoundsPx(windowId: String, density: Float): Rect? {
    val win = _state.value.windows.firstOrNull { it.windowId == windowId } ?: return null
    val b = win.bounds
    return Rect(
      (b.xDp * density).toInt(),
      (b.yDp * density).toInt(),
      ((b.xDp + b.widthDp) * density).toInt(),
      ((b.yDp + b.heightDp) * density).toInt(),
    )
  }

  fun pushNotification(
    title: String,
    message: String,
    severity: SecuritySeverity = SecuritySeverity.INFO,
  ) {
    _state.update { current ->
      val item = DesktopNotificationItem(
        id = "notif_${notifSeq.incrementAndGet()}",
        title = title,
        message = message,
        severity = severity,
        timestamp = System.currentTimeMillis(),
        isRead = false,
      )
      current.copy(notifications = (listOf(item) + current.notifications).take(40))
    }
  }

  fun markAllNotificationsRead() {
    _state.update { current ->
      current.copy(notifications = current.notifications.map { it.copy(isRead = true) })
    }
  }

  fun clearNotifications() {
    _state.update { it.copy(notifications = emptyList()) }
  }
}
