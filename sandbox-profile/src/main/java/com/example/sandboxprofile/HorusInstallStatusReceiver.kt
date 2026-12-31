package com.example.sandboxprofile

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PackageInstallCallbackResult(
  val packageName: String,
  val sessionId: Int,
  val statusCode: Int,
  val statusLabel: String,
  val statusMessage: String,
  val timestampMs: Long,
  val requiresUserAction: Boolean = false,
) {
  val isSuccess: Boolean get() = statusCode == PackageInstaller.STATUS_SUCCESS
  val isFailure: Boolean get() = !isSuccess && !requiresUserAction
}

object HorusInstallStatusTracker {
  private val _results = MutableStateFlow<Map<String, PackageInstallCallbackResult>>(emptyMap())
  val results: StateFlow<Map<String, PackageInstallCallbackResult>> = _results.asStateFlow()

  fun record(result: PackageInstallCallbackResult) {
    val updated = _results.value.toMutableMap()
    updated[result.packageName] = result
    _results.value = updated
  }

  fun latestFor(packageName: String): PackageInstallCallbackResult? = _results.value[packageName]

  fun clear(packageName: String) {
    if (packageName in _results.value) {
      val updated = _results.value.toMutableMap()
      updated.remove(packageName)
      _results.value = updated
    }
  }

  fun statusLabelFor(code: Int): String = when (code) {
    PackageInstaller.STATUS_PENDING_USER_ACTION -> "STATUS_PENDING_USER_ACTION"
    PackageInstaller.STATUS_SUCCESS -> "STATUS_SUCCESS"
    PackageInstaller.STATUS_FAILURE -> "STATUS_FAILURE"
    PackageInstaller.STATUS_FAILURE_BLOCKED -> "STATUS_FAILURE_BLOCKED"
    PackageInstaller.STATUS_FAILURE_ABORTED -> "STATUS_FAILURE_ABORTED"
    PackageInstaller.STATUS_FAILURE_INVALID -> "STATUS_FAILURE_INVALID"
    PackageInstaller.STATUS_FAILURE_CONFLICT -> "STATUS_FAILURE_CONFLICT"
    PackageInstaller.STATUS_FAILURE_STORAGE -> "STATUS_FAILURE_STORAGE"
    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "STATUS_FAILURE_INCOMPATIBLE"
    else -> "STATUS_UNKNOWN($code)"
  }
}

class HorusInstallStatusReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != ACTION_INSTALL_STATUS) return
    val pkg = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
      ?: intent.getStringExtra(EXTRA_TARGET_PACKAGE)
      ?: return
    val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
    val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
      ?: when (status) {
        PackageInstaller.STATUS_PENDING_USER_ACTION -> "Android requested interactive confirmation from the user."
        PackageInstaller.STATUS_SUCCESS -> "PackageInstaller reported STATUS_SUCCESS."
        else -> "No status message provided by OS."
      }

    HorusInstallStatusTracker.record(
      PackageInstallCallbackResult(
        packageName = pkg,
        sessionId = sessionId,
        statusCode = status,
        statusLabel = HorusInstallStatusTracker.statusLabelFor(status),
        statusMessage = message,
        timestampMs = System.currentTimeMillis(),
        requiresUserAction = status == PackageInstaller.STATUS_PENDING_USER_ACTION,
      ),
    )
  }

  companion object {
    const val ACTION_INSTALL_STATUS = "com.example.sandboxprofile.INSTALL_STATUS"
    const val EXTRA_TARGET_PACKAGE = "packageName"
  }
}
