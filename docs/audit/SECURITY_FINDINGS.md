# Universal POS — Security Findings

## Scope and limitations

This is a source-based security audit and hardening update of the Universal POS workspace (`app/` Android Kotlin/Compose, `functions/`, `services/ai-data-analyst/`, and `firestore.rules`). It is not a live penetration test, Firebase Console inspection, or proof of deployed production configuration. No live credentials or customer records were accessed.

Verification state in the current container:
- `:app:compileDebugKotlin`: **Passed** (via `compile_applet`; `processDebugGoogleServices` emitted expected warning because `app/google-services.json` is not present locally).
- Pure JVM unit/verification tests (`SecurityHardeningVerificationTest`, `CatalogAndCheckoutPerformanceTest`, `CsvExportHelperTest`, `BusinessAutopilotEngineTest`, `ReceiptOcrParserTest`, `GlobalAnnouncementLocalizationTest`): **19 passed, 0 failed**.
- Pre-existing repository unit tests (`Code39BarcodeEngineTest`, `LocationAccuracyEngineTest`): **2 failed** on unmodified code; Robolectric test suites (including `AppDatabaseMigrationTest`, `AiGroundingTest`, `CsvAnalystEngineTest`) are **Blocked** offline because Robolectric cannot download `android-all` artifacts (`MavenArtifactFetcher` `IOException`).
- `functions` standalone Node unit tests (`checkout-totals.test.js`, `platform-admin-core.test.js`): **9 passed, 0 failed**. SDK-dependent test files (`checkout-preview.test.js`, `complete-cash-sale.test.js`, `index.test.js`) errored locally due to missing `functions/node_modules`.
- `firestore.test.js` without live emulator: **35 failed (`fetch failed`)** when run directly without `firebase emulators:exec`.
- `services/ai-data-analyst`: `node --test server/lib/gcsSources.test.ts src/utils/csvExport.test.ts`: **20 passed, 0 failed**.
- Flutter CLI: **Unavailable** on `PATH`.

## Findings

### S-01 — Payment callback duplicate guard is now backed by Room persistence (local) and requires server ledger when gateway goes live

- **Finding ID:** S-01
- **Severity:** Medium (reduced from process-local risk on device; external server verification still required in production)
- **File paths:**
  - `app/src/main/java/space/altavox/data/local/PosEntities.kt` (`ProcessedPaymentCallbackEntity`)
  - `app/src/main/java/space/altavox/data/local/PosDaos.kt` (`ProcessedPaymentCallbackDao`)
  - `app/src/main/java/space/altavox/data/local/AppDatabase.kt` (`APP_DATABASE_VERSION = 17`, `MIGRATION_16_17`)
  - `app/src/main/java/space/altavox/data/automation/RoomPaymentCallbackIdempotencyStore.kt`
  - `app/src/main/java/space/altavox/domain/finance/PaymentWebhookVerificationEngine.kt`
  - `app/src/main/java/space/altavox/domain/finance/PaymentAdapter.kt`
  - `app/src/main/java/space/altavox/di/AppModule.kt`, `app/src/main/java/space/altavox/di/DatabaseModule.kt`
- **What changed:** Added durable SQLite idempotency table `processed_payment_callbacks` with a unique composite index on `(organizationId, provider, providerTxId, idempotencyKey)`, implemented `RoomPaymentCallbackIdempotencyStore`, wired it into `N8nAutomationRepository` and `PaymentGatewayRegistry.bindPersistentStore(...)`, and scoped `PaymentGatewayRegistry.acceptCallbackOnce(...)` by `organizationId` and `provider` backed by `ConcurrentHashMap`.
- **Verification:** `SecurityHardeningVerificationTest.paymentCallbackIdempotency_persistsAcrossSimulatedRestartAndScopesByOrganization` **Passed** (verifies replay rejection across simulated store restart and isolation between organizations). Robolectric SQLite migration test (`migration16To17CreatesProcessedPaymentCallbacksAndQueueIndices`) was added in `AppDatabaseMigrationTest.kt` and requires an online/cached Robolectric runtime.
- **Current status:** Mitigated on Android via Room persistence; server-side atomic settlement ledger remains required when live mobile money webhooks are deployed behind Cloud Functions.

### S-02 — Historical Firebase Android client configuration requires maintainer action

- **Finding ID:** S-02
- **Severity:** Low (operational exposure; client key is not an authorization credential)
- **File path:** `SECURITY.md` (`21-23`)
- **Current status:** External maintainer action required; verify Google Cloud API-key restrictions and rotation in Google Cloud Console.

### S-03 — Firestore rule tests require emulator and installed dependencies

- **Finding ID:** S-03
- **Severity:** Medium (verification gap when dependencies or emulator are absent)
- **File path:** `firestore.rules`, `firestore.test.js`, `package.json`
- **Current status:** Blocked in offline sandbox without a running Firestore emulator (`fetch failed`); keep emulator rules tests in CI.

