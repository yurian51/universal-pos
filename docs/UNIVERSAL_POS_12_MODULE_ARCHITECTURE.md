# Universal POS — 12-Module Architecture, Data Model & API Contract

**Status:** DESIGN ONLY — awaiting owner approval before implementation  
**Repository baseline:** `yurian51/universal-pos`, Android Kotlin + Jetpack Compose, Room v8, Firebase Auth/Firestore, WorkManager/outbox; PostgreSQL 16 and OpenAPI are companion-server blueprints.  
**Market defaults:** Tanzania first; TZS; Africa/Dar_es_Salaam; Swahili and English.

> This document completes the cross-module design. It does not add runtime code, execute migrations, deploy an API, connect payment/fiscal providers, or imply that the companion REST service is live.

## 1. Architecture decisions

1. Keep the existing Android stack and feature entry points. Do not replace Room/Firestore with a new backend.
2. Treat Room as the device's operational source for offline work; Firestore remains the current cloud runtime. PostgreSQL is an optional companion/self-hosted adapter, not a second source of truth.
3. Use clean boundaries: Compose UI → ViewModel → application use case → domain interface → repository → Room/Firestore/API adapter.
4. Every business-owned record is tenant-scoped by `business_id`; branch/warehouse scope is explicit where applicable. Never infer tenant from a client-supplied ID alone.
5. A transaction is posted as one logical command. Its document, stock movements, payment allocations, journal, audit event and outbox event must either all commit or all fail within the available transaction boundary.
6. Offline writes are locally durable first. Sync is asynchronous, retryable, idempotent and observable; never block POS sale completion on network access.
7. Financial facts are immutable after posting. Correct with reversal/credit/debit documents; never rewrite historical journals or posted document snapshots.
8. External rails are honest state machines. A locally recorded mobile-money payment is not provider-confirmed until a trusted callback/query verifies it.
9. Domain calculations use decimal-safe arithmetic. Persist money as integer minor units and quantities as scaled integers with declared precision. Rates use basis points.
10. The PostgreSQL schema is additive and versioned. Room requires independent explicit migrations; SQL files must never be treated as Room migrations.

## 2. The 12 product modules

### M01 — Workspace, Business Settings, Users & Access
**Purpose:** multi-business identity, branches, warehouses, configuration, team access, device registration and policy.

**Logical data:** `businesses`, `business_members`, `users`, `branches`, `warehouses`, `business_preferences`, `user_preferences`, `registered_devices`, `document_sequences`, `print_profiles`, `item_table_preferences`.

**Commands / API:** `GET/POST /businesses`, `GET/POST /businesses/{businessId}/members`, `GET/PATCH /businesses/{businessId}/preferences`, `GET/POST /branches`, `GET/POST /warehouses`, `POST /devices/{deviceId}/revoke`.

**Rules:** user preferences are per-user, business preferences are tenant-scoped; role checks occur in domain and server rules; business switch clears/re-scopes transient cart and caches; document sequence allocation is atomic and keyed by business + branch + financial year + document type.

### M02 — Items, Catalogue, Units & Tax
**Purpose:** universal product/service catalogue for retail, stationery, services and industry-specific stock.

**Logical data:** `products`, `product_categories`, `product_variants`, `product_images`, `units`, `product_unit_conversions`, `tax_rates`, `tax_groups`, `tax_group_rates`, `product_tax_assignments`, plus existing barcode/price/stock fields.

**Commands / API:** `GET/POST /products`, `GET/PATCH/DELETE /products/{productId}`, `POST /products/import/preview`, `POST /products/import/commit`, `POST /products/bulk-update`, `GET/POST /units`, `GET/POST /tax-groups`, `GET /products/{productId}/stock-ledger`.

**Rules:** SKU/barcode uniqueness is business-scoped; unit conversion is explicit and precision-safe; document lines snapshot SKU/name/unit/conversion/price/tax/cost; product image storage uses opaque storage keys, not public secrets; a service item may be non-stock-tracked.

### M03 — Parties, CRM & Credit
**Purpose:** customers, suppliers and other counterparties with groups, opening balances, statements and credit controls.

**Logical data:** existing `customers`, `suppliers`; `party_groups`, `party_group_members`, `party_opening_balances`, party contacts/addresses/tax identifiers/credit policy.

**Commands / API:** `GET/POST /parties`, `GET/PATCH /parties/{partyId}`, `POST /parties/import/preview`, `POST /parties/import/commit`, `GET /parties/{partyId}/statement`, `GET /parties/{partyId}/ageing`, `POST /parties/{partyId}/opening-balance`, `POST /parties/{partyId}/credit-payments`.

