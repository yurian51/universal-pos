# Universal POS — Acceptance Criteria & Deployment Guide

**Developed by Altavox Tech** · [https://altavox.space](https://altavox.space)  
**Application ID:** `space.altavox.universalpos` | **Version:** `1.0.0` (`versionCode = 1`) | **Min SDK:** 26 | **Target SDK:** 36

---

## 1. Acceptance Criteria Verification Matrix

All checks recorded below reflect **only** commands, unit/Robolectric/Compose UI tests, Firestore emulator rule tests, APK builds, and RPC deployments actually executed and verified in this repository.

| Platform Requirement | Implementation File(s) | Executed Verification Check | Observed Result | Limitations / Unconfigured Integrations |
|---|---|---|---|---|
| **Altavox Tech Branding & Attribution** | `AppBrand.kt`, `MainActivity.kt` (Splash), `AuthScreen.kt`, `AboutScreen.kt`, `SettingsScreen.kt`, `ReceiptAndExportHelper.kt`, `ThermalPrinterManager.kt`, `README.md`, `docs/*` | `AltavoxPlatformTests` + Robolectric UI test on `AboutScreen` | **5/5** `AltavoxPlatformTests` PASSED | None |
| **Android APK Compilation & Packaging (`space.altavox.universalpos`, minSdk 26)** | `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/google-services.json` | `gradle :app:assembleDebug` + `sha256sum` | **BUILD SUCCESSFUL** — `app/build/outputs/apk/debug/app-debug.apk` (**52,686,466 bytes / 51M**), SHA-256: `9d3c946136fc1743ff206465800227c8a722113645032ab114a3ef543fe927fb` | `:app:assembleRelease` compiled Kotlin/DEX cleanly but stopped at `:app:packageRelease` because `my-upload-key.jks` secrets live in GitHub Actions CI, not in the container |
| **Auth & Named Firestore Hygiene** | `PosRepository.kt`, `EngineRepository.kt`, `MainActivity.kt`, `AppCheckInit.kt`, `GoogleSignInHelper.kt` | `grep -rnE "signInAnonymously\|signInWithEmailAndPassword\|\.apps\.googleusercontent\.com"` | **0 violations** | Requires Google Play Services & user Google Sign-In on device |
| **14-Role Enterprise RBAC & 19 Granular Permissions** | `RbacModels.kt`, `SettingsScreen.kt`, `PosViewModel.kt`, `PosScaffold.kt`, `firestore.rules` | `PosCalculatorTest`, `firestore.test.js` Tests #5, #11, #12, #13 | **9/9** `PosCalculatorTest` PASSED; **13/13** `firestore.test.js` PASSED | Fine-grained UI enforcement pairs with Firestore `memberUids` / `ownerId` / `hasPermission` checks |
| **Tanzania Payments (Incl. AzamPesa) & Lifecycle States** | `PaymentAdapter.kt`, `firestore.rules`, `firestore.test.js` | `AltavoxPlatformTests` (`paymentAdapter_supportsAllTanzaniaMethodsIncludingAzamPesaAndExplicitStatuses`), `firestore.test.js` Test #13 | **PASSED** (`AZAMPESA` + `PENDING`, `PROCESSING`, `SUCCESS`, `FAILED`, `CANCELLED`, `REVERSED`) | Mobile money / Bank / Card gateways remain `gatewayConfigured = false` (`PENDING_VERIFICATION`) until live merchant keys are provisioned |
| **Android Keystore AES-256-GCM, Backup Sealing & DataStore** | `AndroidKeystoreVault.kt`, `SettingsScreen.kt`, `MainActivity.kt` | `AltavoxPlatformTests` (`keystoreVault_sealsAndUnsealsEncryptedBackupAndRejectsTampering`) | **PASSED** (AndroidKeyStore runtime; ephemeral JVM fallback tested + tamper rejection verified) | Hardware TEE attestation depends on physical Android device Keystore |
| **CameraX + ML Kit Barcode Scanner & Bluetooth/USB ESC-POS Printing** | `BarcodeScannerDialog.kt`, `ThermalPrinterManager.kt`, `PosTerminalScreen.kt`, `InventoryScreen.kt`, `PosDialogs.kt`, `ReceiptAndExportHelper.kt` | `compile_applet`, `assembleDebug`, `AltavoxPlatformTests` (ESC/POS byte frame, PDF/HTML/CSV attribution) | **BUILD SUCCESSFUL**; ESC/POS & CSV/Receipt tests **PASSED** | Live camera feed & BT SPP / USB thermal transfer require physical device hardware & runtime permissions (`CAMERA`, `BLUETOOTH_CONNECT`) |
| **Double-Entry Accounting, 10 Engines & Room v3 Migration** | `AccountingEngine.kt`, `PosCalculator.kt`, `domain/engines/**`, `PosDatabase.kt` | `EnginesUnitTest`, `PosCalculatorTest`, `PosDatabaseMigrationTest`, `ExampleUnitTest`, `ExampleRobolectricTest` | **27/27** non-emulator unit/Robolectric/UI tests **PASSED** | Offline Room queue syncs to Firestore upon connectivity |
| **Atomic Firestore Transactions, Rules Emulator & Cloud Deployment** | `PosRepository.kt`, `EngineRepository.kt`, `firestore.rules` | `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`, `gradle :app:testDebugUnitTest --tests '*Rule*'`, `fax.DeployRules` | **13/13** `firestore.test.js` PASSED; **5/5** `PosRepositoryRuleTest` PASSED; `fax.DeployRules` **Succeeded (`{}`)** | Registered both `space.altavox.universalpos` and `com.aistudio.universalpos.qvnrtx` in Firebase project `gen-lang-client-0491685824` |
| **Hybrid Companion DB & CI/CD Pipeline** | `.github/workflows/android-release.yml`, `/infra/postgres/*.sql`, `/infra/openapi.yaml`, `/infra/docker-compose.yml` | Static workflow & schema alignment | Authored and configured | Release keystore secrets & Postgres/Docker server runtime are external to the AI Studio container |

---

## 2. Live Runtime vs. Unconfigured External Integrations

### Running Live in This Android App
- **Authentication & App Check**: Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) federated to Firebase Authentication, paired with `AppCheckInit`.
- **Cloud Database & Security**: Cloud Firestore named database (`ai-studio-android-universa-d4177dc6-bd5f-404b-a6a1-3e3ce97006be`) in project `gen-lang-client-0491685824`, guarded by deployed `firestore.rules`.
- **Security & Hardware Integrations**: `AndroidKeystoreVault` (AES-256-GCM + SHA-256 tamper-evident backup envelopes), `PosPreferencesStore` (DataStore), `BarcodeScannerDialog` (CameraX + ML Kit), `ThermalPrinterManager` (Bluetooth SPP & USB ESC/POS), and A4 PDF/HTML/CSV exports.
- **Cloud AI Orchestration**: `AiOrchestrator` (`Firebase.ai.generativeModel("gemini-3.8-flash")`) with structured JSON outputs and deterministic offline fallbacks.
- **Offline Storage**: Room SQLite v3 (`PosDatabase` with explicit `MIGRATION_2_3`).

