package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.diagnostics.HorusStartupDiagnostics
import com.example.ui.HorusSandboxRoot
import com.example.ui.HorusStartupRecoveryScreen
import com.example.ui.HorusViewModel
import com.example.ui.theme.HorusSandboxTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    HorusStartupDiagnostics.installUncaughtExceptionHandler(applicationContext)
    HorusStartupDiagnostics.recordMilestone(applicationContext, "MAIN_ACTIVITY_ON_CREATE")
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )

    val app = application as? HorusSandboxApp
    setContent {
      HorusSandboxTheme {
        var retryEpoch by remember { mutableIntStateOf(0) }
        val container = remember(retryEpoch) {
          app?.ensureContainerInitialized() ?: runCatching { HorusContainer(applicationContext) }.getOrNull()
        }

        if (container == null) {
          HorusStartupRecoveryScreen(
            errorSummary = app?.startupFailureSummary
              ?: "Core sandbox container failed to initialize.",
            diagnosticLogPath = HorusStartupDiagnostics.diagnosticLogFile(applicationContext).absolutePath,
            recentDiagnostics = HorusStartupDiagnostics.readRecentDiagnostics(applicationContext, maxLines = 40),
            onRetry = { retryEpoch++ },
          )
        } else {
          val vmResult = remember(container, retryEpoch) {
            runCatching {
              HorusViewModel.Factory(container)
            }.onFailure { err ->
              HorusStartupDiagnostics.recordSubsystemFailure(applicationContext, "ViewModelFactory", err)
            }
          }
          val factory = vmResult.getOrNull()
          if (factory == null) {
            HorusStartupRecoveryScreen(
              errorSummary = vmResult.exceptionOrNull()?.let { HorusStartupDiagnostics.formatRedactedError(it) }
                ?: "Unable to initialize HORUS workspace controller.",
              diagnosticLogPath = HorusStartupDiagnostics.diagnosticLogFile(applicationContext).absolutePath,
              recentDiagnostics = HorusStartupDiagnostics.readRecentDiagnostics(applicationContext, maxLines = 40),
              onRetry = { retryEpoch++ },
            )
          } else {
            val vm: HorusViewModel = viewModel(factory = factory)
            HorusSandboxRoot(viewModel = vm)
          }
        }
      }
    }
  }
}
