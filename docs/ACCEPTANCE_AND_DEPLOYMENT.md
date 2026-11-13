# Universal POS — Acceptance Criteria & Deployment Guide

## 1. Acceptance Criteria Verification Matrix

All checks recorded below reflect **only** commands, unit/Robolectric tests, Firestore emulator rule tests, and RPC deployments actually executed and verified in this repository.

| Enterprise Requirement | Implementation File(s) | Executed Verification Check | Observed Result | Limitations / Unconfigured Integrations |
|---|---|---|---|---|
| **Android Build & Kotlin/Compose Compilation** | `app/build.gradle.kts`, `app/src/main/java/com/example/**` | `compile_applet` | **BUILD SUCCESSFUL** | None |
| **Auth & Direct Firestore Access Hygiene** | `PosRepository.kt`, `MainActivity.kt`, `CredentialManager` Google Sign-In | `grep -rnE "signInAnonymously\|signInWithEmailAndPassword\|Firebase\.firestore\b\|FirebaseFirestore\.getInstance\(\)" app/src/main/` | **0 matches (`CLEAN_AUTH_DB_CHECK`)** | Requires Google Play Services & user Google Sign-In on device/emulator |
| **14-Role Enterprise RBAC & 12 Permissions** | `app/src/main/java/com/example/domain/model/RbacModels.kt`, `SettingsScreen.kt`, `PosViewModel.kt`, `firestore.rules` | `PosCalculatorTest` (`gradle :app:testDebugUnitTest --tests 'com.example.domain.finance.*'`) & `firestore.test.js` Test #11 | **10/10** unit/Robolectric tests PASSED; **11/11** JS rule tests PASSED | Fine-grained UI enforcement uses client RBAC + Firestore `memberUids` / `ownerId` / role checks |
| **Double-Entry Accounting Engine (`DE == CR`, Trial Balance, Balance Sheet, P&L)** | `AccountingEngine.kt`, `FinanceScreen.kt`, `PosRepository.kt`, `firestore.rules` | `PosCalculatorTest` (`accountingEngine_*`, `accountingEngine_rejectsUnbalancedJournal`), `PosRepositoryRuleTest` (`observeJournalEntries` assertions), `firestore.test.js` Test #10 | **10/10** unit/Robolectric PASSED; **3/3** `PosRepositoryRuleTest` PASSED; **11/11** `firestore.test.js` PASSED | Multi-currency FX rates and automated bank feed matching require external bank credentials |
| **Minor-Unit Financial Calculations, VAT & Split/Change Math** | `PosCalculator.kt`, `PosModels.kt`, `PosDialogs.kt` | `PosCalculatorTest` (`gradle :app:testDebugUnitTest --tests 'com.example.domain.finance.*' --tests 'com.example.ExampleRobolectricTest' --tests 'com.example.ExampleUnitTest'`) | **10/10 PASSED** | Configured initially for `TZS` and 18% Tanzania VAT (modifiable per business profile) |
| **Atomic POS Sales, Refunds, Stock Transfers & Multi-Tenant Isolation** | `PosRepository.kt`, `firestore.rules`, `firebase-blueprint.json` | `gradle :app:testDebugUnitTest --tests '*Rule*'` against local Firestore + Auth emulators & `node --test firestore.test.js` | **3/3** `PosRepositoryRuleTest` PASSED; **11/11** `firestore.test.js` PASSED | Requires Firestore network for cloud sync; offline sales queue in Room SQLite (`PosLocalDatabase`) |
| **Configurable Industry Modules (Restaurant Tables/KDS & Pharmacy Rx/FEFO/Quarantine)** | `PosModels.kt`, `PosRepository.kt`, `PosViewModel.kt`, `PosDialogs.kt`, `PosTerminalScreen.kt`, `InventoryScreen.kt`, `SettingsScreen.kt`, `firestore.rules` | `compile_applet` + `firestore.test.js` Test #11 (`tables` subcollection & module flags) + `PosRepositoryRuleTest` | **BUILD SUCCESSFUL**; rules verified on emulator | Module visibility is toggled dynamically via `enableRestaurantModule` and `enablePharmacyModule` |
| **Quotations & Convert-to-Sale + Notifications Center** | `PosTerminalScreen.kt`, `PosScaffold.kt`, `PosViewModel.kt`, `PosRepository.kt`, `firestore.test.js` Test #11 | `compile_applet` + `firestore.test.js` Test #11 (`QUOTATION -> COMPLETED`) | **BUILD SUCCESSFUL**; rules verified on emulator | PDF email dispatch requires external SMTP/notification provider |
| **Thermal (58mm/80mm) & A4 Tax Invoice Formatting** | `PosCalculator.kt` / receipt formatters, `PosDialogs.kt`, `AndroidManifest.xml` | `compile_applet` | **BUILD SUCCESSFUL** | ESC/POS Bluetooth printer pairing and live TRA EFD/VFD fiscal signing are not attached in container |
| **Firestore Security Rules Cloud Deployment** | `firestore.rules`, `firebase.json` | `rpc_action(service_name="fax", method_name="DeployRules", arguments={})` | **Succeeded (`{}`)** | Targets provisioned project `gen-lang-client-0261395089`, DB `ai-studio-android-universa-faa3f273-73f6-4e4b-835b-a5c998f61f48` |
| **Hybrid Companion DB & Cloud Run Templates** | `/infra/postgres/001_initial_schema.sql`, `/infra/docker-compose.yml`, `/infra/Dockerfile.api`, `/infra/openapi.yaml`, `/infra/scripts/*.sh` | Static authoring & SQL/YAML schema alignment with `PosModels` | Authored as deployment blueprints | **Not executed at runtime** (no Docker daemon / PostgreSQL / Cloud Run runtime in Android build container) |

