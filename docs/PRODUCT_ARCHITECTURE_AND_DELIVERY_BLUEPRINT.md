# Universal POS — Product Architecture & Delivery Blueprint

**Owner:** Altavox Technologies  
**Target market:** Tanzania first; East Africa-ready  
**Client:** Android (Kotlin + Jetpack Compose); responsive companion web/desktop clients consume the same API contract  
**Default locale:** Swahili / English · **Default currency:** TZS · **Timezone:** Africa/Dar_es_Salaam

## 1. Product principles

1. **Offline-first, not offline-tolerant.** Every operational write is committed locally first, then placed in a durable outbox. Network sync is asynchronous, idempotent and retryable.
2. **Tenant isolation at every boundary.** A user may belong to multiple businesses. Every business-owned row carries `business_id`; branch and warehouse scoped records carry their corresponding IDs. Business switching must never leak cart, party, stock or financial data between tenants.
3. **One financial source of truth.** Store money as integer minor units, quantities as scaled integers (configured precision), and rates as basis points. Use decimal-safe domain calculations. Posted journal entries are balanced and immutable; corrections use reversals.
4. **Snapshot transaction facts.** Sales and purchase lines preserve item name/code, unit, conversion, price, tax method/rate, discount and cost at posting time. Editing a product later must not rewrite historical documents.
5. **Local and cloud contracts match.** Room is the device operational store and cache; Firestore is the current cloud runtime; PostgreSQL 16 is the companion/self-hosted schema blueprint. These are separate adapters over the same domain concepts, not interchangeable databases.
6. **Permission before action.** UI visibility is not security. Each command validates role/permission in the ViewModel/domain boundary and again in the cloud security rules/API.
7. **Never fake external verification.** Mobile-money, bank, fiscalization, email and WhatsApp actions remain pending/unconfigured until a trusted provider response is verified.

## 2. Target modular architecture

```
Compose UI (Android) / Web UI / Desktop UI
        |
Navigation + Screen State + Accessibility + i18n
        |
Feature ViewModels / Application Use Cases
        |
Domain modules (pure Kotlin)
  ├─ workspace & RBAC
  ├─ catalog & units
  ├─ parties & credit
  ├─ sales & receivables
  ├─ procurement & payables
  ├─ inventory & warehouse
  ├─ accounting & cash/bank
  ├─ tax & fiscal adapters
  ├─ reporting & analytics
  ├─ online store
  └─ backup, audit & sync policies
        |
Repository interfaces
        |
Data adapters
  ├─ Room local database + encrypted private files
  ├─ transactional outbox + WorkManager
  ├─ Firestore cloud adapter (current Android runtime)
  └─ PostgreSQL/API adapter (companion deployment blueprint)
```

### Dependency rules

- UI may call application use cases, never raw Firestore or SQL.
- Domain code has no Android, Compose, Firebase or Room dependency.
- Data adapters implement repository interfaces and map DTOs to domain models.
- A transaction command writes the business document, stock movement, payment/journal effects, audit event and outbox event atomically within the strongest available local/cloud transaction boundary.
- Outbox event envelope: `event_id`, `business_id`, `branch_id`, `aggregate_type`, `aggregate_id`, `event_type`, `schema_version`, `idempotency_key`, `occurred_at`, `payload`, `sync_state`, `attempt_count`, `last_error`.
- Conflict policy: append-only financial events are never silently overwritten. Master-data conflicts use explicit version comparison and a user-visible resolve/keep-local/keep-server decision.

## 3. Existing implementation baseline

The current Android app already has substantial foundations:

