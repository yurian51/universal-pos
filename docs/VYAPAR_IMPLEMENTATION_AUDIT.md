# Universal POS — Vyapar Implementation Audit

**Repository:** `yurian51/universal-pos`  
**Audit baseline:** `main` at `ac13fd61469f60b998c41a082d2aebbcc49e1db1`  
**Audit date:** 2026-11-20  
**Purpose:** Record source-backed implementation evidence and correctness gaps before claiming Vyapar feature parity.

## 1. Audit rules

- A screen, model, adapter, workflow template or README claim is not proof of a working end-to-end feature.
- `IMPLEMENTED_VERIFIED` requires executable tests or a reproducible runtime/provider verification. Source presence alone is `PARTIAL`.
- External services remain `BLOCKED_EXTERNAL` until real credentials, provider sandbox/live callbacks and reconciliation are verified.
- Preserve current Kotlin + Jetpack Compose + Room + Firebase foundation and the existing Flutter/hybrid source tree. Do not rebuild or silently replace either.
- Do not merge PR #3 as part of this work. It is a separate UI branch and is currently reported as not mergeable.

## 2. Repository evidence inventory

| Capability | Evidence present on main | Audit status | Verification still required |
|---|---|---|---|
| Android Kotlin/Compose application | `MainActivity.kt`, `PosScaffold.kt`, `app/build.gradle.kts` | PARTIAL | Clean build, install, navigation and device UI tests |
| POS checkout, cart, discounts, split payments | `PosTerminalScreen.kt`, `PosViewModel.kt`, `PosRepository.completeSaleAtomic`, `PosCalculator.kt` | PARTIAL | Full checkout test across cash, credit, split, tax, stock and offline cases |
| Quotations and conversion | `PosTerminalScreen.kt`, `PosRepository.saveQuotation/markQuotationConverted/completeSaleAtomic` | PARTIAL | Conversion idempotency, quote expiry and concurrent conversion |
| Refunds and exchanges | `PosRepository.processRefundAtomic`, `AccountingEngine.buildRefundJournal` | PARTIAL — P0 correctness issue | Item-level return quantities, partial/full refund, repeated request and stock/ledger reconciliation |
| Product catalogue and barcode | `InventoryScreen.kt`, `ProductListScreen.kt`, `BarcodeScannerDialog.kt`, `ScannedCodeParser.kt` | PARTIAL | Real camera/USB scanner, duplicate barcode, permissions and import/export tests |
| Stock movements, adjustments, transfers | `PosRepository.adjustStockAtomic/transferStockAtomic`, `StockMovement` models | PARTIAL | Warehouse-level ledger, concurrent adjustments, transfer receipt and audit reconciliation |
| Batch, expiry and quarantine | `Product`/cached product models, inventory UI and quarantine repository operation | PARTIAL | Multiple batches per SKU, FEFO, partial batch sale, expiry alerts and recall tests |
| Customers, suppliers and credit | `CrmSupplyScreen.kt`, customer/supplier repository operations | PARTIAL | Credit ageing, customer statement reconciliation, group/tags, contact consent and reminder delivery |
| Purchase orders and goods receiving | `CrmSupplyScreen.kt`, `createPurchaseOrder/receivePendingPurchaseAtomic` | PARTIAL | Multi-line partial receipt, repeat receipt, supplier invoice matching and AP settlement |
| Double-entry accounting | `AccountingEngine.kt`, `FinanceScreen.kt`, Firestore journal rules | PARTIAL | Persistent chart-of-accounts lifecycle, period close, reversal, reconciliation and report totals |
| Expenses and cash register | `FinanceScreen.kt`, `recordExpense/openCashSession/cashInOutSession/closeCashSession` | PARTIAL | Concurrent cashier operations, approvals, cash count and shift handover |
| Mobile money and bank payment adapters | `PaymentAdapter.kt`, `PaymentWebhookVerificationEngine.kt`, n8n payment templates | BLOCKED_EXTERNAL / P0 state-model issue | Daraja/Airtel/Mixx/HaloPesa/AzamPesa/bank sandbox, signed callback, provider reconciliation and refunds |
| TRA/VFD and regional fiscal adapters | `TraFiscalEngine.kt` | BLOCKED_EXTERNAL | Official TRA interface, certificate, request signing, authority response and legal certification |
| Reports and exports | `ReportsScreen.kt`, `ReceiptAndExportHelper.kt` | PARTIAL | Complete report catalogue, as-of consistency, drill-down, PDF/CSV/XLSX parity and reconciliation tests |
| Multi-business, branch and warehouse | `PosModels.kt`, `PosRepository.kt`, `SettingsScreen.kt`, Firestore rules | PARTIAL | Cross-tenant/branch negative tests and every query/write authorization path |
| Roles and permissions | `RbacModels.kt`, `firestore.rules` | PARTIAL | Server-side tests for every permission and sensitive workflow |
| Offline sales and sync | `OfflineSaleQueueEntity`, `OutboxEventEntity`, `syncPendingOfflineSales`, `BackgroundSyncService` | PARTIAL — P0 correctness review | Process death, repeated retries, conflict resolution, duplicate events and tenant isolation |
| Backup and restore | `AndroidKeystoreVault.kt`, `SECURITY_AND_RECOVERY.md` | PARTIAL | Real backup schedule, encrypted restore on clean install, integrity and recovery drills |
| n8n automation | `N8nAutomationRepository.kt`, `N8nWorkflowTemplateCatalog.kt`, `infra/n8n/workflows` | PARTIAL | Import/activate each workflow, credential setup, webhook signature, retry and real delivery proof |
| English/Kiswahili | `GlobalLocalizationEngine.kt`, `PosStrings.kt`, n8n localization workflow | PARTIAL | UI string audit, plural/date/currency formatting and language-switch UI tests |
| Online store, delivery and customer messaging | No complete customer-facing end-to-end flow established in the audited screen inventory | MISSING / NOT VERIFIED | Build catalog/store/order/fulfilment and provider delivery flows with tests |
| Loyalty, coupons, gift vouchers and campaigns | Some loyalty fields and automation templates exist; full redemption workflow not established | PARTIAL / NOT VERIFIED | Earn/redeem/expiry/refund and fraud/permission tests |
| Bank reconciliation, fixed assets, depreciation and period close | Accounting engine has core journal/report calculations; full operational workflows not established | MISSING / NOT VERIFIED | Implement persistent workflows and accounting acceptance tests |
| Industry modules (restaurant/pharmacy/manufacturing/hotel/services) | Restaurant tables/KDS, pharmacy fields, BOM/production and industry profile models/engines exist | PARTIAL | End-to-end workflows per profile; permissions and stock/accounting tests |
| Web/desktop/iOS/other platform targets | `universal_pos/` includes Flutter platform scaffolding and native bridge source | PARTIAL / NOT VERIFIED | Per-platform CI builds, bridge contract tests, hardware parity and release artifacts |

