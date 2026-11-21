# Vyapar Feature Parity & Universal POS Ultimate Expansion

**Repository:** yurian51/universal-pos  
**Product:** UNIVERSAL POS ULTIMATE  
**Developer:** ALTAVOX TECH  
**Package:** space.altavox.universalpos

## 1. Objective and non-negotiable rules

Deliver a production-grade capability set covering the publicly documented Vyapar billing, POS, inventory, accounting, payments, party management, reporting, online-store, backup, collaboration and operational workflows, while extending it for international and Tanzania/East Africa use.

This is a feature-parity specification, not a claim that every item is already implemented. Audit every capability against source code and mark IMPLEMENTED_VERIFIED, PARTIAL, MISSING, BLOCKED_EXTERNAL or NOT_APPLICABLE. A screen, model, placeholder, blueprint or mock response is not a working feature.

- Preserve working behavior and architecture. Do not rebuild the app or replace Room/Firebase/n8n without a documented architecture decision.
- Inspect source, schemas, migrations, security rules and tests before changing a module.
- Financial values use integer minor units or exact decimal arithmetic; never floating-point money.
- Every transaction has tenant/business/branch scope, actor, timestamps, audit history and idempotency key.
- Offline operations are durable, queued, retryable and conflict-aware. Never silently discard or duplicate a transaction.
- Never fabricate payments, gateway confirmations, fiscal stamps, tax authority responses, inventory movements, AI results or successful sync.
- External services remain NOT_CONFIGURED until real credentials, contracts, callbacks and verification tests exist.
- Feature flags and industry profiles enable only relevant capabilities.
- English and Kiswahili first, with a complete i18n architecture for more locales.
- Tanzania settings are configurable, not hard-coded globally: TZS default, configurable tax profiles, TRA/EFD only through official specifications and approved provider access.
- Do not copy Vyapar branding, proprietary assets, source code or UI pixel-for-pixel. Build equivalent capabilities with original Universal POS UX.

## 2. Complete feature scope

### A. Business setup, workspace and dashboard
- Guided onboarding, business profile, logo, legal/tax identifiers, address, contacts, fiscal country, timezone, fiscal year, base currency and invoice numbering.
- Multiple businesses, branches, outlets, warehouses, counters and registers.
- Business type and industry profiles; configurable modules and navigation.
- Dashboard widgets for sales, purchases, gross margin, net profit, expenses, cash/bank, receivables, payables, stock value, low stock, expiry, top products, returns and cash flow.
- Date range, branch, warehouse, salesperson, category and payment filters; saved views and customizable layout.
- Daily business status and opening/closing summaries.
- Data freshness, offline, sync backlog and integration health indicators. Never label stale or local-only data as live cloud data.

### B. Sales, POS and invoicing
- Fast touch-first POS, product search, barcode/QR scan, SKU lookup, favourites, categories and quick keys.
- Cart hold/park/resume, multiple concurrent carts, draft bills, notes and customer selection.
- Cash, card, bank transfer, mobile money, wallet, credit, split tender, partial payment and mixed payment.
- Change due, cash denomination, cash rounding rules and payment references.
- Tax-inclusive/exclusive prices, configurable tax groups, exemptions, discounts, surcharges and service charges.
- Item-level and invoice-level fixed/percentage discounts, approval limits and discount reasons.
- Retail, wholesale, tiered, customer-specific and branch-specific price lists.
- Unit conversion and multi-unit sales (piece, pack, box, carton, kg, g, litre, metre, service hour).
- Quotes/estimates, pro-forma invoices, sales orders, delivery notes/challans, invoices, receipts and credit notes.
- Convert quote/order/delivery note to invoice without duplicate stock or accounting postings.
- Recurring invoices and scheduled billing.
- Sales returns, exchanges, refunds, store credit, voids and cancellations with permission checks and full reversal ledger.
- Customer display mode, weighing scale integration, cash drawer kick, receipt printer and barcode scanner support.
- Salesperson attribution, commissions, shifts and cashier-wise totals.
- Custom invoice templates, themes, logo, header/footer, terms, payment instructions, QR, signature, custom fields and multilingual documents.
- Print, PDF, share, email, SMS and WhatsApp share intents; local document copy and delivery status.
- Invoice lifecycle: draft, issued, partially paid, paid, overdue, cancelled, returned, refunded and disputed.
- Sequential invoice numbering with branch/financial-year rules and concurrency-safe allocation.

