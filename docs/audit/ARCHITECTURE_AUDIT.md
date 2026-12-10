# Universal POS — Current Architecture Audit

## Scope and evidence

This report describes the checked-out source tree, not production deployments. The Android Kotlin application is the only module included by the root Gradle settings. A separate Flutter client, Firebase Cloud Functions, Firestore and Storage rules, an AI analyst service, and PostgreSQL/API infrastructure templates also exist. Their presence does not establish runtime parity or production deployment.

The Android client uses Jetpack Compose and `PosViewModel`, with local Room storage and repositories that access Firebase services. The Flutter tree has its own Riverpod/router/sqflite stack and native bridge contracts. Firebase rules provide server-side Firestore authorization. `functions/` contains callable/API logic; `infra/` and `universal_pos/backend/` are separate companion code and schema surfaces, not proof that the Android client uses PostgreSQL.

The audit examined the Android runtime and current database/sync/payment code, Firestore rules and tests, Cloud Functions tests, Flutter CI configuration, and the repository's existing architecture/security documentation. It is not a penetration test, production deployment review, or certification of external gateways.

## Runtime map

| Surface | Current responsibility | Evidence / boundary |
|---|---|---|
| Android UI and state | Compose screens, navigation, `PosViewModel`, delegates | `app/src/main/java/space/altavox/ui/` |
| Android local persistence | Room `AppDatabase` v16; product/cache, queued sales/expenses, parked carts, outbox | `app/src/main/java/space/altavox/data/local/AppDatabase.kt` |
| Android cloud access | Firebase Auth/Firestore and callable Functions through repositories | `app/src/main/java/space/altavox/data/remote/PosRepository.kt` |
| Background work | WorkManager schedules retries; currently drains configured n8n outbox events | `app/src/main/java/space/altavox/nativebridge/services/BackgroundSyncService.kt` |
| Authorization | Firestore rules, verified identity, active membership, permission checks; platform elevation uses a custom claim | `firestore.rules` |
| Flutter | A distinct client with separate state, local database, sync and platform bridge implementations | `universal_pos/` |
| Backend and services | Cloud Functions, AI analyst service, PostgreSQL/OpenAPI templates | `functions/`, `services/ai-data-analyst/`, `infra/` |

## Current validation snapshot

| Check | Result |
|---|---|
| `:app:compileDebugKotlin --no-daemon` | Passed. Gradle warned that `google-services.json` is missing; a Kotlin compile does not validate Firebase runtime configuration. |
| `functions` `npm test` | 29 passed, 0 failed, 3 emulator-dependent tests skipped. |
| Targeted `BusinessAutopilotEngineTest` | 5 passed. |
| Focused Room and staff governance tests | 10 passed (6 startup/database tests and 4 staff-governance Compose tests). The Gradle test timeout was raised from 2 to 10 minutes so the selected Robolectric tests can complete. |
| Firestore emulator tests | 35 passed, 0 failed after restoring root npm dependencies. |
| Flutter analyze/tests | Not run: `flutter` is not available on the current PATH. |

Do not treat the older root-level architecture report's historical test totals or Room version as current validation. This report supersedes that snapshot for the current worktree.

## Findings

### A-01 — Scheduled sync omits the foreground offline-sale synchronization path

