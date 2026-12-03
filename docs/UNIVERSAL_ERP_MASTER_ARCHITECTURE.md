# Universal Business Platform — POS + ERP Master Architecture

**Owner:** Altavox Technologies  
**Product decision:** Unified POS + ERP platform; all advanced ERP domains are included in the target architecture and delivered incrementally.  
**Repository:** `yurian51/universal-pos`  
**Baseline branch:** `feature/universal-command-architecture`  
**Baseline commit inspected:** `eb39f313a34809509acd9a5c019603bf0d97a4f3`  
**Market defaults:** Tanzania first; TZS; Africa/Dar_es_Salaam; Swahili and English.  
**Status:** Architecture decision and target design; not a claim that all modules are implemented or deployed.

## 1. Product decision

Universal POS and Universal ERP are one unified product, not two separately licensed applications with duplicated data.

- **Universal POS** is the fast operational workspace for checkout, sales, services, stock and daily cash operations.
- **Universal ERP** is the expanded capability set for procurement, warehouses, finance, people, manufacturing, assets, projects, compliance and multi-branch operations.
- A business sees modules enabled by its business type, subscription entitlements, permissions and configuration.
- A small shop should retain a simple POS-first experience. An enterprise can enable the full ERP workspace without migrating to a different product.

**Universal Command remains a separate platform control-plane product** for Altavox platform staff. It is not the merchant ERP and must not become an ordinary merchant navigation tab.

## 2. Product planes and boundaries

### 2.1 Merchant plane — Universal Business Platform

Owns tenant business operations and records:

- POS, sales, purchases, stock, service orders and customer/supplier relationships.
- Accounting, cash, bank, tax, payroll and operational costs.
- Branches, warehouses, employees, approvals, documents and integrations.
- Offline device operations, sync, merchant backups and business reporting.

### 2.2 Platform control plane — Universal Command

Owns SaaS/platform lifecycle:

- Platform staff identities, roles, permissions and sessions.
- Business directory and lifecycle metadata.
- Plans, entitlements, subscriptions and platform revenue.
- System health, incidents, releases, feature flags and announcements.
- Support cases, scoped support grants and platform audit events.
- Privacy-minimized aggregate analytics.

A platform role does not automatically grant tenant membership or access to private merchant records. Support access must be separately authorized, reason-bound, time-limited and audited.

## 3. Unified ERP module catalogue

The following modules belong to one product and share identity, master data, accounting, workflow, audit, documents and reporting. Inclusion in this catalogue means architectural scope, not implementation completion.

| ID | Module | Main capabilities |
|---|---|---|
| M01 | Workspace & Organization | Multiple businesses, branches, warehouses, business profile, preferences and device registration |
| M02 | Team, HR & Access | Users, invitations, memberships, roles, granular permissions, employee records and access reviews |
| M03 | Product & Service Catalogue | Products, non-stock services, categories, variants, units, conversions, barcode, tax and media |
| M04 | CRM & Parties | Customers, suppliers, contacts, groups, credit limits, statements and loyalty |
| M05 | Sales & POS | Checkout, quotations, orders, invoices, receipts, split payments, returns, refunds and delivery notes |
| M06 | Procurement & Payables | Purchase requests, approvals, supplier orders, receiving, invoices, returns and supplier payments |
| M07 | Inventory & Warehouse | Stock ledger, counts, transfers, reservations, batches, serials, expiry, damaged stock and replenishment |
| M08 | Accounting & General Ledger | Chart of accounts, journals, receivables, payables, trial balance, balance sheet and P&L |
| M09 | Treasury & Banking | Cash drawers, bank accounts, reconciliation, transfers, loans, cheques and cash-flow forecasting |
| M10 | Tax & Fiscal Compliance | Tax groups, inclusive/exclusive pricing, tax periods, statutory reports and verified fiscal-provider adapters |
| M11 | Manufacturing & Production | BOMs, routings, work orders, material issue/consumption, WIP, finished goods and production costing |
| M12 | Quality, Safety & Compliance | Quality inspections, non-conformance, corrective actions, workplace safety and evidence |
| M13 | Asset Management | Asset register, assignment, maintenance, depreciation and disposal |
| M14 | Fleet & Logistics | Vehicles, drivers, fuel, maintenance, dispatch, delivery and route cost |
| M15 | Projects & Job Costing | Projects, tasks, milestones, budgets, time/cost capture and project profitability |
| M16 | Service & Job Management | Service catalogue, work orders, job cards, materials consumed, technician assignment and completion |
| M17 | HR Attendance & Payroll | Attendance, shifts, leave, timesheets, payroll runs, deductions and payslips |
| M18 | E-commerce & Channels | Online catalogue, orders, stock reservation, channel sync and verified payment callbacks |
| M19 | Documents & Workflow | Document centre, approvals, signatures, templates, retention and workflow automation |
| M20 | Analytics & AI | Operational dashboards, KPIs, forecasting, AI Copilot and permission-filtered insights |
| M21 | Integrations & Developer Platform | Mobile money, banks, WhatsApp, TRA, APIs, webhooks, import/export and integration health |
| M22 | Backup, Recovery & Data Governance | Typed backups, customer-owned storage destinations, restore, retention, export and deletion policy |

