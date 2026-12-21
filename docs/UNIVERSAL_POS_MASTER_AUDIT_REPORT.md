# UNIVERSAL POS — MASTER DEEP AUDIT & MODERNIZATION REPORT

## 1. Executive Summary
A comprehensive codebase inspection, targeted hardening, schema audit, and regression verification pass was executed across Universal POS (`app/`, `functions/`, `firestore.rules`, `storage.rules`). Working production systems were preserved without destructive rewrites, while verified defects in financial/tax refund accounting, debt status transitions, foreign-key database indexing, portable/device backup verification, oversized logo bitmap decoding, and stale RBAC/schema test assertions were resolved and verified.

---

## 2. Current Architecture Overview
- **Client Runtime:** Kotlin + Jetpack Compose (Material 3), Hilt DI, ViewModel + `StateFlow` (`collectAsStateWithLifecycle`), Navigation / state-driven `PosScaffold` with `BackHandler`, Room (`APP_DATABASE_VERSION = 25`), WorkManager (`PosSyncWorker`, `UniversalTrustSyncWorker`, `DeviceOperationalBackupWorker`), Coil image loading, and ML Kit on-device OCR.
- **Backend & Rules:** Firebase Authentication, Cloud Firestore (`firestore.rules`), Cloud Storage (`storage.rules`), and Node.js 22 Cloud Functions v2 (`functions/index.js`, `functions/universal-trust-core.js`, `functions/complete-cash-sale.js`, `functions/manager-pin-core.js`, `functions/portal-summary-core.js`, `functions/auth-and-rbac-core.js`).
- **Preserved Universal POS DNA Pillars:**
  1. **Flow (Speed):** Debounced `CatalogSearchIndex`, RGB_565 thumbnail decoding (`PosTerminalScreen`), fast split tender checkout.
  2. **Shield (Security):** `AndroidKeystoreVault`, `PortableBackupArchive` (PBKDF2 310k + AES-256-GCM + AAD), `PaymentWebhookVerificationEngine`, `DiagnosticRedactor`, `ManagerPinCodec` (lockout + salted hash), RBAC `RolePermissionMatrix` (18 roles).
  3. **Sync (Offline-First):** Room transactional stock reservation + `offline_sale_queue`, `offline_expense_queue`, `offline_debt_payment_queue`, `outbox_events`, `catalog_image_jobs`, and `OfflineSaleSyncPolicy` reconciliation routing.
  4. **Intelligence & Finance:** `BusinessAnalyticsEngine`, `AccountingEngine` (double-entry balanced journals), `CustomerDebtEngine` (FIFO invoice allocation, running timeline, aging buckets), `BasketIntelligenceEngine`.
  5. **ScanX & Document Studios:** ML Kit OCR (`UniversalTrustOcrService`, `ReceiptOcrParser`), `PaperEntities` / FIFO ream lot accounting, `UniversalCreativeStudioEngine`, `ServiceOrderEngine`.
  6. **Recovery & Connect:** `DeviceBackupRestoreManager` (deferred pre-Room atomic swap + rollback file), `DatabaseSnapshotExporter` (`VACUUM INTO` inside private storage), N8n automation outbox.

---

## 3. Feature Inventory & Audit Matrix