- **Severity:** High / P1
- **File and lines:** `app/src/main/java/space/altavox/nativebridge/services/BackgroundSyncService.kt:26-70`; `app/src/main/java/space/altavox/data/remote/PosRepository.kt:4213-4320`; `app/src/main/java/space/altavox/ui/PosViewModel.kt:2593-2627`
- **Observed behavior:** `PosSyncWorker` reads queued sales and includes their count in its result, but drains only configured n8n outbox events. A separate foreground `syncOfflineQueueNow()` path invokes `PosRepository.syncPendingOfflineSales(...)`, which commits through `completeSaleAtomic` and updates queue state.
- **Reproduction:** Queue an offline sale and run its WorkManager sync request; the worker does not invoke the sale repository path. Then trigger the app's foreground sync action while online and inspect the sale submission result and local queue status.
- **Business impact:** Scheduled background retries do not provide end-to-end sale synchronization. Sales remain queued until the foreground path runs, reducing recovery reliability after app termination or unattended reconnection.
- **Recommended correction:** Share one server-authoritative, idempotent sale-sync pipeline between foreground and WorkManager paths, with durable transaction IDs, server acknowledgement, retry/dead-letter states, and explicit conflict reconciliation. Retain the local record until the server confirms the exact transaction.
- **Verification:** Add worker/repository integration tests for online sync, duplicate retry, server timeout after commit, app restart, and conflicting stock; confirm server and local records reconcile.
- **Status:** Open.

### A-02 — Native Android and Flutter are separate implementations without demonstrated parity

- **Severity:** High
- **File and lines:** `settings.gradle.kts:27`; `universal_pos/pubspec.yaml:1-10`; `.github/workflows/quality.yml:39-52`
- **Observed behavior:** Gradle includes the native Android app, while CI separately analyzes/tests the Flutter tree. They have separate domain/state/persistence stacks. No cross-client contract test in the inspected CI proves parity for authorization, checkout, or synchronization.
- **Reproduction:** Inspect root Gradle modules, Flutter dependencies, and the separate CI jobs; compare the clients' persistence and sync implementations.
- **Business impact:** A feature or policy fix can ship in one client but not another, and platform-specific behavior may be advertised without verification.
- **Recommended correction:** Publish a versioned shared API/domain contract and define which client is the supported production source of truth. Add contract and parity tests before advertising equivalent behavior.
- **Verification:** CI should validate shared request/response fixtures and authorization expectations against both clients; publish a per-platform capability matrix.
- **Status:** Open.

### A-03 — Room schema snapshots are disabled

- **Severity:** Medium
- **File and lines:** `app/src/main/java/space/altavox/data/local/AppDatabase.kt:10-28`
- **Observed behavior:** Room schema version is 16 and `exportSchema` is false. Migration code exists, but generated versioned schema snapshots are not enabled at the database declaration.
- **Reproduction:** Inspect the `@Database` declaration and build configuration; no checked-in Room schema history is produced from that declaration.
- **Business impact:** Reviewers and migration tests have less reliable evidence of schema evolution, increasing the risk of data loss during upgrades.
- **Recommended correction:** Enable Room schema export to a version-controlled location and add migration tests from every supported prior version.
- **Verification:** CI builds exported schemas, checks migration paths, and runs integrity assertions against representative old databases.
- **Status:** Open.

### A-04 — Firebase runtime configuration is absent in this checkout

- **Severity:** Medium / external configuration
- **File and lines:** `scripts/with-firebase-config.bat:20-25`; `app/google-services.json` is absent; the Android compile emitted the Google Services Plugin warning.
- **Observed behavior:** Kotlin compilation succeeds, but no Google Services configuration was available in the standard app source locations during the build.
- **Reproduction:** Run `:app:compileDebugKotlin`; observe the missing-file warning from `processDebugGoogleServices`.
- **Business impact:** Firebase-backed sign-in, Firestore, and AI behavior cannot be validated against a configured app in this environment.
- **Recommended correction:** Supply the correct Firebase client configuration through the documented protected build injection mechanism. Keep it out of source control and verify package/signing restrictions.
- **Verification:** Build with the configured injection script, then run Firebase Auth/Firestore integration tests on an emulator or staging project.
- **Status:** Blocked by external configuration.

## Architecture decision

Keep existing local merchant data and Firebase authorization boundaries. Do not treat the PostgreSQL/OpenAPI templates as the active source of truth until a deployed service and migration plan are verified. Resolve the offline sale sync gap and define cross-client contracts before expanding ERP scope.
