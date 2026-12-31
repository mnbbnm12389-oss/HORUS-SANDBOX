package com.example.core.model

enum class DesktopOrientationPreference(val label: String) {
  AUTO("System Auto"),
  PORTRAIT("Portrait Lock"),
  LANDSCAPE("Landscape Lock"),
}

enum class PreferredWindowMode(val label: String) {
  FLOATING("Floating Window"),
  MAXIMIZED("Maximized"),
  EXTERNAL_FREEFORM("External Work Profile (Freeform if Supported)"),
}

enum class WindowDisplayState {
  NORMAL,
  MINIMIZED,
  MAXIMIZED,
}

enum class AppLifecycleState {
  CREATED,
  ACTIVE_FOREGROUND,
  BACKGROUND_PAUSED,
  STOPPED,
  DESTROYED,
}

enum class AppProcessState(val label: String) {
  IN_PROCESS_COMPOSE("In-Process Horus Compose Surface"),
  WORK_PROFILE_TASK_ACTIVE("External Managed Work Profile Task"),
  WORK_PROFILE_COMPANION("Work Profile Companion (Staged / Ready)"),
  STAGED_IN_VAULT("Staged Only (Not Running)"),
}

enum class WindowPresentationKind(val label: String) {
  HORUS_CONSOLE("Horus Internal Console"),
  WORK_PROFILE_COMPANION("Work Profile Companion Window"),
  DESKTOP_UTILITY("Horus Desktop Tool"),
}

data class AppDisplayPreference(
  val appId: String,
  val preferredMode: PreferredWindowMode = PreferredWindowMode.FLOATING,
  val customWidthDp: Int = 0,
  val customHeightDp: Int = 0,
  val uiScale: Float = 1.0f,
)

data class VirtualDisplayProfileState(
  val virtualWidthDp: Int = 0,
  val virtualHeightDp: Int = 0,
  val densityScale: Float = 1.0f,
  val orientationPreference: DesktopOrientationPreference = DesktopOrientationPreference.AUTO,
  val autoMaximizeOnCompactPhone: Boolean = false,
  val showDesktopGrid: Boolean = true,
  val perAppPreferences: Map<String, AppDisplayPreference> = emptyMap(),
)