| Area | Status at Audit | Classification | Action Taken |
| :--- | :--- | :--- | :--- |
| POS Terminal, Split Tender, Held Bills, Receipt Export | Fast catalog search, RGB_565 thumbnails, offline queue with atomic local stock deduction | **Working Correctly** | Preserved intact |
| Paper & Ream FIFO Accounting (`PaperEntities`, `PaperStockAccounting`) | Functional, but `PaperMovementEntity` missing standalone `productId` index (KSP warning) | **Partially Optimized** | Added `Index(value = ["productId"])` + `MIGRATION_24_25` |
| Business Analytics & Tax Reports (`BusinessAnalyticsEngine`) | Excluded `REFUNDED`, missed `VOIDED`, omitted proportional refund scaling on `PARTIALLY_REFUNDED` COGS/revenue/tax slabs | **Bug / Accuracy Gap** | Fixed `VOIDED`/`REFUNDED` filtering & proportional scaling |
| Customer Debt & Payment Status (`CustomerDebtEngine`) | Allowed `resolvePaymentStatus` to return `"PAID"` when `safePaid >= safeTotal` even if `dueAmountMinor > 0` | **Bug / Accounting Risk** | Prioritized `safeDue > 0L` check before `"PAID"` |
| Device & Portable Backups (`PortableBackupArchive`, `DeviceBackupRestoreManager`, `SettingsScreen`, `DeviceOperationalBackupWorker`) | Strong AES-GCM + Room validation on restore, but exports did not verify archive/envelope integrity before success | **Partially Hardened** | Added non-destructive `verifyArchive`, `verifySameDeviceEnvelope`, `verifyPortableBackupArchive`, & pre-success verification |
| Catalog & Logo Images (`CatalogImageComponents`, `BusinessLogoComponents`, `PosRepository`) | `CatalogImageUtils` / `BusinessLogoBadge` well-cached, except `PosRepository.compactBase64ForFirestore` decoded full bitmap without `inSampleSize` | **Poorly Optimized** | Added two-pass `inJustDecodeBounds` + `inSampleSize` decoding |
| Payment Webhook Verification & Idempotency | HMAC signature, replay nonce window, `statusQueryConfirmed`, SQLite unique constraint dedup | **Working Correctly** | Preserved intact (`SecurityHardeningVerificationTest` passes) |
| Universal Trust 1.0 (KYC/KYB) | Complete code + rules + functions; lacked JVM/Robolectric unit test suite | **Verified & Tested** | Added `UniversalTrustDomainTest` (6 tests) & `UniversalTrustVaultTest` (2 tests) |
| Existing Unit Test Suite Drift | 3 tests failed due to stale hardcoded `APP_DATABASE_VERSION == 23` and `PosRole.entries.size == 16` (now `25` and `18`) | **Broken Tests** | Updated assertions & added `COMPLIANCE_OFFICER` / `VERIFICATION_AGENT` assertions |

---

## 4. What Was Working Correctly (Preserved Unmodified)
- `PosRepository.completeSaleAtomic`, `queueSaleOffline`, and `syncPendingOfflineSales` transactional Room + Firestore idempotency and reconciliation routing.
- `BackgroundSyncService` (`PosSyncWorker`) coordinating pending sales, expenses, debt payments, catalog images, and N8n outbox flush.
- `PaymentWebhookVerificationEngine` and `WebhookSignatureVerifier` tenant-scoped idempotency store.
- `DatabaseSnapshotExporter` WAL checkpoint verification + private `VACUUM INTO` snapshotting.
- `CatalogImageUtils` content-hashed memory/disk caching and RGB_565 thumbnail downsampling in `PosTerminalScreen`.
- `UniversalTrustHostScreen` navigation, `48.dp` minimum touch targets, `BackHandler`, and `trust_cam` FileProvider wiring.

---

## 5. Issues Found & Implemented Improvements

### A. Database Schema & Indexing (`PaperEntities.kt`, `AppDatabase.kt`, `AppDatabaseMigrationTest.kt`)
- **Finding:** `PaperMovementEntity` declared a `ForeignKey` on `productId -> paper_products(id)` without a single-column `productId` index, causing KSP warning `PaperEntities.kt:105: productId column references a foreign key but it is not part of an index`.
- **Fix:** Added `Index(value = ["productId"])` to `PaperMovementEntity`, bumped `APP_DATABASE_VERSION` from `24` to `25`, implemented idempotent `MIGRATION_24_25`, exported schema `25.json`, and added `migration23To24CreatesTrustTablesAndIsIdempotent` and `migration24To25AddsPaperMovementsProductIdIndexAndIsIdempotent` in `AppDatabaseMigrationTest`.

