# Universal POS — Prioritized Implementation Roadmap

The roadmap favors merchant data integrity and secure operation before adding more product surface. Items marked “blocked” require external configuration or a separate supported toolchain. Do not mark an item complete based on UI presence or compilation alone.

## P0 — Financial integrity and authorization

### 1. Complete server-authoritative offline sale synchronization

- **Why first:** Current WorkManager reports pending sales but only flushes n8n outbox events.
- **Work:** Design versioned sale-sync API; validate tenant, active membership, branch, catalog prices, stock, taxes, and sale state server-side; persist idempotency key and transaction journal; acknowledge only after commit; define conflict/reconciliation states.
- **Files/surfaces:** Android Room DAOs and `PosSyncWorker`; Firestore/Functions or the explicitly selected backend; Flutter contract mapping.
- **Acceptance:** Offline sale survives force-stop, syncs exactly once after reconnect, server timeout after commit is reconciled, no local queue entry is silently cleared, and both clients share contract fixtures.

### 2. Make external payment transitions durable and replay-safe

- **Why:** The registry duplicate guard is process-local; external gateways are not verified as live.
- **Work:** Put provider callback verification and idempotency in trusted server code; persist provider event IDs, signature verification result, settlement/refund transitions, and reconciliation records. Keep client statuses pending until authoritative confirmation.
- **Acceptance:** Forged signature rejected; exact/concurrent replay applies once; callback after process restart reconciles; refund and partial refund are ledger-consistent.
- **External dependencies:** Provider merchant accounts, callback URLs, credentials, and provider sandbox/live approvals.

### 3. Re-run security rules validation and preserve coverage

- **Work:** `npm ci`, run the Firestore emulator suite, address any failing assertion or rules compilation issue; retain tenant-isolation, membership lifecycle, role escalation, and platform entitlement tests.
- **Acceptance:** Clean-install test command passes, including all added tests; no security gate is disabled.

## P1 — Accounting and data preservation

### 4. Add versioned Room schema exports and upgrade tests

- **Work:** Enable Room schema export; keep snapshots; test every supported database upgrade path, interrupted migration, and recovery using representative merchant data.
- **Acceptance:** No destructive fallback; all records and indexes are preserved and verified.

### 5. Finish accounting close and inventory valuation controls

- **Work:** Implement server-enforced period close/reopen, retained earnings transfer, immutable closing journals, backdate prevention, FIFO or weighted-average valuation, and COGS reconciliation.
- **Acceptance:** Every journal balances; independent ledger totals reconcile to inventory valuation; closed periods reject unauthorized postings.

### 6. Verify backup restore, staff lifecycle, and subscription enforcement

- **Work:** Test tenant-scoped export/restore and partial failure handling; complete invitation acceptance/expiry/revocation lifecycle; enforce entitlements on every write path.
- **Acceptance:** Restore is integrity checked and safely recoverable; revoked memberships/devices lose access; client edits cannot grant plans or permissions.

## P2 — Platform capability and product completeness

### 7. Establish Android/Flutter contract parity

- **Work:** Name the supported release client(s), publish shared API/permission contracts, and add tests for checkout, sync, tenant access, and platform capability differences.
- **Blocked by:** Flutter SDK unavailable in the current environment.
- **Acceptance:** CI runs Flutter analysis/tests and contract tests; feature claims are platform-specific.

### 8. Configure official payment and fiscal integrations

- **Work:** Add jurisdiction/provider adapters only with approved test credentials and documented sandbox verification. Keep unconfigured providers explicitly pending/not configured.
- **Acceptance:** Provider signature, replay, timeout, refund, settlement, fiscal receipt and reconciliation tests pass before “live” status is advertised.

### 9. Complete ERP depth and localization

- **Work:** Prioritize merchant demand for procurement, stock costing, customer credit/CRM, payroll statutory adapters, manufacturing, restaurant workflows, and translation resources. Deliver each as end-to-end flows with persistence, authorization, offline definition, and tests.
- **Acceptance:** Per-feature traceability row is upgraded only after UI, domain, persistence, API, authorization, recovery, and tests are verified.

## Release gates and blockers

- Android Kotlin compile: passed in this snapshot.
- Firebase Android configuration: missing; obtain it through the protected build workflow before runtime/release validation.
- Functions tests: 29 passed; 3 emulator-dependent tests skipped.
- Firestore rules tests: blocked by missing installed root test dependency; restore with `npm ci` and rerun.
- Flutter checks: blocked by missing Flutter CLI.
- Autopilot unit test: result pending in the audit snapshot; update the matrix after completion.
- No deployment or production readiness claim is made. Do not release until P0 gates and required external configuration are verified.
