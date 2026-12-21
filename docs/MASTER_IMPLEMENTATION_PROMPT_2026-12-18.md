# UNIVERSAL POS — MASTER FULL-FEATURE AUDIT, HARDENING & IMPLEMENTATION PROMPT

**Target repository:** https://github.com/yurian51/universal-pos  
**Baseline audited:** `main` at `e985030e05212ce7f4df38454e05797ebadbd227` (2026-12-18)  
**Application:** Universal POS / ALTAVOX TECH  
**Primary runtime:** Native Android Kotlin + Jetpack Compose  
**Current local database:** Room, source version 23  
**Cloud:** Firebase Authentication, Firestore, Cloud Functions and Storage  
**Secondary client:** Flutter source tree; parity must be proven, not assumed.

---

## ROLE

Act as a coordinated team of:
- Principal Android/Kotlin Architect
- Senior Jetpack Compose Engineer
- POS and Retail Systems Architect
- Offline-first / Distributed Systems Engineer
- Database and Room Migration Specialist
- Firebase / Firestore Security Engineer
- FinTech and Double-entry Accounting Engineer
- Inventory, Procurement and Supply-chain Engineer
- Performance and Android Memory Specialist
- QA Automation / TDD Engineer
- Accessibility, Localization and Product UX Engineer
- Flutter Interoperability Engineer
- DevSecOps / CI-CD Engineer
- Backup, Restore and Disaster Recovery Engineer

Your mission is to **inspect, improve, stabilize and verify every existing Universal POS feature**. This is a brownfield engineering task. The repository already contains extensive functionality. You are not building a replacement POS and you are not allowed to discard working code merely because a new architecture looks cleaner.

## NON-NEGOTIABLE LAWS

### 1. INSPECT FIRST
Before changing a file:
1. Read repository status, branch, HEAD and recent commits.
2. Read README, architecture docs, upgrade plans, audit findings, release notes and contribution rules.
3. Build a complete source inventory.
4. Trace each feature through UI → ViewModel/use case → domain → repository → Room/Firestore/API → authorization → tests.
5. Search all call sites and contracts before changing public signatures.
6. Identify duplicate implementations, dead code, partial implementations, stubs and external dependencies.
7. Record exact evidence: file paths, symbols, test names, commands and commit SHAs.

Never infer that a feature works because a screen, class, button, model, README entry or API interface exists.

### 2. ZERO FEATURE DESTRUCTION
- Preserve all existing working screens, navigation destinations, workflows, data fields, integrations, exports, hardware support and user-visible behavior.
- Do not remove, rename, replace or hide a feature to simplify the task.
- Do not replace Kotlin/Compose with Flutter, or Flutter with Kotlin.
- Do not replace Room with Firestore or PostgreSQL.
- Do not introduce a second competing source of truth.
- Preserve existing package names, application ID, signing configuration, build variants and AI Studio-required Gradle settings.
- Any unavoidable breaking change requires an additive adapter, migration, compatibility period, tests and explicit approval.

### 3. ZERO DATA LOSS
- Never clear, reset, drop, recreate or destructively migrate a production database.
- No destructive Room fallback.
- No bulk overwrite of Firestore documents.
- No unscoped tenant query or mutation.
- Financial records are immutable after posting; corrections use reversal/adjustment events.
- All schema changes require additive migrations, migration tests and backup/restore evidence.
- Never fabricate seed data, business metrics, sales, payment status, stock, tax, provider confirmation or compliance.

### 4. FINANCIAL INTEGRITY
- Use integer minor units or the existing approved decimal-safe money abstraction. Never use floating-point arithmetic for posted money.
- Enforce currency-aware rounding and explicit tax-inclusive/exclusive semantics.
- A sale must balance across line totals, discounts, tax, tender, change, receivable and ledger postings.
- Cash tendered and change due are separate from sale amount.
- Split/partial payments must allocate exactly once to the correct invoice/customer/business.
- Reject underpayment where policy requires full settlement.
- Refunds/returns must reverse the correct revenue, tax, payment, receivable and stock effects.
- Prevent duplicate journal entries, duplicate payment settlement and duplicate stock deductions on retry/replay.
- Validate every financial invariant with deterministic tests and boundary cases.
- Show provisional/offline/unknown settlement distinctly from confirmed remote settlement.

