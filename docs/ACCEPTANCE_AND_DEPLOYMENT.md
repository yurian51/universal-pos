# Universal POS — Acceptance Criteria & Deployment Guide

**Developed by Altavox Tech** · [https://altavox.space](https://altavox.space)  
**Application ID:** `space.altavox.universalpos` | **Version:** `1.0.0` (`versionCode = 1`) | **Min SDK:** 26 | **Target SDK:** 36

> Historical verification snapshot: the Room version and test results below predate the current checkout. Use [the current audit](./audit/ARCHITECTURE_AUDIT.md) and [feature matrix](./audit/FEATURE_COMPLETENESS_MATRIX.md) for present status.

---

## 1. Acceptance Criteria Verification Matrix

All checks recorded below reflect **only** commands, unit/Robolectric/Compose UI tests, Firestore emulator rule tests, APK builds, and RPC deployments actually executed and verified in this repository.

| Platform Requirement | Implementation File(s) | Executed Verification Check | Observed Result | Limitations / Unconfigured Integrations |
|---|---|---|---|---|
| **Altavox Tech Branding & Attribution** | `AppBrand.kt`, `MainActivity.kt` (Splash), `AuthScreen.kt`, `AboutScreen.kt`, `SettingsScreen.kt`, `ReceiptAndExportHelper.kt`, `ThermalPrinterManager.kt`, `README.md`, `docs/*` | `AltavoxPlatformTests` + Robolectric UI test on `AboutScreen` | **5/5** `AltavoxPlatformTests` PASSED | None |
| **Android APK Compilation & Packaging (`space.altavox.universalpos`, minSdk 26)** | `app/build.gradle.kts`, `scripts/with-firebase-config.sh`, `GOOGLE_SERVICES_JSON_BASE64` | `scripts/with-firebase-config.sh gradle :app:assembleDebug` + `sha256sum` | **BUILD SUCCESSFUL** — previously recorded debug APK: `app/build/outputs/apk/debug/app-debug.apk` (**52,686,466 bytes / 51M**), SHA-256: `9d3c946136fc1743ff206465800227c8a722113645032ab114a3ef543fe927fb` | Firebase config is injected at build time and never tracked; signed release builds also require `my-upload-key.jks` signing secrets |
| **Auth & Named Firestore Hygiene** | `PosRepository.kt`, `EngineRepository.kt`, `MainActivity.kt`, `AppCheckInit.kt`, `GoogleSignInHelper.kt` | Static grep + `firebase_applet_config.xml` | **0 violations** | Requires Google Play Services & user Google Sign-In on device |
| **14-Role Enterprise RBAC & 19 Granular Permissions** | `RbacModels.kt`, `SettingsScreen.kt`, `PosViewModel.kt`, `PosScaffold.kt`, `firestore.rules` | `PosCalculatorTest`, `AutomationIntegrationRobolectricTest` | **9/9** `PosCalculatorTest` PASSED; **8/8** `AutomationIntegrationRobolectricTest` PASSED | Fine-grained UI enforcement pairs with Firestore `memberUids` / `ownerId` / `hasPermission` checks |
| **Tanzania Payments (Incl. AzamPesa) & Lifecycle States** | `PaymentAdapter.kt`, `PaymentWebhookVerificationEngine.kt`, `firestore.rules` | `AltavoxPlatformTests`, `TraFiscalAndFxTests`, `N8nAutomationTestSuite` | **PASSED** (`AZAMPESA` + `PENDING`, `PROCESSING`, `SUCCESS`, `FAILED`, `CANCELLED`, `REVERSED`) | Mobile money / Bank / Card gateways remain `gatewayConfigured = false` (`PENDING_VERIFICATION`) until live tenant credentials are provisioned |
| **Decimal-Safe Math, Multi-Currency FX & TRA Fiscalization** | `PosCalculator.kt`, `MoneyFormatter.kt`, `AccountingEngine.kt`, `CurrencyExchangeEngine.kt`, `TraFiscalEngine.kt` | `PosCalculatorTest`, `TraFiscalAndFxTests` | **15/15** finance & fiscal tests PASSED (`BigDecimal` `HALF_UP`, FX parsing, Z-Report & TRA VFD/eTIMS/EFRIS payloads) | Live TRA VFD / KRA eTIMS / URA EFRIS submission requires official authority certificates & backend connector |
| **Android Keystore AES-256-GCM, DataStore & Offline Room v5** | `AndroidKeystoreVault.kt`, `AppDatabase.kt`, `PosScaffold.kt`, `PosRepository.kt` | `AltavoxPlatformTests`, `PosDatabaseMigrationTest`, `SettingsEventBusAndReceiptRobolectricTest` | **PASSED** (Room v5 migrations `2->3`, `3->4`, `4->5`, offline retry/acknowledge controls, tamper-evident AES sealing) | Hardware TEE attestation depends on physical Android device Keystore |
| **CameraX + ML Kit Barcode Scanner, Pigeon Bridges & ESC-POS Printing** | `BarcodeScannerDialog.kt`, `ThermalPrinterManager.kt`, `AndroidHardwareBridges.kt`, `ReceiptAndExportHelper.kt` | `compile_applet`, `AltavoxPlatformTests`, `PigeonBridgeContractsTest`, `ProductViewModelTest` | **BUILD SUCCESSFUL**; **9/9** `PigeonBridgeContractsTest` & **5/5** `ProductViewModelTest` PASSED | Live camera feed & BT SPP / USB thermal transfer require physical device hardware & runtime permissions (`CAMERA`, `BLUETOOTH_CONNECT`) |
| **Double-Entry Accounting, 10 Engines & Grounded Gemini AI** | `AccountingEngine.kt`, `domain/engines/**`, `AiOrchestrator.kt`, `EngineViewModelDelegate.kt` | `EnginesUnitTest`, `TraFiscalAndFxTests`, `HiltAndDatabaseModuleTest` | **74/74** non-emulator unit/Robolectric/UI tests **PASSED** | Offline Room queue syncs to Firestore upon connectivity; `PosRepositoryRuleTest` requires local Firebase Emulator |
| **Hybrid Companion DB & CI/CD Pipeline** | `.github/workflows/android-release.yml`, `/infra/postgres/*.sql`, `/infra/openapi.yaml`, `/infra/docker-compose.yml` | Static workflow & schema alignment (`AZAMPESA`, logo/QR fields, `tra_fiscal_receipts`) | Authored and aligned | Release keystore secrets & Postgres/Docker server runtime are external to the AI Studio container |

---

## 2. Live Runtime vs. Unconfigured External Integrations

### Running Live in This Android App
- **Authentication & App Check**: Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) federated to Firebase Authentication, paired with `AppCheckInit` (Debug provider in debug builds, reCAPTCHA in release builds).
- **Cloud Database & Security**: Cloud Firestore named database (`ai-studio-android-universa-faa3f273-73f6-4e4b-835b-a5c998f61f48`) in project `gen-lang-client-0261395089`, guarded by `firestore.rules`.
- **Security & Hardware Integrations**: `AndroidKeystoreVault` (AES-256-GCM + SHA-256 tamper-evident backup envelopes), `PosPreferencesStore` (DataStore), `BarcodeScannerDialog` (CameraX + ML Kit), `ThermalPrinterManager` (Bluetooth SPP & USB ESC/POS), compact QR + scaled logo receipts, and A4 PDF/HTML/CSV exports.
- **Cloud AI Orchestration**: `AiOrchestrator` (`Firebase.ai.generativeModel("gemini-3.8-flash")`) powering BI Q&A, AI Daily Executive Brief, `@PosBot` Command Center assistant, and bilingual Voice disambiguation with deterministic offline fallbacks.
- **Offline Storage**: Room SQLite v5 (`AppDatabase` with explicit `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5`) and manual retry / conflict acknowledgment in `SyncAndOutboxDialog`.

### Explicitly Unconfigured / Blueprint Integrations
1. **Tanzania Mobile Money & External Payment Gateways (M-Pesa Vodacom, Airtel Money, Mixx by Yas, HaloPesa, AzamPesa, Bank/Card)**: Unconfirmed non-cash records stay `PENDING_VERIFICATION` / `RECONCILIATION_REQUIRED` with `PaymentTransactionStatus` tracking (`PENDING`, `PROCESSING`, `SUCCESS`, `FAILED`, `CANCELLED`, `REVERSED`) until live merchant credentials and verified callbacks are active.
2. **Marketplace Partner Apps & TRA EFD/VFD Fiscal Signing**: `TraFiscalEngine` produces deterministic tax breakdowns and SHA-256 verification digests, remaining `NOT_CONFIGURED` / `PENDING_SUBMISSION` until official merchant/TRA certificates and server connectors are provisioned.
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