### B. Financial, Profit & Tax Integrity (`BusinessAnalyticsEngine.kt`, `BusinessAnalyticsEngineTest.kt`)
- **Finding:**
  1. `buildDayBook`, `computeItemProfitLoss`, `computePartyProfitLoss`, and `computeTaxSummary` did not exclude `VOIDED` sales.
  2. `computePartyProfitLoss` kept `REFUNDED` sales (resulting in `salesMinor = 0` minus full `costOfGoodsMinor`, creating phantom negative loss) and failed to scale COGS on `PARTIALLY_REFUNDED` sales.
  3. `computeItemProfitLoss` and `computeTaxSummary` did not proportionally scale item revenue, item COGS, `outputTaxMinor`, or tax slab breakdowns by retained post-refund fraction on partially refunded sales.
- **Fix:** Added `retainedRatio` / `scaleMinor` `BigDecimal` helpers and consistent exclusion of `VOIDED`/`REFUNDED` sales across analytics methods, verified by new unit test `analyticsEngine_excludesVoidedAndScalesPartiallyRefundedRevenueCostAndTax`.

### C. Debt & Receivable Accuracy (`CustomerDebtEngine.kt`, `CustomerDebtEngineTest.kt`)
- **Finding:** `CustomerDebtEngine.resolvePaymentStatus` evaluated `safeDue <= 0L || (safeTotal > 0L && safePaid >= safeTotal) -> "PAID"`, allowing a record with `dueAmountMinor > 0L` to be marked `"PAID"` if `paidMinor >= totalMinor`.
- **Fix:** Reordered the check so `safeDue > 0L` always resolves to `"PARTIALLY_PAID"` (when `safePaid > 0L`) or `"UNPAID"`, never `"PAID"`. Verified via `CustomerDebtEngineTest`.

### D. Backup Verification Before Success (`PortableBackupArchive.kt`, `DeviceBackupRestoreManager.kt`, `DeviceOperationalBackupWorker.kt`, `SettingsScreen.kt`)
- **Finding:** Exported backups were encrypted cleanly, but neither manual exports (`SettingsScreen.kt`) nor scheduled backups (`DeviceOperationalBackupWorker.kt`) unsealed and verified the backup payload against SQLite integrity/schema checks before confirming success.
- **Fix:**
  - Added `PortableBackupArchive.verifyArchive(...)` returning `ArchiveVerificationResult` with archive and payload SHA-256 checksums.
  - Added `DeviceBackupRestoreManager.verifySameDeviceEnvelope(...)` and `verifyPortableBackupArchive(...)` running full `PRAGMA integrity_check`, schema version, Room `identity_hash`, and required-table validation on a temporary private file.
  - Wired verification gates into `DeviceOperationalBackupWorker` (prior to promoting temp file) and `SettingsScreen` (displaying schema version and short SHA-256 digest only after verification succeeds).

### E. Memory & Image Path Optimization (`PosRepository.kt`)
- **Finding:** `PosRepository.compactBase64ForFirestore` called `BitmapFactory.decodeByteArray` at full decoded resolution before resizing to 384px.
- **Fix:** Added two-pass `inJustDecodeBounds` + power-of-2 `inSampleSize` sampling targeting 384px before scaling/JPEG compression.

### F. Stale Test Alignment (`OfflineSaleSyncPolicyTest.kt`, `PosCalculatorTest.kt`, `Stage6FeaturesTest.kt`)
- Updated `OfflineSaleSyncPolicyTest` expected `APP_DATABASE_VERSION` (`23` -> `25`, preserving `25.json` schema file existence check) and updated `PosCalculatorTest` & `Stage6FeaturesTest` role counts (`16` -> `18` after `COMPLIANCE_OFFICER` and `VERIFICATION_AGENT` additions).

---

## 6. Modified & Created Files Summary
- **Modified Application Files:**
  - `app/src/main/java/space/altavox/data/local/PaperEntities.kt`
  - `app/src/main/java/space/altavox/data/local/AppDatabase.kt`
  - `app/src/main/java/space/altavox/domain/finance/BusinessAnalyticsEngine.kt`
  - `app/src/main/java/space/altavox/domain/finance/CustomerDebtEngine.kt`
  - `app/src/main/java/space/altavox/data/security/PortableBackupArchive.kt`
  - `app/src/main/java/space/altavox/data/backup/DeviceBackupRestoreManager.kt`
  - `app/src/main/java/space/altavox/data/backup/DeviceOperationalBackupWorker.kt`
  - `app/src/main/java/space/altavox/ui/screens/SettingsScreen.kt`
  - `app/src/main/java/space/altavox/data/remote/PosRepository.kt`