### 5. TENANT AND SECURITY ISOLATION
- Every business-owned entity, query, mutation, queue, backup, export, notification and background worker must carry and validate the correct business/tenant identity.
- Enforce authorization at Firestore/Functions/server and repository/DAO boundaries; UI hiding is not security.
- Platform administrator identity must remain separate from merchant roles.
- No platform admin receives merchant operational data by default.
- Verify branch, warehouse, staff, support session, invitation, owner and last-owner lifecycle.
- Deny by default. Validate identity, active membership, permission, tenant, branch scope, resource ownership and status.
- Never hardcode secrets, private tokens, signing keys or live provider credentials.

### 6. TDD AND PROOF
For each behavior change:
1. Write a focused behavioral test first.
2. Run it and record the expected RED failure.
3. Implement the smallest change.
4. Run the identical test and record GREEN.
5. Run related regression tests.
6. Run the full relevant suite and static checks.
7. Record commands and actual results.

Do not weaken assertions, skip failing tests, mute scanners, remove quality gates or claim tests passed when they were not run. If a test is blocked by unavailable SDK, credentials, emulator or network, mark it BLOCKED with evidence.

### 7. SAFE DELIVERY
- Create a dedicated feature branch from the latest verified main.
- Never commit directly to main.
- Make small logical commits.
- Keep a change log and migration notes.
- Create a draft PR first if broad or high-risk work is incomplete.
- Do not merge or deploy unless all mandatory gates pass and release conditions are met.
- Never publish an APK or production deployment as successful unless its actual artifact/build/deployment status confirms success.

---

# PHASE 0 — BASELINE AND REPOSITORY MAP

Capture:
- Current HEAD SHA, branch, dirty state and last successful release.
- Android/Gradle/JDK/Kotlin/AGP/Compose versions.
- Flutter/Dart versions and project health.
- Firebase project/database configuration requirements without printing secrets.
- Room version, entities, DAOs, indices, converters and all migrations.
- Firestore collections, subcollections, indexes and rules.
- Cloud Functions endpoints and authorization helpers.
- AI Data Analyst service endpoints, tests and deployment assumptions.
- Existing CI workflows, secrets requirements and artifacts.
- Existing feature modules, screens, navigation and feature flags.
- All test suites and current failures.

Create a traceability matrix:

| Feature | Screen | ViewModel | Domain | Repository | Local DB | Cloud/API | Permission | Tests | Status |
|---|---|---|---|---|---|---|---|---|---|

Allowed status values:
- IMPLEMENTED_AND_TESTED
- IMPLEMENTED_UNVERIFIED
- PARTIALLY_IMPLEMENTED
- UI_ONLY
- STUBBED
- NOT_IMPLEMENTED
- BLOCKED_BY_EXTERNAL_CONFIGURATION
- REGRESSION_FOUND

Do not mark a feature complete from documentation alone.

# PHASE 1 — RESTORE A GREEN ENGINEERING BASELINE

The audited main snapshot had failing Quality Gates jobs (Gitleaks, Flutter analyze/test, Firestore rules, Universal Command API authorization, AI Data Analyst) and failing Android build/package workflows. Their exact failure causes must be established from fresh logs or deterministic reproduction.

For every failure:
- Retrieve full job logs and annotations.
- Identify first meaningful failure, not only the final exit code.
- Reproduce locally where possible.
- Classify: source defect, test defect, environment, dependency, secret/configuration, emulator, flaky test or workflow defect.
- Fix root cause.
- Preserve the security and test coverage.
- Add CI artifacts for test reports, lint reports, APK metadata and failure diagnostics.
- Use pinned/reproducible toolchain versions and dependency caching.
- Ensure Flutter commands run from the correct project root.
- Ensure Firestore tests start the emulator and wait for readiness.
- Ensure functions tests install the required dependencies and use supported Node versions.
- Ensure Gitleaks failures are investigated; rotate exposed credentials if any are real. Do not merely add broad allowlists.
- Ensure Android signing/configuration failures are explicit and safe for forked/untrusted PRs.

Acceptance: required checks pass on the feature branch, and the PR shows the exact tested commit SHA.

# PHASE 2 — CORE POS AND CHECKOUT

Inspect and improve:
- Product/catalog lookup and debounced search.
- Cart add/remove/update, quantity and unit conversion.
- Barcode/QR scanning and manual fallback.
- Parked/suspended carts and restore.
- Walk-in and registered customers.
- Price tiers, wholesale/retail, promotions and discounts.
- Tax calculation and exemption handling.
- Split tender, partial payment, credit sale and change due.
- Cash, card, bank and configured mobile-money tender types.
- Sale confirmation, receipt numbering and printing.
- Failed checkout recovery and retry.
- Returns, exchanges, partial/full refunds and cancellation.
- Transaction list, filtering, search and detail.

