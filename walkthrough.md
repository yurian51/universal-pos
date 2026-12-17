# Universal POS — Engineering Hardening & v1.2.1 Walkthrough

## Overview

This walkthrough summarizes the **Universal POS v1.2.1 (Build 4)** cross-app modernization and bug-fix pass completed on 2026-12-17, building on the **v1.2.0 (Build 3)** release (2026-12-16) and prior P0 hardening across the Android app (`:app`), Firestore indexes (`firestore.indexes.json`), GitHub Actions workflows (`.github/workflows/`), and Cloud Functions scripts (`functions/`).

## Implemented Changes (v1.2.1 / Build 4 — 2026-12-17)

- Kept Room schema v23, `firestore.rules`, `firestore.indexes.json`, dependencies, `applicationId`, signing configs, and Android permissions unchanged; all newly added Composable parameters carry backward-compatible defaults.
- **Document & order filtering helper (`app/src/main/java/space/altavox/domain/finance/DocumentAndOrderFilterHelper.kt`):** Added `SaleDocumentStatusFilter`, `StoreOrderStatusFilter`, and `DocumentAndOrderFilterHelper` with bilingual `.label(isSw)` helpers and case-insensitive search/status filtering, covered by `DocumentAndOrderFilterHelperTest.kt` (4 unit tests).
- **Menu Hub tier badge & locked ERP tiles (`MenuHubScreen.kt`, `PosScaffold.kt`):** Restored `menu_tier_badge` and `menu_view_plan_button` (navigating to `SETTINGS:PLAN`), always displays `HR_PAYROLL`, `FIXED_ASSETS`, and `FLEET_PROJECTS` with lock badges (`menu_tile_lock_<route>`) when not entitled on the active plan, switched to `Icons.AutoMirrored.Filled.MenuBook`, added `searchKeywords` and Swahili labels, and excluded locked ERP routes (and `SETTINGS:*` sub-routes) from `recentMenuRoutes`. Resolves the previously failing `MerchantTierVisibilityTest > regularMerchant_seesTierBadgeAndLockedErpTilesInMenuHub`.
- **M-Pesa Hub dead-end route fix & polish (`PosScaffold.kt`, `MpesaBusinessHubScreen.kt`):** Added `PosNavDestination.MPESA_HUB` (under `NavGroup.FINANCE`, matching `"MPESA_HUB"`, `"MPESA"`, `"MOBILE_MONEY"` in `navigateByRouteName` and rendering in `GroupedNavigationSidebar`) so existing Dashboard and Menu Hub shortcuts open `MpesaBusinessHubScreen` instead of falling through to Dashboard. Added synchronized display-only privacy masking (`mpesa_privacy_toggle_button`, leaving QR/copy/USSD payloads unmutated), `SecondaryScrollableTabRow` with haptics, `PullToRefreshBox`, and `ClearSearchIconButton` on QR amount and SMS paste fields.
- **Sales Documents & Online Store (`SaleDocumentsScreen.kt`, `OnlineStoreScreen.kt`):** Added synchronized privacy toggles (`sale_docs_privacy_toggle_button`, `online_store_privacy_toggle_button`), `PullToRefreshBox`, search with `ClearSearchIconButton`, `SaleDocumentStatusFilter` / `StoreOrderStatusFilter` chips with live counts and reset CTAs, Swahili labels, `SecondaryScrollableTabRow` + `AnimatedContent` + `Icons.AutoMirrored.Filled.AssignmentReturn` on Sales Documents, and one-tap **Call** buttons (`online_store_call_<id>`) on Online Store orders using `PhoneDialHelper.sanitizeForDialer` + `ACTION_DIAL`.
- **Stationery, Paper & Service Orders (`ServiceOrdersScreen.kt`, `paper/StationeryHubScreen.kt`, `paper/PaperManagementScreen.kt`):** Added synchronized privacy masking and Swahili localization to `ServiceOrdersScreen` (wired with `isSwahili = state.language == "sw"`), `ClearSearchIconButton`, `MenuAnchorType.PrimaryNotEditable` on all 3 dropdowns, and one-tap **Call** buttons (`service_order_call_<id>`). Upgraded `StationeryHubScreen` (with masked active job `dueMinor` and `Icons.AutoMirrored.Filled.MenuBook`) and `PaperManagementScreen` (Swahili labels/messages; preserving permission-based `canViewCosts` gating without conflating with privacy toggle) to `SecondaryScrollableTabRow` with haptics and `AnimatedContent`.
- **ERP, Engines, Settings, Ledger Dialog & Barcode Scanner (`erp/HrPayrollScreen.kt`, `erp/FixedAssetsScreen.kt`, `erp/FleetProjectsScreen.kt`, `engines/TreasuryCommandScreen.kt`, `engines/IntelligenceScreen.kt`, `engines/OperationsHubScreen.kt`, `engines/HealthAndMarketplaceScreen.kt`, `engines/VoiceAndIdentityOverlays.kt`, `SettingsScreen.kt`, `CustomerDebtLedgerDialog.kt`, `CrmSupplyScreen.kt`, `BarcodeTransactionScreen.kt`, `PosScaffold.kt`):** Added synchronized display-only privacy toggles across HR/Payroll, Fixed Assets, Fleet & Projects, Treasury, Intelligence, and Barcode Scan & Sell (plus `hideAmounts` propagation into `CustomerDebtLedgerDialog` and `SyncAndOutboxDialog`). Added scan haptics, a guarded Clear Cart confirmation dialog (`scan_checkout_clear_confirm_button` / `scan_checkout_clear_cancel_button`), and Swahili labels to `BarcodeTransactionScreen`. Upgraded remaining tab bars (except the untouched internal `PlatformAdminScreen.kt:365`) to `SecondaryTabRow` / `SecondaryScrollableTabRow` with haptics, enforced `minimumInteractiveComponentSize()` on `settings_search_clear`, and localized the Notifications and `SyncAndOutboxDialog` headers/tabs/empty states.
- **Version bump (`app/build.gradle.kts`, `.github/workflows/android-release.yml`, `OfflineSaleSyncPolicyTest.kt`):** Bumped default `versionCode` to `4` (CI floor `>= 4`) and `versionName` to `1.2.1`, aligned workflow fallbacks/PR tags, and updated version assertions in `OfflineSaleSyncPolicyTest.kt`.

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