### S-04 — Root dependency advisories & absent local `app/google-services.json`

- **Finding ID:** S-04
- **Severity:** Medium
- **File paths:** `package.json`, `package-lock.json`, `app/build.gradle.kts`
- **Actual observed behavior:** `app/google-services.json` is absent locally (expected for protected secrets); `:app:processDebugGoogleServices` emits a build warning and live Firebase Auth/Firestore integration cannot be executed locally. Root `npm audit` previously identified transitive dev-dependency advisories.
- **Current status:** Open / External configuration required.

### S-05 — Room multi-tenant DAO mutation and lookup scoping enforced

- **Finding ID:** S-05 (Added & Resolved)
- **Severity:** High (cross-tenant local SQLite modification/read IDOR)
- **File paths:**
  - `app/src/main/java/space/altavox/data/local/PosDaos.kt` (`OfflineSaleQueueDao`, `ParkedCartDao`, `OutboxEventDao`, `SimulationScenarioDao`, `OfflineExpenseQueueDao`, `ServiceOrderDao`)
  - `app/src/main/java/space/altavox/data/local/EventDao.kt` (`markUploading`, `markAcked`, `recordAttemptFailure`)
  - `app/src/main/java/space/altavox/data/remote/PosRepository.kt`, `app/src/main/java/space/altavox/data/automation/LocalEventBus.kt`, `app/src/main/java/space/altavox/data/automation/N8nAutomationRepository.kt`, `app/src/main/java/space/altavox/ui/PosViewModel.kt`
- **Root cause:** Update/delete/find-by-id queries in Room DAOs matched only primary key `localId`/`id` without `AND businessId = :businessId`.
- **Fix:** Added mandatory `businessId: String` parameters and `AND businessId = :businessId` predicates across all queue/outbox/cart/scenario/service-order DAO mutations and lookups, and updated all repository, worker, ViewModel, and test callers.
- **Verification:** `:app:compileDebugKotlin` **Passed** across all callers; full Robolectric Room runtime tests remain **Blocked** offline.
- **Current status:** Fixed in source code.

### S-06 — WebView print surface, HTML escaping, and CSV formula injection hardened

- **Finding ID:** S-06 (Added & Resolved)
- **Severity:** Medium
- **File paths:**
  - `app/src/main/java/space/altavox/ui/export/ReceiptAndExportHelper.kt` (`printHtmlDocument`, `csvCell`, `escapeHtml`)
  - `app/src/main/java/space/altavox/domain/analyst/CsvAndGcsLoader.kt` (`sanitizeCsvCell`, `buildCsvText`)
- **Fix:** Disabled JavaScript, file access, content access, universal/file URL access, enabled SafeBrowsing (API 26+), and blocked external navigation in `printHtmlDocument` `WebViewClient`. Expanded `escapeHtml` to escape `"` and `'`. Prefix-neutralized formula trigger characters (`=`, `+`, `@`, `\t`, `\r`, and `-` unless plain negative decimal literal) across Android CSV exports.
- **Verification:** `SecurityHardeningVerificationTest.csvFormulaNeutralization_blocksFormulaTriggersWhilePreservingNegativeNumbers` and `escapeHtml_neutralizesQuotesApostrophesAndTags` **Passed**.
- **Current status:** Fixed in code and JVM-verified.

### S-07 — Diagnostic sharing and optional telemetry redact sensitive fields

- **Finding ID:** S-07 (Added & Resolved)
- **Severity:** Medium
- **File paths:**
  - `app/src/main/java/space/altavox/domain/telemetry/PrivacySafeAnalytics.kt` (`DiagnosticRedactor`, `PrivacySafeAnalyticsTracker`)
  - `app/src/main/java/space/altavox/data/security/AndroidKeystoreVault.kt` (`analyticsConsentEnabled = false` by default)
  - `app/src/main/java/space/altavox/ui/screens/AboutScreen.kt`, `app/src/main/java/space/altavox/ui/screens/GeneralPreferencesTab.kt`, `app/src/main/java/space/altavox/ui/navigation/PosScaffold.kt`
- **Fix:** Enforced opt-in telemetry consent (off by default), strict property allowlisting, and automated redaction of emails, phone numbers, Bearer tokens, Google API keys, `tin`/`vat`/`password`/`secret`/`token` pairs, and device file paths.
- **Verification:** `SecurityHardeningVerificationTest.diagnosticRedactorAndPrivacyTelemetry_enforceConsentAndStripSensitiveData` **Passed**.
- **Current status:** Implemented and JVM-verified.

## Controls observed

- Firestore rules enforce verified identity, active business membership, granular RBAC permissions, immutable financial records, and `platform_admin` custom claim restrictions.
- Local SQLite queries for queue/cart/outbox/service-order operations now enforce `businessId` predicates at the DAO boundary.
- Exported CSV tables and printed HTML receipts/reports sanitize formula triggers and HTML characters and run inside locked-down non-interactive WebViews.