## 4. Reference architecture

```text
Universal Business Platform (single merchant product)
  ├─ POS-first experience
  ├─ ERP workspace (entitlement- and permission-aware)
  ├─ Shared navigation, search, notifications and document centre
  └─ Shared application/domain contracts
       |
       ├─ Identity & tenant context
       ├─ RBAC / approvals / policy engine
       ├─ Master data & numbering
       ├─ Accounting & inventory ledgers
       ├─ Workflow / event / audit services
       ├─ Reporting / AI query gateway
       └─ Integration adapters
       |
       ├─ Local Room database + encrypted private files
       ├─ Durable outbox + WorkManager
       ├─ Firestore cloud adapter (current live cloud path)
       └─ Optional PostgreSQL/API adapter (not assumed deployed)
```

### Dependency rules

1. UI calls application use cases, not raw Firestore/SQL.
2. Domain rules remain independent of Android, Compose, Firebase, Flutter and database SDKs.
3. Repository interfaces isolate Room, Firestore and any future PostgreSQL adapter.
4. Modules exchange versioned domain commands/events rather than directly mutating another module's tables.
5. A posted financial operation records its source document, stock effects, payment allocation, journal, audit and outbox event within the strongest available atomic boundary.
6. Financial facts are immutable after posting; corrections use reversals, credit notes or adjustment documents.
7. Every business-owned record has an immutable tenant identifier. Branch and warehouse scope is explicit.
8. A module is enabled only when both its plan entitlement and the current user's permission allow it. UI hiding is not authorization.

## 5. Shared domain contracts

### 5.1 Tenant identity

- `business_id` is mandatory for every tenant-owned entity.
- `branch_id` and `warehouse_id` are mandatory where the record is operationally scoped.
- A user may belong to multiple businesses and have a different role, permission set and branch scope in each.
- Business switching must reset or re-scope in-memory carts, caches, queries and pending UI state.
- Client-supplied tenant IDs are never trusted without server-side membership validation.

### 5.2 Users, roles and permissions

Separate platform staff from merchant users.

Merchant identity model:
- `users`: identity/profile independent of a specific business.
- `business_members`: user-to-business membership, status, role, branch scope and custom permission overrides.
- `roles` / `role_permissions`: system templates and business custom roles.
- `invitations`: pending, expiring, single-use invitation state.
- `sessions/devices`: device registration and revocation metadata.

Role assignment must be membership-scoped, not a global property on the user. Permission evaluation is server-authoritative. Owners cannot be removed by ordinary administrators; last-owner protection and owner-transfer workflow are required.

### 5.3 Typed product/service records

Products and services must remain distinct business concepts even if they share catalogue presentation:
- Products may be stock-tracked, batched, serialized, expired, purchased and transferred.
- Services are non-stock by default and may create service/job orders, consume optional materials and record labour.
- A service sale must not create a fake stock item.
- Transaction lines snapshot the description, unit, quantity, price, discount, tax, cost and service/product identity at posting time.

### 5.4 Accounting and inventory ledgers

- Store money in integer minor units with explicit currency; calculate with decimal-safe arithmetic.
- Store quantities as scaled integers with declared precision and conversion rules.
- Stock changes are represented by immutable stock movements; balances are projections.
- Financial postings are balanced, immutable journal entries; statements derive from posted source records.
- Manufacturing cost flow must support raw materials, work in progress and finished goods without double-counting inventory or expenses.

## 6. Cross-module workflows

### Procure-to-pay
Purchase request → approval → purchase order → goods receipt → quality check (where applicable) → supplier invoice → payable → payment → bank/cash reconciliation.

### Order-to-cash
Quotation/order → stock reservation → POS/fulfilment → invoice → payment allocation → receipt → ledger posting → customer statement.

### Plan-to-produce
Demand/reorder signal → production plan → BOM validation → material availability → work order → material issue → WIP/labour/overhead capture → quality inspection → finished goods receipt → production variance and cost posting.

### Record-to-report
Source transaction → subledger → journal → general ledger → reconciliation → period close → financial statements and audit package.