---

## 2. Live Runtime vs. Templates vs. Unconfigured External Integrations

### Running Live in This Android App
- **Authentication**: Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) federated to Firebase Authentication.
- **Cloud Database & Security**: Cloud Firestore named database (`ai-studio-android-universa-faa3f273-73f6-4e4b-835b-a5c998f61f48`) guarded by deployed `firestore.rules`.
- **Offline Storage**: Room SQLite (`PosLocalDatabase`) caching catalog products, parked carts, and queued offline sales with idempotent replay (`idempotencyKey`).
- **Domain Engines**: Minor-unit `PosCalculator`, immutable double-entry `AccountingEngine`, 14-role RBAC matrix, FEFO batch quarantine & Rx enforcement, and dining table/KDS workflow.

### Explicitly `NOT CONFIGURED` External Gateways
The application strictly refuses to simulate fake payment approvals or fake fiscal signatures:
1. **Tanzania Mobile Money Gateways (M-Pesa Vodacom, Airtel Money, Mixx by Yas, HaloPesa)**:
   - `PaymentGatewayRegistry` reports `gatewayConfigured = false`.
   - Non-cash mobile money tenders are recorded honestly as `PENDING_VERIFICATION` / `RECONCILIATION_REQUIRED` and surfaced in the Notifications Center until live merchant API keys and callback webhooks are integrated.
2. **TRA EFD / VFD Fiscal Signing**:
   - Printable 58mm/80mm thermal receipts and A4 invoices include TIN, VRN, VAT breakdown, and itemized totals, while TRA VFD cryptographic fiscal signatures require official TRA VFD credentials on a companion backend.
3. **Self-Hosted PostgreSQL / Redis / Companion API (`/infra`)**:
   - Provided as production-ready SQL DDL (with Row-Level Security & double-entry `CHECK` constraints), Docker Compose, OpenAPI 3.0 spec, and Cloud Run/backup shell scripts for organizations deploying an external sync server.

---

## 3. Deployment Runbook

### A. Firebase Rules & Project Configuration (Already Provisioned & Deployed)
- **Project ID**: `gen-lang-client-0261395089`
- **Named Firestore Database**: `ai-studio-android-universa-faa3f273-73f6-4e4b-835b-a5c998f61f48`
- `firestore.rules` has been deployed via `fax.DeployRules`. If you edit `firestore.rules` locally, re-verify with:
  ```bash
  FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
  gradle :app:testDebugUnitTest --tests '*Rule*'
  ```

### B. Android Release Build (APK / AAB)
1. Configure your release keystore environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) in your CI/CD secrets (do **not** commit keystores or modify `signingConfigs` in `app/build.gradle.kts`).
2. Ensure OAuth SHA-1/SHA-256 fingerprints for your release keystore are registered in Firebase Console for Google Sign-In (`CredentialManager`).
3. Build release artifacts:
   ```bash
   gradle :app:bundleRelease
   gradle :app:assembleRelease
   ```

### C. Optional Self-Hosted / GCP Companion Backend (`/infra`)
1. Copy `/infra/.env.selfhosted.example` to `.env` and populate `POSTGRES_PASSWORD`, `JWT_SECRET`, Mobile Money merchant credentials, and TRA VFD certificates.
2. Start PostgreSQL 16 + Redis 7 locally or on a VPS:
   ```bash
   docker compose -f infra/docker-compose.yml up -d
   ```
   `/infra/postgres/001_initial_schema.sql` automatically initializes multi-tenant tables, double-entry journal `CHECK` constraints, `outbox_events`, and Row-Level Security policies.
3. Schedule encrypted/compressed backups using `/infra/scripts/backup-postgres.sh`, or deploy the companion API service to Google Cloud Run via `/infra/scripts/cloudrun-deploy.sh`.