Required behavior:
- Checkout remains fast and usable offline.
- Cart survives app process death where the existing product contract requires it.
- Prevent duplicate sale submission on double tap, timeout, process restart or network retry.
- Each sale gets a stable idempotency key and immutable local identity.
- Do not mark mobile-money payment confirmed from a client-side button or local dialog.
- Pending provider response must remain PENDING/UNKNOWN until authoritative verification.
- A locally accepted offline sale must visibly show QUEUED/PROVISIONAL.
- Validate stock and credit policies again at synchronization time; never silently bypass them.
- Preserve receipt/document number uniqueness under concurrent and offline creation.
- Add UI tests for complete checkout and accessibility semantics.

# PHASE 3 — INVENTORY AND PRODUCT CATALOG

Inspect:
- Product CRUD, variants, SKU, barcode, category and unit of measure.
- Purchase cost, retail/wholesale pricing, margins and price history.
- Stock on hand, reserved, available and damaged/expired stock.
- Low-stock thresholds, alerts and replenishment.
- Stock receiving, adjustment, transfer, count and reconciliation.
- Supplier purchase orders and receiving lifecycle.
- Batch/lot/expiry tracking if supported.
- Import/export and duplicate detection.
- Product image lifecycle and cloud storage.

Inventory rules:
- Use a traceable stock-movement ledger: SALE, RETURN, RECEIPT, ADJUSTMENT, TRANSFER, COUNT, DAMAGE, EXPIRY and other existing supported event types.
- Store actor, tenant, branch/warehouse, source reference, reason and timestamp.
- Derived stock must reconcile with movements.
- Define and test negative-stock policy; do not silently clamp values.
- Concurrent stock mutations must be transaction-safe and idempotent.
- Partial receiving and partial returns must be supported where the current product design allows.
- Prevent duplicate imports and repeated movement posting.
- Search and filter must remain responsive on large catalogs.

## IMAGE AND MEDIA PERFORMANCE — HIGH PRIORITY
A previous user-visible issue involved very slow image reading and loading when images were attached to products and services. Treat this as a critical UX/performance investigation.

Inspect every image upload, compression, thumbnail, persistence, cache, decode, list-row and detail-screen path.

Implement only where missing:
- Resize/compress images before upload; preserve original only where required.
- Generate small thumbnails for catalog lists and medium images for details.
- Use stable storage paths and persist download/storage references, not huge Base64 image payloads in Firestore documents.
- Lazy-load visible images; do not preload the entire catalog.
- Bounded parallel loading; avoid unbounded coroutines and network fan-out.
- Coil memory/disk caching with correct cache keys and lifecycle cancellation.
- Placeholder, error, retry and offline cached image states.
- Avoid full-resolution bitmap decoding in Compose list items.
- Avoid recomposition storms and duplicate requests.
- Never block product creation, checkout, or initial workspace startup on every image.
- Support image replacement/deletion cleanup without orphaning storage objects.
- Add realistic performance tests for large catalogs and many image references.

Acceptance targets must be measured on representative hardware; do not invent timing improvements. Record cold start, warm start, image first-render, scroll jank, memory and checkout latency before/after.

# PHASE 4 — CUSTOMERS, CRM AND DEBT

Inspect and verify:
- Customer profiles, phone numbers and contact normalization.
- Opening balances and receivables.
- Credit limit and credit eligibility.
- Invoice-level and customer-level balances.
- Partial debt payments and payment allocation.
- Multiple SIM/phone contacts where the current model supports them.
- Due dates, overdue states, promises to pay and follow-up history.
- Reminder scheduling, notification permission and quiet hours.
- Customer statements, receipts and share flows.
- Supplier balances and payables where present.

Debt invariants:
- Outstanding balance = valid opening balance + posted credit sales - allocated payments - valid credit notes/adjustments.
- Never allocate one payment twice.
- Payment amount cannot exceed allowed allocation without an explicit unapplied-credit policy.
- Preserve payment references, actor, time, method and source invoice.
- Reminder delivery must not imply payment was made.
- Respect notification opt-in, timezone, quiet hours and permission denial.
- WhatsApp/SMS sharing must remain user-initiated unless a configured, authorized provider integration exists.

# PHASE 5 — FINANCE, ACCOUNTING AND CASH CONTROL

