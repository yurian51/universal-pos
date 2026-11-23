# Universal POS — Enterprise Commerce, Retail & Business Operating Platform (v1.0.0)

**Developed by Altavox Tech**  
Website: [https://altavox.space](https://altavox.space)

**Universal POS** (`space.altavox.universalpos`) is a multi-tenant, offline-first Android Point of Sale and Business Operating Platform engineered with **Kotlin + Jetpack Compose (Material 3)**, **Hilt DI**, **Room SQLite v10 (`AppDatabase`)**, **WorkManager**, **Android Keystore AES-256-GCM**, **DataStore**, **CameraX + ML Kit Barcode Scanning**, **Bluetooth SPP / USB ESC-POS Thermal Printing**, **OkHttp n8n Automation**, and **Firebase Authentication + Cloud Firestore + Firebase AI Logic**, configured initially for **Tanzania & East Africa** (`TZS`, 18% VAT, Swahili `sw` + English `en`, and Tanzania Mobile Money rails).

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
1. **Authentication, Security & Account Lifecycle**:
   - Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) -> Firebase Authentication, paired with `AppCheckInit`.
   - Hardware-backed **Android Keystore (`AndroidKeyStore`) AES-256-GCM** encryption (`AndroidKeystoreVault`) with SHA-256 encrypted backup envelopes (`sealBackupEnvelope` / `unsealBackupEnvelope`) and **DataStore** preferences (`PosPreferencesStore`).
   - Multi-tenant workspace bootstrap (`businesses`, `branches`, `warehouses`, `members`, `accounts`, `audit_logs`) with Fail-Closed Firestore Security Rules (`firestore.rules`) and a re-authenticated **Delete Account** flow cascading across Firestore and local Room tables.
2. **POS Terminal, Barcode Scanning & Customized Printing**:
   - **CameraX + ML Kit Barcode Scanning** (`BarcodeScannerDialog`) with runtime `CAMERA` permission flow + manual/USB-wedge fallback.
   - Retail vs. wholesale tier pricing, line & cart discounts, split & partial payments, parked carts, **Quotations & Convert-to-Sale**, atomic **Refunds & Exchanges**.
   - **Bluetooth SPP & USB Host ESC/POS Thermal Printing** (`ThermalPrinterManager`), **58mm/80mm Thermal & A4 Tax Invoice HTML/Print**, and native **A4 PDF Invoice export** (`writeInvoicePdfToUri`) with custom business logos (bounded sizing) and configurable QR code sizing (`SMALL`/`MEDIUM`/`LARGE`), all carrying `"Developed by Altavox Tech"` and `https://altavox.space`.
   - **Configurable Industry Profiles** (16 business verticals including Supermarkets, Retail, Restaurants, Hotels, Pharmacies, Hardware, Wholesale, Fashion, Electronics, Beauty Salons, Services, Stationery & Business Services, E-Commerce, Distributors, Mini-Markets, and Multi-Branch Enterprises).
3. **Deterministic Double-Entry Accounting, FX & Fiscal Engines**:
   - All money, tax-inclusive/exclusive VAT, discount, refund VAT reversal, and multi-currency conversions (`PosCalculator`, `MoneyFormatter`, `AccountingEngine`, `CurrencyExchangeEngine`) execute using **`java.math.BigDecimal`** (`RoundingMode.HALF_UP`).
   - Real-time Chart of Accounts posting balanced immutable `JournalEntry` records enforcing **`TOTAL DEBITS == TOTAL CREDITS`** in both Kotlin (`AccountingEngine`) and `firestore.rules`.
   - Live **Trial Balance**, **Balance Sheet (`Assets = Liabilities + Retained Earnings`)**, Cash Drawer Reconciliation, and **P&L**.
   - Country fiscalization readiness (`TraFiscalEngine`) supporting Tanzania TRA VFD, Kenya KRA eTIMS, Uganda URA eFRIS, and International VAT with deterministic SHA-256 digests and honest `NOT_CONFIGURED` / `PENDING_SUBMISSION` status gating.
4. **Offline-First Room v10, n8n Automation Outbox & 10 Innovation Engines**:
   - Room SQLite v10 (`AppDatabase`, `MIGRATION_2_3`..`MIGRATION_9_10`, `ProductDao`, `EventDao`, `BillableServiceDao`) offline queueing with idempotency keys (`offline_sale_queue`, `outbox_events`, `local_events`, `simulation_scenarios`), WorkManager `BackgroundSyncService`, and interactive **Retry** / **Acknowledge & Clear** recovery controls inside `SyncAndOutboxDialog`.
   - Secure OkHttp **`N8nClientManager`** + transactional **`LocalEventBus`** + **Automation Center** (22 workflow templates, JSON import/export, webhook & credential management).
   - 10 domain & AI engines: Business Intelligence (with grounded **AI Daily Brief**), Digital Twin, Profit Protection, Business DNA & Manufacturing BOM, Voice Commerce (Swahili/English), Commerce Identity QR & Warranties, Autonomous Replenishment, Command Center Chat (grounded `@PosBot` via `AiOrchestrator` with deterministic fallback), Business Health Score, and Marketplace Integration Catalog.
