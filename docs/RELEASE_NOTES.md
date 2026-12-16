# Universal POS — Release Notes

**Developed by Altavox Tech** · [https://altavox.space](https://altavox.space)  
**Package / Application ID:** `space.altavox.universalpos`  
**Minimum Android SDK:** API 26 (Android 8.0) · **Target SDK:** API 36

---

## v1.2.0 (Build 3) — 2026-12-16

1. **Offline Sale Cash-Session Linkage (Room v23)**
   - Added `cashSessionId` to `offline_sale_queue` via idempotent `MIGRATION_22_23` (preserving all existing queued rows) and exported Room schema snapshot `23.json`.
   - Offline sales now retain their originating shift session ID and append `origSession=<id>` to sync notes, linking back only when that shift is still open (closed shifts are never silently mutated).
2. **Bounded Offline Receipt Sequencing & Firestore Index**
   - Replaced the unbounded `businesses/{id}/sales` full-collection scan in `syncPendingOfflineSales` with a bounded `memberUids` + `receiptNumber` range query capped at 25 documents (`OfflineSaleReceiptSequencer`) backed by a composite index in `firestore.indexes.json`.
   - Added graceful `FAILED_PRECONDITION` fallback using `DocumentSequenceDao` so offline replay never falls back to scanning the full collection while the index deploys.
3. **Durable Automation & Payment Configuration**
   - Added atomic `AutomationConfigStore` (`n8n_config_<orgId>.json`, `fsync` + atomic rename) so non-secret n8n connection settings, payment provider configs, and onboarded country profiles survive app restarts and cold-start `PosSyncWorker` runs.
   - API keys and webhook secrets remain exclusively inside encrypted `AndroidKeystoreVault` `n8n_vault_<orgId>.enc` files, and both config and vault files are wiped during local account deletion.
   - Serialized `LocalEventBus.publish` duplicate-correlation checks and inserts with `outboxPublishMutex` to close concurrent publish races.
4. **Encrypted Staged Device Restores**
   - Upgraded `pending-device-restore.pkg` to format v2 using streaming AES-256-GCM envelope encryption (per-package 256-bit DEK wrapped via `AndroidKeystoreVault`, `ownerScope` as GCM AAD, and SHA-256 verification) while keeping legacy v1 packages readable during upgrade.
5. **Release Pipeline & Database ID Hygiene**
   - Bumped default `versionCode` to `3` and `versionName` to `1.2.0` (aligned in `app/build.gradle.kts` and `.github/workflows/android-release.yml`).
   - Added unsigned `:app:compileReleaseKotlin` verification when release signing secrets are absent, and temporary `functions/.env` injection (with `EXIT`-trap cleanup) for `FIRESTORE_DATABASE_ID` during Firebase deploy.
   - Updated `.github/workflows/quality.yml` to execute `flutter test test tests`, and aligned stale fallback database IDs in `functions/scripts/migrate-manager-pin.js` and `FirestoreEmulatorTestBase.kt`.
6. **Modernized Daily Workflow & FinTech UX**
   - **Dashboard:** Upgraded the hero card to the deep-emerald and navy brand gradient with a localized time-of-day greeting, Today's Revenue spotlight, one-tap privacy hide/show balance toggle, translucent hero sync pill, pull-to-refresh, and clickable KPI cards that jump straight to matching reports, transactions, expenses, or inventory.
   - **POS Register & Checkout:** Added a horizontal category pill strip with live counts, an **In stock** quick filter, a **Grid / List** catalog view toggle, live emerald in-cart quantity badges (`×N`) with active card borders, one-tap search clear, animated segmented Catalog/Cart switcher, slide-in high-contrast sticky Pay bar, one-tap preset discount chips (`5%`–`20%`, lock-badged when exceeding role cap), dynamic rounded-up quick cash tender suggestions (`QuickCashTenderCalculator`), tactile haptic feedback, and full Swahili localization.
   - **Home Transactions & Navigation:** Added date-window quick filters (`All time` / `Today` / `7D` / `30D`) that dynamically scope summary metrics and chip counts, a 4th accent-styled **Net cash** metric card, pull-to-refresh, search clear button, `SecondaryTabRow`, full Swahili payment/metric labels, live cart-count badge on the POS tab, and smooth `AnimatedContent` crossfade transitions between destinations.

---

## Highlights in v1.1.0 (Build 2) — P0 Hardening
- Restricted `firebase-appcheck-debug` to `debugImplementation` with split debug/release stubs, enabled Room schema export (`22.json`), serialized `syncPendingOfflineSales` and removed the hardcoded `managerPinOverrideAuthorized = true` override, eagerly bound persistent payment callback deduplication, capped inline Base64 catalog images, and hardened CI release publishing (`--prerelease --latest=false` for debug APKs, guarded `npm ci`/`npm audit`, SDK `apksigner` lookup).

---

## Highlights in v1.0.0

1. **Altavox Tech Identity & Full Attribution**
   - Branded launch Splash Screen, Auth Screen footer, Settings, dedicated **About & App Info** screen, 58mm/80mm thermal receipts, A4 HTML & PDF tax invoices, PDF reports, and CSV exports displaying `"Developed by Altavox Tech"` and clickable `https://altavox.space`.
2. **Native Hardware & Security**
   - **CameraX + ML Kit Barcode Scanning** (`CAMERA` runtime permission + manual/USB keyboard-wedge entry fallback).
   - **Bluetooth SPP & USB ESC/POS Thermal Printing** with runtime `BLUETOOTH_CONNECT` permission handling on Android 12+.
   - **Android Keystore AES-256-GCM** encrypted backup sealing with SHA-256 integrity checks and **DataStore** persistent preferences.
3. **Tanzania Multi-Rail Payments (Including AzamPesa)**
   - Supports Cash, Bank Transfer, Card, M-Pesa, Airtel Money, Mixx by Yas, HaloPesa, and **AzamPesa** with explicit `PaymentTransactionStatus` states (`PENDING`, `PROCESSING`, `SUCCESS`, `FAILED`, `CANCELLED`, `REVERSED`) enforced in Kotlin and Cloud Firestore rules.
4. **Multi-Tenant POS, Double-Entry Accounting, Offline Room v5 & 10 Engines**
   - 14-role RBAC (19 permissions), 15 configurable business profiles, atomic Firestore transactions, deterministic `BigDecimal` tax/discount/FX/fiscal engines (`PosCalculator`, `CurrencyExchangeEngine`, `TraFiscalEngine`), Room v5 (`AppDatabase`) offline queue + `LocalEventBus` outbox with interactive retry/dismiss controls, OkHttp `N8nClientManager` automation center, and 10 intelligence/operations engines powered by grounded Firebase AI Logic (`AppCheck`-protected).
5. **Reproducible Android Release & CI/CD Pipeline**
   - ProGuard/R8 release shrink rules (`app/proguard-rules.pro`), `build_release.sh`, and automated GitHub Actions release signing, SHA-256 checksum generation, artifact upload, and tag publishing configured in `.github/workflows/android-release.yml`.