**Rules:** one party identity may have customer, supplier or both roles; duplicate detection uses normalized phone/email/TIN plus user confirmation; opening balances post through controlled opening journals; statements derive from posted source transactions, not editable running totals.

### M04 — Sales, POS & Receivables
**Purpose:** retail/wholesale checkout, quotations, orders, invoices, delivery notes, receipts, returns, exchanges and customer balances.

**Logical data:** existing `sales`, `sales_lines`, `sale_documents`, `sale_document_lines`, `payments`, `refunds`, `document_sequences`, `idempotency_records`.

**Commands / API:** `POST /sales`, `GET /sales`, `GET /sales/{saleId}`, `POST /sales/{saleId}/payments`, `POST /sales/{saleId}/refunds`, `POST /sales/{saleId}/convert`, `GET/POST /quotations`, `GET/POST /delivery-challans`, `POST /payments/{paymentId}/reconcile`.

**Rules:** server/domain recomputes totals, tax, discounts and change; split payments allocate exactly; credit sales create receivables; refund cannot exceed refundable balance; returned inventory is explicit; each command requires idempotency key; posted invoice snapshots are immutable.

### M05 — Purchases, Receiving & Payables
**Purpose:** supplier orders, goods receiving, supplier invoices, purchase returns and payment lifecycle.

**Logical data:** existing `purchases`, `purchase_lines`, `purchase_documents`, `purchase_document_lines`, `purchase_returns`, `document_sequences`, `idempotency_records`.

**Commands / API:** `POST /purchases/orders`, `POST /purchases/receipts`, `POST /purchases/invoices`, `GET /purchases`, `GET /purchases/{purchaseId}`, `POST /purchases/{purchaseId}/payments`, `POST /purchases/{purchaseId}/returns`, `GET /suppliers/{supplierId}/payables`.

**Rules:** receipt quantities cannot exceed outstanding order quantity unless an authorized override is recorded; stock increases only at receiving/approved invoice stage defined by business policy; supplier credit creates payable; purchase returns reverse stock/cost/payable consistently; approval thresholds are permission-checked.

### M06 — Inventory, Warehouses & Stock Control
**Purpose:** stock ledger, adjustments, counts, transfers, reservations, reorder and valuation.

**Logical data:** `stock_movements`, `stock_adjustments`, `stock_adjustment_lines`, `stock_transfers`, `stock_transfer_lines`, `stock_counts`, `stock_count_lines`, `warehouses`, `bulk_update_jobs`, `barcode_label_jobs`.

**Commands / API:** `GET /stock/balances`, `GET /stock/movements`, `POST /stock/adjust`, `POST /stock/transfer`, `POST /stock/counts`, `POST /stock/counts/{countId}/post`, `GET /stock/reorder-recommendations`, `POST /stock/reservations`.

**Rules:** ledger is append-only; balance is a projection of movements; transfer uses paired dispatch/receipt events and in-transit state; negative-stock policy is business-configurable; count variance posts only after review; inventory costing method is explicitly configured and never silently changed.

### M07 — Finance, Accounting, Expenses, Cash & Bank
**Purpose:** double-entry ledger, payments, expenses, cash sessions, bank/mobile-money accounts, transfers, reconciliation, cheques and loans.

**Logical data:** `ledger_accounts`, `journal_entries`, `journal_lines`, `expenses`, `expense_categories`, `expense_attachments`, `expense_approvals`, `recurring_expense_rules`, `cash_sessions`, `bank_accounts`, `account_transfers`, `bank_statement_lines`, `bank_reconciliations`, `cheques`, `loan_accounts`, `loan_repayments`.

**Commands / API:** `POST /expenses`, `GET /expenses`, `POST /expenses/{expenseId}/approve`, `POST /cash-sessions`, `POST /cash-sessions/{sessionId}/close`, `GET/POST /bank-accounts`, `POST /account-transfers`, `POST /bank-reconciliations`, `GET /accounting/journal-entries`, `GET /accounting/trial-balance`, `GET /accounting/balance-sheet`, `GET /accounting/profit-and-loss`.

**Rules:** debits equal credits; posted journals are immutable; expense + journal + audit commit atomically; account transfer posts both sides; mobile money is an account/payment method, not proof of gateway connectivity; reconciliation matches imported statement lines without rewriting source transactions.

### M08 — Reports, Analytics & Management Intelligence
**Purpose:** operational and financial reports, saved filters, dashboards, exports and scheduled delivery.