| Area | Existing entry points | Status / key next step |
|---|---|---|
| Workspace & multi-business | `PosViewModel`, `PosRepository`, `Business`, `Branch`, `Warehouse` | Existing; strengthen tenant tests and business-scoped offline queues |
| Settings | `SettingsScreen`, `BusinessSettingsEditor`, `PosPreferencesStore` | Business profile, tax, branches, users, audit, security, invoice templates and integrations exist; General Preferences tab added as first slice (language and device theme); product HSN/MRP snapshots now persist through Room v16 |
| Items / inventory | `InventoryScreen`, `ProductListScreen`, `ProductViewModel`, `CachedProductEntity` | Product CRUD, scanning, stock and tax basics exist; next: normalized units, variants/images, category and bulk/import workflows |
| Parties | `CrmSupplyScreen`, `Customer`, `Supplier` | Customer/supplier, statements, payments and reminders exist; next: unified groups, full TIN/email/address/credit fields and duplicate-safe import |
| Sales / POS | `PosTerminalScreen`, `SaleDocumentsScreen`, `PosCalculator` | POS, quotations/orders, returns, discounts, split/partial payment and receipts exist; next: document numbering, invoice tax groups, delivery challans and immutable line snapshots |
| Purchases | `CrmSupplyScreen`, `PurchaseOrder`, `PurchaseReturn` | Purchase orders/receipts/returns exist; next: purchase invoice lifecycle, line snapshots, supplier credit and approval |
| Accounting / cash-bank | `FinanceScreen`, `AccountingEngine`, `BusinessSuiteModels` | Cash drawer, ledgers and statements exist; next: multiple account types, reconciliation, cheques and loan schedules |
| Reports | `ReportsScreen`, `UniversalReportBuilder` | Date filters, core reports and exports exist; next: full report catalogue, saved filters, schedules and role-scoped exports |
| Online store | `OnlineStoreScreen`, `StoreOrder` | Store surface and order model exist; next: public catalogue API, QR/link, stock reservation and verified payment flow |
| Security & backup | `AndroidKeystoreVault`, `PortableBackupArchive`, `DeviceBackupRestoreManager` | Keystore, encrypted archive, audit and device backup foundations exist; full cloud business backup and tested restore drill remain separate work |

Do not interpret a screen, model, or PostgreSQL table as proof that its end-to-end workflow is complete. A module is complete only after persistence, tenant rules, offline replay, audit, tests and real device/provider verification are covered.

## 4. Database schema catalogue

The PostgreSQL blueprint is additive: apply `001_initial_schema.sql`, then `002_intelligence_and_engines.sql`, then `003_business_suite_expansion.sql`. The Android Room database remains a smaller device operational store and must receive explicit Room entities/DAOs/migrations for each feature that needs offline operation.

### Identity, tenant and configuration
- `businesses`, `users`, `business_members`, `branches`, `warehouses`
- `user_preferences` (language, device theme, UI density and user defaults)
- `business_preferences` (currency, timezone, date/number formats, rounding, negative-stock policy, default warehouse/payment, sale/purchase defaults)
- `document_sequences` (business + branch + document type + financial year + prefix + next number)
- `print_profiles`, `item_table_preferences`, `registered_devices`

### Catalog and inventory
- `products`, `product_categories`, `product_images`, `product_variants`
- `units`, `product_unit_conversions` (base-unit multiplier stored as scaled integer/rational fields)
- `tax_rates`, `tax_groups`, `tax_group_rates`, `product_tax_assignments`
- `stock_movements`, `stock_adjustments`, `stock_counts`, `stock_transfers`, `stock_transfer_lines`
- Product snapshots on document lines preserve SKU, name, unit, quantity conversion, price, discount, tax and cost.

### Parties and commerce
- Existing `customers` and `suppliers`, extended with party groups, tax assignment and contact metadata.
- `party_groups`, `party_group_members`, `party_opening_balances`
- `sales`, `sales_lines`, `sale_documents`, `payments`, `refunds`
- `purchases`, `purchase_lines`, `purchase_documents`, `purchase_returns`
- `store_settings`, `store_catalogue_items`, `store_orders`, `store_order_lines`, `store_order_events`

### Finance and accounting
- Existing `ledger_accounts`, `journal_entries`, `journal_lines`, `expenses`, `cash_sessions`
- `bank_accounts`, `account_transfers`, `bank_statement_lines`, `bank_reconciliations`
- `cheques`, `loan_accounts`, `loan_repayments`, `expense_categories`, `recurring_expense_rules`, `expense_attachments`, `expense_approvals`
- Mobile money is an account type (M-Pesa, Airtel Money, Mixx by Yas, HaloPesa), not a fake payment gateway.