### C. Purchases and supplier operations
- Supplier directory, contacts, tax identifiers, addresses, opening balances and supplier groups.
- Purchase quotations, purchase orders, goods received notes, purchase bills, debit notes and supplier returns.
- Partial receipts, backorders, landed costs, freight, duties and additional charges.
- Supplier-specific price lists, lead times, minimum order quantities and payment terms.
- Purchase approval workflow and budget controls.
- Purchase payment, advance, partial settlement and payable allocation.
- Automatic stock update only on the configured receipt/posting event.
- Purchase-to-stock-to-ledger traceability and duplicate invoice detection.
- Supplier performance, purchase history and outstanding balances.

### D. Inventory and warehouse management
- Product/service catalogue with SKU, barcode, QR, image, description, brand, category, subcategory, tags and custom attributes.
- Variants (size, colour, model), bundles, kits, composites and assemblies.
- Batch/lot, serial number, IMEI, manufacturing date, expiry date and warranty tracking.
- Multiple units of measure, conversion factors and precision controls.
- Opening stock, stock adjustment, stock count, cycle count and physical inventory reconciliation.
- Stock transfers between warehouses/branches, transfer dispatch and receiving confirmation.
- Stock reservation, committed stock, available-to-promise and backorders.
- Reorder points, minimum/maximum levels, safety stock and replenishment suggestions.
- Low-stock, out-of-stock, overstock, expiry and dead-stock alerts.
- FIFO, weighted average and configurable costing; valuation history.
- Stock movement ledger, stock ageing, valuation and item profitability.
- Damaged, expired, quarantined, returned and write-off stock with reason and approval.
- Barcode generation, label layouts, batch printing and scan-based stock count.
- Supplier/customer product mapping and import/export via CSV/XLSX.
- Multi-location stock visibility with permission-aware access.
- Inventory audit trail; no silent quantity edits.

### E. Customers, suppliers and CRM
- Unified party directory with customer/supplier/both classification.
- Individual and company profiles, contacts, billing/shipping addresses, tax IDs and custom fields.
- Groups, tags, notes, attachments, communication history and activity timeline.
- Opening balances, party ledger, credit/debit balance and transaction history.
- Credit limits, credit days, risk status, overdue ageing and blocked-account rules.
- Customer-specific pricing, discounts, tax treatment and payment terms.
- Supplier-specific purchase conditions and lead time.
- Customer statements, account confirmation and balance sharing.
- Bulk payment reminders and configurable reminder schedules.
- Loyalty points, tiers, rewards, coupons, gift vouchers and redemption controls.
- Customer feedback, complaints, returns and support cases.
- Consent, communication preferences and privacy/data export controls.

### F. Accounting and finance
- Double-entry general ledger with immutable posted journal entries.
- Chart of accounts templates with localization and editable account mapping.
- Cash book, bank book, petty cash, cash drawers and bank accounts.
- Income, other income, expenses, recurring expenses and expense categories.
- Expense attachments, receipt capture, approvals, billable expenses and reimbursements.
- Accounts receivable/payable, party ledgers, ageing and settlement allocation.
- Payment-in, payment-out, contra, bank transfer, deposits, withdrawals and journal vouchers.
- Opening balances and controlled adjustments.
- Bank reconciliation, statement import, matching rules and unmatched transaction queue.
- Cash register opening, closing, cash count, variance and cashier handover.
- Loans, interest, credit cards, overdrafts and liability accounts.
- Fixed assets, depreciation schedules and disposal accounting.
- Cost centres, projects, departments and branch-level profitability.
- Trial balance, profit & loss, balance sheet, cash flow and general ledger.
- Period close, lock dates, audit trail and controlled reopening.
- Multi-currency accounts, exchange rates, realized/unrealized FX gains/losses.
- Accounting export/import mapping; Tally-compatible export where format is supported.
- Enforce balanced debits and credits, reversal entries instead of destructive edits, and reproducible report totals.