**Logical data:** `saved_report_definitions`, `scheduled_reports`, `report_delivery_attempts`, plus read models/projections for sales, margin, stock, parties, cash, tax and accounting.

**Commands / API:** `GET /reports/sales`, `GET /reports/purchases`, `GET /reports/inventory`, `GET /reports/receivables`, `GET /reports/payables`, `GET /reports/profitability`, `GET /reports/tax`, `GET /reports/cash-bank`, `POST /reports/export`, `GET/POST /reports/schedules`, `GET /intelligence/bi-snapshot`.

**Rules:** reports are derived from posted records; filters include tenant/branch/date/currency; exports are permission-scoped and audited; profit reports disclose costing assumptions; offline reports disclose data freshness and pending sync counts.

### M09 — Online Store & Order Management
**Purpose:** optional public catalogue, QR/link storefront, order capture, fulfilment and order/payment state.

**Logical data:** `store_settings`, `store_catalogue_items`, `store_orders`, `store_order_lines`, `store_order_events`, inventory reservations and verified payment references.

**Commands / API:** `GET/PATCH /store/settings`, `POST /store/publish`, public `GET /store/{storeSlug}/catalogue`, public `POST /store/{storeSlug}/orders`, `GET /store/orders`, `POST /store/orders/{orderId}/accept`, `POST /store/orders/{orderId}/fulfil`, `POST /store/orders/{orderId}/cancel`.

**Rules:** public catalogue exposes only published fields; orders are tenant-bound server-side; inventory reservation has expiry and release rules; order creation does not imply payment; only verified provider events can mark external payments confirmed.

### M10 — Utilities, Data Quality & Business Lifecycle
**Purpose:** import/export, data verification, recycle bin, financial-year review/close, scheduled maintenance and safe bulk operations.

**Logical data:** `import_batches`, `import_rows`, `bulk_update_jobs`, `recycle_bin_entries`, `financial_years`, `year_closings`, verification findings and export job metadata.

**Commands / API:** `POST /imports/{type}/preview`, `POST /imports/{type}/commit`, `GET /data-verification`, `POST /data-verification/{findingId}/resolve`, `GET /recycle-bin`, `POST /recycle-bin/{entryId}/restore`, `POST /recycle-bin/{entryId}/purge`, `GET /financial-years`, `POST /financial-years/{yearId}/pre-close-review`, `POST /financial-years/{yearId}/close`.

**Rules:** imports always preview and report accepted/rejected rows before commit; destructive purge requires elevated permission and retention policy; restore checks unique keys and dependencies; pre-close review is not an accounting close; official close requires balanced closing journals, lock policy, reversal governance and explicit approval.

### M11 — Offline Sync, Backup, Audit & Device Trust
**Purpose:** reliable offline operation, sync observability, conflict resolution, encrypted backup/restore and immutable audit history.

**Logical data:** `outbox_events`, `idempotency_records`, `sync_conflicts`, `audit_logs`, `registered_devices`, backup manifests and encrypted archive metadata.

**Commands / API:** `POST /sync/outbox`, `GET /sync/status`, `GET /sync/conflicts`, `POST /sync/conflicts/{conflictId}/resolve`, `POST /backup/export`, `POST /backup/restore/preview`, `POST /backup/restore/commit`, `GET /audit-logs`, `POST /devices/{deviceId}/revoke`.

**Rules:** event envelope includes event ID, tenant, branch, aggregate, type, schema version, idempotency key, occurred-at, payload and attempt state; duplicate event replay is harmless; financial conflicts never last-write-wins; restore is previewed, verified and audited; secrets remain in Keystore/server vault, never in exports or Firestore business documents.

### M12 — Integrations, Payments, Fiscalization & Automation
**Purpose:** provider adapters, TRA/fiscal readiness, mobile-money/bank rails, n8n automation, marketplace connections, AI/voice and industry engines.

**Logical data:** `integration_connections`, `provider_credentials_ref`, `provider_webhook_events`, `payment_attempts`, `fiscal_documents`, `automation_workflows`, `automation_runs`, `marketplace_connections`, plus existing warranty/BOM/replenishment/intelligence models.

**Commands / API:** `GET/POST /integrations`, `POST /integrations/{integrationId}/test`, `POST /webhooks/{providerKey}`, `POST /payments/intents`, `GET /payments/{paymentId}/status`, `POST /fiscal-documents`, `GET /fiscal-documents/{id}`, `GET /automation/workflows`, `POST /automation/workflows/{id}/run`, existing `/intelligence/ask`, `/voice/parse`, `/marketplace/connections`, `/production/boms`.

