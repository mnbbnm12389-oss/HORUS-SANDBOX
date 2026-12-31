package com.example.sandboxprofile

data class ArchitectureOptionAssessment(
  val name: String,
  val status: String,
  val securityBoundary: String,
  val hostFileRestriction: String,
  val compatibility: String,
  val requiredPermissions: String,
  val performanceMemory: String,
  val lifecycleLimitation: String,
)

object IsolationFeasibilityAssessment {
  val matrix: List<ArchitectureOptionAssessment> = listOf(
    ArchitectureOptionAssessment(
      name = "Android Managed Work Profile + Local Vault (Selected)",
      status = "ACTIVE ARCHITECTURE",
      securityBoundary = "OS-enforced Linux UID & user partition isolation (userId 10+, separate /data/user/<id>/ and SELinux domain). Enforces DISALLOW_CROSS_PROFILE_COPY_PASTE & DISALLOW_SHARE_INTO_MANAGED_PROFILE when Profile Owner.",
      hostFileRestriction = "Cross-profile storage is blocked by Android OS; Horus host file access is locked behind a DataStore kill switch and SAF.",
      compatibility = "Full ART compatibility for signed APKs and split bundles inside the managed profile on Android 7.0+ (API 24+).",
      requiredPermissions = "BIND_DEVICE_ADMIN on HorusDeviceAdminReceiver; zero broad storage permissions.",
      performanceMemory = "Native ART execution with minimal overhead beyond standard multi-user memory (~80-150 MB active profile delta).",
      lifecycleLimitation = "Requires user provisioning consent via ACTION_PROVISION_MANAGED_PROFILE on devices with FEATURE_MANAGED_USERS. Cannot isolate shared OS kernel/network stack without a profile VPN, nor prevent OS-level screenshots unless screen capture is disabled.",
    ),
    ArchitectureOptionAssessment(
      name = "Android Virtualization Framework (AVF)",
      status = "BLOCKED ON UNPRIVILEGED APPS",
      securityBoundary = "Hardware-backed hypervisor microVM isolation (pKVM).",
      hostFileRestriction = "Complete VM memory and storage separation.",
      compatibility = "Requires Android 13+ supported SoCs and system-signed guests.",
      requiredPermissions = "MANAGE_VIRTUAL_MACHINE / USE_CUSTOM_VIRTUAL_MACHINE (privileged signature/system permissions unavailable to standard apps).",
      performanceMemory = "High (~512 MB+ dedicated guest RAM per VM).",
      lifecycleLimitation = "Not usable by ordinary Play/user-installed applications.",
    ),
    ArchitectureOptionAssessment(
      name = "In-Process Virtual Container / Dynamic Code Loading",
      status = "REJECTED (INSECURE & POLICY PROHIBITED)",
      securityBoundary = "Shares a single Linux UID and SELinux context with the host Horus app—no genuine kernel isolation.",
      hostFileRestriction = "Any loaded code inside the same process can read Horus's private files and memory.",
      compatibility = "Fragile binder hooking that breaks across Android OS updates.",
      requiredPermissions = "Violates Google Play Dynamic Code Loading (DCL) integrity policy.",
      performanceMemory = "Unpredictable native hooking crashes.",
      lifecycleLimitation = "Cannot provide authentic security boundaries.",
    ),
  )

  val uneliminableWorkProfileLimitations: List<String> = listOf(
    "Shared Linux Kernel & Hardware Drivers: A Managed Work Profile shares the host kernel; kernel-level exploits bypass profile boundaries.",
    "Shared Network Interface: Unless a Work Profile Always-On VPN is configured, profile traffic traverses the host network stack.",
    "Notification Metadata: System shade displays Work Profile notifications unless user configures sensitive lockscreen redaction.",
    "Host App Intents: Launching host applications via Host Applications screen exits the Work Profile boundary.",
  )
}
