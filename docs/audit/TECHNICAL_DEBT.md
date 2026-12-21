# Universal POS — Technical Debt Register

This register is ordered by financial integrity, security, and operational risk. "Status" reflects the current source snapshot and verified local checks, not a live production deployment.

## TD-01 — Scheduled WorkManager sync now invokes shared offline sales and expenses sync

- **Priority:** P1 / High
- **Evidence:** `app/src/main/java/space/altavox/nativebridge/services/BackgroundSyncService.kt` (`PosSyncWorkerEntryPoint`, `PosSyncWorker.doWork`), `app/src/main/java/space/altavox/data/remote/PosRepository.kt` (`loadBusinessAndActorForSync`, `syncPendingOfflineSales`, `syncPendingOfflineExpenses`)
- **Change made:** Added Hilt `@EntryPoint` injection in `PosSyncWorker` so scheduled background sync checks Firebase Auth state, loads each queued business via `loadBusinessAndActorForSync(businessId)`, executes `PosRepository.syncPendingOfflineSales(...)` and `syncPendingOfflineExpenses(...)` before draining `N8nAutomationRepository` outbox events, and returns `Result.retry()` without deleting or acknowledging unconfirmed local rows when offline or unauthenticated.
- **Verification limitation:** Kotlin compilation passed (`compile_applet`). End-to-end WorkManager execution against live Firebase Firestore/Auth could not run in this environment because `app/google-services.json` is absent and Android emulator/Robolectric runtime jars are unavailable offline.
- **Status:** Fixed in code; live integration verification blocked by missing external Firebase config.

## TD-02 — Payment callback idempotency migrated from process-local memory to Room persistence (Android client)

- **Priority:** P0 / High
- **Evidence:** `app/src/main/java/space/altavox/data/local/PosEntities.kt` (`ProcessedPaymentCallbackEntity`), `app/src/main/java/space/altavox/data/local/PosDaos.kt` (`ProcessedPaymentCallbackDao`), `app/src/main/java/space/altavox/data/local/AppDatabase.kt` (`MIGRATION_16_17`), `app/src/main/java/space/altavox/data/automation/RoomPaymentCallbackIdempotencyStore.kt`, `app/src/main/java/space/altavox/di/AppModule.kt`, `app/src/main/java/space/altavox/domain/finance/PaymentWebhookVerificationEngine.kt`, `app/src/main/java/space/altavox/domain/finance/PaymentAdapter.kt`
- **Change made:** Replaced in-memory-only callback tracking with Room table `processed_payment_callbacks` (unique index on `(organizationId, provider, providerTxId, idempotencyKey)`), wired via `RoomPaymentCallbackIdempotencyStore` in `AppModule` and `N8nAutomationRepository`, and scoped `PaymentGatewayRegistry.acceptCallbackOnce(...)` by `organizationId` and `provider`.
- **Verification:** `SecurityHardeningVerificationTest.paymentCallbackIdempotency_persistsAcrossSimulatedRestartAndScopesByOrganization` **Passed** on JVM; Room migration `16 -> 17` test added to `AppDatabaseMigrationTest.kt` (Robolectric offline-blocked).
- **Status:** Android client persistence fixed and JVM-verified; server-side Firestore transaction ledger still required when live gateway webhooks are deployed.

## TD-03 — Financial year close is validation-only

- **Priority:** P1 / High
- **Evidence:** `app/src/main/java/space/altavox/domain/finance/FinancialYearClosingEngine.kt` (`19-21`)
- **Status:** Open; UI/docs present this accurately as a pre-close readiness review.

## TD-04 — Historical Room schema snapshots and end-to-end migration evidence remain incomplete

- **Priority:** P1 / Medium
- **Evidence:** `app/src/main/java/space/altavox/data/local/AppDatabase.kt` currently declares `APP_DATABASE_VERSION = 23` and `exportSchema = true`; the checked-in schema directory currently exposes `23.json` only.
- **Status:** Partially mitigated. Schema export is enabled, but historical snapshots for supported upgrade paths and full database migration tests still need to be checked in and verified. The migration-chain test and selected migration tests are not a substitute for opening representative old database files and validating retained records, indices, constraints, and foreign keys across every supported upgrade path.

## TD-05 — Firestore emulator dependencies must be restored before local rule tests

- **Priority:** P1 / Medium
- **Evidence:** `firestore.test.js`, root `package.json`
- **Status:** Open in environments without running Firebase Firestore emulator (`fetch failed` when emulator is not running).

## TD-06 — Firebase runtime configuration is unavailable in this checkout

- **Priority:** P1 / Medium, external blocker
- **Evidence:** `:app:processDebugGoogleServices` reports `File google-services.json is missing.`
- **Status:** Blocked by external configuration (`app/google-services.json` must be supplied via secure build configuration, never committed).

## TD-07 — Flutter quality gates cannot be reproduced locally

- **Priority:** P2 / Medium
- **Evidence:** `.github/workflows/quality.yml:39-52`; Flutter CLI absent from `PATH`.
- **Status:** Blocked by missing toolchain.

## TD-08 — Root documentation synchronization

- **Priority:** P2 / Medium
- **Status:** Documentation updated alongside `PosSyncWorker` fix and Room `APP_DATABASE_VERSION = 17`.

## TD-09 — High-severity advisories in root development dependencies

- **Priority:** P2 / Medium
- **Evidence:** Root `package.json` / `package-lock.json`
- **Status:** Open for dev dependencies; production dependency audit was clean in earlier review.