### 7. Cross-Screen Workflow Speed & Persistent Preferences (2026-12-17)
- Kept `v1.2.0 (Build 3)`, Room schema v23, `firestore.rules`, dependencies, and Android permissions unchanged; all newly added Composable parameters carry backward-compatible defaults.
- **Domain helpers (`app/src/main/java/space/altavox/domain/finance/CatalogAndPartySortHelper.kt`):** Added `InventorySortOption` (`NAME_ASC`, `LOW_STOCK_FIRST`, `HIGHEST_VALUE`, `PRICE_DESC`, `PRICE_ASC`), `CustomerFilterOption` (`ALL`, `WITH_DEBT`, `OVER_LIMIT`, `WHOLESALE`), `CustomerSortOption` (`HIGHEST_DEBT`, `NAME_ASC`, `TOP_SPENT`), `CatalogAndPartySortHelper` (using `BigInteger` for overflow-safe stock valuation with selling-price fallback when purchase cost is `0`), `RecentRoutesHelper` (regex-sanitized, uppercased, excluding `"MENU"`, deduplicated, capped at 6, `|`-serialized), and `PhoneDialHelper.sanitizeForDialer` (optional leading `+`, 3–20 ASCII digits).
- **Persistent preferences (`app/src/main/java/space/altavox/data/security/AndroidKeystoreVault.kt`):** Extended `PosLocalPreferences` with `hideFinancialAmounts`, `posCatalogListView`, and `recentMenuRoutes`, and added DataStore keys, `preferencesFlow` mapping, and `setHideFinancialAmounts`, `setPosCatalogListView`, `recordRecentMenuRoute`, and `clearRecentMenuRoutes` on `PosPreferencesStore` (automatically wiped by `clearAll()`).
- **Shared UI components (`PosModernEnhancements.kt`):** Added an optional `tag` parameter to `PrivacyBalanceToggleButton` and a reusable `48.dp` `ClearSearchIconButton` with haptic tap feedback and bilingual `contentDescription`.
- **Dashboard & Home Transactions (`DashboardScreen.kt`, `HomeTransactionsScreen.kt`):** Wired optimistic local override state synced with `prefs.hideFinancialAmounts`; added `PrivacyBalanceToggleButton` (`home_privacy_toggle_button`) alongside `SecondaryTabRow` and masked all four `TransactionMetricCard` values when enabled.
- **POS Terminal & Receipts (`PosTerminalScreen.kt`, `PosDialogs.kt`):** Persisted `posCatalogListView` via optimistic override and optional `CatalogPane` parameters; added a `DeleteSweep` Clear Cart `IconButton` (`pos_clear_cart_button`, shown only when `cartItems` is non-empty) guarded by a confirmation `AlertDialog` (`pos_clear_cart_confirm_button` / `pos_clear_cart_cancel_button`) invoking `viewModel.clearCart()` and `viewModel.notify(...)`; updated `ReceiptPreviewDialog` with a one-tap Copy button (`receipt_copy_button`), `AnimatedVisibility` expand/collapse for the full receipt, and Swahili labels.
- **Inventory (`InventoryScreen.kt`, `InventoryReportsPanel.kt`):** Added `PrivacyBalanceToggleButton` (`inventory_privacy_toggle_button`), upgraded `ScrollableTabRow` to `SecondaryScrollableTabRow` with haptics, wrapped tab content in `PullToRefreshBox` and `AnimatedContent`, added a search icon and `ClearSearchIconButton` (`inventory_search_clear_button`), added `InventorySortOption` `FilterChip` controls (`inventory_sort_*`, tap again to reset), localized key headers/controls for Swahili, and passed `hideAmounts` to `InventoryValuationPanel` (masking total, warehouse, and category figures on-screen).
- **CRM & Supply (`CrmSupplyScreen.kt`):** Added optional `hideAmounts`/`onToggleHideAmounts`, upgraded `TabRow` to `SecondaryScrollableTabRow` with `PrivacyBalanceToggleButton` (`crm_privacy_toggle_button`), added search icon and `ClearSearchIconButton` (`crm_search_clear_button`), wrapped tabs in `PullToRefreshBox` and `AnimatedContent`, added `CustomerFilterOption` chips with live counts (`crm_customer_filter_*`), `CustomerSortOption` chips (`crm_customer_sort_*`), and an empty-filter reset button (`crm_clear_customer_filters_button`), added one-tap Call (`crm_call_customer_<id>`) and WhatsApp/Remind (`crm_remind_customer_<id>`, shown when `outstandingBalanceMinor > 0L` and phone sanitizes non-empty) actions, localized customer/supplier labels, and masked monetary values on-screen.
- **Finance & Reports (`FinanceScreen.kt`, `ReportsScreen.kt`):** Added optional `hideAmounts`/`onToggleHideAmounts` (plus `onRefresh` on `ReportsScreen`), privacy toggles (`finance_privacy_toggle_button`, `reports_privacy_toggle_button`), `PullToRefreshBox` (and `AnimatedContent` on Finance), `SecondaryScrollableTabRow` / `SecondaryTabRow` with haptics, Swahili localization for Finance header and 5 tab titles, and display-only masking of Cash Drawer lines, closed session summary, expense total, and on-screen `activeReport.kpis` (leaving `activeAccountingExport` and `activeReport` exports unmutated; preserved `expense_search_clear`).
- **Menu Hub & Scaffold (`MenuHubScreen.kt`, `PosScaffold.kt`):** Added a horizontal `Recently Used` / `Zilizotumika Hivi Karibuni` `AssistChip` strip (`menu_recent_<route>`, up to 6 routes, hidden when empty or searching), `ClearSearchIconButton` (`menu_hub_search_clear_button`), empty-search card (`menu_hub_empty_state`, `menu_hub_clear_empty_button`), and Swahili localization for the profile banner, search placeholder, and 7 section headers. Wired preference persistence, recent route recording, and `ReportsScreen` refresh in `PosScaffold.kt`.
- **New tests:** Added `app/src/test/java/space/altavox/domain/finance/CatalogAndPartySortHelperTest.kt` (4 unit tests) and `app/src/test/java/space/altavox/data/security/PosPreferencesStorePersistenceTest.kt` (1 Robolectric persistence/clear test).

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
- **Safe dialing, bounded local shortcut state, and display-only masking (2026-12-17):** Customer Call actions sanitize phone numbers via `PhoneDialHelper.sanitizeForDialer` (optional leading `+`, 3–20 ASCII digits) and open `Intent.ACTION_DIAL` with `Uri.fromParts("tel", dialNumber, null)`, avoiding any `CALL_PHONE` permission; WhatsApp/reminder sharing requires an explicit user tap and never marks debts as paid. `recentMenuRoutes` is regex-sanitized, uppercased, deduplicated, excludes `"MENU"`, and is capped at 6 items inside Preferences DataStore (cleared together with all local preferences on `clearAll()`). `hideFinancialAmounts` masks on-screen UI text only, keeping `activeAccountingExport`, `activeReport`, and generated PDF/Excel/CSV/receipt files unmutated, and inventory valuation uses `BigInteger` to prevent integer overflow.
- **Consistent display-only masking, safe dialing, and entitlement-safe shortcuts (v1.2.1 — 2026-12-17):** Privacy masking (`hideFinancialAmounts`) across M-Pesa Hub, Sales Documents, Online Store, Service Orders, Stationery Hub, HR/Payroll, Fixed Assets, Fleet & Projects, Treasury, Intelligence, Barcode Scan & Sell, Customer Debt Ledger, and the Offline Sync/Outbox dialog affects rendered UI text only; exported PDF/Excel/CSV files, printed receipts, QR payloads, USSD strings, shared reminders, and payment input fields remain unmutated. Newly added Call buttons in Online Store and Service Orders sanitize numbers with `PhoneDialHelper.sanitizeForDialer` and launch `Intent.ACTION_DIAL` with `Uri.fromParts("tel", ..., null)` without requesting `CALL_PHONE`. Locked ERP routes remain gated behind `SubscriptionPlanCatalog.isErpRouteEntitled` and `LockedEnterpriseModuleScreen`, and are excluded from `recentMenuRoutes` persistence alongside `SETTINGS:*` sub-routes. Cost visibility in `PaperManagementScreen` remains governed by its `canViewCosts` permission check rather than the UI privacy toggle.
- **Remaining operational items outside this workspace:** Deploy the new composite index in `firestore.indexes.json` and Cloud Functions via Firebase CLI/CI; Cloud Functions callables do not yet enable `enforceAppCheck: true`; the standalone `services/ai-data-analyst` service relies on network/IAM protection; and `storage.rules` restricts catalog media writes/deletes to the uploading owner UID.

