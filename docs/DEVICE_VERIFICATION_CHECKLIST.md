# HORUS SANDBOX — Real Android Device Verification Checklist

> **Environment Notice**: This build was verified via Gradle compilation and Robolectric JVM tests. Because no physical Android hardware or ADB bridge is attached in this cloud build environment, the hardware checks below **must** be executed on a physical Android device before production release.

## Test Device Metadata (Fill During Physical Run)

- Device Model / OEM: __________________________
- Android Version & Security Patch: __________________________
- SoC / ABI (`arm64-v8a`, etc.): __________________________
- Build Variant Installed (`debug` / `release`): __________________________
- `FEATURE_MANAGED_USERS` Supported (`true` / `false`): __________________________

---

## Task 1 — Managed Work Profile Lifecycle

- [ ] **1.1 Provisioning Flow**: Open *Virtual Environment* -> tap **Provision Horus Work Profile** -> confirm Android system Managed Profile setup completes cleanly and `HorusDeviceAdminReceiver.onProfileProvisioningComplete` activates Profile Owner (`PROFILE_OWNER_ACTIVE`).
- [ ] **1.2 Failed/Cancelled Provisioning Gate**: Cancel Managed Profile provisioning on a fresh personal profile, then attempt **Deploy to Work Profile** on any staged APK in *Applications* -> verify Horus blocks installation (`ProvisioningRequired`) and **never** installs into the host personal profile.
- [ ] **1.3 Single APK Work Profile Install**: Stage a valid signed `.apk` -> tap **Deploy to Work Profile** -> verify `PackageInstaller.Session` installs the package inside the badged Work Profile user (`userId >= 10`) and **not** in the personal profile launcher.
- [ ] **1.4 Split APK Bundle Install**: Stage a multi-split `.apks`, `.apkm`, or `.xapk` bundle -> tap **Deploy to Work Profile** -> verify all matching ABI/density/language splits commit atomically in one `PackageInstaller.Session` and launch cleanly.
- [ ] **1.5 Cross-Profile Launch**: Tap **Launch** on an installed Work Profile app -> verify `LauncherApps.startMainActivity()` opens the badged Work Profile instance.
- [ ] **1.6 Profile Cleanup & Removal**: Invoke Work Profile removal (`WorkProfileManager.removeManagedWorkProfile()` / `dpm.wipeData(0)` or Android Settings -> Passwords & accounts -> Remove Work Profile) -> verify all isolated profile app data disappears from the device without disturbing personal host apps.

## Task 2 — Isolation Security Audit

- [ ] **2.1 Cross-Profile Clipboard Block**: With Profile Owner active, copy sensitive text in personal profile -> attempt paste inside a Work Profile app -> confirm OS blocks paste (`DISALLOW_CROSS_PROFILE_COPY_PASTE`).
- [ ] **2.2 Cross-Profile Share Gate**: Keep *Allow Work Profile Cross-Share Policy* OFF in *Settings* -> tap Share from a personal gallery/file app -> verify Work Profile targets are hidden/blocked (`DISALLOW_SHARE_INTO_MANAGED_PROFILE`). Toggle ON -> verify share targets become selectable.
- [ ] **2.3 Cross-Profile Intents & Contacts**: Verify Work Profile dialer/contacts lookup cannot read personal host contacts (`setCrossProfileContactsSearchDisabled(true)`).
- [ ] **2.4 Host File Access Kill Switch**: Keep *Host File Access* OFF -> open *File Manager* -> verify host directories cannot be queried or copied. Toggle ON, grant a folder via SAF `OpenDocumentTree`, then toggle OFF -> verify persisted URI permission is released and subsequent reads fail.
- [ ] **2.5 Notification & Shared Storage Boundaries**: Trigger a notification inside an isolated app and verify lockscreen/work-badge behavior matches OEM settings; verify an isolated Work Profile app using `MediaStore` / scoped storage only sees Work Profile media, never personal profile DCIM/Downloads.

## Task 3 & Task 4 — Storage & Package Verification

- [ ] **3.1 Backup Integrity Check**: Create a backup in *Backup & Restore*, export via SAF, modify 1 byte externally or rename manifest -> verify restore rejects tampered archive.
- [ ] **3.2 Split Signature Mismatch Gate**: Import a `.apks` bundle where one split APK was re-signed with a different debug key -> verify *Install Center* flags `MISMATCHED_SPLIT_SIGNATURES` and *Applications* refuses Work Profile deployment.

## Task 5 & Task 6 — Virtual Root & Live GMS Diagnostics

- [ ] **5.1 Virtual Root Audit Chain**: Toggle Virtual Root ON, set Allow/Prompt/Deny rules, evaluate requests, and inspect `HORUS_SANDBOX/VirtualRoot/virtual_su_audit.jsonl` to confirm hash-chained entries and zero host `/system` modification.
- [ ] **6.1 Google Services 5-Tier Diagnostics**: Open *Google Services* and tap Refresh -> verify real package versions, X.509 certificate SHA-256, `AccountManager` Google auth detection, Play Store availability, and honest Play Integrity precondition reporting on both GMS-certified and AOSP/non-GMS test devices (if available).
