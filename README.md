# HORUS SANDBOX
### Android Virtual Desktop & Isolated Application Environment

**HORUS SANDBOX** is an Android application designed to provide an isolated application environment combined with a desktop-style multi-window experience.

HORUS aims to bring desktop-like application management to Android devices while maintaining separation between the host Android environment and applications managed inside an Android Work Profile.

---

## Overview

HORUS SANDBOX combines application isolation, package management, private storage, security policies, and a virtual desktop workspace in one Android application.

Instead of functioning as a conventional application launcher, HORUS provides an internal desktop environment where users can organize and manage multiple application windows.

The project is designed around Android's supported security and application-management mechanisms.

## Key Features

### 1. HORUS Virtual Desktop
- Desktop-style workspace.
- Desktop shortcuts and application launcher.
- Internal taskbar.
- Running applications panel.
- Notification center.
- Desktop configuration settings.
- Adaptive layouts for phones and tablets.

### 2. Multi-Window Environment
- Multiple simultaneous internal windows.
- Window dragging and resizing.
- Minimize, maximize, restore, and close.
- Window focus and Z-order management.
- Window tiling.
- Unique window and application instance identifiers.
- Workspace boundary management.
- Window state persistence and lifecycle tracking.

### 3. Application Isolation
- Android Managed Work Profile integration.
- Work Profile provisioning workflow.
- Isolated application installation.
- Cross-profile application launching through Android APIs.
- Protection against silent installation into the host personal profile.
- Profile lifecycle management.

### 4. Package Management
- APK inspection.
- APKS archive parsing.
- APKM archive parsing.
- XAPK archive parsing.
- Split APK extraction.
- Package metadata inspection.
- Certificate fingerprint inspection.
- Package integrity and signature consistency checks.
- Static permission risk indicators.

### 5. Private Storage Vault

HORUS uses a dedicated storage structure:

```text
HORUS_SANDBOX/
├── Applications/
├── Packages/
├── Clones/
├── VirtualSystem/
├── VirtualRoot/
├── GoogleServices/
├── SharedFiles/
├── Backups/
└── Logs/
```

Storage security features include:
- Scoped storage management.
- SAF-based file access.
- Host File Access kill switch.
- ZIP Slip protection.
- ZIP bomb and extraction limits.
- SHA-256 backup integrity verification.
- Encrypted vault records.
- Cryptographic deletion support.

### 6. Virtual Root Policy System

HORUS includes a local virtual SU policy manager:

- Allow
- Deny
- Prompt
- Master enable/disable switch.
- Security audit records.
- Hash-chain integrity verification.

**Important:** This is a local virtual permission policy system. It does not provide actual Android kernel root, Magisk, or system-level privileges.

### 7. Google Services Diagnostics

The diagnostic system distinguishes between:

- Google Mobile Services detection.
- GMS operational status.
- Google account authentication availability.
- Google Play Store availability.
- Play Integrity prerequisites.

HORUS does not spoof Google certification or Play Integrity verdicts.

---

## Technology & Architecture

HORUS is built as a modular Android application.

### Project Modules

| Module | Responsibility |
|---|---|
| `:app` | Main application and user interface |
| `:core` | Models, database, preferences, and shared services |
| `:storage` | Private vault and storage security |
| `:package-engine` | APK inspection and package processing |
| `:sandbox-profile` | Managed Work Profile integration |
| `:security` | Security policies and diagnostics |

### Main Technologies
- Android SDK
- Kotlin
- Jetpack Compose
- Android Room
- Preferences DataStore
- Android Keystore
- Android PackageInstaller APIs
- LauncherApps API
- Storage Access Framework (SAF)
- Gradle

---

## Important Android Limitations

HORUS respects Android's security boundaries.

The following capabilities are not guaranteed by an ordinary third-party Android application:

- Embedding arbitrary external Work Profile application activities inside internal Compose windows.
- Kernel-level root or Magisk functionality.
- Android Virtualization Framework hypervisor access.
- Modifying external application DisplayMetrics or Configuration.
- Spoofing Play Integrity or device certification.

On devices without native Freeform Window Management, external applications may open as standard Android tasks rather than embedded desktop windows.

The internal HORUS window manager remains independent of native Android Freeform support.

---

## Project Verification

Latest reported development verification:

| Verification | Result |
|---|---|
| Android build | Successful |
| Unit tests | 30 passed |
| Robolectric tests | Included |
| Failed tests | 0 |

These results represent automated development-environment verification.

**Physical-device verification is still required** for Managed Work Profile provisioning, real application installation, cross-profile launching, and hardware-dependent security behavior.

---

## Security

Security is a core design requirement.

HORUS follows these principles:

- No silent fallback to the host personal profile.
- No unauthorized host storage access.
- No claims of kernel-level isolation.
- No fabricated root privileges.
- No Play Integrity spoofing.
- No guaranteed physical NAND erasure claims.
- Explicit documentation of Android platform limitations.