### Operations, integrity and lifecycle
- `audit_logs`, `outbox_events`, `idempotency_records`, `sync_conflicts`
- `import_batches`, `import_rows`, `bulk_update_jobs`, `barcode_label_jobs`
- `recycle_bin_entries` (soft-delete snapshots and restore metadata), `financial_years`, `year_closings`
- `scheduled_reports`, `report_delivery_attempts`

All tenant tables must enforce Row-Level Security using the active business context. Use restrictive policies in production, least-privilege DB roles, encrypted transport, encrypted device storage and server-side secret vaults. Never store provider API secrets in business documents.

## 5. Screen and navigation inventory

### Settings
- General: language, theme, number/date preferences and user defaults.
- Business: legal identity, TIN/VRN, currency, timezone, tax behaviour, receipt branding and industry modules.
- Transactions: numbering, due dates, discounts, extra charges, round-off, stock policy and item columns.
- Print: A4/A5, bilingual/tax templates, 58/80mm, logo, QR/barcode, printer and share actions.
- Tax: tax rates/groups, inclusive/exclusive policy and tax summaries.
- People & Access: owner/manager/cashier/accountant/custom roles, permissions, PIN/password policy.
- Backup & Security: encrypted export/import, restore preview, retention, audit, device and sync controls.

### Core modules
- Items: catalogue list, create/edit, barcode scan, variants, units, images, tax group, stock ledger, import/export and bulk update.
- Parties: customer/supplier directory, create/edit, groups, balances, statements, ageing and reminders.
- Sales: POS, quotation, sales order, tax invoice, delivery challan, sale return, payment allocation and receipt.
- Purchases: purchase order, goods received, purchase invoice, supplier payment, purchase return and approval.
- Reports: sales/purchase, item/party/user performance, profit, stock, receivable/payable ageing, cash/bank, expenses/income, tax, trial balance and balance sheet.

### Additional modules
- Cash & Bank, Expenses, Online Store, Utilities, Data Verification, Recycle Bin and Financial Year Close.
- Floating `+` action menu is a command launcher; each action routes to a real form/workflow and is permission checked.

## 6. Delivery sequence and acceptance gates

1. **Settings foundation** — General preferences, business defaults, tax/transaction/print settings, encrypted backup UX, settings tests.
2. **Items** — categories, unit conversion, variants/images, tax assignment, import preview, bulk update, barcode labels, stock movement.
3. **Parties** — unified customer/supplier lifecycle, groups, contact/TIN, opening balances, credit limits, statements and import deduplication.
4. **Sales** — sequence allocation, line snapshots, discounts/charges/rounding, tax groups, payment allocation, offline replay, returns and print/share.
5. **Purchases** — purchase order → receive → invoice → supplier payment → return, cost/stock accounting and approvals.
6. **Reports** — date range and filters, deterministic report queries, CSV/XLSX/PDF, chart summaries and scheduled delivery.
7. **Cash & Bank / Online Store / Utilities / Year Close** — build on verified ledgers and stable sync contracts.

### Definition of done for each module
- Swahili and English labels and validation.
- Business/branch isolation tests.
- Room migration + DAO tests for offline data.
- Firestore rules/API authorization tests.
- Outbox idempotency, retry and conflict tests.
- Audit trail and restore/export compatibility.
- Empty/loading/error/offline states.
- Accessibility, tablet/phone layout and keyboard/scanner flow.
- Unit + repository + Compose tests pass; CI builds APK/AAB.
- Device test on Android hardware. External provider flows require sandbox/production evidence before being marked connected.


## Complete 12-module contract

The consolidated module boundaries, logical data model, endpoint matrix, cross-module event catalogue, permission domains, offline/sync rules and approval boundary are documented in [UNIVERSAL_POS_12_MODULE_ARCHITECTURE.md](UNIVERSAL_POS_12_MODULE_ARCHITECTURE.md). This is a design artifact only; implementation remains gated on owner approval.
