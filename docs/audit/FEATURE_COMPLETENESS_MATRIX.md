# Universal POS — Feature Completeness Matrix

## Classification

- `IMPLEMENTED_AND_TESTED`: implementation is wired and focused tests passed in the current verification snapshot.
- `IMPLEMENTED_UNVERIFIED`: code paths are connected, but behavior was not verified by a passing focused runtime test in this environment.
- `PARTIALLY_IMPLEMENTED`: important lifecycle, operational, platform, persistence, or recovery work is missing.
- `UI_ONLY`: visible interface exists without demonstrated working business logic.
- `STUBBED`: placeholder or non-operational implementation.
- `NOT_IMPLEMENTED`: no implementation found in the audited runtime.
- `BLOCKED_BY_EXTERNAL_CONFIGURATION`: implementation depends on credentials, provider approval, or deployment configuration unavailable in this checkout.

## Traceability matrix

| Feature | UI | Domain logic | Persistence | API / integration | Authorization | Tests and status |
|---|---|---|---|---|---|---|
| Sign-in and account lifecycle | Android auth screens | Firebase email/password and Google sign-in flows | Firebase Auth; local preferences | Firebase Auth | Verified identity/email gating and tenant rules | Compile passed; `google-services.json` absent locally — `IMPLEMENTED_UNVERIFIED` |
| Tenant, branch, roles | Settings and staff surfaces | Kotlin RBAC and Room `businessId`-scoped DAOs (`PosDaos`, `EventDao`) | Firestore business/member records + Room DAO isolation | Firestore rules; callable Functions in selected flows | Active membership, permission checks, platform-admin claim, local `businessId` predicates | Compile passed; Functions pure Node core tests 9/9 passed; Firestore emulator unavailable offline — `PARTIALLY_IMPLEMENTED` |
| POS checkout and sales | Compose POS (`CatalogSearchIndex` debounced search) and Mobile Money icon+status dialogs | Decimal-safe calculation, payment-state helpers, sale repository | Firestore sales plus indexed Room offline queue (v17) | Firestore; external payment providers are not live here | Firestore sale permission and schema rules | Compile passed; `CatalogAndCheckoutPerformanceTest` (5,000 products x 25 queries: 9.79 ms JVM vs 28.28 ms baseline) passed — `PARTIALLY_IMPLEMENTED` |
| Offline sales synchronization | Sync status pill (icon+text), dashboard pending queue banner, recovery dialog | Shared `syncPendingOfflineSales` + `syncPendingOfflineExpenses` called from both foreground `PosViewModel` and background `PosSyncWorker` | Room `offline_sale_queue` & `offline_expense_queue` with composite `(businessId, createdEpochMs)` indices | Foreground + WorkManager paths call shared `PosRepository` sync methods | Business-scoped queue, `Result.retry()` when unauthenticated/offline, Firestore rules | Compile passed; end-to-end WorkManager+Firestore test blocked without Firebase config/Robolectric cache — `IMPLEMENTED_UNVERIFIED` |
| Automation outbox / n8n | Automation Center and sync controls | Event bus, retry/backoff, persistent callback idempotency | Room outbox (`EventDao` scoped by `businessId`) + `processed_payment_callbacks` | Tenant-configured n8n webhook | Business-scoped events and HMAC replay checks | `SecurityHardeningVerificationTest` payment idempotency passed (JVM); external endpoints unconfigured — `PARTIALLY_IMPLEMENTED` |
| Inventory and catalog | Product screens, scanning/import tools, debounced search | `CatalogSearchIndex`, stock, replenishment and validation engines | Firestore and Room product/cache data | Firestore | Inventory permissions and tenant rules | `CatalogAndCheckoutPerformanceTest` passed (2/2); `Code39BarcodeEngineTest` had 1 pre-existing failure — `PARTIALLY_IMPLEMENTED` |
| Accounting, exports & BI tables | Accounting, reports, AI Data Analyst CSV export tab | Double-entry engines, CSV formula neutralization (`CsvAndGcsLoader`, `ReceiptAndExportHelper`), locked-down WebView print | Firestore journal/expense records | Client SAF/share export + `services/ai-data-analyst` | Escaped HTML, neutralized formulas (`= + @ - \t \r`), blocked WebView navigation | `SecurityHardeningVerificationTest` (4/4), `CsvExportHelperTest` (2/2), `services/ai-data-analyst` tests (20/20) passed — `IMPLEMENTED_AND_TESTED` (for export/calculation layer) |
| Financial year closing | Pre-close review UI | Read-only period validation | Reads journal/account data | No demonstrated posting/period-lock service | No server-enforced close lifecycle | Open (`TD-03`) — `PARTIALLY_IMPLEMENTED` |
| External payments | Payment selection and reconciliation UI (with icon+text offline indicator) | Persistent Room `RoomPaymentCallbackIdempotencyStore` + `PaymentWebhookVerificationEngine` | `processed_payment_callbacks` (Room v17) | Live M-Pesa/Airtel/Mixx/HaloPesa/AzamPesa server webhooks unconfigured | Signature + status-query gate + per-org unique index | Idempotency & scoping verified in JVM `SecurityHardeningVerificationTest`; live provider blocked — `BLOCKED_BY_EXTERNAL_CONFIGURATION` |
| Fiscalization and tax submission | Fiscal receipt/status surfaces | Jurisdiction engine can identify unconfigured/pending states | Receipt and tax records | Official TRA/KRA/URA endpoints not configured | Provider-authoritative signing unavailable | `BLOCKED_BY_EXTERNAL_CONFIGURATION` |
| Privacy telemetry & diagnostics | Opt-in switches in General Settings & About screen; Redacted Diagnostics & Feedback intents | `DiagnosticRedactor` + `PrivacySafeAnalyticsTracker` (opt-in default off) | `PosPreferencesStore` encrypted preferences | OS Share / `mailto:` chooser with safe fallback | Stripped PII/tokens/keys/TIN/paths; allowlisted keys only | `SecurityHardeningVerificationTest` telemetry/redaction test passed — `IMPLEMENTED_AND_TESTED` |
| Business Autopilot | Dashboard recommendations and confirm dialog | Evidence-based risk/restock ranking | Existing risk and purchase-order records | Uses current repository operations | Confirmation requires authorized user action | `BusinessAutopilotEngineTest` 5/5 passed — `IMPLEMENTED_AND_TESTED` |
| Command/Admin authorization core | Admin API callables and test fixtures | Server-defined active-role permission mapping and bounded directory reads | Firebase Admin SDK | Cloud Functions callable/API handlers | Verified identity, allowed role claims | `functions` standalone Node tests 9/9 passed (`checkout-totals.test.js`, `platform-admin-core.test.js`) — `IMPLEMENTED_AND_TESTED` for tested core |
| Flutter client | Flutter screens and navigation | Separate Riverpod/domain implementation | sqflite | Native bridge and HTTP packages | Parity unverified locally | Flutter CLI unavailable — `IMPLEMENTED_UNVERIFIED` |
| PostgreSQL/OpenAPI companion | No Android UI path established | SQL schema and API templates | PostgreSQL schema templates | OpenAPI/Docker/Cloud Run assets | RLS defined in templates | Not built/deployed locally — `STUBBED` |