### G. Taxes, compliance and fiscal documents
- Country-specific tax engine with configurable VAT/GST/sales tax, rates, inclusive/exclusive modes and exemptions.
- Tax groups, compound taxes, withholding tax and item/party-specific tax treatment.
- Tax summary, sales tax, purchase tax, input/output tax and filing-period reports.
- E-invoice/e-way bill/fiscal receipt adapter architecture where legally applicable.
- Tanzania: configurable TRA/EFD/VFD adapter, fiscal receipt status, control codes and official verification response only.
- Kenya KRA eTIMS, Uganda URA eFRIS and other country adapters only against current official specifications.
- Tax rounding, credit-note reversal and audit-ready source transaction links.
- Compliance configuration by legal entity and jurisdiction. Do not assume Indian GST/UPI/E-way bill rules apply in Tanzania.
- Mark unsupported or unconfigured integrations clearly; never issue fake compliant documents.

### H. Payments and collections
- Payment method registry and tenant-level gateway configuration.
- Cash, bank, card, QR, wallet, credit and payment-link workflows.
- Tanzania adapters: M-Pesa Daraja, Airtel Money, Mixx by Yas, HaloPesa, AzamPesa and banks, subject to merchant onboarding and official API access.
- Unified payment lifecycle: initiated, pending, authorized, captured, settled, failed, reversed, refunded, disputed and reconciled.
- Signed webhook verification, idempotency, replay protection and transaction reference uniqueness.
- Payment allocation across invoices and customer accounts.
- Payment links, QR collection, partial payments and receipts.
- Settlement reports, gateway fees, chargebacks, reconciliation and refund controls.
- Never mark a transaction paid from a client-side success screen alone. Require trusted provider confirmation or verified cash tender.

### I. Receivables, payables and reminders
- Due date, payment terms, partial settlement and outstanding balance.
- Customer and supplier ageing buckets and overdue dashboards.
- Automated reminders by in-app notification, SMS, email and WhatsApp provider integration.
- Reminder templates, language, frequency, quiet hours, opt-out and delivery logs.
- Bulk reminders with preview and permission checks.
- Collection follow-up tasks and promise-to-pay tracking.
- Supplier due calendar and planned payment schedule.

### J. Online store and digital commerce
- Public storefront with business branding, catalogue, categories, search and product details.
- Product availability based on authorized stock source; never oversell reserved stock.
- Cart, checkout, customer details, pickup/delivery choice and order confirmation.
- Configurable delivery zones, fees, schedules and fulfilment status.
- Online payment adapter and cash-on-delivery options where enabled.
- Store links, QR codes, share-to-WhatsApp and social sharing.
- Order management: new, accepted, processing, ready, dispatched, delivered, cancelled and returned.
- Sync store orders to POS, inventory, customer and accounting once only.
- Store settings, SEO metadata, domain mapping and privacy/terms pages.
- Multi-branch fulfilment and pickup location selection.

### K. Delivery, challans and fulfilment
- Delivery notes/challans, consignor/consignee, address, instructions and proof of delivery.
- Shipment/consignment tracking, delivery status, driver/agent assignment and route notes.
- Partial deliveries and backorders.
- Customer acknowledgement/signature/photo attachment with permissions.
- Convert delivery note to invoice with stock/accounting idempotency.
- Delivery fees, returns to warehouse and failed-delivery reasons.