## PoC Verification

### v1.2.1 (Build 4) Verification (2026-12-17)
- **Platform build (`compile_applet`):** `Build succeeded - the applet is compiled` (first attempt across all 25 created/updated files).
- **Targeted unit & Robolectric suite (8 classes — 40/40 passed, 0 failed, 0 skipped):**
  - Command: `timeout 240 ./gradlew :app:testDebugUnitTest --tests "space.altavox.domain.finance.DocumentAndOrderFilterHelperTest" --tests "space.altavox.domain.finance.CatalogAndPartySortHelperTest" --tests "space.altavox.data.security.PosPreferencesStorePersistenceTest" --tests "space.altavox.ui.screens.MerchantTierVisibilityTest" --tests "space.altavox.ui.screens.StationeryServicesAndProfileTest" --tests "space.altavox.ui.screens.CustomerDebtWorkflowUiTest" --tests "space.altavox.data.remote.OfflineSaleSyncPolicyTest" --tests "space.altavox.ui.StartupAndAppDatabaseTest"` — `BUILD SUCCESSFUL in 1m 35s` (38 actionable tasks: 10 executed, 28 up-to-date).
  - `StartupAndAppDatabaseTest`: **9/9 passed**
  - `StationeryServicesAndProfileTest`: **8/8 passed**
  - `OfflineSaleSyncPolicyTest`: **6/6 passed** (verifies `versionCode >= 4` / `versionName >= 1.2.1`, Room schema v23 export, receipt sequencer, and automation config persistence)
  - `MerchantTierVisibilityTest`: **4/4 passed** (including `regularMerchant_seesTierBadgeAndLockedErpTilesInMenuHub`, previously failing)
  - `DocumentAndOrderFilterHelperTest`: **4/4 passed**
  - `CatalogAndPartySortHelperTest`: **4/4 passed**
  - `CustomerDebtWorkflowUiTest`: **4/4 passed**
  - `PosPreferencesStorePersistenceTest`: **1/1 passed**
