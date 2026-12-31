package com.example.sandboxprofile.desktop

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.HorusDatabase
import com.example.core.model.AppLifecycleState
import com.example.core.model.AppProcessState
import com.example.core.model.DesktopOrientationPreference
import com.example.core.model.SecuritySeverity
import com.example.core.model.VirtualDisplayProfileState
import com.example.core.model.WindowDisplayState
import com.example.core.model.WindowPresentationKind
import com.example.core.prefs.HorusPreferencesRepository
import com.example.core.repo.HorusCoreRepository
import com.example.sandboxprofile.WorkProfileManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HorusWindowManagerAndDisplayTest {

  @Test
  fun `window creation assigns unique window and instance identifiers`() {
    val wm = HorusWindowManager(nativeFreeformSupported = false)
    wm.updateViewport(800f, 600f)

    val w1 = wm.openWindow(
      appId = "horus.console.file_manager",
      title = "File Manager",
      subtitle = "Horus Console",
      presentationKind = WindowPresentationKind.HORUS_CONSOLE,
      profileId = "HORUS_HOST_VAULT",
      processState = AppProcessState.IN_PROCESS_COMPOSE,
      allowNewInstance = true,
    )
    val w2 = wm.openWindow(
      appId = "horus.console.file_manager",
      title = "File Manager",
      subtitle = "Horus Console",
      presentationKind = WindowPresentationKind.HORUS_CONSOLE,
      profileId = "HORUS_HOST_VAULT",
      processState = AppProcessState.IN_PROCESS_COMPOSE,
      allowNewInstance = true,
    )

    assertNotEquals(w1.windowId, w2.windowId)
    assertNotEquals(w1.instanceId, w2.instanceId)
    assertEquals(2, wm.state.value.windows.size)
    assertEquals(2, wm.state.value.instances.size)
    assertEquals(1, wm.state.value.instances[w1.instanceId]?.instanceNumber)
    assertEquals(2, wm.state.value.instances[w2.instanceId]?.instanceNumber)
  }

  @Test
  fun `window movement and resizing clamp strictly inside desktop bounds and minimum size`() {
    val wm = HorusWindowManager()
    wm.updateViewport(400f, 600f)

    val win = wm.openWindow(
      appId = "horus.console.install_center",
      title = "Install Center",
      subtitle = "Console",
      presentationKind = WindowPresentationKind.HORUS_CONSOLE,
      profileId = "HORUS_HOST_VAULT",
      processState = AppProcessState.IN_PROCESS_COMPOSE,
    )

    // Attempt to drag far past negative and positive bounds
    wm.moveWindow(win.windowId, -500f, -500f)
    var current = wm.state.value.windows.first { it.windowId == win.windowId }
    assertTrue(current.bounds.xDp >= 0f)
    assertTrue(current.bounds.yDp >= 0f)

    wm.moveWindow(win.windowId, 1000f, 1000f)
    current = wm.state.value.windows.first { it.windowId == win.windowId }
    assertTrue(current.bounds.xDp + current.bounds.widthDp <= 400.01f)
    assertTrue(current.bounds.yDp + current.bounds.heightDp <= 600.01f)

    // Attempt to shrink below min window size, then grow past desktop width
    wm.resizeWindow(win.windowId, -900f, -900f)
    current = wm.state.value.windows.first { it.windowId == win.windowId }
    assertEquals(wm.state.value.viewport.minWindowWidthDp, current.bounds.widthDp, 0.1f)
    assertEquals(wm.state.value.viewport.minWindowHeightDp, current.bounds.heightDp, 0.1f)

    wm.resizeWindow(win.windowId, 900f, 900f)
    current = wm.state.value.windows.first { it.windowId == win.windowId }
    assertTrue(current.bounds.xDp + current.bounds.widthDp <= 400.01f)
    assertTrue(current.bounds.yDp + current.bounds.heightDp <= 600.01f)
  }

  @Test
  fun `minimize restore maximize and focus manage Z-order without killing process`() {
    val wm = HorusWindowManager()
    wm.updateViewport(800f, 600f)

    val w1 = wm.openWindow(
      appId = "horus.console.a",
      title = "Console A",
      subtitle = "A",
      presentationKind = WindowPresentationKind.HORUS_CONSOLE,
      profileId = "HORUS_HOST_VAULT",
      processState = AppProcessState.IN_PROCESS_COMPOSE,
    )
    val w2 = wm.openWindow(
      appId = "horus.console.b",
      title = "Console B",
      subtitle = "B",
      presentationKind = WindowPresentationKind.HORUS_CONSOLE,
      profileId = "HORUS_HOST_VAULT",
      processState = AppProcessState.IN_PROCESS_COMPOSE,
    )

    // w2 initially on top
    assertEquals(w2.windowId, wm.state.value.focusedWindowId)
    assertTrue(wm.state.value.windows.first { it.windowId == w2.windowId }.zOrder >
      wm.state.value.windows.first { it.windowId == w1.windowId }.zOrder)

    // Focus w1 -> moves w1 above w2
    wm.focusWindow(w1.windowId)
    assertEquals(w1.windowId, wm.state.value.focusedWindowId)
    assertTrue(wm.state.value.windows.first { it.windowId == w1.windowId }.zOrder >
      wm.state.value.windows.first { it.windowId == w2.windowId }.zOrder)

    // Maximize and restore w1 preserves original bounds
    val originalBounds = wm.state.value.windows.first { it.windowId == w1.windowId }.bounds
    wm.toggleMaximizeOrRestore(w1.windowId)
    assertEquals(WindowDisplayState.MAXIMIZED, wm.state.value.windows.first { it.windowId == w1.windowId }.windowState)
    wm.toggleMaximizeOrRestore(w1.windowId)
    assertEquals(WindowDisplayState.NORMAL, wm.state.value.windows.first { it.windowId == w1.windowId }.windowState)
    assertEquals(originalBounds, wm.state.value.windows.first { it.windowId == w1.windowId }.bounds)

    // Minimize w1 -> leaves visible list, pauses lifecycle, NEVER kills processState, and focuses w2
    wm.minimizeWindow(w1.windowId)
    assertFalse(wm.state.value.visibleWindowsInZOrder.any { it.windowId == w1.windowId })
    assertEquals(w2.windowId, wm.state.value.focusedWindowId)
    val inst1 = wm.state.value.instances[w1.instanceId]!!
    assertEquals(AppLifecycleState.BACKGROUND_PAUSED, inst1.lifecycleState)
    assertEquals(AppProcessState.IN_PROCESS_COMPOSE, inst1.processState)

    // Restore w1 -> returns to visible & ACTIVE_FOREGROUND
    wm.restoreWindow(w1.windowId)
    assertTrue(wm.state.value.visibleWindowsInZOrder.any { it.windowId == w1.windowId })
    assertEquals(w1.windowId, wm.state.value.focusedWindowId)
    assertEquals(AppLifecycleState.ACTIVE_FOREGROUND, wm.state.value.instances[w1.instanceId]?.lifecycleState)
  }

  @Test
  fun `workspace resizing and orientation changes adapt and re-clamp windows`() {
    val wm = HorusWindowManager()
    wm.updateViewport(900f, 650f)
    assertEquals(DeviceFormFactor.TABLET_OR_LANDSCAPE, wm.state.value.viewport.formFactor)

    val win = wm.openWindow(
      appId = "horus.console.settings",
      title = "Settings",
      subtitle = "Console",
      presentationKind = WindowPresentationKind.HORUS_CONSOLE,
      profileId = "HORUS_HOST_VAULT",
      processState = AppProcessState.IN_PROCESS_COMPOSE,
    )
    wm.moveWindow(win.windowId, 400f, 200f)

    // Shrink workspace to small portrait phone
    wm.updateViewport(340f, 620f)
    val smallVp = wm.state.value.viewport
    assertEquals(DeviceFormFactor.SMALL_PHONE, smallVp.formFactor)
    assertFalse(smallVp.isLandscape)
    val clamped = wm.state.value.windows.first { it.windowId == win.windowId }.bounds
    assertTrue(clamped.xDp + clamped.widthDp <= 340.01f)
    assertTrue(clamped.yDp + clamped.heightDp <= 620.01f)

    // Apply virtual display landscape preference & custom density scale
    wm.updateViewport(
      physicalWidthDp = 360f,
      physicalHeightDp = 740f,
      displayProfile = VirtualDisplayProfileState(
        densityScale = 1.25f,
        orientationPreference = DesktopOrientationPreference.LANDSCAPE,
      ),
    )
    val landscapeVp = wm.state.value.viewport
    assertTrue(landscapeVp.isLandscape)
    assertEquals(1.25f, landscapeVp.densityScale, 0.01f)
  }

  @Test
  fun `multi-window per instance vs closing window lifecycle and non-freeform work profile fallback`() {
    val wm = HorusWindowManager(nativeFreeformSupported = false)
    wm.updateViewport(700f, 500f)

    val w1 = wm.openWindow(
      appId = "com.isolated.app",
      title = "Isolated App",
      subtitle = "Work Profile",
      presentationKind = WindowPresentationKind.WORK_PROFILE_COMPANION,
      profileId = "WORK_PROFILE_USER",
      processState = AppProcessState.WORK_PROFILE_TASK_ACTIVE,
    )
    val w2 = wm.attachAdditionalWindowToInstance(w1.instanceId, "Log")!!
    assertEquals(w1.instanceId, w2.instanceId)
    assertEquals(2, wm.state.value.instances[w1.instanceId]?.windowIds?.size)

    // Closing first window keeps instance paused/active with second window remaining
    wm.closeWindow(w1.windowId)
    assertEquals(1, wm.state.value.instances[w1.instanceId]?.windowIds?.size)
    assertNotEquals(AppLifecycleState.STOPPED, wm.state.value.instances[w1.instanceId]?.lifecycleState)

    // Closing last window stops tracking cleanly without corrupting Work Profile process identity
    wm.closeWindow(w2.windowId)
    assertEquals(AppLifecycleState.STOPPED, wm.state.value.instances[w1.instanceId]?.lifecycleState)
    assertEquals(0, wm.state.value.windows.size)

    // Notifications
    wm.pushNotification("Alert", "Work profile check", SecuritySeverity.WARNING)
    assertEquals(1, wm.state.value.unreadNotificationsCount)
    wm.markAllNotificationsRead()
    assertEquals(0, wm.state.value.unreadNotificationsCount)

    // Device without native freeform windowing handles WorkProfile launch honestly
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = HorusDatabase.createInMemory(context)
    val wpm = WorkProfileManager(context, HorusCoreRepository(db), HorusPreferencesRepository(context))
    assertFalse(wpm.isFreeformWindowingSupported())
    val launchRes = wpm.launchIsolatedPackageWithOptions("com.isolated.app", wm.computeLaunchBoundsPx(w1.windowId, 2f))
    assertFalse(launchRes.launched)
    assertFalse(launchRes.usedFreeformBounds)
  }
}