### L. Reports, analytics and exports
- Sales, purchase, expense, income, tax, inventory, party, payment, cashier and accounting reports.
- Daily/monthly/yearly summaries and comparison periods.
- Sales by item/category/brand/customer/supplier/branch/user/channel.
- Gross margin, net profit, discount impact and item profitability.
- Stock summary, movement, valuation, ageing, batch expiry and reorder reports.
- Receivable/payable ageing, party statements and collection performance.
- Cash flow, cash/bank book, reconciliation and expense analysis.
- Tax summaries and jurisdictional filing exports.
- Dashboard charts, filters, drill-down to source transaction and saved reports.
- Export PDF, CSV and XLSX; print and share with access control.
- Large report generation must be paginated/background-capable and consistent with a defined as-of timestamp.
- Minimum 37 report templates as a parity target, with report catalogue and coverage tests.

### M. Multi-user, teams and security
- Owner/admin/staff roles and granular permissions for view/create/edit/delete/approve/export/refund/discount/close/reopen.
- Role templates and custom roles; branch/warehouse data scope.
- Multi-device and multi-user synchronization with session/device management.
- Invite, activate, suspend and revoke users.
- Approval limits and maker-checker workflow for refunds, adjustments, expenses, discounts and journals.
- PIN/biometric re-authentication for sensitive operations.
- Secure token storage, encrypted local sensitive data, least privilege and tenant isolation.
- Audit log for login, configuration, data export, edits, approvals and financial actions.
- Session expiry, device revocation and account recovery.
- Never rely on UI-only permission checks; enforce authorization in repository/backend/security rules.

### N. Backup, restore, migration and continuity
- Automatic scheduled backup, manual backup, encrypted export and cloud backup destination adapters.
- Backup status, timestamp, size, integrity verification and retention policy.
- Restore preview, business selection, schema compatibility and confirmation workflow.
- Device migration and transfer to new phone/desktop.
- Offline export to CSV/PDF/XLSX where appropriate.
- Backup encryption, integrity hash, key management and recovery documentation.
- Restore must be tested, not merely backup creation.
- Conflict-safe sync, tombstones, retries, dead-letter handling and sync diagnostics.

### O. Messaging, documents and paperless workflows
- Share invoice, estimate, receipt, statement, reminder, purchase order and report.
- WhatsApp/SMS/email provider adapters with delivery state and retry.
- Custom message templates and per-transaction automatic messaging settings.
- Attachments, document archive, searchable transaction files and retention.
- Digital signature/acknowledgement where legally valid.
- Avoid exposing sensitive customer or financial data in public links.

### P. Utilities, import/export and settings
- Bulk product/party import with mapping, preview, validation, duplicate detection and rollback.
- Export business data with permission checks and audit.
- Units, categories, brands, tax rates, payment modes, invoice templates and numbering.
- Financial year, date/time, timezone, decimal precision and regional formats.
- Multi-currency and multi-language configuration.
- Data cleanup tools with dry-run, dependency checks and explicit confirmation.
- Help centre, diagnostics, support bundle with secrets/PII redacted.
- Subscription/plan entitlements only where a real billing system is configured.
- Rewards/referrals only where supported by a real service; no fake balances.

### Q. Industry-specific operating profiles
Use reusable modules, not duplicated transaction engines:
- Retail, supermarket and convenience store.
- Wholesale, distributor and stockist.
- Restaurant/cafe: table/order management, KOT, kitchen status, menu, modifiers, combos, service charge and split bills.
- Pharmacy: batch/expiry, controlled-item permissions, prescription-required flags and applicable local regulation.
- Hardware/building materials: length/area/volume/weight units, cut quantities and project/customer pricing.
- Fashion: size/colour matrix and variants.
- Electronics: serial/IMEI, warranty, repair and exchange.
- Beauty/salon/services: service catalogue, staff, appointment and commission.
- Manufacturing: BOM, raw materials, work orders, production consumption, finished goods and wastage.
- E-commerce and omnichannel order fulfilment.
- Hotel/lodging: room/service billing integration where enabled.
- Repair/workshop: job cards, parts, labour and status.
- Each profile has its own acceptance tests and permission matrix.