**Rules:** provider secrets are server-side references; webhook signatures and replay windows are validated; provider event IDs are deduplicated; fiscal status remains `NOT_CONFIGURED`, `PENDING_SUBMISSION`, `SUBMITTED`, `REJECTED` or `FISCALIZED` only with evidence; automation actions require allowlists, scopes, audit and idempotency; AI outputs never post financial transactions without explicit user confirmation.

## 3. Shared canonical data conventions

| Concern | Canonical rule |
|---|---|
| Primary IDs | UUID in cloud/API; stable local UUID generated before sync |
| Tenant | `business_id` required on every tenant-owned aggregate |
| Scope | `branch_id` and `warehouse_id` required when the operation is scoped |
| Money | signed `BIGINT` minor units; currency code stored with monetary aggregate |
| Quantity | signed scaled integer + declared precision/unit; no floating-point persistence |
| Rates | integer basis points; tax method and inclusive/exclusive mode snapshotted |
| Time | UTC instant in storage; business timezone used for display and financial date |
| Versions | `schema_version`, aggregate revision and updated-at for sync contracts |
| Deletion | soft-delete for recoverable master data; posted finance/stock facts are reversed |
| Idempotency | unique key scoped by business + actor/device + command; store request hash and result |
| Audit | actor, role, device, business, branch, action, target, before/after digest, timestamp |
| Status | explicit enum/state machine; unknown status must not be treated as success |

### Core posting model

A sale/purchase/expense/stock adjustment command validates permissions and business policy, recalculates totals from trusted master data and snapshots, then persists the aggregate and all side effects. The financial posting service emits balanced journal lines. The inventory posting service emits append-only movements. The audit service records actor and source. The outbox records the same business event for replication. A retry with the same idempotency key returns the original result rather than posting twice.

## 4. API contract conventions

- Base path: `/api/v1`; JSON UTF-8; OpenAPI 3.x.
- Authentication: Firebase ID token on current cloud runtime; companion API verifies token server-side.
- Authorization: business membership + role/permission + branch scope checked on every command.
- Required headers: `Authorization: Bearer …`, `Idempotency-Key` for non-repeatable writes, `X-Device-Id`, `X-Client-Version`.
- Pagination: opaque `cursor`, `limit`; deterministic sort with stable tie-breaker.
- Concurrency: `If-Match`/aggregate revision for mutable master data; posted ledgers are append-only.
- Errors: stable `code`, localized `message`, `fieldErrors[]`, `requestId`, retryability flag.
- Timeouts/retries: exponential backoff with jitter for transient failures; never retry validation/permission failures.
- Webhooks: signature, timestamp tolerance, event ID dedupe, raw-body verification and secret rotation.
- API compatibility: additive optional fields; breaking changes require versioned schema and migration window.

### Proposed endpoint coverage versus current contract

The existing `infra/openapi.yaml` already covers health, businesses, branches, warehouses, products, stock adjustment/transfer, customers, suppliers, sales, quotations, refunds, purchases, expenses, cash sessions, journals, trial balance, audit, outbox sync and several intelligence/industry endpoints.

The following are design gaps to add to OpenAPI only after approval: unified party/groups/statements; tax and unit masters; sales payment allocation and delivery challans; purchase receipt/invoice/return lifecycle; stock counts/balances/reservations; bank account/transfer/statement reconciliation; expanded report catalogue/schedules; online-store public/private order lifecycle; imports, verification, recycle bin and year-close controls; backup/restore; sync conflict resolution; integration/provider/fiscal document lifecycle.

## 5. PostgreSQL schema mapping and migration policy

The current `001_initial_schema.sql` + `002_intelligence_and_engines.sql` + `003_business_suite_expansion.sql` remain the companion schema baseline. The third migration already defines meaningful parts of the model, including preferences, devices, tax groups, catalogue extensions, party groups/opening balances, document sequences, document snapshots, stock adjustments/transfers/counts, bank reconciliation, cheques/loans, expenses, store orders, import jobs, recycle bin, financial years, scheduled reports and sync conflicts.

Before adding any SQL migration:
1. Inventory all existing tables, constraints, indexes, triggers and RLS policies across all three SQL files.
2. Map each logical entity above to its existing physical table; do not create duplicates with different names.
3. Add only missing tables/columns/indexes/checks/foreign keys in a new numbered migration.
4. Ensure all tenant foreign-key relationships include tenant consistency, not just independent foreign keys.
5. Add RLS policies and tests for select/insert/update/delete and cross-business denial.
6. Add rollback/forward compatibility notes and migration tests.
7. Keep Room migrations separately versioned; no destructive migration without export/restore verification.

