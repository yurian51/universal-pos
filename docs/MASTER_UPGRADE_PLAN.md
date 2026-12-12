# Universal POS — Master Engineering Upgrade Plan

Status: execution plan, evidence-led  
Target: Android/Kotlin retail POS and companion infrastructure  
Rule: inspect existing implementation before replacing it; preserve working behavior; no fake fiscal/payment confirmations.

## 1. Verified repository facts

Verified from the repository README, Gradle configuration, and source paths inspected during this work:

- Android app uses Kotlin, Jetpack Compose/Material 3, Hilt, Room SQLite v17, WorkManager, DataStore, Android Keystore AES-GCM, Firebase Auth/Firestore, and Firebase AI Logic.
- Product positioning is multi-tenant and Tanzania/East Africa-oriented; README states TZS, Swahili/English and local mobile-money rails.
- README documents retail/wholesale pricing, discounts, split/partial payments, parked carts, quotations, refunds/exchanges, barcode scanning, ESC/POS printing, PDF invoices, and industry profiles.
- README documents BigDecimal-based money/tax calculations, double-entry accounting, immutable journal entries, trial balance, balance sheet, cash reconciliation and P&L.
- README describes fiscalization readiness with explicit NOT_CONFIGURED/PENDING_SUBMISSION states; it explicitly says no fiscal stamp is fabricated without an official signing response.
- Offline storage/outbox and WorkManager sync are documented. Do not assume every entity or workflow is fully offline-capable without tests.
- Repository contains Firestore rules and a Node test harness, PostgreSQL/Cloud Run blueprints, OpenAPI, Docker/Redis assets, and CI workflows. These are artifacts/configurations, not proof of deployed production services.
- Current open PR #43 improves the Digital Twin UI and has a regression test. CI runs were failing on both the PR and base at the time of comparison; this does not establish that every failure is unrelated without accessible job logs.

## 2. Engineering principles

1. Inspect-first: map implementation, contracts, migrations, tests and call sites before edits.
2. Zero fake data: never fabricate fiscalization, payment settlement, stock availability, forecasts, or compliance.
3. Ledger integrity: posted financial events are immutable; corrections use reversals/adjustments.
4. Offline-safe: local transaction acceptance must be explicit; sync status and conflict outcomes visible.
5. Tenant isolation: authorization enforced in backend/rules, not only UI.
6. Backward compatibility: additive schema migrations, migration tests, rollback/backup strategy.
7. Vertical slices: ship complete, tested user workflows rather than disconnected screens.
8. No production merge/release until build, tests, security checks and review evidence are green or explicitly waived.

## 3. Prioritized workstreams

### P0 — Release confidence and repository health (first)
- Establish reproducible baseline: clean checkout, JDK/Gradle/SDK versions, build variants, required secrets, emulator services.
- Separate CI failures into environment/configuration, flaky tests, genuine regressions, and quality-policy violations. Preserve logs/artifacts.
- Define required CI checks: Kotlin compile, unit/Robolectric, Firestore rules emulator, lint/static analysis, dependency/security scan, APK assembly, artifact hash.
- Add test matrix and documented local commands; make CI failures actionable and avoid silently skipped checks.
- Verify Room migration chain from every supported schema version to current v17; test backup/restore and corrupted/partial backup recovery.

Acceptance: clean reproducible debug build; all required tests pass; CI reports artifacts and actionable logs; migration tests prove data preservation.

### P1 — Transaction integrity and offline behavior
- Create an entity-by-entity offline capability matrix: read/write, local persistence, queued sync, conflict semantics, retry, idempotency.
- Audit sale/return/expense/payment posting for atomicity and idempotency keys; prevent duplicate posting after retry/restart.
- Define sync state machine (LOCAL_ONLY → QUEUED → IN_FLIGHT → ACKNOWLEDGED or NEEDS_REVIEW); terminal failures remain visible and recoverable.
- Use server-authoritative sequence/IDs where needed; don't rely on device wall-clock ordering.
- Add conflict policy per aggregate (catalog/pricing vs sale/journal/stock movement); never silently overwrite financial events.
- Add sync diagnostics: last successful sync, pending count/age, retry, export diagnostics with PII redaction.