### R. Automation, AI and integrations
- n8n workflow catalogue for reminders, reorder, daily reports, backup checks, approvals and customer messaging.
- Event-driven automation with signed webhooks, retries, idempotency and audit logs.
- Automation enable/disable, dry-run, run history and failure queue.
- AI summaries, sales insights, anomaly detection, reorder suggestions and natural-language queries grounded in authorized business data.
- AI must cite underlying records/period and label estimates; no invented transactions or actions.
- Human approval for payments, refunds, accounting adjustments, destructive operations and external messages at scale.
- API keys, OAuth/webhook secrets stored securely; redact secrets from logs.
- Import/export integrations and documented public API.

## 3. Tanzania and international defaults

- Default locale English and Kiswahili; default currency TZS, both configurable per business.
- Timezone is selected from business settings; device timezone is only a safe fallback.
- Tax configuration is jurisdiction-specific. Do not hard-code 18% VAT for every tenant or assume it is always the correct rate.
- Payment registry includes the named Tanzania mobile-money providers and banks, but each provider remains NOT_CONFIGURED until real credentials and verified callbacks exist.
- TRA/EFD/VFD integration is an official adapter boundary, not a fabricated fiscal stamp.
- Support international currencies, tax regimes, date formats, units, languages and numbering formats.
- Preserve original currency, exchange rate, base-currency amount and rate timestamp on financial records.

## 4. Architecture and implementation constraints

Keep the current Android Kotlin + Jetpack Compose foundation and existing Room/Firebase/n8n components. Extend existing domain/data/UI layers. Maintain clean boundaries between domain logic, persistence, providers and UI.

- Domain modules: sales, purchases, inventory, parties/CRM, finance, tax/fiscal, payments, reporting, online store, fulfilment, identity/RBAC, backup/sync, automation and industry profiles.
- Single source of truth for posting sales, stock movements, payments and journals. No parallel engines that create duplicate postings.
- Transaction orchestration: validate actor/tenant -> validate stock/pricing/tax -> persist local transaction -> create inventory movements -> create balanced journal -> enqueue sync/events -> reconcile provider status.
- Room schema migrations are forward-only, tested from every supported version and never destructive in production.
- Cloud Firestore rules and backend APIs enforce tenant and branch isolation. Local UI state is not an authorization boundary.
- Use idempotency keys for sales, payments, refunds, webhooks, sync events and automation.
- Outbox/inbox patterns with bounded retries, exponential backoff, dead-letter recovery and observability.
- Concurrency control for invoice numbering, stock reservation, payment allocation and sync conflict resolution.
- Provider adapters expose states: NOT_CONFIGURED, CONFIGURED_UNVERIFIED, ACTIVE, DEGRADED, DISABLED.
- Keep secrets out of source control, logs, crash reports and support exports.
- Reuse current engines where correct; avoid unnecessary dependencies and overengineering.

## 5. Delivery plan and priority

### P0 — Correctness and foundation
1. Audit current implementation against every section in this document.
2. Establish a feature registry with owner, code path, data model, permission, offline behavior, tests and evidence.
3. Fix correctness gaps in sales posting, inventory ledger, double-entry finance, refunds, payments, tenant isolation, database migrations and sync idempotency.
4. Make CI reliable and produce repeatable build/test evidence.
5. Add regression tests before extending critical transaction paths.

### P1 — Core Vyapar parity
1. Complete sales documents, purchases, party ledgers and payment allocation.
2. Complete inventory batch/expiry, warehouse transfers, stock count and alerts.
3. Complete expense, cash/bank, receivable/payable and reminders.
4. Complete tax reports, invoice customization, print/share and exports.
5. Complete backup/restore, multi-user controls and essential reports.