5. **14-Role Enterprise RBAC**:
   - 14 roles mapped to 19 granular permissions across UI (`RbacModels.kt`) and Cloud Firestore rules (`firestore.rules`).

---

## Hybrid Cloud & Self-Hosted Infrastructure Templates (`/infra`)

This repository also ships deployment blueprints for pairing Universal POS with a self-hosted or GCP Cloud Run + PostgreSQL companion stack:
- `/infra/postgres/001_initial_schema.sql`, `/infra/postgres/002_intelligence_and_engines.sql` & `/infra/postgres/003_business_suite_expansion.sql`: Multi-tenant PostgreSQL 16 schemas with minor-unit `BIGINT` money columns, `AZAMPESA` payment enum parity, double-entry `CHECK` constraints, outbox events, receipt branding columns, `tra_fiscal_receipts`, and PostgreSQL Row-Level Security (`tenant_isolation_*`).
- `/infra/docker-compose.yml` & `/infra/Dockerfile.api`: Docker stack for PostgreSQL 16, Redis 7, and companion sync API container.
- `/infra/openapi.yaml`: OpenAPI 3.0 contract for companion REST & outbox sync endpoints.
- `/infra/scripts/cloudrun-deploy.sh` & `/infra/scripts/backup-postgres.sh`: Cloud Run rollout and compressed backup scripts.

### Explicitly Unconfigured External Gateways (`NOT CONFIGURED`)
Live third-party merchant credentials are **not** bundled and real payments or fiscal stamps are **never** simulated:
- **Tanzania Mobile Money APIs** (M-Pesa Vodacom, Airtel Money, Mixx by Yas, HaloPesa, **AzamPesa**) & **Bank/Card Gateways**: `PaymentGatewayRegistry` respects tenant `configuredProviders` configuration and marks unverified non-cash records as `PENDING_VERIFICATION` / `PROCESSING` with `gatewayConfigured = false` until live merchant API credentials and TLS webhooks are connected.
- **TRA EFD / VFD, KRA eTIMS & URA eFRIS Fiscal Signing**: `TraFiscalEngine` generates itemized tax breakdowns and SHA-256 verification digests, returning `NOT_CONFIGURED` or `PENDING_SUBMISSION` until an official fiscal signing server issues a verification code (`FISCALIZED` is never fabricated locally).
- **Docker / PostgreSQL / Cloud Run Companion API**: Provided as blueprints under `/infra`; the Android client communicates directly with Firebase Auth, Cloud Firestore, n8n (when configured by the tenant), and local Room SQLite.

---

## Building & Testing the Android App

### Local build & tests
Install **Gradle 9.3.1** and JDK 17 (or run `./build_release.sh` where Gradle Wrapper or release keystore is configured):

```bash
# Run all 74 non-emulator unit & Robolectric tests (PosRepositoryRuleTest requires Firebase Emulators on 127.0.0.1:8085/9099)
gradle :app:testDebugUnitTest --tests "com.example.ExampleUnitTest" --tests "com.example.ExampleRobolectricTest" --tests "com.example.automation.*" --tests "com.example.data.local.*" --tests "com.example.di.*" --tests "com.example.domain.*" --tests "com.example.nativebridge.*" --tests "com.example.platform.*" --tests "com.example.ui.*"

# Build debug APK
gradle :app:assembleDebug
sha256sum app/build/outputs/apk/debug/app-debug.apk
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk` (Android 8.0+ / API 26+).

### Automated GitHub Actions CI/CD
Workflow: [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml)

- Runs unit/Robolectric tests, builds the debug APK, and computes APK SHA-256 checksums.
- Builds and signs `app-release.apk` and `app-release.aab` when repository Actions signing secrets (`KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`) are configured.
- Publishes release artifacts and checksums to GitHub Releases on `v*` tags when signing secrets are present.

**Important:** Release signing in `app/build.gradle.kts` uses the alias `upload`. Keep the keystore and passwords private; never commit them to the repository.

---