Acceptance: airplane-mode sale flow persists and prints with clear provisional status; reconnect/restart causes exactly-once logical posting; reconciliation detects unresolved conflicts.

### P2 — Inventory and financial correctness
- Formalize stock movement ledger (sale, return, receiving, adjustment, transfer, count) with reason, actor, location, timestamp and source reference.
- Reconcile derived on-hand quantities against movement ledger; support negative-stock policy by tenant.
- Validate COGS method and stock valuation (FIFO/weighted average policy, not silently mixed); document accounting treatment.
- Ensure refunds reverse tax, tender, revenue and inventory according to actual returned condition; partial refunds tested.
- Add cash drawer close/open, expected vs counted, variance reason and supervisor authorization.
- Introduce invariant/property tests: balanced journals, nonnegative quantities where policy requires, rounding, discounts, FX, tax-inclusive/exclusive, refunds and idempotency.

Acceptance: all business mutations produce traceable event(s); reconciliation can explain differences; deterministic money arithmetic tests cover boundaries.

### P3 — Tanzania fiscalization and payments (compliance-gated)
- Treat TRA EFD/VFD integration as a regulated integration project, not a local receipt template.
- Obtain current TRA technical requirements, approved provider/device/API and certification path; validate obligations by taxpayer category and current law with qualified Tanzanian tax counsel/TRA.
- Model fiscal lifecycle explicitly: NOT_CONFIGURED, READY, SUBMITTED, PENDING, FISCALIZED, REJECTED, VOID/REVERSAL as provider requirements dictate. Never label locally generated hash/QR as TRA-approved.
- Maintain immutable request/response references, fiscal device identity, retries and reconciliation; avoid storing secrets/PII in logs.
- Mobile money: provider adapter interface, merchant credentials in secure backend/keystore as appropriate, signed webhook validation, idempotency, timeout/unknown-state reconciliation. A timeout is not a failed or successful payment.
- PCI scope: prefer certified terminal/tokenized provider flows; do not store PAN/CVV. Confirm applicable PCI obligations with acquirer/QSA.

Acceptance: certification/approval evidence documented; sandbox and failure tests pass; no live payment/fiscal status can be simulated.

### P4 — Multi-branch, tenant and role hardening
- Trace tenantId/businessId/branchId/workspaceId across Room, Firestore, SQL schemas, API and export paths.
- Enforce branch-scoped permissions at rules/backend and test adversarial cross-tenant reads/writes.
- Define transfer protocol (dispatch, in-transit, received, discrepancy) and inter-branch reconciliation.
- Make offline branch identity and permitted actions explicit; prevent stale permissions from authorizing privileged actions indefinitely.
- Review role matrix for least privilege, manager approval, audit trail and account lifecycle.

Acceptance: rules tests deny cross-tenant and unauthorized branch access; branch transfer balances and can be reconciled; role tests cover sensitive operations.

### P5 — UX, accessibility and operational support
- Instrument critical task flows with privacy-safe metrics: checkout duration, scan success, receipt print success, sync pending age, crash-free sessions.
- Simplify checkout, customer debt/credit, return, cash close, stock receive and backup/restore using task-based usability tests with actual merchants.
- English/Swahili localization completeness; pluralization, currency formatting, large text, touch target and screen-reader checks.
- Add in-app diagnostic export, support code and status screen; redact customer identifiers and credentials.
- Hardware compatibility matrix: Android devices, USB/Bluetooth printers, scanner wedge, paper widths, reconnect behavior.

Acceptance: usability sessions show reduced checkout errors/time; localization and accessibility checks pass; support diagnostics contain no secrets.

### P6 — Digital Twin / BI
- Keep simulations read-only with immutable baseline snapshot/version and explicit assumptions, date range, coverage and confidence limitations.
- Distinguish actuals, derived metrics and projections visually and in exports.
- Forecast only with sufficient history; expose sample size, seasonality, missing data and validation error. Fall back to “insufficient data”, not invented numbers.
- Compare forecast to actuals over rolling windows; measure MAPE/MAE where appropriate and segment by SKU/store.
- Add scenario persistence/versioning, export and scenario-vs-actual review.
- Do not publish break-even without validated fixed costs and contribution margin; distinguish cash flow, profit and working capital.

