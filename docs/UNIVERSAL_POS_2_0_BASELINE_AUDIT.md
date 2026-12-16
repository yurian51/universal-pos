# Universal POS 2.0 — Baseline Engineering Audit

- **Date:** 2026-12-16
- **Organization:** ALTAVOX TECH
- **Product:** Universal POS (`space.altavox.universalpos`)
- **Target Repository:** `https://github.com/yurian51/universal-pos`
- **Active Environment:** Cloud Android workspace (no `.git` metadata, no `gh` CLI, no `node`/`npm` on `PATH`, no Android Emulator/ADB)

## 1. Environment & Access Limitations (Verified)

| Capability | Status | Evidence |
| --- | --- | --- |
| Git repository metadata (`.git`) | Unavailable | Workspace is not a git checkout; local `git` cannot inspect branches, commit history, or create commits/branches. |
| GitHub CLI (`gh`) / remote API | Unavailable | `gh` CLI is not installed; remote `main`, active branches, open PRs (including PR #43 referenced in `docs/MASTER_UPGRADE_PLAN.md`), and live GitHub Actions logs cannot be inspected directly. |
| Node.js / npm | Unavailable | Neither `node` nor `npm` is on `PATH`. `firestore.test.js`, `functions` Node tests, `services/ai-data-analyst` tests, and `package-lock.json` generation cannot run locally in this container. |
| Firebase CLI | Available (`15.39.0`) | `/usr/local/bin/firebase` is present; Firestore rules deployment uses the workspace provisioning service (`DeployRules`). |
| Gradle / JDK | Available | Gradle `9.3.1` via `./gradlew` (`gradle/wrapper/gradle-wrapper.properties`); JVM and Robolectric 4.16.1 unit tests run locally. |
| Android Emulator / ADB | Unavailable | Instrumented tests under `app/src/androidTest/` cannot run in this environment. |

## 2. Top Five Highest-Risk Engineering Problems

1. **Broken CI/CD Pipelines & Debug Release Overwriting Latest Signed Release (`P0`)**
   - `package-lock.json` is missing at the repository root, `functions/`, and `services/ai-data-analyst/`. Previously, `.github/workflows/quality.yml:65-67,81-83` (`cache: npm`, `npm ci`, `npm audit`) and `.github/workflows/android-release.yml:401` (`npm ci`) would fail unconditionally on GitHub Actions.
   - `.github/workflows/build-apk.yml:217-221` built a debug APK signed with a temporary keystore on push to `main` (without running tests or lint) and published it to GitHub Releases with `--latest`, overwriting `android-release.yml`'s signed release (`make_latest: true`).
   - `.github/workflows/android-release.yml:262` invoked bare `apksigner verify` without locating `apksigner` under Android SDK `build-tools`.
   - `app/src/test/java/space/altavox/platform/AltavoxPlatformTests.kt:160` called `.performClick()` on `about_technical_details_toggle` without `.performScrollTo()` first, failing line 162 in Robolectric and blocking `android-release.yml:199` (`:app:testDebugUnitTest`).
   - `app/build.gradle.kts:174` set `failFast = true`, masking subsequent unit test failures after the first failure.
   - *P0 remediation applied in this pass* (see Section 5). Remaining: commit `package-lock.json` lockfiles from a Node-equipped workstation, verify `android-startup.yml:57` SDK `platforms;android-36.1` alignment if auto-download is disabled, and run live CI on GitHub.

2. **Offline Sale Sync Authorization Bypass, Missing Concurrency Lock & Unbounded Collection Scan (`P0`)**
   - `app/src/main/java/space/altavox/data/remote/PosRepository.kt:5520` hardcoded `managerPinOverrideAuthorized = true` when replaying every queued offline sale through `completeSaleAtomic`. That bypassed online customer `creditEligible`, `ON_HOLD`/`SUSPENDED`, and `creditLimitMinor` checks (`PosRepository.kt:4797-4807`) as well as RBAC checks (`PosRepository.kt:4447-4474`), and stamped `PIN_OVERRIDE_APPROVED` onto audit logs (`PosRepository.kt:5044`) even when no manager PIN had been entered.
   - `syncPendingOfflineSales` (`PosRepository.kt:5444`) lacked a concurrency mutex (unlike `offlineExpenseSyncMutex` at `PosRepository.kt:222`), allowing overlapping `PosViewModel` and `PosSyncWorker` replays to race on pending rows and receipt numbering.
   - `PosRepository.kt:5459-5462` performs an unbounded full-collection read of `businesses/{id}/sales` on every offline sync solely to compute `maxExisting + 1L` for `receiptNumber`, creating read-cost, latency, memory, and multi-terminal duplicate-number risks at scale.
   - `BackgroundSyncService.kt:258` used `ExistingWorkPolicy.REPLACE` on `triggerImmediateSync`, cancelling an actively running sync worker whenever another event triggered sync, and required battery-not-low (`BackgroundSyncService.kt:282`) even for immediate checkout sync.
   - `PosRepository.kt:5510` passes `activeCashSessionId = null` when replaying offline sales, disconnecting offline cash sales from their originating shift session.
   - *P0 remediation applied:* added `offlineSaleSyncMutex`, changed `managerPinOverrideAuthorized` to `false`, extracted `OfflineSaleSyncPolicy` to route credit/RBAC/PIN/stock/unverified-payment rejections to `RECONCILIATION_REQUIRED`, rethrew `CancellationException`, switched immediate WorkManager policy to `APPEND_OR_REPLACE`, and exempted immediate sync from `requiresBatteryNotLow`. *Remaining:* replace the unbounded `sales` scan with a transactional server/document counter, add persisted offline-override provenance if offline manager PIN approval is required, and link replayed cash sales to their originating cash session.

3. **Firestore Database ID Drift in Cloud Functions & Volatile Automation/Payment State (`P0`)**
   - `firebase.json:7`, `app/src/main/res/values/firebase_applet_config.xml:3`, and `scripts/release-manifest-core.js:3` target `ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605`.
   - Before this pass, `functions/platform-admin.js:10` hardcoded `ai-studio-android-universa-faa3f273-73f6-4e4b-835b-a5c998f61f48` and ignored `process.env.FIRESTORE_DATABASE_ID` (contradicting `docs/ALTAVOX_ECOSYSTEM_INTEGRATION_REPORT.md:43`). `functions/index.js:11` and `functions/scripts/migrate-manager-pin.js:9` also defaulted to `faa3f273-...`. Note that `.github/workflows/android-release.yml:423,432` sets `FIRESTORE_DATABASE_ID` in the shell step for `publish-release-manifest.js`, not as a Cloud Functions runtime `.env` variable.
   - `N8nAutomationRepository.kt:87-98` stores `connectionConfigs`, `paymentConfigsByTenant`, workflows, executions, versions, approvals, audit logs, translation tasks/audits, language packs, localization policies, and country profiles solely in RAM `ConcurrentHashMap`s. Only encrypted secrets (`n8n_vault_<orgId>.enc`) persist to disk (`N8nAutomationRepository.kt:143-168`). After any restart or in a cold-start `PosSyncWorker`, `getConnectionConfig(businessId).baseUrl` is blank so outbox delivery to n8n is silently skipped (`BackgroundSyncService.kt:135-143`).
   - `PaymentGatewayRegistry.bindPersistentStore(...)` was only called lazily inside `AppModule.provideN8nAutomationRepository` (`AppModule.kt:119`). Callbacks arriving before `N8nAutomationRepository` was instantiated fell back to volatile in-memory deduplication (`PaymentAdapter.kt:246-261`).
   - *P0 remediation applied:* updated `functions/platform-admin.js` and `functions/index.js` to honor `process.env.FIRESTORE_DATABASE_ID` and align `DEFAULT_DATABASE_ID` to `d0ae9c0b-...`; eagerly bound `RoomPaymentCallbackIdempotencyStore` in `DatabaseModule.provideAppDatabase` and `PosSyncWorker.doWork`. *Remaining:* update `functions/scripts/migrate-manager-pin.js` and `FirestoreEmulatorTestBase.kt`, run `functions` Node tests where Node is available, configure `FIRESTORE_DATABASE_ID` in deployed Cloud Functions env if targeting another database, and persist non-secret automation/payment configs durably in Room/Firestore.

4. **Release Security Surface & Missing Room Schema Governance (`P0`)**
   - `app/build.gradle.kts:142` declared `implementation(libs.firebase.appcheck.debug)` because `AppCheckInit.kt:8` imported `DebugAppCheckProviderFactory` inside `app/src/main/`, bundling the debug App Check library into release builds.
   - `AppDatabase.kt:43` had `exportSchema = false` with no KSP `room.schemaLocation` configured and no committed schema JSON snapshots across 22 schema versions / 26 entities.
   - Cloud Functions callables (`functions/index.js`, `functions/platform-admin.js`) verify `request.auth` (and email verification / admin records), but none specify `enforceAppCheck: true`.
   - `firestore.rules` sits at 196,371 bytes of source after the prior DRY refactor (recently deployed under the 256,000-byte compiled executable limit). Adding unrefactored rules risks hitting the ceiling again.
   - `storage.rules:23-61` scopes catalog images under `/users/{uid}/businesses/{businessId}/...` with `request.auth.uid == uid`, preventing other active staff members of the same business from deleting or reading via authenticated Storage SDK without tokenized URLs.
   - `services/ai-data-analyst/server.ts` enforces strict path/UUID checks on `/output/:runId/charts/:chartFile` (lines 299-326) and `GCS_ALLOWED_BUCKETS` allowlisting on `/api/download-file` (lines 555-594), but exposes its HTTP routes without built-in authentication (relying entirely on network perimeter/IAM).
   - *P0 remediation applied:* split `AppCheckDebugProvider.kt` into `app/src/debug/` and `app/src/release/`, moved `firebase-appcheck-debug` to `debugImplementation`, enabled `exportSchema = true` with KSP `room.schemaLocation = "$projectDir/schemas"`, and capped `InlineCatalogImageFetcher` inline Base64 URI length at `CatalogImageStoragePath.MAX_DATA_URI_CHARS`. *Remaining:* evaluate Play Integrity App Check for Play Store release builds (currently reCAPTCHA via `firebase_applet_config.xml:4`), enable `enforceAppCheck: true` on callables once clients and CI are verified, add authentication/IAM enforcement before deploying `services/ai-data-analyst`, and plan `firestore.rules` consolidation.

5. **Monolithic God-Objects, Split Checkout Authority & Unwired Companion Backends (`P1`)**
   - Core files are heavily concentrated: `PosRepository.kt` (8,607 lines), `PosViewModel.kt` (5,470+ lines), `PosScaffold.kt` (2,175+ lines), `ReceiptAndExportHelper.kt` (1,523 lines), `UniversalInvoiceTemplates.kt` (1,400+ lines), `N8nAutomationRepository.kt` (1,047 lines), `AppDatabase.kt` (797 lines).
   - Primary online checkout executes inside a client-side Firestore transaction (`PosRepository.completeSaleAtomic`), while `functions/complete-cash-sale.js` implements a separate server-side cash-sale callable.
   - `infra/postgres/` (`001_initial_schema.sql`, `002_intelligence_and_engines.sql`, `003_business_suite_expansion.sql`) uses integer/exact money types (no `DOUBLE PRECISION`/`FLOAT`/`REAL` detected) and defines row-level security policies (`ENABLE ROW LEVEL SECURITY`), alongside `infra/openapi.yaml`, `docker-compose.yml`, and `Dockerfile.api`, but has no deployed API server connected to the Android client.
   - Live mobile-money (M-Pesa, Airtel Money, Mixx by Yas, HaloPesa, AzamPesa), card terminal, and TRA VFD / KRA eTIMS / URA EFRIS external network gateways are not configured; adapters correctly fail closed (`PENDING_VERIFICATION` / `RECONCILIATION_REQUIRED` / `NOT_CONFIGURED`) without fabricating approvals.
   - `universal_pos/` (Flutter companion) and `app/` (Android native) coexist in the repo without cross-platform contract drift verification in CI.

## 3. Baseline Inventory (24-Area Matrix)

| # | Audit Area | Key Files & Facts |
| --- | --- | --- |
| 1 | Repository & Git State | No `.git` directory or `gh` CLI in workspace; `metadata.json` (`Universal POS`) preserves `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`. |
| 2 | Build, Gradle & SDK | AGP `9.1.1`, Kotlin `2.2.10`, KSP `2.3.5`, Gradle `9.3.1`, `compileSdk 36.1`, `minSdk 26`, `targetSdk 36`, `versionCode 3`, `versionName "1.2.0"`, Java 11 source/target. |
| 3 | Libraries & BOMs | Compose BOM `2024.09.00`, Firebase BOM `34.17.0`, Room `2.7.0`, Hilt `2.59.2`, Coil `2.7.0`, WorkManager `2.10.0`, Robolectric `4.16.1`, ML Kit barcode/text/translate, CameraX, Play App Update. |
| 4 | Modules & Companion Stacks | Single Android module `:app`, Cloud Functions (`functions/`), companion Flutter app (`universal_pos/`), Node/React service (`services/ai-data-analyst/`), research agent (`services/pos-research-agent/`), Postgres/OpenAPI/n8n blueprints (`infra/`). |
| 5 | CI/CD Workflows | 5 workflows in `.github/workflows/`: `android-release.yml` (445 lines), `build-apk.yml` (275 lines), `quality.yml` (100 lines), `android-startup.yml` (87 lines), `pos-research-agent.yml` (36 lines). P0 fixes applied to first three. |
| 6 | Documentation & Drift | 29 files in `docs/` + 5 in `docs/audit/`. Stale references found: `docs/ARCHITECTURE_AUDIT.md:20` lists Room v5 and `faa3f273-...`; `docs/ALTAVOX_ECOSYSTEM_INTEGRATION_REPORT.md:43` claimed `functions/platform-admin.js` read `FIRESTORE_DATABASE_ID` (now fixed to match). |
| 7 | Android Architecture | MVVM + Hilt + Jetpack Compose. `UniversalPosApplication` handles deferred restore + Coil `ImageLoaderFactory`. `PosRepository` and `PosViewModel` act as god-objects. |
| 8 | Room Database & Migrations | `AppDatabase` (`universal_pos_offline.db`), `APP_DATABASE_VERSION = 23`, 26 entities, 20 DAOs, contiguous `MIGRATION_2_3..MIGRATION_22_23`, `.fallbackToDestructiveMigrationFrom(1)` only. `PosDatabase` is a typealias to `AppDatabase`. Schema export enabled (`app/schemas/.../22.json`, `23.json`). |
| 9 | Firestore Config & Rules | Named DB `ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605` (`firebase.json:7`, `firebase_applet_config.xml:3`). `AppModule.kt:48` uses named DB with 100 MB persistent cache. `firestore.rules` (196 KB source) recently deployed under 256 KB compiled limit; fail-closed default `allow read, write: if false;`. |
| 10 | Cloud Storage Rules | `storage.rules` (78 lines): verified owner UID checks, safe segment regex, JPEG/PNG MIME checks, 768 KB–2 MB size limits. Owner-only paths restrict multi-staff writes/deletes. |
| 11 | Cloud Functions | `functions/index.js` (397 lines), `functions/platform-admin.js` (245 lines), `complete-cash-sale.js` (161 lines), `checkout-preview.js`, `checkout-totals.js`, `manager-pin.js` (`scrypt` + `timingSafeEqual`), `portal-core.js`. All use `onCall` with `request.auth` checks; no `enforceAppCheck: true`. Default DB ID now aligned to `d0ae9c0b-...`. |
| 12 | PostgreSQL & OpenAPI | `infra/postgres/001..003` (RLS enabled, no float/real/double money types found) + `infra/openapi.yaml` (45 KB). Blueprints only; not connected to `:app`. |
| 13 | Flutter Companion | `universal_pos/` has both `test/` and `tests/`; `quality.yml:51` runs `flutter test tests` only. Not executed in this container. |
| 14 | AI Data Analyst Service | `services/ai-data-analyst/server.ts` (1,537 lines). Safe chart path validation and `GCS_ALLOWED_BUCKETS` proxy allowlist; no built-in route auth; missing `package-lock.json`. |
| 15 | Authentication & App Check | Zero `signInAnonymously` or `signInWithEmailAndPassword` in `app/src/main/`. Google Sign-In via Credential Manager (`androidx.credentials` + `googleid`). Release uses `RecaptchaAppCheckProviderFactory` (`firebase_applet_config.xml:4`); `firebase-appcheck-debug` now restricted to `debugImplementation`. |
| 16 | RBAC & Tenant Isolation | `RolePermissionMatrix` checked in `PosRepository` and `N8nAutomationRepository`; Room DAOs enforce `businessId` scoping. Offline sync hardcoded PIN bypass removed in this pass. |
| 17 | Money & Pricing Math | `domain/finance/` has zero `Double`/`Float` money fields; uses `Long` minor units and `BigDecimal` rounding (`PosCalculatorTest`, `TraFiscalAndFxTests`). Double-entry accounting enforced (`AccountingEngine`). |
| 18 | Payments & Idempotency | `PaymentAdapter.kt` covers Cash, M-Pesa, Airtel Money, Mixx by Yas, HaloPesa, AzamPesa, Bank Transfer, Card, Customer Credit. Never fabricates external confirmations. `RoomPaymentCallbackIdempotencyStore` now bound eagerly in `DatabaseModule` and `PosSyncWorker`. |
| 19 | Fiscalization (TRA/KRA/URA) | `TraFiscalEngine.kt` builds canonical SHA-256-digested JSON payloads and Z-report summaries; never marks unconfigured/unsigned receipts `FISCALIZED`. No live VFD HTTP submission. |
| 20 | Offline Sync & Outbox | `LocalEventBus` uses `outboxDrainMutex`, interrupted-upload recovery, `OutboxBackoff`, and `DEAD_LETTER`. `PosSyncWorker` syncs sales, expenses, debt payments, catalog images, and outbox. `PosRepository.syncPendingOfflineSales` now mutex-protected; `triggerImmediateSync` uses `APPEND_OR_REPLACE`. `N8nAutomationRepository` configs remain in-memory only. |
| 21 | Backup, Restore & Crypto | `DeviceBackupRestoreManager.kt` + `PortableBackupArchive.kt` + `AndroidKeystoreVault.kt` (AES-GCM, SHA-256, `ownerUid` scope, `PRAGMA integrity_check`, schema v12–v22 check, Room identity hash, WAL checkpoint, rollback recovery). Note: staged `pending-device-restore.pkg` is plaintext SQLite inside `noBackupFilesDir` until next startup install. |
| 22 | Image Pipeline & Caching | `CatalogImageLoaderFactory.kt` (80 MB disk, 18% memory, RGB_565, bounded OkHttp, `InlineCatalogImageModel` FNV-1a key, `handleTrimMemory`) + `CatalogImageLifecycleRepository.kt` (staging, orphan cleanup, compact inline fallback). `resolveCatalogImageModel` is unused in `app/src/main`. Inline fetch length guard added in this pass. |
| 23 | Exports, Printing & Telemetry | `ReceiptAndExportHelper.kt` WebView disables JS, file/content/universal URL access, blocks navigation, enables SafeBrowsing. `escapeHtml` escapes quotes/tags; CSV neutralizes formulas; `DiagnosticRedactor` + opt-in `PrivacySafeAnalyticsTracker` strip PII/secrets. |
| 24 | Permissions, Signing & Play Policy | `AndroidManifest.xml`: `allowBackup="false"`, `FileProvider` `exported="false"`, no `READ_EXTERNAL_STORAGE`/`READ_MEDIA_*`. Declares Bluetooth/Location/Camera/Audio/NFC/Biometric/Notifications. Release enables R8 minification & resource shrinking; `debugConfig` and `release` `signingConfigs` untouched. |

## 4. Feature Classification Matrix

| Feature / Subsystem | Status | Notes |
| --- | --- | --- |
| Android Debug Build (`:app:assembleDebug`) | `IMPLEMENTED AND VERIFIED` | Verified via `compile_applet` (see `walkthrough.md`). |
| Android Signed Release Build & AAB | `BLOCKED BY EXTERNAL CONFIGURATION` | Requires `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, and `GOOGLE_SERVICES_JSON_BASE64` in GitHub Actions. |
| Room Schema v2–v23 Migrations | `IMPLEMENTED AND VERIFIED` | `AppDatabaseMigrationTest` (including `MIGRATION_22_23` idempotency) & `PosDatabaseMigrationTest` pass on Robolectric. |
| Room Exported Schema JSON (`v22`, `v23`) | `IMPLEMENTED AND VERIFIED` | Exported via KSP `room.schemaLocation` (`v2–v21` historical JSONs are not retroactively committed). |
| Double-Entry Accounting & Minor-Unit Math | `IMPLEMENTED AND VERIFIED` | `PosCalculatorTest` & `TraFiscalAndFxTests` pass; zero float money fields in `domain/finance`. |
| Customer Credit, Partial Payments & Debt Reminders | `PARTIALLY IMPLEMENTED` | Entities, migrations (v21→v22), queues, and sync exist; full end-to-end Firestore emulator replay tests not yet run locally. |
| Multi-Branch Stock Transfers | `IMPLEMENTED BUT UNVERIFIED` | Room cache (`v20→v21`) and UI/repo code exist; live multi-device Firestore sync requires emulator/cloud verification. |
| Offline Sale Sync Queue & Reconciliation Policy | `IMPLEMENTED AND VERIFIED` | Mutex, `managerPinOverrideAuthorized = false`, `OfflineSaleSyncPolicy`, and bounded 25-doc receipt query implemented and unit-tested. |
| Offline-to-Online Bounded Receipt Sequencing | `IMPLEMENTED AND VERIFIED` | `OfflineSaleReceiptSequencer` queries top 25 matching `receiptNumber` docs with `firestore.indexes.json` composite index and `DocumentSequenceDao` fallback on `FAILED_PRECONDITION` (deploy index before production load). |
| Offline Sale Cash-Session Linkage | `IMPLEMENTED AND VERIFIED` | `cashSessionId` persisted via `MIGRATION_22_23`, passed into `completeSaleAtomic` on replay (only updates still-open shifts), and logged as `origSession=` in sync notes. |
| Payment Callback Replay Idempotency | `IMPLEMENTED AND VERIFIED` | `RoomPaymentCallbackIdempotencyStore` bound eagerly in `DatabaseModule` and `PosSyncWorker`. |
| Live Mobile Money & Card Gateways | `BLOCKED BY EXTERNAL CONFIGURATION` | Merchant credentials/webhook infrastructure absent; adapters fail closed as `PENDING_VERIFICATION`. |
| TRA VFD / KRA eTIMS / URA EFRIS Payload Builder | `IMPLEMENTED AND VERIFIED` | Canonical payload + SHA-256 digest tested; live authority submission is `BLOCKED BY EXTERNAL CONFIGURATION`. |
| n8n Transactional Outbox (`LocalEventBus`) | `IMPLEMENTED AND VERIFIED` | `outboxPublishMutex` serializes dedupe+insert alongside `outboxDrainMutex`; tested in `SettingsEventBusAndReceiptRobolectricTest`. |
| n8n Connection & Payment Config Persistence | `IMPLEMENTED AND VERIFIED` | Non-secret connection, payment provider, and country configs persist atomically in `AutomationConfigStore` (`n8n_config_<orgId>.json`); secrets stay in `AndroidKeystoreVault`. Workflows/audit logs remain in memory. |
| Device Encrypted Backup & Portable Archive | `IMPLEMENTED AND VERIFIED` | Staged `pending-device-restore.pkg` now uses streaming AES-256-GCM envelope encryption (v2) with legacy v1 read support; `DeviceBackupRestoreManagerTest` passes. |
| Catalog Image Processing & Caching | `IMPLEMENTED AND VERIFIED` | `CatalogImageLifecycleRepositoryTest`, `CatalogImageProcessorTest`, `CatalogImageUtilsTest`, and oversized inline guard pass. |
| Firestore Security Rules Deployment | `IMPLEMENTED BUT UNVERIFIED` | Deployed live via `DeployRules` (< 256 KB compiled); `firestore.test.js` cannot execute locally without Node.js. |
| Cloud Functions (`functions/`) | `IMPLEMENTED BUT UNVERIFIED` | Database ID aligned in `index.js` and `platform-admin.js`; `node --test` and deployment require Node.js / GitHub Actions. |
| Server-Authoritative Cash Checkout Callable | `PARTIALLY IMPLEMENTED` | `functions/complete-cash-sale.js` exists, but primary POS flow still writes via client transaction `PosRepository.completeSaleAtomic`. |
| PostgreSQL Backend & OpenAPI Server | `DOCUMENTED ONLY` | SQL schemas and `openapi.yaml` exist under `infra/`; no deployed API runtime connected to Android. |
| Flutter Companion App (`universal_pos/`) | `IMPLEMENTED BUT UNVERIFIED` | Flutter SDK unavailable in container; `quality.yml` runs only `tests/` (not `test/`). |
| AI Data Analyst Companion Service | `IMPLEMENTED BUT UNVERIFIED` | Source exists; Node.js unavailable locally; lacks built-in HTTP route authentication. |
| Automated CI Secret Scan (`gitleaks`) | `IMPLEMENTED BUT UNVERIFIED` | Configured in `quality.yml:26-35`; executes on GitHub Actions. |
| Instrumented UI Tests (`androidTest/`) | `NOT IMPLEMENTED` | Only placeholder `ExampleInstrumentedTest.kt` exists; no emulator in container. |

## 5. Summary of P0 Remediations Applied (2026-12-16)

- `.github/workflows/build-apk.yml`: changed debug APK release publish from `--latest` to `--prerelease --latest=false`.
- `.github/workflows/quality.yml`: guarded `npm ci` / `npm audit` and removed `cache: npm` when `package-lock.json` is absent.
- `.github/workflows/android-release.yml`: resolved `apksigner` dynamically from Android SDK `build-tools` and guarded root `npm ci` when `package-lock.json` is absent.
- `functions/platform-admin.js` & `functions/index.js`: honored `process.env.FIRESTORE_DATABASE_ID` and aligned `DEFAULT_DATABASE_ID` to `ai-studio-android-universa-d0ae9c0b-36a0-436b-a415-82a818a9e605`.
- `app/build.gradle.kts`, `AppCheckInit.kt`, `app/src/debug/.../AppCheckDebugProvider.kt`, `app/src/release/.../AppCheckDebugProvider.kt`: moved `firebase-appcheck-debug` to `debugImplementation`; enabled KSP `room.schemaLocation = "$projectDir/schemas"`; set `failFast = false` on Gradle `Test` tasks.
- `app/src/main/java/space/altavox/data/local/AppDatabase.kt`: enabled `exportSchema = true`.
- `app/src/main/java/space/altavox/di/DatabaseModule.kt` & `BackgroundSyncService.kt`: eagerly bound `RoomPaymentCallbackIdempotencyStore` to `PaymentGatewayRegistry`; updated `PosSyncWorker` deferred message to include debt payments; switched `triggerImmediateSync` to `ExistingWorkPolicy.APPEND_OR_REPLACE` and `requireBatteryNotLow = false`.
- `app/src/main/java/space/altavox/data/remote/OfflineSaleSyncPolicy.kt` & `PosRepository.kt`: added `offlineSaleSyncMutex`, stopped passing `managerPinOverrideAuthorized = true` on offline sale replay, routed credit/auth/PIN/stock/unverified-payment rejections to `RECONCILIATION_REQUIRED`, and rethrew `CancellationException`.
- `app/src/main/java/space/altavox/ui/components/CatalogImageLoaderFactory.kt`: rejected inline Base64 data URIs larger than `CatalogImageStoragePath.MAX_DATA_URI_CHARS`.
- `app/src/test/java/space/altavox/platform/AltavoxPlatformTests.kt`: added `.performScrollTo()` before `.performClick()` on `about_technical_details_toggle`.
- `app/src/test/java/space/altavox/data/remote/OfflineSaleSyncPolicyTest.kt`: added Robolectric/JVM regression tests for the offline sync policy, eager persistent callback store binding, oversized inline image guard, and exported Room schema file.

## 6. Summary of v1.2.0 (Build 3) P1 Remediations Applied (2026-12-16)

- `PosEntities.kt` & `AppDatabase.kt`: bumped `APP_DATABASE_VERSION` to `23`, added `cashSessionId` (`TEXT NOT NULL DEFAULT ''`) to `OfflineSaleQueueEntity`, added idempotent `MIGRATION_22_23`, and exported `23.json`.
- `PosRepository.kt`, `OfflineSaleSyncPolicy.kt` & `firestore.indexes.json`: propagated `cashSessionId` into `queueSaleOffline` and back into `completeSaleAtomic` + `origSession=` sync note (only mutating still-open shifts); replaced the unbounded `sales` scan with a bounded 25-document `memberUids` + `receiptNumber` query (`OfflineSaleReceiptSequencer`) backed by a composite index and `FAILED_PRECONDITION` `DocumentSequenceDao` fallback; deleted `n8n_config_*.json` alongside `n8n_vault_*.enc` during local account wipe.
- `AutomationConfigStore.kt` & `N8nAutomationRepository.kt`: added atomic `fsync` + rename persistence for non-secret n8n connection, payment provider, and country compliance configs; secrets remain solely in `AndroidKeystoreVault`.
- `LocalEventBus.kt`: guarded `countDuplicateCorrelation` + `insertEvent` with `outboxPublishMutex`.
- `DeviceBackupRestoreManager.kt`: upgraded `pending-device-restore.pkg` to v2 streaming AES-256-GCM envelope encryption (wrapped 256-bit DEK, `ownerScope` AAD, zeroized DEK) while preserving legacy v1 read support.
- `app/build.gradle.kts`, `.github/workflows/android-release.yml`, `.github/workflows/quality.yml`, `functions/scripts/migrate-manager-pin.js`, `FirestoreEmulatorTestBase.kt`: bumped default version to `1.2.0` (`versionCode = 3`), added unsigned `:app:compileReleaseKotlin` CI gate, materialized temporary `functions/.env` with `EXIT` cleanup during deploy, changed `flutter test tests` to `flutter test test tests`, and aligned remaining stale `faa3f273-...` fallback DB IDs.