## 3. P0 correctness findings

### P0-01 — Unverified mobile-money payment is recorded as a completed sale

**Evidence:** `app/src/main/java/com/example/data/remote/PosRepository.kt`, `completeSaleAtomic` (around lines 1225–1600), and `app/src/main/java/com/example/domain/finance/PaymentAdapter.kt`.

The payment adapters return `PENDING_VERIFICATION` when a mobile-money provider is not configured or has not confirmed a payment. The sale transaction nevertheless writes sale `status = COMPLETED`, reduces stock and posts a sale journal. This mixes an invoice/sale record with a settled/fulfilled transaction.

**Required correction:**
- Represent sale, fulfilment, payment and settlement as distinct states.
- Do not label a payment as confirmed until a verified provider callback or authorized manual reconciliation.
- Define whether pending orders reserve stock or reduce available-to-promise stock; never silently treat pending funds as settled.
- Reconcile customer balance, payment allocations, cash drawer and journal entries when provider confirmation/failure/reversal arrives.
- Add tests for unconfigured provider, pending callback, duplicate callback, failed callback, reversal and partial split payment.

### P0-02 — Partial refund can restore all original sale quantities

**Evidence:** `PosRepository.processRefundAtomic` (around lines 1898–2040).

When `restoreInventory` is true, the current flow reads the original sale item list and adds each original item quantity back to stock. The method accepts a refund amount but no returned-item quantities. A partial monetary refund can therefore restore the entire sale basket.

**Required correction:**
- Introduce explicit returned item/quantity lines tied to original sale lines.
- Validate cumulative returned quantities never exceed sold quantities.
- Make restock disposition explicit: sellable, damaged, expired or quarantined.
- Derive COGS reversal from the actual returned lines, not only a proportional cash amount.
- Add idempotency key per refund request and tests for partial return, full return, repeated request, concurrent refund and no-restock refund.
- Until item-level return quantities are supported, reject partial refunds that request inventory restoration rather than over-restocking.