### Hire-to-pay
Employee onboarding → contract → attendance/leave/time → approved payroll run → payslip → payroll journal → payment → statutory reporting.

## 7. Offline-first and synchronization contract

Local operational writes must be durable before the UI reports success. The sync contract must include:

- Event envelope: `event_id`, `business_id`, `branch_id`, `aggregate_type`, `aggregate_id`, `event_type`, `schema_version`, `idempotency_key`, `occurred_at`, `payload`, `sync_state`, `attempt_count`, `last_error`.
- Per-business and per-device queue isolation.
- Server-side idempotency and replay detection.
- Exponential backoff with jitter, retry caps and dead-letter visibility.
- Acknowledgement only after the remote transaction commits.
- Conflict records with source versions and user-visible resolution for master data.
- No silent last-write-wins for posted sales, payments, stock movements or journals.
- Sync health exposes queue depth, oldest pending age, retries, rejected events and last successful sync.

A connectivity check alone is not a sync. A worker that only forwards automation webhooks must not be presented as a completed business-data synchronization pipeline.

## 8. Backup and recovery contract

Universal Smart Backup & Recovery follows a WhatsApp-like user experience but uses typed business data:

- Detect and enumerate business entities (products, services, parties, sales, purchases, expenses, journals, employees, settings, documents and attachments).
- Generate a versioned manifest with business identity, schema version, entity counts, checksums, file references and creation timestamp.
- Support full and incremental backups, encryption, compression, resumable upload, verification and retention.
- Destinations: managed cloud storage and optional customer-owned Google Drive via OAuth.
- Google Drive is a backup destination, not the live database or a prerequisite for POS use.
- Restore preview shows counts and dependencies; supports full restore or safe selective restore.
- Restore uses stable IDs, dependency ordering, duplicate detection, owner confirmation and rollback/staging.
- Test restores regularly; “upload succeeded” is not equivalent to “backup is recoverable”.
- Central platform backups must be governed by explicit consent, retention, privacy and tenant-isolation policies.

## 9. Storage and infrastructure strategy

- Current production path remains Room + Firebase Auth/Firestore until a separately tested migration is approved.
- Firebase/Google Cloud remains the managed cloud path for operational data and object storage.
- Customer Google Drive is optional BYOS backup.
- PostgreSQL/Redis/companion API assets under `infra/` remain reference blueprints until deployment, secrets, migrations, monitoring, restore and rollback are verified.
- Do not run Firestore and PostgreSQL as competing writable sources of truth.
- Introduce provider interfaces for storage and database adapters; do not hard-wire Google Drive into domain logic.

## 10. Universal Command boundary

Universal Command is a separate web + Android platform operations suite:
- Dedicated platform staff registry and platform roles.
- Dedicated Admin API; clients do not use Firebase Admin credentials.
- Platform metrics and health are server-produced projections, not scans over all tenant records.
- Billing, audit, incidents, feature flags, releases and support are platform-owned domains.
- Tenant content access requires a purpose-bound, time-limited support grant and is audited.
- No hidden impersonation or unlogged tenant export.
- Critical actions use step-up authentication, idempotency and dual approval.

## 11. SaaS packaging and entitlements

Package capabilities, not hard-coded screen visibility:
- Free: essential POS, basic catalogue/stock, manual export/backup and limited users/branches.
- Pro: automation, scheduled backup, richer reporting, additional users/branches and advanced finance.
- Business: selected ERP domains, procurement approvals, multi-branch, warehouse and CRM capabilities.
- Enterprise: full ERP entitlement catalogue, advanced controls, API/integrations, governance, audit and support SLAs.

Exact quotas and prices must follow measured infrastructure costs, payment fees, support load and customer validation. BYOS does not remove the platform's responsibility for metadata, access control and recoverability.

## 12. Delivery gates

1. **Foundation gate:** establish canonical client/runtime, resolve CI failures, tenant isolation, RBAC parity, data migrations and offline sync correctness.
2. **Core ERP gate:** complete users/invitations, catalogue, procurement, warehouse, accounting/treasury, document workflows and verified backup/restore.
3. **Advanced ERP gate:** manufacturing, quality, HR/payroll, assets, fleet and project costing.
4. **Platform operations gate:** deploy Universal Command API/web/Android, projections, audit, health, subscriptions and security operations.
5. **Ecosystem gate:** verified payment/fiscal providers, WhatsApp, public APIs, webhooks and integration catalogue.
6. **Scale gate:** load tests, restore drills, multi-tenant security tests, observability, incident response and capacity/cost models.

Every gate requires code, migrations, automated tests, security review, observable acceptance evidence and rollback instructions. A design document or UI placeholder is not a completed feature.