## Validation notes (verified in this execution session)

- `compile_applet` (`:app:compileDebugKotlin` & APK assembly): **Passed** (warning from `processDebugGoogleServices`: `google-services.json` is missing locally).
- Pure JVM unit suites (`SecurityHardeningVerificationTest`, `CatalogAndCheckoutPerformanceTest`, `CsvExportHelperTest`, `BusinessAutopilotEngineTest`, `ReceiptOcrParserTest`, `GlobalAnnouncementLocalizationTest`): **19 passed, 0 failed**.
- Pre-existing unrelated tests observed failing: `Code39BarcodeEngineTest` (1 failed, 1 passed), `LocationAccuracyEngineTest` (1 failed, 1 passed).
- Robolectric suites (including `AppDatabaseMigrationTest`, `AiGroundingTest`, `CsvAnalystEngineTest`): **Blocked** in offline container (`MavenArtifactFetcher` `IOException` downloading `android-all` JARs).
- `functions` pure Node tests (`checkout-totals.test.js`, `platform-admin-core.test.js`): **9 passed, 0 failed** (`checkout-preview.test.js`, `complete-cash-sale.test.js`, `index.test.js` require `functions/node_modules` install).
- `services/ai-data-analyst`: `node --test server/lib/gcsSources.test.ts src/utils/csvExport.test.ts`: **20 passed, 0 failed**.
- `flutter`: CLI unavailable in environment.
