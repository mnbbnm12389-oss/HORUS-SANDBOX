# HORUS SANDBOX — Architecture & Security Feasibility

## 1. Isolation Architecture Selection

Horus Sandbox uses **Android Managed Work Profile (`DevicePolicyManager`) + Scoped Local `HORUS_SANDBOX/` Vault**:

| Architecture | Status | Security Boundary | Host File Isolation |
|---|---|---|---|
| **Managed Work Profile + Vault** | **Selected** | OS Linux UID (`userId >= 10`), separate `/data/user/<id>/`, SELinux profile separation | Kernel-enforced cross-profile isolation (`DISALLOW_CROSS_PROFILE_COPY_PASTE`, `DISALLOW_SHARE_INTO_MANAGED_PROFILE`) + DataStore SAF kill switch |
| **Android Virtualization Framework (AVF)** | **Blocked for standard apps** | Hardware pKVM hypervisor VM | Requires `MANAGE_VIRTUAL_MACHINE` system/privileged permissions |
| **In-Process Virtual Container (DCL)** | **Rejected** | Shares Horus's own Linux UID & SELinux context | Violates Google Play DCL policy; no authentic security boundary |

## 2. Module Layout

- `:core`: Room database (`SandboxAppEntity`, `SecurityEventEntity`, `VirtualRootRuleEntity`, `AppSecurityPolicyEntity`, `BackupRecordEntity`), Preferences DataStore, `KeystoreVaultCipher` (AndroidKeyStore AES-256-GCM master wrapping + independent DEKs for cryptographic deletion), and `HorusCoreRepository`.
- `:storage`: `HORUS_SANDBOX/` 9-compartment vault manager (`Applications/`, `Packages/`, `Clones/`, `VirtualSystem/`, `VirtualRoot/`, `GoogleServices/`, `SharedFiles/`, `Backups/`, `Logs/`), `ZipSecurityGuards` (Zip Slip canonical path checks, entry count cap, per-entry/total byte quotas, compression ratio checks), Host File Access SAF gatekeeper, cryptographic key destruction + unlink (`cryptographicDelete`), and SHA-256 manifest-verified `.zip` backup/restore.
- `:package-engine`: Real `APK`, `APKS`, `APKM`, and `XAPK` archive parser, ZIP structural integrity checks, bounded extraction, malformed package identifier rejection, X.509 certificate SHA-256 verification, split APK signature & package consistency checks (`MISMATCHED_SPLIT_SIGNATURES`), and static metadata permission risk auditor.
- `:sandbox-profile`: `HorusDeviceAdminReceiver` (enforcing `DISALLOW_CROSS_PROFILE_COPY_PASTE`, `DISALLOW_SHARE_INTO_MANAGED_PROFILE`, cross-profile contacts/caller-ID isolation), `WorkProfileManager` (`ACTION_PROVISION_MANAGED_PROFILE`, pre-deployment signature/tamper gate, `PackageInstaller.Session`, `LauncherApps`, `wipeData(0)` profile cleanup), `IsolationFeasibilityAssessment`, and `HostAppIntegrationManager` using `<queries>` manifest visibility.
- `:security`: `VirtualRootManager` (local Virtual SU Allow/Deny/Prompt policy registry & SHA-256 hash-chained `virtual_su_audit.jsonl`—never roots host OS), `GmsDiagnosticManager` (5-tier unspoofed detection: GMS detected, GMS operational, Google auth available, Play Store available, Play Integrity preconditions met), and `SecurityCenterAuditor`.
- `:app`: Jetpack Compose Material 3 Dark Obsidian Slate & Amber Gold UI across all 12 screens.

## 3. Storage & Cryptographic Deletion Model

- Vault blobs written via `writeEncryptedVaultBlob` use an independent per-record 256-bit AES-GCM Data Encryption Key (DEK) wrapped under the `AndroidKeyStore` master key (`horus_vault_master_key`).
- Deleting a vault artifact via `cryptographicDelete` zeroes and deletes the wrapped DEK material before unlinking the file.
- **Physical Erasure Disclaimer**: Because Android flash storage (`eMMC`/`UFS`) uses Flash Translation Layer (FTL) wear-leveling, unprivileged Android applications cannot guarantee physical block-level overwriting of NAND flash. Physical data-at-rest erasure relies on Android File-Based Encryption (FBE) combined with DEK key destruction.

## 4. Uneliminable Platform & Managed Profile Limitations

- **No Host Root / Magisk**: Ordinary Android apps cannot patch the host kernel, mount `/system`, or run Magisk modules.
- **No Play Integrity Spoofing**: Horus never forges Play Integrity verdicts, device certification, or installer provenance.
- **Shared Linux Kernel & Drivers**: A Managed Work Profile shares the host Linux kernel; kernel-level vulnerabilities bypass OS user/profile boundaries.
- **Shared Network Stack**: Unless a Work Profile Always-On VPN is configured, Work Profile network traffic traverses the host device's network interface.
- **Notification & System Shade Metadata**: Work Profile notifications are isolated in profile context but surfaced in the shared system notification shade according to user lockscreen/privacy settings.
- **Host App Transitions**: Launching host apps from Host Applications exits the Work Profile boundary intentionally via standard Android launcher intents.
- **Static Inspection Scope**: APK metadata & permission analysis inspects static archive manifests and certificates only and cannot detect dynamic or zero-day runtime threats.
- **Physical Device Verification Required**: Provisioning (`ACTION_PROVISION_MANAGED_PROFILE`), real `PackageInstaller` commits, `LauncherApps` cross-profile execution, and OEM GMS checks require execution on physical Android hardware (see `docs/DEVICE_VERIFICATION_CHECKLIST.md`).

## 5. HORUS Virtual Desktop & Multi-Window Environment

- **Internal Multi-Window Engine (`HorusWindowManager` + `AdaptiveDisplayEngine`)**:
  - Works on ordinary Android phones without requiring `PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT`.
  - Renders an obsidian-slate desktop canvas, desktop shortcuts, floating/maximized/minimized windows with draggable title bars, corner resize grips, Z-order focus stack, internal taskbar, Application Launcher, Running Applications panel, Notification Center, and Desktop Settings.
  - Enforces minimum window sizes and clamps all window bounds strictly inside the current desktop viewport across phone, tablet, and portrait/landscape changes.
- **Lifecycle vs Visual Window Separation**:
  - Tracks `windowId`, `instanceId`, `appId`, `profileId`, `AppLifecycleState`, and `AppProcessState` independently.
  - Minimizing a window pauses visual state without killing the underlying instance; closing a window cleans up visual tracking without corrupting Vault or Work Profile app data.
- **Virtual Device Display Profile Boundaries**:
  - Virtual width/height, density scaling (`LocalDensity`), orientation preference, and per-app window modes genuinely apply to Horus's internal Compose workspace and console windows.
  - **Honest OS Boundary**: Changing Compose window dimensions or `LocalDensity` inside Horus does **not** override `DisplayMetrics` / `Configuration` inside external third-party APK processes.
- **Managed Work Profile Presentation**:
  - Unprivileged Android apps cannot embed external third-party Work Profile `Activity` surfaces inside Compose (`TaskView` requires privileged system/Launcher permissions).
  - Horus presents external Work Profile packages via **Work Profile Companion Windows** inside the desktop, launching isolated runtime tasks via `LauncherApps.startMainActivity()`—passing `ActivityOptions.setLaunchBounds(Rect)` only when the host device advertises `FEATURE_FREEFORM_WINDOW_MANAGEMENT`, and otherwise launching into a genuine isolated Work Profile task without weakening security boundaries or simulating execution.

