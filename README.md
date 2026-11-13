# Universal POS — Enterprise Commerce, Retail & Business Operating Platform (v1.0.0)

**Developed by Altavox Tech**  
Website: [https://altavox.space](https://altavox.space)

**Universal POS** (`space.altavox.universalpos`) is a multi-tenant, offline-first Android Point of Sale and Business Operating Platform engineered with **Kotlin + Jetpack Compose (Material 3)**, **Room SQLite v3**, **Android Keystore AES-256-GCM**, **DataStore**, **CameraX + ML Kit Barcode Scanning**, **Bluetooth SPP / USB ESC-POS Thermal Printing**, and **Firebase Authentication + Cloud Firestore + Firebase AI Logic**, configured initially for **Tanzania & East Africa** (`TZS`, 18% VAT, Swahili `sw` + English `en`, and Tanzania Mobile Money rails).

---

## Application Identity & Platform Specs

- **Application Name:** Universal POS
- **Developer:** Altavox Tech ([https://altavox.space](https://altavox.space))
- **Application ID / Package Name:** `space.altavox.universalpos`
- **Minimum Android SDK:** API 26 (Android 8.0 Oreo)
- **Target Android SDK:** API 36
- **Version:** `1.0.0` (`versionCode = 1`)

---

## Runtime Architecture Overview

### What Runs Live in This Android Application
1. **Authentication, Security & Preferences**:
   - Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) -> Firebase Authentication, paired with `AppCheckInit`.
   - Hardware-backed **Android Keystore (`AndroidKeyStore`) AES-256-GCM** encryption (`AndroidKeystoreVault`) with SHA-256 encrypted backup envelopes (`sealBackupEnvelope` / `unsealBackupEnvelope`) and **DataStore** preferences (`PosPreferencesStore`).
   - Multi-tenant workspace bootstrap (`businesses`, `branches`, `warehouses`, `members`, `accounts`, `audit_logs`) with strict Fail-Closed Firestore Security Rules (`firestore.rules`).
2. **POS Terminal, Barcode Scanning & Printing**:
   - **CameraX + ML Kit Barcode Scanning** (`BarcodeScannerDialog`) with runtime `CAMERA` permission flow + manual/USB-wedge fallback.
   - Retail vs. wholesale tier pricing, line & cart discounts, split & partial payments, parked carts, **Quotations & Convert-to-Sale**, atomic **Refunds & Exchanges**.
   - **Bluetooth SPP & USB Host ESC/POS Thermal Printing** (`ThermalPrinterManager`), **58mm/80mm Thermal & A4 Tax Invoice HTML/Print**, and native **A4 PDF Invoice export** (`writeInvoicePdfToUri`), all carrying `"Developed by Altavox Tech"` and `https://altavox.space`.
   - **Configurable Industry Profiles** (15 business verticals including Supermarkets, Retail, Restaurants, Hotels, Pharmacies, Hardware, Wholesale, Fashion, Electronics, Beauty Salons, Services, E-Commerce, Distributors, Mini-Markets, and Multi-Branch Enterprises).
3. **Double-Entry Financial Accounting Engine**:
   - Real-time Chart of Accounts posting balanced immutable `JournalEntry` records enforcing **`TOTAL DEBITS == TOTAL CREDITS`** in both Kotlin (`AccountingEngine`) and `firestore.rules`.
   - Live **Trial Balance**, **Balance Sheet (`Assets = Liabilities + Retained Earnings`)**, Cash Drawer Reconciliation, and **P&L**.
4. **Offline-First Room v3 Queue & 10 Innovation Engines**:
   - Room SQLite v3 (`PosDatabase`, `MIGRATION_2_3`) offline queueing with idempotency keys (`offline_sale_queue`, `outbox_events`, `simulation_scenarios`) + in-app **Notifications Center**.
   - 10 domain & AI engines: Business Intelligence, Digital Twin, Profit Protection, Business DNA & Manufacturing BOM, Voice Commerce (Swahili/English), Commerce Identity QR & Warranties, Autonomous Replenishment, Command Center Chat (`@PosBot`), Business Health Score, and Marketplace Integration Catalog.
5. **14-Role Enterprise RBAC**:
   - 14 roles mapped to 19 granular permissions across UI (`RbacModels.kt`) and Cloud Firestore rules (`firestore.rules`).

---

## Hybrid Cloud & Self-Hosted Infrastructure Templates (`/infra`)

This repository also ships deployment blueprints for pairing Universal POS with a self-hosted or GCP Cloud Run + PostgreSQL companion stack:
- `/infra/postgres/001_initial_schema.sql` & `/infra/postgres/002_intelligence_and_engines.sql`: Multi-tenant PostgreSQL 16 schemas with minor-unit `BIGINT` money columns, double-entry `CHECK` constraints, outbox events, and PostgreSQL Row-Level Security (`tenant_isolation_*`).
- `/infra/docker-compose.yml` & `/infra/Dockerfile.api`: Docker stack for PostgreSQL 16, Redis 7, and companion sync API container.
- `/infra/openapi.yaml`: OpenAPI 3.0 contract for companion REST & outbox sync endpoints.
- `/infra/scripts/cloudrun-deploy.sh` & `/infra/scripts/backup-postgres.sh`: Cloud Run rollout and compressed backup scripts.

### Explicitly Unconfigured External Gateways (`NOT CONFIGURED`)
Live third-party merchant credentials are **not** bundled and real payments are **never** simulated:
- **Tanzania Mobile Money APIs** (M-Pesa Vodacom, Airtel Money, Mixx by Yas, HaloPesa, **AzamPesa**) & **Bank/Card Gateways**: `PaymentGatewayRegistry` exposes explicit `PaymentTransactionStatus` (`PENDING`, `PROCESSING`, `SUCCESS`, `FAILED`, `CANCELLED`, `REVERSED`) and marks non-cash records as `PENDING_VERIFICATION` or `RECONCILIATION_REQUIRED` with `gatewayConfigured = false` until live merchant API credentials and TLS webhooks are connected.
- **TRA EFD / VFD Fiscal Signing**: Receipts include TIN/VRN/VAT breakdowns and non-PII QR digests; live TRA fiscal signing requires official TRA VFD certificates on a companion server.
- **Docker / PostgreSQL / Cloud Run Companion API**: Provided as blueprints under `/infra`; the Android client communicates directly with Firebase Auth, Cloud Firestore, and local Room SQLite.

---

## Building & Installing the Android APK

### Local build
The repository currently does not include the Gradle Wrapper scripts/JAR. Install **Gradle 9.3.1** and JDK 17, then run:

```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
sha256sum app/build/outputs/apk/debug/app-debug.apk
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk` (Android 8.0+ / API 26+).

### Automated GitHub Actions CI/CD
Workflow: [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml)

- Runs all `:app:testDebugUnitTest` unit/Robolectric tests.
- Builds the debug APK on pushes, pull requests and manual workflow runs.
- Calculates and uploads the APK SHA-256 checksum.
- Builds and uploads a signed release APK when all three repository Actions secrets are configured:
  - `KEYSTORE_BASE64`: Base64-encoded Java keystore containing the alias `upload`.
  - `STORE_PASSWORD`: keystore password.
  - `KEY_PASSWORD`: upload-key password.
- Publishes `app-release.apk` and its checksum to GitHub Releases when a `v*` tag is pushed and signing secrets are configured.

**Important:** Release signing in `app/build.gradle.kts` currently uses the alias `upload`. Keep the keystore and passwords private; never commit them to the repository. Without signing secrets, CI still builds and uploads the installable debug APK, but it does not publish a release APK.

### Downloading the APK
- **Debug build:** open the successful GitHub Actions run and download the `universal-pos-debug-apk` artifact.
- **Signed release:** open the GitHub Release for the version tag and download `app-release.apk`.

### Install on Android
Transfer the APK to an Android 8.0+ device and allow installation from the selected file manager/browser if Android prompts. With ADB:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## Project Structure
- `app/src/main/java/com/example/domain/` — `AppBrand`, models, RBAC matrix, `PosCalculator`, `AccountingEngine`, `PaymentGatewayRegistry`, 10 engines
- `app/src/main/java/com/example/data/` — Room entities/DAOs (`PosDatabase`), `AndroidKeystoreVault` + `PosPreferencesStore`, `PosRepository`, `EngineRepository`
- `app/src/main/java/com/example/ui/` — Splash, Auth, `PosViewModel`, M3 themes, `PosScaffold`, `ThermalPrinterManager`, `BarcodeScannerDialog`, `ReceiptAndExportHelper`, all POS & About screens
- `.github/workflows/android-release.yml` — Automated Android build, test, checksum & APK release workflow
- `firestore.rules`, `firebase-blueprint.json`, `firestore.test.js` — Security rules, schema contract, and emulator rule test suite
- `infra/` — PostgreSQL RLS schema, Docker Compose, OpenAPI 3.0 spec, and Cloud Run/backup scripts
- `docs/` — Architecture, Audit, Release Notes, and Acceptance/Deployment guides

---

**Developed by Altavox Tech** · [https://altavox.space](https://altavox.space)
