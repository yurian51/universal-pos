# Universal POS — Engineering Hardening & v1.2.0 Walkthrough

## Overview

This walkthrough summarizes the **Universal POS v1.2.0 (Build 3)** release improvements completed on 2026-12-16 across the Android app (`:app`), Firestore indexes (`firestore.indexes.json`), GitHub Actions workflows (`.github/workflows/`), and Cloud Functions scripts (`functions/`), building on the prior P0 hardening pass.

## Implemented Changes (v1.2.0 / Build 3 — 2026-12-16)

### 1. Offline Sale Cash-Session Linkage (Room v23)
- Added `@ColumnInfo(defaultValue = "''") val cashSessionId: String = ""` to `OfflineSaleQueueEntity` (`app/src/main/java/space/altavox/data/local/PosEntities.kt`).
- Bumped `APP_DATABASE_VERSION` to `23` in `AppDatabase.kt`, added idempotent `MIGRATION_22_23` (checking `PRAGMA table_info('offline_sale_queue')` before `ALTER TABLE`), registered it in `ALL_MIGRATIONS`, and exported `app/schemas/space.altavox.data.local.AppDatabase/23.json`.
- Updated `PosRepository.queueSaleOffline` and all three enqueue call sites to persist `activeCashSessionId` (trimmed, capped at 128 chars). During `syncPendingOfflineSales`, queued sales pass their original `cashSessionId` (only linking if that shift is still open) and append `origSession=<id>` to the sync note.

### 2. Bounded Offline Receipt Sequencing & Composite Index
- Added `OfflineSaleReceiptSequencer` in `OfflineSaleSyncPolicy.kt` (`REMOTE_SCAN_LIMIT = 25L`, ASCII range bounds `[prefix-, prefix.)`, `computeNextSequence`).
- Replaced the unbounded `businesses/{id}/sales` scan in `PosRepository.syncPendingOfflineSales` with a bounded `whereArrayContains("memberUids", uid)` + `receiptNumber` range query ordered descending and capped at 25 documents, with `FAILED_PRECONDITION` fallback to `DocumentSequenceDao.allocateNext(...)` (and timestamp fallback when no prior counter exists), `CancellationException` rethrow, and `advanceTo` after provisional `OFF-` commits.
- Added the supporting composite index on `sales` (`memberUids` `CONTAINS`, `receiptNumber` `DESCENDING`) in `firestore.indexes.json` (validated as valid JSON).

### 3. Durable Automation Config & Outbox Publish Safety
- Created `app/src/main/java/space/altavox/data/automation/AutomationConfigStore.kt` using atomic `fsync` + `renameTo` JSON files (`n8n_config_<safeOrgId>.json`, `schemaVersion = 1`) for non-secret n8n connection settings, payment provider configs, and country profiles.
- Wired `AutomationConfigStore` into `N8nAutomationRepository` with lazy per-tenant loading and in-memory rollback when persistence fails. API keys and webhook secrets remain solely in encrypted `AndroidKeystoreVault` `n8n_vault_<orgId>.enc` files, and both config and vault files are removed during local account wipe.
- Added `outboxPublishMutex` (`Mutex`) in `LocalEventBus.publish` guarding duplicate-correlation checks and event insertion against concurrent publish races.

### 4. Encrypted Staged Device Restores
- Upgraded `DeviceBackupRestoreManager` staged restore packages (`pending-device-restore.pkg`) to format v2 using streaming 8 KB `AES/GCM/NoPadding` envelope encryption (random 32-byte DEK wrapped via `AndroidKeystoreVault`, 12-byte IV, `ownerScope` as GCM AAD, DEK zeroized in `finally`, manual `cipher.update`/`doFinal` calls to avoid tag-swallowing stream wrappers).
- Kept legacy v1 packages readable during upgrade in `installPendingRestore`, wrapping `GeneralSecurityException` and `IOException` into `IllegalArgumentException`.

