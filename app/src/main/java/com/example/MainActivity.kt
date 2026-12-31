package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.HorusSandboxRoot
import com.example.ui.HorusViewModel
import com.example.ui.theme.HorusSandboxTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    val app = application as HorusSandboxApp
    setContent {
      HorusSandboxTheme {
        val vm: HorusViewModel = viewModel(factory = HorusViewModel.Factory(app.container))
        HorusSandboxRoot(viewModel = vm)
      }
    }
  }
}