**Known design risks to resolve during implementation:** tenant-consistent composite foreign keys in all child tables; RLS coverage for every tenant table; unique idempotency constraints; payment/provider event dedupe; stock projection rebuild; journal source uniqueness; document sequence concurrency; offline schema evolution; data-retention rules; backup restore conflict strategy.

## 6. Room / Firestore / PostgreSQL adapter mapping

| Layer | Responsibility | Must not do |
|---|---|---|
| Room | offline operational records, local projections, pending commands/outbox | act as proof a provider payment/fiscal action succeeded |
| Firestore | current cloud sync/runtime, membership/security rules and cloud documents | accept client-calculated financial truth without validation |
| PostgreSQL | optional companion/self-hosted relational adapter and reporting scale | become a parallel writer without explicit migration/cutover design |
| WorkManager | durable background sync/retry | silently discard failed financial events |
| Domain | calculations, state transitions, policies and validation | depend on Android/Firebase/SQL APIs |
| API | auth, tenant authorization, validation, idempotency, server-side posting | trust tenant IDs, totals or provider callbacks supplied without verification |

## 7. Cross-module event catalogue

Canonical events include `business.preference.updated`, `catalog.item.upserted`, `party.upserted`, `sale.posted`, `sale.payment.recorded`, `sale.refunded`, `purchase.received`, `purchase.posted`, `stock.adjusted`, `stock.transferred`, `expense.posted`, `cash-session.closed`, `bank.statement.imported`, `bank.reconciliation.completed`, `store.order.created`, `store.order.fulfilled`, `report.export.requested`, `backup.restore.completed`, `integration.webhook.verified`, `fiscal.document.status.changed`.

Every event has a stable ID, tenant, aggregate revision, schema version, occurred-at and idempotency key. Event consumers record processed event IDs. Replaying an event must not duplicate a journal, payment, stock movement, notification or external side effect.

## 8. Permission domains

Use existing RBAC roles/permissions as the starting point and expand granular permissions without relying on role-name checks in UI code. Permission domains:
- workspace: business, branch, warehouse, members, devices, settings
- catalogue: view/create/edit/archive/import/export/tax
- parties: view/create/edit/credit-limit/opening-balance/statement
- sales: POS/discount/credit/void/refund/receipt
- purchases: order/receive/invoice/pay/return/approve
- inventory: view/adjust/count/transfer/reorder
- finance: expenses/approve/cash-close/bank-transfer/reconcile/journal
- reports: view/export/schedule
- store: publish/order/fulfil/refund
- lifecycle: verify/restore/purge/year-close
- integrations: configure/test/webhook/fiscalize/automation-run
- security: audit/backup/restore/role-admin

All permissions are evaluated against business + branch + record state. Sensitive actions require re-authentication or manager approval where configured.

## 9. Delivery and acceptance gates (design sequence, not execution)

1. Foundation: tenant contracts, settings, RBAC, document sequence and shared money/quantity types.
2. Catalogue + parties: Room schema, repositories, offline flows, import previews and duplicate tests.
3. Sales + purchases: document lifecycle, snapshots, posting, payment allocations and reversals.
4. Inventory + finance: stock ledger, warehouse controls, journals, cash/bank and reconciliation.
5. Reports + store: deterministic queries, export, reservations and verified payment status.
6. Lifecycle + sync: backup/restore, data verification, recycle bin, year-close, conflict UX and replay.
7. Integrations: provider sandbox, fiscal sandbox, automation allowlists and webhook security.
8. Hardening: tenant isolation, migration, property-based accounting tests, offline/online replay, device matrix, accessibility and CI.

A module is implementation-ready only when its acceptance checklist includes: bilingual UI/validation; tenant/branch tests; Room migration/DAO tests; Firestore/API authorization tests; offline outbox retry/idempotency/conflict tests; audit and backup compatibility; loading/empty/error/offline states; accessibility and device tests; and evidence for any external provider.

## 10. Approval boundary

This change is documentation-only. No app source, SQL migration, Firestore rule, OpenAPI endpoint, provider integration or production deployment is changed by this design task.

**Awaiting owner approval:** approve this 12-module architecture and contract for implementation, or request corrections. After approval, implementation should proceed in small reviewable pull requests with verified tests and explicit scope.