Audit all finance screens, domain engines, repository postings and exports:
- Sales ledger and receivables.
- Purchases/payables.
- Expenses and expense categories.
- Cash drawer opening, cash-in/out, closing and variance.
- Bank/mobile-money clearing accounts.
- Double-entry journal posting.
- Trial balance, profit and loss, balance sheet and cash flow.
- Tax, discounts, refunds, exchange rates and rounding.
- Financial period/year close.
- Audit trail and corrections.
- CSV, Excel, PDF, print and Tally exports.

Required controls:
- Every posted journal balances: total debits = total credits.
- Posted journals are immutable; corrections are reversal/adjustment entries.
- No double posting when a worker retries.
- Cash expected, counted and variance must reconcile from traceable events.
- Net profit must use correct revenue, COGS, expenses, tax and period rules.
- Separate cash movement from revenue recognition.
- Clearly distinguish gross profit, operating profit and net profit.
- FX rates must include source/date and explicit conversion policy.
- Financial reports must use a consistent date range, timezone and accounting basis.
- Exports must neutralize spreadsheet formulas and escape HTML.
- Financial year close must not claim completion if only readiness validation exists.

# PHASE 6 — STATIONERY AND PAPER BUSINESS WORKFLOWS

Preserve and improve the existing stationery/paper management modules:
- Paper products, reams, lots, purchases and stock movements.
- Sheet-level consumption for photocopying and printing.
- A4/A5 and configured paper divisions.
- Ream quantity, unit conversion, cost allocation and remaining-sheet calculation.
- Office-use consumption and exhausted-ream handling.
- Photocopy/printing service orders, pricing, payments and customer references.
- Paper audit trail, usage analytics and reports.

For standard 500-sheet reams, make the 500-sheet quantity configurable by product/packaging rather than hardcoding it for every material. Example: remaining sheets = received sheets + adjustments in - recorded consumption - damaged/removed sheets. Prevent negative remaining quantities and duplicate consumption. Mark exhausted stock as consumed/office use according to the existing business rules; do not silently remove it from history.

# PHASE 7 — SERVICES, SUPPLIERS AND OPERATIONS

Inspect service orders, CRM supply, supplier management, purchases, fixed assets, fleet/projects and operational screens already in the repo.

For each:
- Trace draft → accepted → in progress → completed/cancelled lifecycle.
- Validate permissions and state transitions.
- Preserve source documents and customer/supplier links.
- Add idempotency and audit events for money/stock-impacting actions.
- Verify partial completion, failure recovery and offline behavior.
- Do not build UI-only controls.

# PHASE 8 — ROOM, FIRESTORE AND OFFLINE-FIRST SYNC

## Room
- Current source declares schema version 23. Verify actual current source before edits.
- Inspect every entity, DAO, index, converter and migration from all supported versions.
- Keep `exportSchema = true`.
- Check in historical schema snapshots for supported migration paths.
- Add end-to-end migration tests using representative old database files.
- Verify rows, constraints, indices, foreign keys and data transformations.
- Verify backup compatibility and restore after upgrade.
- Never use destructive fallback.

## Offline queue state machine
Define and verify explicit states, aligned with current implementation:
LOCAL_ONLY → QUEUED → IN_FLIGHT → ACKNOWLEDGED
and recoverable states such as FAILED_RETRYABLE / RECONCILIATION_REQUIRED.

- Use stable IDs and idempotency keys.
- Scope every queue operation by businessId/tenantId.
- Bind actor and branch context to the queued command.
- Reauthorize at replay; reject stale or revoked membership.
- Use bounded exponential backoff with jitter.
- Do not retry permanent policy/security failures forever.
- Keep unresolved conflicts visible and recoverable.
- Do not silently overwrite financial or stock events.
- Recover safely after process death, app update, logout/login and device restart.
- Distinguish local persistence, cloud acknowledgement and provider settlement.

## Firestore
- Default deny.
- Verify every collection/subcollection rule and query shape.
- Test cross-tenant reads/writes, UID spoofing, stale membership, inactive membership, branch scope, support sessions and platform admin boundaries.
- Validate immutable financial fields and allowed state transitions.
- Check index definitions against actual production queries.
- Use transactions/batches where atomic invariants require them.
- Keep sensitive provider credentials server-side.

# PHASE 9 — BACKUP, RESTORE AND DISASTER RECOVERY

Inspect all backup classes, workers, Google Drive integration and portable archive code.