### P2 — Growth and omnichannel
1. Online store, order lifecycle, delivery notes and fulfilment.
2. Loyalty, customer engagement, automated reminders and messaging.
3. Bank reconciliation, advanced reports, import/export and accounting interoperability.
4. Multi-branch analytics, approval workflows and industry profiles.

### P3 — Advanced Universal capabilities
1. Manufacturing, restaurant, pharmacy, hotel and service verticals.
2. Verified payment provider integrations and fiscal adapters.
3. n8n automation, AI insights and public API integrations.
4. Advanced BI, forecasting and multi-entity consolidation.

Do not start every vertical simultaneously. Complete and verify one shared engine before building dependent industry workflows.

## 6. Definition of done for every feature

A feature is complete only when all applicable criteria pass:
- End-to-end UI workflow exists and is accessible by the correct role.
- Domain validation and error states are implemented.
- Persistent schema and tested migrations exist.
- Offline create/read/update behavior and later sync are proven where supported.
- Idempotency and duplicate-submit tests pass.
- Tenant/branch isolation and backend authorization tests pass.
- Audit history is recorded for sensitive actions.
- Reports reconcile to source transactions.
- English and Kiswahili strings are externalized; no hard-coded UI text in new screens.
- Accessibility, loading, empty, error and retry states are covered.
- Unit, repository, integration and UI tests pass as appropriate.
- Documentation and feature registry are updated.
- External integrations are tested against sandbox/provider responses; otherwise explicitly remain blocked/unconfigured.

## 7. Required test scenarios

- Sell online and offline; sync repeatedly; assert exactly one sale, one stock movement set and one balanced journal.
- Retry a payment callback multiple times; assert one payment allocation.
- Refund a partially paid sale; assert correct cash/customer balance, stock and tax reversal.
- Transfer stock between warehouses; assert dispatch is unavailable at source and receipt occurs once at destination.
- Receive purchase partially; assert inventory and payable match received quantity and approved bill.
- Apply tax-inclusive and tax-exclusive prices with discounts, returns and currency conversion; assert deterministic rounding.
- Attempt cross-tenant and unauthorized branch access through direct repository/backend calls; assert denial.
- Restore an encrypted backup into a clean installation and reconcile totals.
- Close and reopen a cash register with counted cash; assert variance is recorded.
- Generate reports for the same as-of timestamp and reconcile to the ledger.
- Simulate provider timeout, duplicate webhook, invalid signature and reversal.
- Test schema migration from every supported Room database version.
- Test large product imports with invalid rows, duplicates and rollback.
- Test reminder opt-out, quiet hours and delivery failure retry.

## 8. Feature coverage register

Maintain a machine-readable or Markdown coverage table with one row per capability:
**Feature ID | Capability | Status | Existing code path | Required change | Permission | Offline behavior | Tests | Evidence | Blocker**.

Allowed status values: IMPLEMENTED_VERIFIED, PARTIAL, MISSING, BLOCKED_EXTERNAL, NOT_APPLICABLE.

Do not mark this specification itself as implementation evidence. Audit the repository and attach actual file paths, test names, CI run links and provider verification records.

## 9. Benchmark sources

Public feature inventory checked against Vyapar official product pages and feature guide:
- https://vyapar.com/
- https://vyaparapp.in/business-management-software
- https://vyaparapp.in/blog/vyapar-app-features/
- https://vyapar.com/pos-software
- https://vyaparapp.in/free/small-business-accounting-software/cloud-based

Availability can vary by platform, plan, country and product version. Re-check the live official product before claiming exact parity. This document captures broad capability scope and adds Universal POS-specific international, offline-first, Tanzania and enterprise requirements.

---
**Developed by ALTAVOX TECH** · https://altavox.space