## Project Structure
- `app/src/main/java/com/example/domain/` — `AppBrand`, models, RBAC matrix, `PosCalculator`, `MoneyFormatter`, `AccountingEngine`, `CurrencyExchangeEngine`, `TraFiscalEngine`, `PaymentGatewayRegistry`, `AiOrchestrator`, and 10 engines
- `app/src/main/java/com/example/data/` — Room v10 `AppDatabase` (`ProductDao`, `EventDao`, `BillableServiceDao`, `ProductRepository`, `BackgroundSyncService`), `AndroidKeystoreVault` + `PosPreferencesStore`, `PosRepository`, `EngineRepository`
- `app/src/main/java/com/example/automation/` — `LocalEventBus`, `N8nClientManager` (OkHttp), n8n models & catalog templates
- `app/src/main/java/com/example/ui/` — Splash, Auth, `PosViewModel`, `EngineViewModelDelegate`, M3 themes, `PosScaffold`, `ThermalPrinterManager`, `BarcodeScannerDialog`, `ReceiptAndExportHelper`, Settings/About/Engine screens
- `.github/workflows/android-release.yml` & `build_release.sh` — CI/CD and release build/checksum scripts
- `firestore.rules`, `firebase-blueprint.json`, `firestore.test.js` — Security rules, schema contract, and emulator rule test suite
- `infra/` — PostgreSQL RLS schema, Docker Compose, OpenAPI 3.0 spec, and Cloud Run/backup scripts
- `docs/` — Architecture, Product Architecture & Delivery Blueprint, Audit, Release Notes, and Acceptance/Deployment guides

---

**Developed by Altavox Tech** · [https://altavox.space](https://altavox.space)


### Latest working utility workflows
- Inventory spreadsheet import now includes a validation preview, accepted/rejected row counts, row-level rejection reasons and explicit confirmation before persistence.
- Settings includes a read-only cross-module Data Verification scan and a Tally XML Journal voucher export with invalid-entry reporting.
- Financial Year Close currently provides pre-close validation only; it does not post closing journals or lock the accounting period.
- Detailed behavior and scope boundaries: [docs/IMPORT_VERIFICATION_AND_TALLY_EXPORT.md](docs/IMPORT_VERIFICATION_AND_TALLY_EXPORT.md).
- Cash Drawer reconciliation now uses overflow-safe integer arithmetic, validates cash movements, previews shortage/overage before close and commits the close plus audit event transactionally.
- Detailed behavior and boundaries: [docs/CASH_DRAWER_RECONCILIATION.md](docs/CASH_DRAWER_RECONCILIATION.md).
- Expense posting now validates and normalizes input, writes the expense and double-entry journal atomically, and appends a cashier-attributed immutable audit event in the same Firestore transaction.
- Detailed behavior and boundaries: [docs/EXPENSE_POSTING_CONTROLS.md](docs/EXPENSE_POSTING_CONTROLS.md).


## Stationery & Business Services

The dedicated `STATIONERY_SERVICES` industry profile is selectable from Business OS settings and is resolved by `BusinessDnaEngine`. When enabled, the inventory product editor offers stationery-oriented categories (notebooks and paper, writing supplies, school supplies, files and folders, office equipment, art and craft, books, printer consumables) and units (piece, pack, box, ream, dozen, set, roll, cartridge).

A dedicated **Stationery & Services** workspace screen is available from the Commerce navigation group. Its billable-service catalogue supports photocopying, printing, scanning, typing, lamination, binding, passport photos, internet/computer use and custom services. Each service stores a billing unit, selling rate and estimated unit cost. Services can be edited or archived, and are scoped to a business with optional branch-specific overrides.

The offline catalogue is persisted in Room `billable_services` through `MIGRATION_8_9` and `MIGRATION_9_10` (AppDatabase v10). Active service names are checked case-insensitively across the branch-visible catalogue; selling rates must be positive. Local changes are queued with `syncStatus=PENDING` and pushed to the business-scoped Firestore `billable_services` collection. The foreground Firestore listeners keep an open catalogue current; a durable `BillableServiceSyncWorker` additionally pulls remote records and drains the local pending queue independently of the screen lifecycle. The worker is scheduled for an immediate run after local saves/archives and a six-hour periodic reconciliation, with a connected-network constraint and exponential retry. Firestore rules enforce tenant ownership and catalogue-management permissions. Archived services remain available in historical records and are synchronized as inactive records. The POS catalogue displays configured services for enabled stationery businesses. A selected service becomes a non-inventory `CartItem` with `inventoryTracked=false`; it contributes revenue, estimated direct cost, VAT calculation and sale totals while bypassing cloud and offline stock reservation/deduction. The Reports workspace includes a Service Revenue & Profit report with quantities sold/refunded, gross revenue, refunds, net revenue, estimated direct cost, gross profit and margin; returned service lines are matched to the originating sale so product refunds are not mixed into service revenue. It also includes a Service Branch Performance report grouped by branch and UTC sale day, showing distinct services, units sold/refunded, gross revenue, service refunds, net revenue, estimated cost and gross profit; refund rows are attributed to the originating sale's branch and day. The inventory-tracking flag is preserved in checkout fingerprints, offline queue payloads, parked carts and sale item maps. Refund processing also avoids stock restoration and COGS restoration for service lines.

Test coverage checks tenant/branch isolation, archive behavior, entity validation, Business DNA profile resolution, service checkout arithmetic and refund COGS behavior.

**Verification boundary:** service catalogue replication is implemented through Firestore listeners plus the WorkManager background reconciliation worker. Migration logic for v8→v9→v10 is present, but a dedicated end-to-end migration test and full service sync/checkout integration run remain outstanding. The Android build and tests must pass before production release.