### 5. Modernized Daily Workflow & FinTech UX
- Added pure domain helpers in `app/src/main/java/space/altavox/domain/finance/QuickCashTenderCalculator.kt` (`QuickCashTenderCalculator` with tiered zero-decimal and two-decimal rounded-up tender suggestions, `HomeTxDateRange`, and `DashboardDisplayHelper` greetings & privacy masking) plus reusable `AnimatedSegmentedToggle` and `PrivacyBalanceToggleButton` in `app/src/main/java/space/altavox/ui/components/PosModernEnhancements.kt` (preserving `48.dp` minimum touch targets).
- **Dashboard (`DashboardScreen.kt`):** Wrapped the feed in Material 3 `PullToRefreshBox`, upgraded the hero card to the official `BrandDeepGreen` -> `BrandDeepGreenMid` -> `BrandDeepNavy` gradient with subtle emerald/gold accents, added a localized time-of-day greeting, Today's Revenue spotlight, one-tap privacy balance hide/show toggle (`••••••` across hero, KPIs, receivables/payables, and month overview), translucent `SyncStatusPill(onDarkHero = true)`, and clickable `KpiCard` tiles routing straight to matching reports, transactions, expenses, or inventory.
- **POS Register & Checkout (`PosTerminalScreen.kt`, `PosTerminalDialogs.kt`, `PosDialogs.kt`):** Added a horizontal category pill strip with live counts, an **In stock** toggle filter, a **Grid / List** catalog view toggle (compact list mode for fast scanning on narrow screens and large catalogs), live emerald in-cart quantity badges (`×N`) with active card borders, one-tap search clear, `AnimatedSegmentedToggle` for compact Catalog/Cart switching, slide-in high-contrast sticky Pay bar, fixed `pos_category_dropdown` touch target to `>= 48.dp`, added 1-tap preset discount chips (`5%`–`20%`, lock-badged when exceeding role allowance), replaced static cash banknote buttons in `CheckoutDialog` with dynamic `QuickCashTenderCalculator` suggestions, added light haptic feedback, and localized visible strings for Swahili.
- **Home Transactions & Navigation (`HomeTransactionsScreen.kt`, `PosScaffold.kt`):** Added `HomeTxDateRange` chips (`All time` / `Today` / `7D` / `30D`) that scope feed rows, chip counts, and summary metrics; added an accent-tinted 4th **Net cash** metric card; wrapped the transaction list in `PullToRefreshBox`; upgraded `TabRow` to `SecondaryTabRow` with smooth `AnimatedContent` tab transitions; added search clear and Swahili payment/metric labels; added a live cart-count badge on the POS bottom tab; localized `HOME`/`MENU`/`DESKTOP_APP` in `labelFor`; added haptic tap feedback on tab selection; and wrapped destination switching in `AnimatedContent` crossfades.

### 6. Release Version, CI/CD & Database ID Hygiene
- Bumped `versionCode` to `3` (with CI floor `>= 3`) and `versionName` to `1.2.0` in `app/build.gradle.kts` (signing configs and keystore files untouched) and aligned `.github/workflows/android-release.yml` (`1.2.`, base `3`).
- Added an unsigned `:app:compileReleaseKotlin` verification step when release signing secrets are absent, and temporary `functions/.env` injection (cleaned up via `EXIT` trap) for `FIRESTORE_DATABASE_ID` during Firebase deploy.
- Updated `.github/workflows/quality.yml` to run `flutter test test tests`, and aligned fallback database IDs in `functions/scripts/migrate-manager-pin.js` and `app/src/test/java/space/altavox/base/FirestoreEmulatorTestBase.kt` to `ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605`.
- Updated `docs/RELEASE_NOTES.md`, `docs/UNIVERSAL_POS_2_0_BASELINE_AUDIT.md`, and `docs/UNIVERSAL_POS_2_0_MIGRATION_PLAN.md`.

### Prior Retained Hardening (P0 & Earlier)
- Split debug App Check into `debugImplementation` with release no-op stub (`AppCheckDebugProvider.kt`).
- Serialized `syncPendingOfflineSales` (`offlineSaleSyncMutex`), removed hardcoded `managerPinOverrideAuthorized = true`, and routed failing replays to `RECONCILIATION_REQUIRED` via `OfflineSaleSyncPolicy`.
- Eagerly bound persistent `RoomPaymentCallbackIdempotencyStore` in `DatabaseModule` and `PosSyncWorker`; guarded inline Base64 catalog image lengths in `InlineCatalogImageFetcher`.
- Hardened `WebView` receipt printing, HTML escaping, CSV formula neutralization, workspace-scoped Room DAOs (`MIGRATION_16_17`–`MIGRATION_21_22`), and deployed `firestore.rules` under the 256 KB compiled limit.

---

# Security Summary

