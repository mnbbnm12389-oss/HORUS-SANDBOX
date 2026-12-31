package com.example.sandboxprofile

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager

class HorusDeviceAdminReceiver : DeviceAdminReceiver() {
  override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
    super.onProfileProvisioningComplete(context, intent)
    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return
    val admin = ComponentName(context, HorusDeviceAdminReceiver::class.java)
    if (!dpm.isProfileOwnerApp(context.packageName)) return

    runCatching {
      dpm.setProfileName(admin, "Horus Sandbox")
      // Enforce strict default isolation restrictions across profile boundaries
      dpm.addUserRestriction(admin, UserManager.DISALLOW_CROSS_PROFILE_COPY_PASTE)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        dpm.addUserRestriction(admin, UserManager.DISALLOW_SHARE_INTO_MANAGED_PROFILE)
      }
      dpm.setCrossProfileContactsSearchDisabled(admin, true)
      dpm.setCrossProfileCallerIdDisabled(admin, true)
      dpm.setProfileEnabled(admin)
    }
  }

  override fun onEnabled(context: Context, intent: Intent) {
    super.onEnabled(context, intent)
  }
}