### Explicitly Unconfigured / Blueprint Integrations
1. **Tanzania Mobile Money & External Payment Gateways (M-Pesa Vodacom, Airtel Money, Mixx by Yas, HaloPesa, AzamPesa, Bank/Card)**: `gatewayConfigured = false`; unconfirmed non-cash records stay `PENDING_VERIFICATION` / `RECONCILIATION_REQUIRED` with `PaymentTransactionStatus` tracking (`PENDING`, `PROCESSING`, `SUCCESS`, `FAILED`, `CANCELLED`, `REVERSED`).
2. **Marketplace Partner Apps & TRA EFD/VFD Fiscal Signing**: Require external backend webhooks and official merchant/TRA certificates.
3. **Self-Hosted PostgreSQL / Redis / Companion API (`/infra`)**: Deployment templates only; not executed in the container.
4. **Device / ADB Execution**: No Android emulator or `adb` binary is available inside the cloud build environment, so on-device camera, thermal printer RFCOMM/USB transfers, and `adb install` require an external Android device or CI runner.

---

## 3. Deployment & Installation Runbook

### A. Installing the Compiled Debug APK on Android 8.0+ (API 26+)
1. Download or copy `app/build/outputs/apk/debug/app-debug.apk` (verify SHA-256: `9d3c946136fc1743ff206465800227c8a722113645032ab114a3ef543fe927fb`).
2. On a developer workstation with Android Platform Tools:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
3. Or transfer the `.apk` file to an Android device, enable **Install unknown apps** for the Files app when prompted, and tap **Install**.

### B. Automated Release Signing via GitHub Actions (`.github/workflows/android-release.yml`)
1. Add GitHub Repository Secrets:
   - `KEYSTORE_BASE64`: Base64-encoded JKS/PKCS12 upload keystore (`base64 -w 0 my-upload-key.jks`).
   - `STORE_PASSWORD`: Keystore store password.
   - `KEY_PASSWORD`: Release key password.
2. Register the release keystore SHA-1 and SHA-256 fingerprints in Firebase Console for package `space.altavox.universalpos`.
3. Push to `main` / `master` or push a version tag (`git tag v1.0.0 && git push origin v1.0.0`) to automatically test, assemble, checksum (`sha256sum`), and publish `app-release.apk` as a workflow artifact and GitHub Release.

### C. Re-verifying Firestore Rules Locally
```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
gradle :app:testDebugUnitTest --tests '*Rule*'
```