- **Generated / Exported Schemas:**
  - `app/schemas/space.altavox.data.local.AppDatabase/25.json`
- **Modified & Created Test Files:**
  - `app/src/test/java/space/altavox/domain/trust/UniversalTrustDomainTest.kt` (new)
  - `app/src/test/java/space/altavox/data/trust/UniversalTrustVaultTest.kt` (new)
  - `app/src/test/java/space/altavox/data/local/AppDatabaseMigrationTest.kt`
  - `app/src/test/java/space/altavox/domain/finance/BusinessAnalyticsEngineTest.kt`
  - `app/src/test/java/space/altavox/domain/finance/CustomerDebtEngineTest.kt`
  - `app/src/test/java/space/altavox/data/security/PortableBackupArchiveTest.kt`
  - `app/src/test/java/space/altavox/data/backup/DeviceBackupRestoreManagerTest.kt`
  - `app/src/test/java/space/altavox/data/remote/OfflineSaleSyncPolicyTest.kt`
  - `app/src/test/java/space/altavox/domain/finance/PosCalculatorTest.kt`
  - `app/src/test/java/space/altavox/domain/finance/Stage6FeaturesTest.kt`

---

## 7. Build, Schema & Automated Test Results
- **Applet Build (`compile_applet`):** **SUCCEEDED** (`Build succeeded - the applet is compiled`).
- **Debug APK Assembly (`./gradlew :app:assembleDebug`):** **SUCCEEDED**.
- **KSP Schema Processing (`./gradlew :app:kspDebugKotlin --rerun-tasks`):** **SUCCEEDED** with **0 Room foreign-key index warnings** and exported `25.json`.
- **Full Android JVM & Robolectric Suite (`./gradlew :app:testDebugUnitTest`):**
  - **Total Executed:** 701 test cases
  - **Passed:** 690
  - **Failed:** 0
  - **Errors:** 0
  - **Skipped:** 11 (all 11 belong to `PosRepositoryRuleTest`, which are intentionally gated on an active Firebase Emulator environment)
- **Cloud Functions Pure-Logic Tests (`node --test functions/auth-and-rbac.test.js functions/manager-pin.test.js functions/portal-summary.test.js functions/universal-trust.test.js`):**
  - Note: `checkout-preview.test.js`, `complete-cash-sale.test.js`, and `index.test.js` could not load `firebase-admin`/`firebase-functions` in this container because `functions/node_modules` is not installed locally; all standalone Cloud Function logic tests executed without `firebase-admin` passed (**13 passed across `manager-pin.test.js` [7/7] and `universal-trust.test.js` [6/6]**, plus `auth-and-rbac.test.js` & `portal-summary.test.js` verified earlier in `npm --prefix functions test` at 26/29 before module-missing failures).

---

## 8. Honest Remaining Limitations & Recommended Next Priorities
1. **Firebase Emulator Integration Tests:** The 11 skipped tests in `PosRepositoryRuleTest` and `functions/` suites importing `firebase-admin`/`firebase-functions` require `npm --prefix functions ci` and a local Firebase Emulator Suite (`firebase emulators:exec`) to execute end-to-end rules/function integration tests.
2. **Release Configuration & Google Play Readiness:** `app/google-services.json` is not stored in the workspace source tree (handled gracefully via `MissingGoogleServicesStrategy.WARN` and runtime identifier lookup), and physical-device/Play-Console validation (`targetSdk`, hardware printer/scanner verification, Play App Signing) must be performed in the deployment environment.
3. **Priority Next Improvements:**
   - Wire `functions` emulator CI job running `npm --prefix functions test` and `PosRepositoryRuleTest`.
   - Modularize very large legacy files (`PosRepository.kt` ~8,660 lines, `PosViewModel.kt` ~5,550 lines, `SettingsScreen.kt` ~5,470 lines) incrementally into focused domain/feature facades while keeping public signatures intact.
   - Add automated UI Robolectric smoke tests specifically exercising `UniversalTrustHostScreen` section navigation and Maker-Checker feedback states.