Acceptance: simulation cannot mutate sales, stock, cash, journals or payment records; deterministic tests cover assumptions and no-data cases.

### P7 — Platform/integration strategy
- Choose a canonical sync API and document ownership: Firebase direct client vs companion API/Postgres. Avoid dual-write ambiguity.
- If companion API is promoted, define outbox/inbox, idempotency, schema versioning, auth, tenant context, observability and disaster recovery first.
- Treat PostgreSQL/Docker/Cloud Run assets as blueprints until deployment and operational ownership are confirmed.
- Publish versioned OpenAPI, integration adapters and export/import contracts; support CSV/XLSX with audit and validation.
- Add subscription entitlement checks without blocking offline critical transactions unexpectedly; define grace periods and data portability.

Acceptance: one documented source of truth per aggregate; integration contract tests; backup/restore and disaster-recovery drill recorded.

## 4. Suggested 30/60/90-day execution

### Days 0–30: stabilize and prove
- Baseline build/CI and collect logs.
- Map architecture/data flow and risk register.
- Room migration/backup tests.
- Sale/refund/payment/ledger invariant tests.
- Tenant/Firestore rules test audit.
- Fiscalization gap analysis with authoritative requirements; no premature live implementation.

### Days 31–60: reliability vertical slices
- Offline sale → receipt → queued sync → server acknowledgement → reconciliation.
- Stock movement and receiving/adjustment ledger.
- Cash close and variance workflow.
- Branch-aware permissions and transfer MVP if current data model supports it.
- Diagnostic status screen and redacted support export.

### Days 61–90: compliance and insight foundations
- Approved fiscal provider/device sandbox integration plan and adapter implementation only after confirmed specifications.
- Payment provider sandbox lifecycle and webhook reconciliation.
- Digital Twin baseline/coverage and forecast-vs-actual.
- Pilot with a small set of merchants and collect task/error metrics.

### Months 6–12
- Multi-branch central reporting and robust transfer reconciliation.
- Mature BI/forecasting after data quality/volume gates.
- API/partner ecosystem, accounting exports and subscription tiers.
- Security review, threat modeling, incident response and recovery exercises.
- Performance/load testing, staged releases and Play internal testing.

## 5. Metrics and proposed targets (targets, not current facts)

- Logical duplicate posted sales/refunds: 0.
- Journal imbalance: 0.
- Cross-tenant authorization leaks: 0.
- Successful sync within 1 hour: ≥99% for connected devices, with offline exclusions explicitly measured.
- Unresolved sync conflicts older than 24h: tracked and decreasing; no silent loss.
- Crash-free sessions: ≥99.5% pilot target.
- Checkout latency: p95 <1.5s for local operations on supported reference devices.
- Restore drill: 100% successful for tested backup artifacts.
- Forecast accuracy: report MAE/MAPE by SKU and horizon; do not set a universal accuracy target before baseline.

## 6. Backlog issue template

Every task should include:
- Evidence/path and current behavior
- User/business impact
- Threat/data-integrity impact
- Proposed change and alternatives
- Dependencies and migration/rollback
- Acceptance criteria
- Unit/integration/UI/rules tests
- Observability and rollout plan
- Owner, priority, estimate and risk
- Definition of verified (CI link, artifact, test output)

## 7. Immediate execution sequence

1. Complete baseline CI diagnosis with retrievable logs and reproduce locally.
2. Audit existing sale/refund/sync flow and idempotency before adding new features.
3. Add/repair tests for the highest-risk invariants.
4. Implement one offline transaction vertical slice.
5. Conduct fiscalization discovery with TRA/approved vendors; document official integration path.
6. Only then expand multi-branch and BI/AI scope.

## 8. Non-goals / anti-patterns

- No fake VAT/EFD fiscal receipts, payment success, AI insights or forecast data.
- No destructive Room schema changes without migration and backup verification.
- No UI-only authorization.
- No cloud migration or dual-write architecture solely because it sounds scalable.
- No microservices until measured scale/team/operational needs justify them.
- No merge/release based solely on a green web preview; Android build/tests are authoritative for Android deliverables.