### P0-03 — Refund operation lacks caller-supplied idempotency

**Evidence:** `PosRepository.processRefundAtomic` creates a new random refund document ID and an automation idempotency value based on the current time. A retried user action can create a second refund while refundable balance remains.

**Required correction:** accept a stable request idempotency key, use it as the deterministic refund document identity, and make the stock movement, journal, audit and automation event share that identity. Test repeated and concurrent submissions.

### P0-04 — Room migration coverage is incomplete

**Evidence:** `AppDatabase.kt` declares schema version 5 and registers `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5`; there is no `MIGRATION_1_2` in the current source.

**Required correction:**
- Establish every historically shipped schema version and provide a valid path to version 5.
- Export Room schemas and preserve them in version control.
- Test migrations from each supported historical schema using actual pre-migration database fixtures.
- Verify row counts, indexes, constraints, and data values after every migration.
- Never enable destructive migration fallback for production user data.

### P0-05 — Room migration tests do not prove historical upgrade safety

**Evidence:** `PosDatabaseMigrationTest.kt` creates an in-memory database at the current schema and tests DAO behavior. It does not create a v1/v2/v3/v4 database fixture and upgrade it.

**Required correction:** add historical schema fixtures and migration tests for every supported upgrade path, including populated data and rollback/error handling.

### P0-06 — Tenant/branch scoping must be proven at the repository boundary

**Evidence:** `PosDaos.kt` contains cache operations scoped by business in some queries, but `ProductCacheDao.decrementLocalStock(productId, qty)` and several mutation methods identify records only by product/local ID. Firestore rules provide a default deny and nested business rules, but rules alone do not prove all application query and offline queue paths are correctly scoped.

**Required correction:** include businessId/branchId in every local mutation predicate, verify the entity belongs to the active tenant/branch before mutation, and test malicious cross-tenant IDs against Room, repository and Firestore emulator.

## 4. High-priority gaps to close after P0

1. **Sales and documents:** invoice numbering concurrency, estimate/order/delivery note lifecycle, credit notes, recurring invoices and customizable templates.
2. **Inventory:** multiple batches per SKU, serial/IMEI tracking, FEFO, stock reservation, stock counts, valuation methods and warehouse-specific availability.
3. **Purchases:** multi-item PO, partial GRN, supplier bills, purchase returns and payment allocations.
4. **Accounting:** chart-of-accounts setup, account reconciliation, period close, fixed assets, depreciation, multi-currency revaluation and audit-safe reversals.
5. **CRM:** party groups, custom fields, credit days/limits, ageing, statements, consent, loyalty redemption and automated reminders.
6. **Reporting:** a complete catalogue with saved filters, drill-down and totals reconciled to source ledgers.
7. **Commerce:** storefront, cart/checkout, order fulfilment, delivery notes, pickup/delivery and order-to-ledger integration.
8. **Operations:** encrypted scheduled backups, restore verification, device migration, multi-user device/session management and audit export.
9. **Industry profiles:** complete each profile end-to-end using shared engines; do not treat profile flags or data models as completed vertical products.
10. **Automation:** activate and verify n8n templates against real configured integrations; include dry-run, permission, audit and dead-letter recovery.
11. **Internationalization:** externalize all user-facing strings and test complete English/Kiswahili journeys.
12. **Cross-platform:** require build/test/release evidence for every target; source scaffolding alone is not a release.

## 5. Release gates

A feature must not be marked `IMPLEMENTED_VERIFIED` until all applicable gates pass:

- Domain validation and business rules.
- Persistent data model and forward-only migration.
- UI workflow with loading, empty, error, retry and permission states.
- Offline behavior and conflict recovery where supported.
- Idempotency and concurrency tests.
- Tenant/branch isolation tests.
- Audit trail for sensitive/financial operations.
- Reports reconcile to source transactions.
- English and Kiswahili coverage.
- Unit, repository, integration and UI tests.
- CI build and test evidence for the target platform.
- Real provider sandbox/authority verification for external integrations.

## 6. Verification status at audit time

- Source inspection: performed for the paths listed above.
- GitHub Actions runs for the audited `main` SHA: no workflow runs were returned by the inspected endpoint.
- Combined commit status: no status entries were returned.
- Local Android build: not run in this audit.
- Automated test suite: not run in this audit.
- External payment/fiscal provider sandbox: not connected or verified.
- Production deployment/APK/AAB: not changed by this audit.