- **Release Kotlin compilation:**
  - Command: `timeout 240 ./gradlew :app:compileReleaseKotlin` — `BUILD SUCCESSFUL in 2m 58s` (9 actionable tasks: 4 executed, 5 up-to-date; warnings only, no errors).
- **Static secret, permission & legacy tab-row scan (`app/src/main`):**
  - Command: `grep -rnIE 'AIzaSy|ghp_|sk-|signInAnonymously|CALL_PHONE|READ_EXTERNAL_STORAGE|TabRow\(|ScrollableTabRow\(' app/src/main`
  - Zero matches for `AIzaSy`, `ghp_`, `signInAnonymously`, `CALL_PHONE`, or `READ_EXTERNAL_STORAGE`. Only `sk-` match is the redaction regex in `N8nClientManager.kt:118`. Only remaining legacy `ScrollableTabRow` is the untouched internal `PlatformAdminScreen.kt:365`; all other screens/dialogs use `SecondaryTabRow` or `SecondaryScrollableTabRow`.
- **Not executed in this environment (blocked by missing tools/secrets):** Signed release APK/AAB packaging (CI keystore secrets), Firebase index/Functions deployment (Firebase CLI/CI), `node`/`npm` tests, Flutter checks, and Android instrumented tests (`androidTest/`, no emulator/ADB).