For security issues, please use GitHub's private vulnerability reporting when enabled for the repository.

---

## Development Status

**Status: Active Development**

HORUS SANDBOX is under continuous development.

The current implementation includes the modular application architecture, private storage vault, package inspection, Managed Work Profile integration, local security policies, Google Services diagnostics, and Virtual Desktop environment.

Further physical-device testing and compatibility validation are required before production readiness can be claimed.

---

## Roadmap

- [x] Modular Android architecture.
- [x] Private storage vault.
- [x] APK and split-package inspection.
- [x] Managed Work Profile integration.
- [x] Virtual Root policy manager.
- [x] Google Services diagnostics.
- [x] Virtual Desktop workspace.
- [x] Internal multi-window manager.
- [x] Adaptive workspace layouts.
- [ ] Physical-device Work Profile verification.
- [ ] Real split APK installation verification.
- [ ] Cross-profile security testing on hardware.
- [ ] OEM compatibility testing.
- [ ] Further application compatibility improvements.

---

## Download and Install HORUS SANDBOX

1. Open the repository's **Releases** page on GitHub (`https://github.com/<owner>/<repo>/releases`).
2. Select the **latest stable release**, or for testing before production signing keys are added, select the latest **Development Debug Pre-Release** (clearly labeled **Pre-release**).
3. Download the `.apk` asset attached to the release (`horus-sandbox-<tag>.apk` for production or `horus-sandbox-<tag>-debug.apk` for development testing) and optionally verify its **SHA-256 checksum** listed in the release notes.
4. Open the downloaded `.apk` on your Android phone to begin installation.
5. Allow installation from your browser or file manager (**Install unknown apps**) if Android requests permission.
6. Open **HORUS SANDBOX** and follow the initial setup instructions (including optional Managed Work Profile onboarding on supported devices).

### Triggering a Release or Development Debug Build Manually (GitHub Actions)

1. Open the **Actions** tab in the GitHub repository and select **HORUS SANDBOX APK Release**.
2. Click **Run workflow**.
3. Choose the **build_mode**:
   - `development-debug` *(default)* — builds `./gradlew :app:assembleDebug` using `HORUS_DEBUG_KEYSTORE_BASE64` (if configured), repository `debug.keystore` / `debug.keystore.base64`, or a generated development debug keystore, and publishes a clearly labeled **Pre-release** directly on the **Releases** page for real-phone testing (no production secrets required).
   - `release` — builds `./gradlew :app:assembleRelease` and publishes a production-signed APK directly to **GitHub Releases** (requires `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, and `RELEASE_KEY_PASSWORD`; fails safely if secrets are missing).
4. Optionally enter a **release_tag** (for example `v1.0.0` or `dev-test-1`). Existing tags are rejected safely so unrelated releases are never overwritten.
5. **No Actions Artifacts are used:** the APK is uploaded directly to **GitHub Releases**, where it remains downloadable under **Assets**.

### Development Debug vs. Production-Signed Releases

- **Development Debug (`development-debug`)**: If the `HORUS_DEBUG_KEYSTORE_BASE64` repository secret is configured (or `debug.keystore.base64` / `debug.keystore` is present), repeated `development-debug` builds keep the **exact same signing certificate** (`androiddebugkey`) so APKs can update in place on a test phone. If none is present, the workflow generates an ephemeral debug keystore via `keytool` so testing builds still succeed, though updating to a later build signed by a different ephemeral key will require uninstalling first. Always marked as a **GitHub Pre-release** and never labeled as production.
- **Production Release (`release`)**: Signed with your private upload keystore (`upload` alias via GitHub Secrets) for distribution. Android requires uninstalling a `development-debug` build before installing a `release`-signed build (and vice versa) because their signing certificates differ.

### Required & Optional GitHub Secrets

In **Settings → Secrets and variables → Actions**, configure:

#### Persistent Development Signing (Recommended for `development-debug` updates)

| Secret Name | Purpose |
|---|---|
| `HORUS_DEBUG_KEYSTORE_BASE64` | Base64-encoded `.keystore` (`storepass: android`, `alias: androiddebugkey`, `keypass: android`) to keep `development-debug` APKs update-compatible across GitHub runs |

To generate and encode a persistent debug keystore locally:
```bash
keytool -genkeypair -noprompt -keystore debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
base64 -w 0 debug.keystore
```

#### Production Release Signing (Required for `release` builds)

| Secret Name | Purpose |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded `.jks` upload keystore containing key alias `upload` |
| `RELEASE_STORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_PASSWORD` | Key password for alias `upload` |

---

## License

License: To be determined.

A license will be added when the project's distribution and contribution terms are finalized.

---

**HORUS SANDBOX**
*An isolated Android environment with a desktop experience.*
