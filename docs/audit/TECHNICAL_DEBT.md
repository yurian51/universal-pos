# Universal POS — Technical Debt Register

This register is ordered by financial integrity, security, and operational risk. “Status” refers to the current source checkout and validation snapshot, not a production deployment.

## TD-01 — Scheduled sync does not invoke the offline-sale upload/acknowledgement path

- **Priority:** P1 / High
- **Evidence:** `BackgroundSyncService.kt:26-70`; `PosRepository.kt:4213-4320`; `PosViewModel.kt:2593-2627`
- **Observed behavior:** Foreground sync processes queued sales through `syncPendingOfflineSales`, while `PosSyncWorker` only drains the n8n outbox and reports queued sale counts.
- **Reproduction:** Queue a sale and run the scheduled worker; compare it with the foreground sync action.
- **Impact:** Queued sales are not retried by the scheduled worker and can remain unsynchronized after app termination or unattended reconnection.
- **Remediation:** Invoke one shared server-authoritative sale-sync pipeline from both foreground and WorkManager execution. Never acknowledge or delete a local sale before a matching server receipt.
- **Verification:** Worker integration tests cover retry, app restart, duplicate submission, timeout-after-commit, and stock conflict.
- **Status:** Open.

## TD-02 — Payment callback idempotency is not durable in the registry helper

- **Priority:** P0 / High
- **Evidence:** `app/src/main/java/space/altavox/domain/finance/PaymentAdapter.kt:193-237`
- **Observed behavior:** Callback identifiers are stored in a process-local mutable set.
- **Reproduction:** Mark a callback, recreate the registry/process, and mark the same provider reference again.
- **Impact:** The helper alone cannot prevent replay across restarts or server instances.
- **Remediation:** Use provider event IDs and an atomic server-side idempotency ledger that commits the callback state change once.
- **Verification:** Replayed/concurrent callbacks and process restart leave one financial transition and a durable audit record.
- **Status:** Open; callers must not depend solely on the client helper.

## TD-03 — Financial year close is validation-only

- **Priority:** P1 / High
- **Evidence:** `app/src/main/java/space/altavox/domain/finance/FinancialYearClosingEngine.kt:19-21`
- **Observed behavior:** The engine performs pre-close checks; it does not generate closing journals or enforce a server-side period lock.
- **Reproduction:** Invoke `FinancialYearClosingEngine.review`; the result is a `FinancialYearReview`, with no posting/lock operation in the engine.
- **Impact:** A successful review is not an accounting close and does not prevent backdated postings.
- **Remediation:** Implement an authorized server-enforced close workflow with balanced closing entries, period locks, reversal/reopen controls, and an audit trail.
- **Verification:** Tests prove balanced closing entries, blocked backdating, authorization, idempotent retries, and controlled reopening.
- **Status:** Open; current UI/docs must continue to call this a pre-close review only.

## TD-04 — Room schema history is not exported

- **Priority:** P1 / Medium
- **Evidence:** `app/src/main/java/space/altavox/data/local/AppDatabase.kt:10-28`
- **Observed behavior:** `AppDatabase` is version 16 with `exportSchema = false`.
- **Reproduction:** Inspect the Room declaration and build configuration for schema export.
- **Impact:** Upgrade review and migration testing have less reliable schema artifacts, increasing data migration risk.
- **Remediation:** Enable schema export, check in snapshots, and test upgrades from every supported version without destructive fallback.
- **Verification:** CI validates each migration path, row counts, indexes, and referential/data integrity.
- **Status:** Open.

## TD-05 — Firestore emulator dependencies must be restored before local rule tests

- **Priority:** P1 / Medium
- **Evidence:** `firestore.test.js`, root `package.json`
- **Observed behavior:** The first test attempt stopped before assertions because `@firebase/rules-unit-testing` was missing locally; after `npm ci`, the suite passed 35/35.
- **Reproduction:** Remove/omit installed root dependencies, then run the rules emulator command.
- **Impact:** Local rule tests are not runnable until locked dependencies are restored; CI has an `npm ci` step.
- **Remediation:** Keep dependency restoration before running the emulator test command.
- **Verification:** `npx --yes firebase-tools@13.35.1 emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"` passed 35 tests.
- **Status:** Closed for this checkout; dependency bootstrap requirement documented.

## TD-06 — Firebase runtime configuration is unavailable in this checkout

- **Priority:** P1 / Medium, external blocker
- **Evidence:** `scripts/with-firebase-config.bat:20-25`; Android build warning from `processDebugGoogleServices`; no `app/google-services.json` found.
- **Observed behavior:** Kotlin compilation succeeds, but Firebase client integration cannot be validated with a configured Android application.
- **Reproduction:** Run `:app:compileDebugKotlin` and inspect the Google Services Plugin warning.
- **Impact:** Auth, Firestore, AI, and release behavior cannot be verified in this environment.
- **Remediation:** Supply config through the repository's protected injection workflow; never commit the file.
- **Verification:** Configured build and staging/emulator Auth/Firestore tests succeed.
- **Status:** Blocked by external configuration.

## TD-07 — Flutter quality gates cannot be reproduced locally

- **Priority:** P2 / Medium
- **Evidence:** `.github/workflows/quality.yml:39-52`; Flutter CLI absent from PATH.
- **Observed behavior:** CI defines `flutter analyze` and `flutter test tests`, but both local commands failed because the `flutter` executable is unavailable.
- **Reproduction:** Run either command from `universal_pos/` in the current environment.
- **Impact:** Flutter client changes and platform parity remain unverified locally.
- **Remediation:** Use the repository's supported Flutter SDK version/toolchain and run both checks; keep CI gates enabled.
- **Verification:** CI and local Flutter analyzer/tests pass with the pinned SDK.
- **Status:** Blocked by missing toolchain.

## TD-08 — Root documentation overstated scheduled offline sync and used stale Room version

- **Priority:** P2 / Medium
- **Evidence:** Prior root `README.md` described Room v8 and implied queued offline sale synchronization; current implementation is Room v16 and the scheduled worker does not upload sales.
- **Observed behavior:** Documentation was inconsistent with source: foreground sale sync exists, but scheduled WorkManager sale sync does not.
- **Reproduction:** Compare the former README claims with `AppDatabase.kt` and `BackgroundSyncService.kt`.
- **Impact:** Operators and developers can assume a sale was synchronized when only locally queued.
- **Remediation:** README now identifies Room v16 and distinguishes foreground sale sync from scheduled outbox-only work; superseded architecture/acceptance snapshots link to the current audit.
- **Verification:** Review public feature descriptions against this matrix after every release.
- **Status:** Documentation correction made; underlying TD-01 remains open.

## TD-09 — High-severity advisories in development dependencies

- **Priority:** P2 / Medium
- **Evidence:** Root `package.json:11-15`; `npm audit` output for `@grpc/grpc-js` and `websocket-driver`.
- **Observed behavior:** Full `npm audit` reports 6 high-severity transitive dev-dependency advisories; `npm audit --omit=dev --audit-level=high` reports 0 vulnerabilities.
- **Reproduction:** From the repository root, run `npm ci`, then `npm audit`.
- **Impact:** Development and CI environments can be exposed if vulnerable packages process untrusted data.
- **Remediation:** Update compatible dev dependency versions/lockfile without forced major downgrade; track any remaining advisory with an explicit expiry.
- **Verification:** Full audit is clean or accepted residual risk is documented; Firestore rule tests pass after updates.
- **Status:** Open.