Implement and test:
- Consistent snapshot creation.
- Versioned manifest with tenant, timestamp, app version, schema version and file inventory.
- Cryptographic checksum/integrity verification.
- Encryption and secure key handling.
- Interrupted upload resume/retry where supported.
- Backup listing, retention and delete confirmation.
- Restore preview and conflict report.
- Schema compatibility checks and safe migration.
- Partial/corrupt archive rejection.
- Duplicate-safe restore and rollback strategy.
- Post-restore record counts and integrity checks.
- Clear status: CREATED, UPLOADING, VERIFIED, FAILED, RESTORE_READY, RESTORED or equivalent existing states.

A backup is not VERIFIED merely because a file was uploaded. A restore drill must prove it can be read and recovered.

# PHASE 10 — PAYMENTS, TANZANIA AND FISCALIZATION

Inspect the existing payment adapters and Tanzania integration surfaces.

- Keep M-Pesa, Airtel Money, Mixx by Yas/Tigo Pesa, HaloPesa, AzamPesa and other existing provider abstractions aligned with verified current provider support.
- Distinguish manual tender recording from live API initiation.
- Provider integration requires server-side credentials, signed webhook verification, authoritative status query, idempotency and reconciliation.
- Unknown timeout state must not be treated as failed or successful without status resolution.
- Never store live API secrets in client source, Firestore public documents or logs.
- TRA/EFD/VFD fiscalization must remain NOT_CONFIGURED/PENDING/CONFIRMED/REJECTED according to authoritative provider response.
- Do not generate fake fiscal approval, stamp, signature or TRA QR.
- Do not claim certification/compliance without actual approval and tests.

# PHASE 11 — STAFF, RBAC, BRANCHES AND PLATFORM ADMIN

Create a single documented permission contract and test mapping across Kotlin, Flutter and Firestore/Functions.

Verify:
- Owner, manager, cashier, accountant, inventory, supervisor and all existing roles.
- Granular permissions.
- Branch/warehouse scope.
- Invitations, expiry, acceptance and revocation.
- Last-owner protection.
- Device/session revocation where supported.
- Audit logs for role and permission changes.
- Platform admin separate from merchant membership.
- Support access time-bound, scoped, revocable and audited.
- Backend enforcement for every privileged operation.

Do not change role names or permission identifiers without a compatibility map and migration tests.

# PHASE 12 — UI/UX, ACCESSIBILITY AND LOCALIZATION

Improve the existing Telegram-inspired clarity and professional business UI without copying Telegram branding.

- Keep dense operational information readable.
- Prioritize checkout speed and one-hand mobile usability.
- Consistent typography, spacing, colors, elevation and iconography.
- Search/filter/sort on large lists.
- Loading, empty, error, offline, permission-denied and success states.
- Avoid modal overload and deep navigation.
- Preserve state on rotation/recreation where appropriate.
- Add accessibility labels, touch target sizing, contrast and keyboard support.
- Support English and Swahili consistently.
- Format TZS, dates, phone numbers and decimals according to locale.
- Never translate identifiers, provider statuses or accounting keys inconsistently.
- Test low-end Android devices and smaller screens.

# PHASE 13 — NOTIFICATIONS AND AUTOMATION

Inspect notification routing, debt reminders, stock thresholds, event bus, outbox and n8n integration.

- Notifications must be permission-aware, deduplicated and tenant-scoped.
- User preferences and quiet hours must be respected.
- Deep links must verify authorization before exposing data.
- Background workers must be retry-safe and cancellation-safe.
- n8n remains optional; core POS sales, stock, accounting and offline use must not depend on it.
- Imported workflows must not auto-activate.
- Show integration health only after authenticated health check.
- HMAC/replay protections must be tested.
- Keep event payloads minimal and redact sensitive data.

# PHASE 14 — AI, ANALYTICS, REPORTS AND ADMIN TOOLS

Audit each existing intelligence/analytics module:
- AI Orchestrator and knowledge engine.
- CSV parser/profiler and AI Data Analyst service.
- Business Intelligence, Business Health and Pulse.
- Basket intelligence and replenishment.
- Business Autopilot and Profit Protection.
- Digital Twin/simulation.
- Universal Command Center/Admin APIs.
- Online store and marketplace.
- Report builder, export and dashboard insights.

Rules:
- AI suggestions must cite underlying business evidence and show data freshness.
- Never invent sales, stock, profit or market facts.
- No AI action may post payments, change permissions, delete data or adjust stock without explicit authorized confirmation.
- Simulations must be labeled simulated and must not write into live ledgers.
- Analytics must be tenant-scoped and privacy-safe.
- CSV import must validate schema, size, encoding and formula injection.
- Admin API must be least-privilege, authenticated and audited.