**Conclusion:** Universal POS has substantial foundations, but complete Vyapar parity is not yet proven. Fix P0 transaction integrity first, then implement and verify the remaining feature groups in dependency order. No feature is promoted to verified based only on documentation or UI presence.

## 7. Implementation update — 2026-11-21

The findings above remain the historical baseline. The following source changes have since been added on `feat/vyapar-feature-parity-ultimate`. They are implementation mitigations, not a declaration of full feature parity.

| Finding / area | Current implementation | Status after change | Still required |
|---|---|---|---|
| P0-01 unverified payment | `completeSaleAtomic` rejects any adapter result not in `SUCCESS` before Firestore transaction writes. Card and bank transfer remain pending without terminal/provider proof; mobile money waits for callback; customer credit is described and accounted for as receivable, not cash. | MITIGATED — fail closed | Real provider initiation, signed callbacks, durable event inbox, settlement journal and full sale/payment state machine |
| Payment reconciliation | Firestore transaction validates tenant ownership and allowed transition; exact callback replay is a no-op; duplicate provider transaction IDs are checked within the payment-method namespace. | IMPLEMENTED IN SOURCE / NOT TEST-VERIFIED | Emulator run, provider signature verification and reconciliation of sale, journal, drawer and customer balances |
| P0-02 partial/split refund | Partial monetary refund requesting full-basket restock is rejected until returned item quantities exist. Refunds on split-tender sales are also blocked until refund tender allocation exists. | MITIGATED — safe rejection | Returned sale-line quantities, cumulative return validation, disposition-aware restock/COGS reversal and tender-specific refund allocation |
| P0-03 refund idempotency | Deterministic refund document identity, stable automation outbox identity, request key reuse across ViewModel retries, same-sale in-flight guard and request-payload matching including stock-restoration intent. | IMPLEMENTED IN SOURCE / PARTIAL DURABILITY | Persist request keys across process death and run concurrent/replay emulator tests |
| P0-06 cached stock scope | Cached stock decrement now requires business, branch, active product, non-quarantined status, positive quantity and sufficient stock. Offline stock reservation and queue insertion share one Room transaction; a failed line rolls back prior reservations. | IMPLEMENTED IN SOURCE / NOT TEST-VERIFIED | Audit every remaining Room/offline mutation and run cross-tenant emulator/device tests |
| Offline queue atomicity | Offline stock reservation and queue insertion execute in one Room transaction. Missing/wrong-branch/quarantined/insufficient cached stock rolls back the queue write. Legacy `local_room_` products without tenant/branch identity are rejected for offline checkout. | IMPLEMENTED IN SOURCE / NOT TEST-VERIFIED | Historical Room fixtures, process-death tests and durable offline external-payment reconciliation UI |
| Offline automation | Queue entries emit `sale.queued_offline`, use a dedicated `upos-sale-queued-offline` webhook and carry payment methods plus a reconciliation flag. Added importable n8n template UPOS-23. | IMPLEMENTED IN SOURCE / NOT TEST-VERIFIED | Import/activate against a real configured n8n instance and verify webhook delivery/retry/dead-letter behavior |
| Enterprise UI | Shared responsive headers, section headings, neutral surfaces, semantic badges and full Material 3 typography scale applied across core and intelligence screens. Latest main-branch navigation and terminal work preserved during branch sync. | IMPLEMENTED IN SOURCE / NOT UI-TEST-VERIFIED | Run Compose tests, screenshot/device matrix, accessibility and localization audit |

### Validation after implementation update

- Regression tests have been added for payment adapter states, unverified checkout, payment reconciliation replay/duplicate IDs/provider namespaces, partial/split refund safety, refund replay and request-payload mismatch, cached-stock tenant/branch scope, insufficient stock, quarantine, atomic offline queue rollback, offline n8n event contract and shared Compose components.
- Tests and Gradle build have not been executed in this session. Do not mark these changes `IMPLEMENTED_VERIFIED` until CI succeeds.
- GitHub Actions currently returns `startup_failure` for the branch's `BuildFailed` runs with zero jobs created; no Android Gradle job has been observed.
- Feature branch was synchronized with current `main`; current comparison reports 0 commits behind and the PR reports `mergeable=true`.
- Room migration 1→2 history and historical migration fixtures remain unresolved. No speculative migration was added.
