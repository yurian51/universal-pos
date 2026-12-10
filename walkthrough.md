# Universal POS — Engineering Hardening & Improvement Walkthrough

## Overview

This walkthrough summarizes the security hardening, performance optimizations, offline sync wiring, dashboard/checkout UX improvements, privacy-safe telemetry, and verification checks completed on the Universal POS workspace (`app/` Android Kotlin/Compose + supporting Node modules).

## Implemented Changes

### 1. Multi-Tenant Data Isolation & Offline Sync Reliability
- Enforced `businessId` scoping across Room local database operations (`OfflineSaleQueueDao`, `ParkedCartDao`, `OutboxEventDao`, `SimulationScenarioDao`, `OfflineExpenseQueueDao`, `ServiceOrderDao`, `EventDao`) and updated all repository, outbox, worker, ViewModel, and test callers so records belonging to one workspace cannot be modified or read by another workspace's identifier.
- Upgraded `PosSyncWorker` (`BackgroundSyncService.kt`) with a Hilt `@EntryPoint` so scheduled WorkManager sync runs `PosRepository.syncPendingOfflineSales(...)` and `syncPendingOfflineExpenses(...)` in addition to draining the automation outbox, safely returning `Result.retry()` without acknowledging unconfirmed local rows when offline or signed out.
- Added composite indices on `(businessId, createdEpochMs)` for `offline_sale_queue` and `offline_expense_queue` in Room schema v17 (`MIGRATION_16_17`).

### 2. Durable Payment Callback Idempotency
- Added `ProcessedPaymentCallbackEntity` (`processed_payment_callbacks` with a unique index on `(organizationId, provider, providerTxId, idempotencyKey)`), `ProcessedPaymentCallbackDao`, and `RoomPaymentCallbackIdempotencyStore`.
- Wired `RoomPaymentCallbackIdempotencyStore` into `N8nAutomationRepository`, `AppModule`, and `PaymentGatewayRegistry.bindPersistentStore(...)`, scoping callback checks by organization and provider so duplicates are rejected across app restarts without cross-tenant collisions.

### 3. Safe Exports, Printing, and Catalog Performance
- Locked down `WebView` settings in `ReceiptAndExportHelper.printHtmlDocument` (JavaScript disabled, file/content/universal URL access disabled, SafeBrowsing enabled on API 26+, external URL navigation blocked).
- Expanded HTML escaping in `ReceiptAndExportHelper.escapeHtml` (`"`, `'`, `<`, `>`, `&`) and added spreadsheet formula neutralization across CSV exporters (`ReceiptAndExportHelper.csvCell` and `CsvAndGcsLoader.sanitizeCsvCell`).
- Introduced `CatalogSearchIndex` (`app/src/main/java/space/altavox/domain/inventory/CatalogSearchIndex.kt`) and 75 ms debounced search in `PosTerminalScreen.kt` to eliminate repeated per-keystroke lowercase allocations on large catalogs.

### 4. Dashboard UX, Accessibility, and Opt-In Privacy Diagnostics
- Added reduced-motion support (`Settings.Global.ANIMATOR_DURATION_SCALE`), icon + text status pills (`SyncStatusPill`), and a conditional Sync Queue action banner to `DashboardScreen.kt`.
- Added explicit icons and status labels to the Mobile Money notice inside `PosDialogs.kt` so payment state never relies on color alone.
- Added `DiagnosticRedactor` and opt-in `PrivacySafeAnalyticsTracker` (disabled by default via `PosLocalPreferences.analyticsConsentEnabled`), plus redacted Diagnostics Share and Feedback actions in `AboutScreen.kt` and `GeneralPreferencesTab.kt`.

---

# Security Summary

- **Workspace-scoped local persistence:** Queue mutations and lookups in Room require matching `businessId` values, preventing accidental or cross-workspace record tampering on shared terminals.
- **Persistent payment replay protection:** Callback idempotency keys are stored in Room (`processed_payment_callbacks` with a unique constraint per organization, provider, transaction ID, and key) rather than volatile process memory alone.
- **Safe receipt printing and spreadsheet export:** Printed HTML templates block scripting and external navigation, escape HTML quotes/tags, and prefix spreadsheet formula trigger characters (`=`, `+`, `@`, tabs, carriage returns, and formulaic `-` expressions) while preserving normal negative numeric values.
- **Redacted diagnostics and opt-in telemetry:** Usage telemetry is off by default, rejects non-allowlisted property keys, and scrubs email addresses, phone numbers, Bearer tokens, Google API keys, secrets, TIN/VAT pairs, and private file paths before diagnostic text can be shared.

## PoC Verification

Verified with focused automated checks on this workspace:
- **Android Build (`compile_applet`):** Passed after all edits (`app/google-services.json` is absent locally, generating the expected Google Services warning).
- **Security Verification Suite (`SecurityHardeningVerificationTest` — 4/4 Passed on JVM):** Confirmed formula prefix neutralization (`CsvAndGcsLoader.sanitizeCsvCell` and `ReceiptAndExportHelper.csvCell`), HTML quote/script escaping, persistent replay blocking across simulated store restarts without cross-organization collision, opt-out telemetry suppression, allowlist enforcement, and PII/secret redaction.
- **Performance & CSV Suites (`CatalogAndCheckoutPerformanceTest`, `CsvExportHelperTest` — 4/4 Passed on JVM):** Verified exact equivalence across 5,000 products x 25 queries in `9.79 ms` (vs `28.28 ms` unindexed baseline) and clean export of 2,000 tabular rows in `42.54 ms`.
- **Supporting Kotlin & Node Suites:** `BusinessAutopilotEngineTest` (5/5), `ReceiptOcrParserTest` (3/3), `GlobalAnnouncementLocalizationTest` (3/3), `functions` standalone unit tests (9/9), and `services/ai-data-analyst` tests (20/20) passed. Robolectric database migration execution (`AppDatabaseMigrationTest.migration16To17CreatesProcessedPaymentCallbacksAndQueueIndices`), Flutter checks, and live Firestore emulator runs could not execute in this offline sandbox without external dependencies/config.