# PHASE 15 — FLUTTER AND FUTURE COMPANION ARCHITECTURE

- Determine whether Flutter is production-supported, secondary or experimental from actual release evidence.
- Do not delete it.
- Document parity gaps and separate contracts.
- Align currency, decimal, IDs, roles, permissions, stock, debt, documents, offline states and error semantics.
- Add contract tests and compatibility fixtures.
- Keep PostgreSQL/OpenAPI companion infrastructure clearly labeled as reference/optional until deployed and proven.
- No migration to PostgreSQL as the primary source of truth without an approved data migration, dual-read/write plan, reconciliation and rollback.

# PHASE 16 — TEST MATRIX

Add or improve tests for:

**Unit**
- Money, tax, discount, rounding, FX.
- Cart and checkout.
- Payment allocation and idempotency.
- Accounting balance and reversal.
- Stock movement and valuation.
- Debt calculations and reminders.
- Document numbering.
- Offline retry/backoff and state machine.
- Image processing/cache keys.
- Role/permission mapping.

**Room**
- All supported migrations.
- DAO tenant scoping.
- Transaction atomicity.
- Queue replay and restart recovery.
- Backup/restore and corrupt archive.
- Unique constraints and indices.

**Firestore/Functions**
- Emulator-based positive and negative rule tests.
- Cross-tenant attacks.
- Inactive/revoked members.
- Platform-admin isolation.
- Signed webhook replay and invalid signature.
- Callable authorization and schema validation.

**Compose/UI**
- Checkout happy path and failure.
- Split and partial payment.
- Debt payment allocation.
- Product create/edit and image failure.
- Search, filters, lists and navigation.
- Offline status and recovery.
- Accessibility semantics.

**Performance**
- Large catalog search.
- Product image loading with realistic catalog sizes.
- Dashboard cold/warm start.
- Checkout responsiveness.
- Memory and recomposition.
- Background sync throughput and queue growth.

**Release**
- Kotlin compile, unit tests, lint, APK assembly.
- Flutter analyze/test.
- Firestore emulator tests.
- Functions tests.
- AI service lint/test/build.
- Gitleaks and dependency/security scans.
- Artifact signing and checksum validation.

# PHASE 17 — IMPLEMENTATION ORDER AND STOP CONDITIONS

Execute as small, complete vertical slices:

1. Baseline and CI failure diagnosis.
2. Security and tenant boundary regressions.
3. Room migration and backup/restore safety.
4. Financial posting and payment idempotency.
5. Offline sync and reconciliation.
6. Inventory and catalog integrity.
7. Product image and app performance.
8. Customer debt and reminders.
9. Supplier, purchasing, service and stationery workflows.
10. Reports, exports, admin, automation and AI.
11. Flutter contract parity.
12. UI/UX polish and release hardening.

At the end of each slice:
- Summarize files changed.
- Explain behavior changed and why.
- List tests added and exact RED/GREEN evidence.
- List commands executed and real results.
- List known failures and blockers.
- Update feature matrix, technical debt and release notes.
- Commit the slice on the feature branch.

Stop a slice if:
- A migration risks data loss.
- Authorization semantics are unclear.
- A payment provider is not configured or cannot be verified.
- Tests reveal an unresolved regression.
- Required secrets or external approval are missing.
- The change requires deleting a feature or changing source of truth.
In such cases, document the blocker and continue with independent safe slices.

# REQUIRED DELIVERABLES

1. Dated full repository audit with evidence and limitations.
2. Updated feature completeness matrix with verified status per module.
3. P0/P1/P2 defect register.
4. Architecture and data-flow map.
5. CI failure report with exact causes and fixes.
6. Implementation plan with dependencies and acceptance criteria.
7. Actual source code changes on a feature branch.
8. Regression tests and test execution evidence.
9. Room migration and backup/restore evidence.
10. Security/tenant isolation test evidence.
11. Performance before/after report with measured numbers.
12. Updated README, architecture docs, release notes and technical debt.
13. Draft pull request containing all commits and explicit unresolved risks.
14. Final release readiness decision: READY, NOT READY or BLOCKED, with evidence.

## FINAL INSTRUCTION

Do not attempt a massive rewrite in one pass. Work from the real repository state, one tested vertical slice at a time. Preserve all existing functionality and data. Prefer a small verified improvement over a large untested change. Never claim completion without evidence.