- **Staged device restores are now encrypted at rest:** `pending-device-restore.pkg` uses streaming AES-256-GCM envelope encryption with a per-package key wrapped by Android Keystore and bound to the workspace/owner scope, preventing plaintext SQLite exposure while waiting for app restart.
- **Automation secrets stay isolated from settings:** Non-secret integration settings live in atomically written JSON files so they survive restarts, while API keys and webhook secrets remain strictly inside encrypted Android Keystore vault files; both are removed together when wiping local account data.
- **No debug attestation or hardcoded secrets in release builds:** Debug App Check stays isolated to debug builds, offline sales cannot bypass credit limits or role permissions (and preset discount chips above a cashier's cap still require manager PIN override), and the static scan found zero hardcoded keys or unsupported sign-in flows.
- **Bounded offline replay and duplicate-event protection:** Offline receipt numbering reads at most 25 matching documents instead of scanning the entire sales collection, and concurrent event publishes are serialized with a mutex to prevent duplicate outbox entries.
- **Remaining operational items outside this workspace:** Deploy the new composite index in `firestore.indexes.json` and Cloud Functions via Firebase CLI/CI; Cloud Functions callables do not yet enable `enforceAppCheck: true`; the standalone `services/ai-data-analyst` service relies on network/IAM protection; and `storage.rules` restricts catalog media writes/deletes to the uploading owner UID.

## PoC Verification

Verified on this workspace on 2026-12-16 (after both the v1.2.0 reliability/security changes and the UI/UX modernization):
- **Android debug build & targeted unit/Robolectric suites (94/94 passed, 0 failed, 0 skipped):**
  - Command: `timeout 240 ./gradlew :app:testDebugUnitTest --tests "space.altavox.domain.finance.QuickCashTenderCalculatorTest" --tests "space.altavox.ui.screens.PosTerminalScreenTest" --tests "space.altavox.ui.screens.HomeTransactionsPaymentFilterTest" --tests "space.altavox.ui.SyncStatusAndDashboardTest" --tests "space.altavox.ui.StartupAndAppDatabaseTest" --tests "space.altavox.platform.AltavoxPlatformTests" --tests "space.altavox.ui.DashboardMetricsTrendTest" --tests "space.altavox.ui.screens.CustomerDebtWorkflowUiTest" --tests "space.altavox.data.local.AppDatabaseMigrationTest" --tests "space.altavox.data.remote.OfflineSaleSyncPolicyTest" --tests "space.altavox.data.backup.DeviceBackupRestoreManagerTest" --tests "space.altavox.automation.SettingsEventBusAndReceiptRobolectricTest" --tests "space.altavox.automation.AutomationIntegrationRobolectricTest" --tests "space.altavox.security.SecurityHardeningVerificationTest" --tests "space.altavox.di.HiltAndDatabaseModuleTest" --tests "space.altavox.ui.update.AppReleaseInfoTest"` — `BUILD SUCCESSFUL` (3m 1s)
  - `AppDatabaseMigrationTest`: 14/14 passed (including `migration22To23AddsCashSessionIdAndIsIdempotent`)
  - `AutomationIntegrationRobolectricTest`: 10/10 passed
  - `StartupAndAppDatabaseTest`: 9/9 passed (including `dashboardScreen_rendersAt360dpWithoutErrors`)
  - `SettingsEventBusAndReceiptRobolectricTest`: 8/8 passed
  - `SyncStatusAndDashboardTest`: 7/7 passed
  - `DeviceBackupRestoreManagerTest`: 6/6 passed (verifies staged restore package does not contain plaintext `"SQLite format 3"` or `"restored"`)
  - `OfflineSaleSyncPolicyTest`: 6/6 passed (verifies bounded receipt sequencer, automation config persistence without plaintext secrets, and version/schema checks)
  - `HiltAndDatabaseModuleTest`: 5/5 passed
  - `AltavoxPlatformTests`: 5/5 passed
  - `PosTerminalScreenTest`: 5/5 passed (including dynamic quick cash `20,000` & `Exact`, change due, and non-cash overpayment blocking)
  - `QuickCashTenderCalculatorTest`: 4/4 passed (verifies TZS/USD rounded tenders, `HomeTxDateRange` windows/labels, and `DashboardDisplayHelper` greetings/masking)
  - `CustomerDebtWorkflowUiTest`: 4/4 passed
  - `SecurityHardeningVerificationTest`: 4/4 passed
  - `HomeTransactionsPaymentFilterTest`: 3/3 passed
  - `AppReleaseInfoTest`: 3/3 passed
  - `DashboardMetricsTrendTest`: 1/1 passed
- **Release Kotlin compilation:**
  - Command: `timeout 240 ./gradlew :app:compileReleaseKotlin` — `BUILD SUCCESSFUL` (3m 34s)
- **Platform build (`compile_applet`):** `Build succeeded - the applet is compiled`
- **Static secret & prohibited-auth scan (`app/src/main`):**
  - Command: `grep -rnIE --exclude-dir=.gradle --exclude-dir=build --exclude-dir=schemas 'signInAnonymously|signInWithEmailAndPassword|AIzaSy|ghp_|sk-' app/src/main`
  - Only match: the outbound log redaction regex in `N8nClientManager.kt:118`. Zero hardcoded keys or anonymous/password sign-in calls.
- **Artifacts verified on disk:**
  - `app/schemas/space.altavox.data.local.AppDatabase/23.json` (exists)
  - `app/build/outputs/apk/debug/app-debug.apk` (exists)
- **Not executed in this environment (blocked by missing tools/secrets):**
  - Signed release APK/AAB packaging (`KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` required in CI).
  - Deploying `firestore.indexes.json` composite index and Cloud Functions (requires Firebase CLI/CI outside this container).
  - `firestore.test.js`, `functions` Node tests, and `services/ai-data-analyst` tests (`node`/`npm` unavailable on `PATH`).
  - Flutter `universal_pos/` checks (Flutter SDK unavailable) and Android instrumented tests (`androidTest/`, no emulator/ADB).
