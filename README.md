# Universal POS — Enterprise Commerce, Retail & Business Operating Platform (v1.0)

**Universal POS** is a multi-tenant, offline-first Android Point of Sale and Business Operating Platform engineered with **Kotlin + Jetpack Compose (Material 3)**, **Room SQLite** offline queueing, and **Firebase Authentication + Cloud Firestore** atomic transactions, configured initially for **Tanzania & East Africa** (`TZS`, 18% VAT, Swahili `sw` + English `en`, and Tanzania Mobile Money payment rails).

---

## Runtime Architecture Overview

### What Runs Live in This Android Application
1. **Authentication & Multi-Tenant Isolation**:
   - Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) -> Firebase Authentication.
   - Multi-tenant workspace bootstrap (`businesses`, `branches`, `warehouses`, `members`, `accounts`, `audit_logs`).
   - Strict Firestore Security Rules (`firestore.rules`) enforcing tenant membership (`memberUids`), `ownerId` guards, immutable ledgers (`audit_logs`, `stock_movements`, `refunds`, `journal_entries`), and non-negative stock/balances.
2. **POS Terminal & Industry Modules**:
   - Barcode/SKU scanning, retail vs. wholesale tier pricing, line & cart discounts, split payments, parked/held carts, **Quotations & Convert-to-Sale**, **Thermal (58mm/80mm)** & **A4 Tax Invoice** HTML/Print formatting, and atomic **Refunds & Exchanges**.
   - **Configurable Industry Modules** (`Settings -> Configurable Industry Modules`):
     - *Restaurant & Hospitality*: Dining table management, table assignment during checkout, and Kitchen Display System (`QUEUED -> PREPARING -> READY -> SERVED`) — hidden unless enabled.
     - *Pharmacy & Health Supply*: FEFO expiry sorting, batch quarantine/release blocking sale of recalled/expired items, TFDA/TMDA registration tracking, and mandatory prescription reference verification at checkout — hidden unless enabled.
3. **Double-Entry Financial Accounting Engine**:
   - Real-time Chart of Accounts (`1010 Cash`, `1020 Bank & Mobile Money`, `1200 Accounts Receivable`, `1300 Inventory Asset`, `2010 Accounts Payable`, `2100 Output VAT Payable`, `4000 Sales Revenue`, `5000 Cost of Goods Sold`, `6000 Operating Expenses`).
   - Every sale, refund, goods receipt (GRN), and operating expense posts an immutable, balanced `JournalEntry` enforcing **`TOTAL DEBITS == TOTAL CREDITS`** both in Kotlin (`AccountingEngine`) and in `firestore.rules`.
   - Live **Trial Balance**, **Balance Sheet Equation (`Assets = Liabilities + Retained Earnings`)**, and **P&L** inside the Finance module.
4. **Offline-First Room Queue & Notifications Center**:
   - Room SQLite tables (`cached_products`, `offline_sale_queue`, `parked_carts`) enable offline sales that replay idempotently via `idempotencyKey`.
   - In-app **Notifications Center** alerts staff to low/out-of-stock SKUs, expiring/quarantined batches, pending offline sync items, payments needing reconciliation, and cash drawer variances.
5. **14-Role Enterprise RBAC**:
   - `PLATFORM_SUPER_ADMIN`, `ORGANIZATION_OWNER`, `BUSINESS_OWNER`, `GENERAL_MANAGER`, `BRANCH_MANAGER`, `ACCOUNTANT`, `FINANCE_MANAGER`, `INVENTORY_MANAGER`, `WAREHOUSE_MANAGER`, `CASHIER`, `SALESPERSON`, `PROCUREMENT_OFFICER`, `AUDITOR`, `CUSTOMER_SUPPORT` mapped to 12 granular permissions.

---

## Hybrid Cloud & Self-Hosted Infrastructure Templates (`/infra`)

This repository also ships production deployment blueprints for pairing Universal POS with a self-hosted or GCP Cloud Run + PostgreSQL companion stack:
- `/infra/postgres/001_initial_schema.sql`: Multi-tenant PostgreSQL 16 schema with minor-unit `BIGINT` money columns, `CHECK (total_debit_minor = total_credit_minor)` double-entry constraints, outbox events, and PostgreSQL Row-Level Security (`tenant_isolation_*`).
- `/infra/docker-compose.yml` & `/infra/Dockerfile.api`: Docker stack for PostgreSQL 16, Redis 7, and companion sync API container.
- `/infra/openapi.yaml`: OpenAPI 3.0 contract for companion REST & outbox sync endpoints.
- `/infra/scripts/cloudrun-deploy.sh` & `/infra/scripts/backup-postgres.sh`: Cloud Run rollout and compressed backup scripts.

### Explicitly Unconfigured External Gateways (`NOT CONFIGURED`)
Live third-party credentials are **not** bundled and are never simulated:
- **Tanzania Mobile Money APIs** (M-Pesa Vodacom, Airtel Money, Mixx by Yas, HaloPesa): `PaymentGatewayRegistry` marks non-cash mobile money records as `PENDING_VERIFICATION` or `RECONCILIATION_REQUIRED` with `gatewayConfigured = false` until real merchant credentials and webhook endpoints are provisioned.
- **TRA EFD / VFD Fiscal Signing**: Receipt formatting includes TIN/VAT headers; live TRA fiscal signature API calls require official TRA VFD certificates configured in your backend environment.
- **Docker / PostgreSQL / Cloud Run Companion API**: Provided as deployment templates under `/infra`; the running Android client talks directly to Firebase Auth, Cloud Firestore, and local Room SQLite.

---

## Project Structure
- `app/src/main/java/com/example/domain/` — Models, RBAC matrix, `PosCalculator`, `AccountingEngine`, `PaymentGatewayRegistry`
- `app/src/main/java/com/example/data/` — Room entities/DAOs (`PosLocalDatabase`) & `PosRepository`
- `app/src/main/java/com/example/ui/` — `PosViewModel`, Material 3 theme, navigation scaffold, POS/Inventory/Finance/CRM/Settings screens
- `firestore.rules`, `firebase-blueprint.json`, `firestore.test.js` — Security rules, schema contract, and emulator rule test suite
- `infra/` — PostgreSQL RLS schema, Docker Compose, OpenAPI 3.0 spec, and Cloud Run/backup scripts
- `docs/` — Architecture and Acceptance/Deployment guides