### Follow-Up Verification (2026-12-17 — Workflow Speed & Persistent Preferences)
- **Platform build (`compile_applet`):** `Build succeeded - the applet is compiled` (after adding the missing `ButtonDefaults` import in `PosTerminalScreen.kt`).
- **Startup Robolectric suite & release Kotlin compilation:**
  - Command: `timeout 240 ./gradlew :app:testDebugUnitTest --tests "space.altavox.ui.StartupAndAppDatabaseTest" :app:compileReleaseKotlin` — `BUILD SUCCESSFUL in 3m 18s` (47 actionable tasks: 7 executed, 4 from cache, 36 up-to-date).
  - `StartupAndAppDatabaseTest`: **9/9 passed**, 0 failed, 0 skipped.
  - `:app:compileReleaseKotlin`: **passed** (warnings only, no errors).
- **Targeted unit/Robolectric run (9 classes — 32/33 passed, 1 failed, 0 skipped, 2m 42s):**
  - `PosPreferencesStorePersistenceTest`: 1/1 passed (write -> fresh store read -> `clearAll()`).
  - `CatalogAndPartySortHelperTest`: 4/4 passed.
  - `QuickCashTenderCalculatorTest`: 4/4 passed.
  - `SyncStatusAndDashboardTest`: 7/7 passed.
  - `CustomerDebtWorkflowUiTest`: 4/4 passed.
  - `FinanceExpenseSearchTest`: 1/1 passed.
  - `HomeTransactionsPaymentFilterTest`: 3/3 passed.
  - `PosTerminalScreenTest`: 5/5 passed.
  - `MerchantTierVisibilityTest`: **3/4 passed, 1 failed** — `regularMerchant_seesTierBadgeAndLockedErpTilesInMenuHub` (`java.lang.AssertionError` at `MerchantTierVisibilityTest.kt:85`, asserting `menu_tier_badge` is displayed). Confirmed pre-existing drift via `grep -rnIE "menu_tier_badge|menu_view_plan_button" app/src/`, which matched only lines 85–86 of `MerchantTierVisibilityTest.kt` and zero files in `app/src/main/`; ERP tiles remain gated behind existing business feature flags (`MenuHubScreen.kt`), and tier-gating behavior was left untouched as outside the approved plan scope.
- **Static secret & permission scan (2026-12-17):**
  - Scanned new/edited security & helper files plus `AndroidManifest.xml` for `AIzaSy|sk-|signInAnonymously|CALL_PHONE|READ_EXTERNAL_STORAGE` — **clean** (zero matches).

### Baseline Verification (2026-12-16)
Verified on this workspace on 2026-12-16 (after the initial v1.2.0 reliability/security changes and UI/UX modernization):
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
