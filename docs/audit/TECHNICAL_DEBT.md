# Universal POS — Technical Debt Register

This register is ordered by financial integrity, security, and operational risk. “Status” refers to the current source checkout and validation snapshot, not a production deployment.

## TD-01 — Offline sale queue has no upload/acknowledgement path in the scheduled worker

- **Priority:** P0 / Critical
- **Evidence:** `app/src/main/java/space/altavox/nativebridge/services/BackgroundSyncService.kt:26-70`
- **Observed behavior:** The worker counts pending offline sales but drains only configured n8n outbox events.
- **Reproduction:** Queue a sale, run `PosSyncWorker`, and inspect the local sale state and remote business sales. The worker reports the pending count without committing/acknowledging the sale.
- **Impact:** Cross-device sales and stock can diverge; the UI may imply sync without durable server acknowledgement.
- **Remediation:** Add a server-authoritative sale-sync endpoint and durable idempotency/reconciliation state machine. Never delete or acknowledge a local sale before a matching server receipt.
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

## TD-05 — Firebase emulator rules suite has not passed in this environment

- **Priority:** P1 / Medium
- **Evidence:** `firestore.test.js`, root `package.json`
- **Observed behavior:** Emulator launched; tests stopped before assertions because `@firebase/rules-unit-testing` was missing locally.
- **Reproduction:** Run the rules emulator command before restoring root npm dependencies.
- **Impact:** No current pass evidence for Firestore rule changes.
- **Remediation:** Run `npm ci` from the repository root and rerun the configured emulator command. Preserve failures and fix them rather than skipping tests.
- **Verification:** Full rules suite passes after clean install.
- **Status:** Blocked pending dependency restore and rerun.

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

## TD-08 — Root documentation overstated offline sync and used stale Room version

- **Priority:** P2 / Medium
- **Evidence:** Prior root `README.md` described Room v8 and implied queued offline sale synchronization; current implementation is Room v16 and the worker does not upload sales.
- **Observed behavior:** Documentation was inconsistent with source.
- **Reproduction:** Compare the former README claims with `AppDatabase.kt` and `BackgroundSyncService.kt`.
- **Impact:** Operators and developers can assume a sale was synchronized when only locally queued.
- **Remediation:** README now identifies Room v16 and explicitly says offline sale upload is incomplete; the older root audit report is marked historical.
- **Verification:** Review public feature descriptions against this matrix after every release.
- **Status:** Documentation correction made; underlying TD-01 remains open.
