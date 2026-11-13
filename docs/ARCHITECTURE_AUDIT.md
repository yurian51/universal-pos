# Universal POS — Complete Architecture Audit Report

**Audit Scope:** Full codebase, Gradle dependencies, Android UI routes, Room & PostgreSQL schemas, Cloud Firestore blueprint & Security Rules, OpenAPI specification, financial engines, RBAC model, offline queue, and deployment infrastructure.

---

## 1. Executive Verification Matrix (6 Mandatory Checks)

| # | Audit Check | Verdict | Observed Evidence & Status |
|---|---|---|---|
| 1 | **PostgreSQL is the financial source of truth** | **FAIL / INCOMPLETE (Blueprint Only)** | Live Android app (`PosRepository.kt`) reads/writes financial transactions directly to Cloud Firestore and local Room (`PosDatabase.kt`). Retrofit/OkHttp/Moshi are commented out in `app/build.gradle.kts`, `/infra/Dockerfile.api` references an absent Node.js `package.json`/`dist/server.js`, and the `api` service in `/infra/docker-compose.yml` is commented out. `/infra/postgres/001_initial_schema.sql` exists as a hardened DDL schema blueprint only and is not executed in runtime. |
| 2 | **Firestore is only a realtime projection layer** | **FAIL / INCOMPLETE (Architectural Drift)** | Because no Node.js/PostgreSQL API service or outbox worker exists in this Android container, Cloud Firestore currently serves as the **primary operational store** via client transactions (`completeSaleAtomic`, `processRefundAtomic`, `recordPurchaseAtomic`, `recordExpense`, `recordCustomerCreditPayment`), rather than a read-only outbox projection from PostgreSQL `outbox_events`. |
| 3 | **Tenant isolation is enforced** | **PASS (Firestore Rules) / HARDENED (PostgreSQL DDL)** | **Firestore:** Fail-closed `firestore.rules` enforce `ownerId`, `memberUids`, and active membership (`members/{uid}` + `hasPermission`/`hasAnyPermission`). Fixed staff visibility gap in `PosRepository.saveStaffMember` by propagating `memberUids` across tenant subcollections. **PostgreSQL DDL:** Fixed empty-setting UUID cast bug using `NULLIF(current_setting('app.current_business_id', true), '')::uuid`, added explicit `WITH CHECK` policies, added `stock_movements` to RLS, and added RLS on `businesses` and `users` (DDL only, unexecuted). |
| 4 | **Financial operations use database transactions** | **PASS (Firestore Client Transactions) / HARDENED (SQL Triggers)** | **Firestore:** `completeSaleAtomic` (idempotency check moved inside `db.runTransaction` via `tx.get(saleRef)` + atomic quotation closure + stock/customer/cash-session/journal writes), `processRefundAtomic` (reads authoritative sale inside transaction, restores stock/credit, updates open cash drawer, posts balanced journal), `recordPurchaseAtomic`, `transferStockAtomic`, `adjustStockAtomic`, `recordCustomerCreditPayment`, `recordExpense`, `cashInOutSession`, and `closeCashSession` all execute inside `db.runTransaction`. **SQL:** Added `idempotency_key` unique constraints on `purchases`, `payments`, `refunds`, `expenses`, `cash_sessions`, append-only mutation triggers, and `DEFERRABLE INITIALLY DEFERRED` double-entry balance trigger. |
| 5 | **API contracts are consistent** | **PASS (Schema & OpenAPI Aligned; Server Unimplemented)** | Expanded `/infra/openapi.yaml` from a 10-path stub into a full OpenAPI 3.0.3 contract with `BearerAuth`, `X-Business-Id` header, `Idempotency-Key` header, full `components/schemas` aligned with Kotlin/`firebase-blueprint.json`/SQL, unambiguous `balanceMinor` vs `changeDueMinor`, and all missing endpoints (`/branches`, `/warehouses`, `/customers`, `/suppliers`, `/expenses`, `/cash-sessions`, `/payments/{id}/reconcile`, `/stock/adjust`, `/stock/transfer`, `/accounting/journal-entries`, `/audit-logs`, `/products/{id}/quarantine`). |
| 6 | **No mock business functionality presented as production** | **PASS** | `PaymentGatewayRegistry` returns `PENDING_VERIFICATION` / `RECONCILIATION_REQUIRED` with `gatewayConfigured = false` for unconfigured M-Pesa/Airtel/Mixx/HaloPesa/Card/Bank rails—never faking payment confirmation. Removed `"2026-12-31"` hardcoded expiry cutoff (`PosViewModel.computeNotifications`), fixed `"8-Role RBAC"` chip to `"14-Role RBAC"` (`AuthScreen.kt`), and gated `BusinessSettingsEditor` / `Add Branch` behind `PosPermission.MANAGE_SETTINGS`. |

---

## 2. Inspected Inventory (Files, Dependencies, Routes, Models, Endpoints, Configs)

### A. Gradle Configuration & Active Dependencies
- `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`
- **Active runtime dependencies:** Jetpack Compose (`2024.09.00`), Material 3, Navigation Compose (`2.8.9`), Room (`2.7.0` with KSP `2.3.5`), DataStore Preferences (`1.1.7`), Firebase BOM (`34.17.0` — `firebase-firestore`, `firebase-auth`), Credential Manager (`1.5.0`) + Google ID (`1.1.1`), Kotlin Coroutines (`1.10.2`).
- **Commented-out / unused dependencies in `app/build.gradle.kts`:** `retrofit` (`2.12.0`), `converter-moshi`, `okhttp`, `logging-interceptor`, `moshi-kotlin`, `coil-compose`, `firebase-ai`, `firebase-appcheck-*`, `androidx.camera.*`, `play-services-location`, `accompanist-permissions`.
- **AndroidManifest permissions:** `INTERNET`, `ACCESS_NETWORK_STATE` (install-time only; no camera/storage permissions requested).

### B. UI Screens & Navigation (`MainActivity.kt` + `PosScaffold.kt`)
- **Auth gate:** `AuthScreen` (Google Sign-In via Jetpack `CredentialManager` `GetSignInWithGoogleOption`; zero `signInAnonymously` calls).
- **Authenticated routes (`PosNavDestination` enum in `PosScaffold.kt`):**
  1. `DASHBOARD` → `DashboardScreen` (KPIs, gross/net profit, low/out-of-stock alerts, branch performance, recent transactions)
  2. `POS` → `PosTerminalScreen` + `PosDialogs` (catalog search, SKU/barcode lookup, tax-exclusive/inclusive totals, split payments, hold/resume, quotations, dining tables/KDS, refunds/exchanges, cash sessions, thermal/A4 receipt preview & sharing)
  3. `INVENTORY` → `InventoryScreen` (multi-branch SKUs, stock adjustments, inter-branch transfers, damaged/expired write-offs, pharmacy FEFO/quarantine, CSV import/export)
  4. `CRM_SUPPLY` → `CrmSupplyScreen` (customers, credit limits, receivable settlement, suppliers, purchase orders / GRNs)
  5. `FINANCE` → `FinanceScreen` (operating expenses, double-entry Chart of Accounts, immutable Journal Entries, Trial Balance, Balance Sheet, P&L, cash drawer shifts)
  6. `REPORTS` → `ReportsScreen` (sales analytics, branch breakdown, CSV export, payment reconciliation visibility)
  7. `SETTINGS` → `SettingsScreen` (business configuration gated by `PosPermission.MANAGE_SETTINGS`, branch management, 14-role RBAC staff assignment, audit logs)
- **Top bar overlays:** Branch switcher, Sync queue & offline toggle dialog, Notifications center, EN/SW language switcher, Sign out.

### C. Data Models & Persistence Layers
- **Domain models & engines:**
  - `PosCalculator.kt` — integer minor-unit arithmetic (`calculateSaleTotals` supporting both `taxInclusivePricing = false` and `true`, split payments, refunds, cash variance).
  - `AccountingEngine.kt` — balanced double-entry builder (`SALE`, `REFUND`, `PURCHASE`, `EXPENSE`, `ADJUSTMENT`), Trial Balance, Balance Sheet (`Assets == Liabilities + Equity + Net Income`).
  - `RbacModels.kt` — 14 enterprise RBAC roles (`PLATFORM_SUPER_ADMIN` through `CUSTOMER_SUPPORT`) & 13 granular `PosPermission` entries.
  - `PosModels.kt` — `UserProfile`, `Business`, `Branch`, `Warehouse`, `BusinessMember`, `Product`, `StockMovement`, `Customer`, `Supplier`, `PurchaseOrder`, `Sale`, `PaymentRecord`, `RefundRecord`, `Expense`, `CashSession`, `DiningTable`, `LedgerAccount`, `JournalEntry`, `AuditLog`.
- **Local Room (`PosDatabase.kt` v2, `PosEntities.kt`, `PosDaos.kt`):**
  - `CachedProductEntity`, `CachedCustomerEntity`, `OfflineSaleQueueEntity`, `ParkedCartEntity` (`fallbackToDestructiveMigration(true)`).
- **Cloud Firestore (`firebase-blueprint.json`, `firestore.rules`, `PosRepository.kt`):**
  - Root `/users/{userId}` and `/businesses/{businessId}` plus 17 tenant subcollections (`branches`, `warehouses`, `members`, `products`, `stock_movements`, `customers`, `suppliers`, `purchases`, `sales`, `payments`, `refunds`, `expenses`, `cash_sessions`, `audit_logs`, `accounts`, `journal_entries`, `tables`).
- **PostgreSQL DDL (`/infra/postgres/001_initial_schema.sql` — unexecuted blueprint):**
  - 20 normalized tables with `BIGINT` minor units, `UUID` tenant keys, immutability triggers, deferrable double-entry verification trigger, and RLS policies.
- **OpenAPI & Infra (`/infra/openapi.yaml`, `docker-compose.yml`, `Dockerfile.api`, `.env.selfhosted.example`, `scripts/`):**
  - Target companion REST spec and PostgreSQL/Redis Docker Compose blueprint (`api` container commented out pending Node.js backend repository).

---

## 3. Architectural Weaknesses Found & Fixed During Audit

1. **Non-atomic sale idempotency pre-check (`PosRepository.kt`)**: Previously queried the `sales` collection outside `runTransaction`. Moved idempotency verification inside `db.runTransaction` via `tx.get(saleRef)` on deterministic sale document IDs derived from `idempotencyKey`.
2. **Client-side-only `taxInclusivePricing` mismatch (`PosCalculator.kt`, `PosRepository.kt`, `PosViewModel.kt`)**: Added `taxInclusivePricing` support in `PosCalculator.calculateSaleTotals(...)` and wired `business.taxInclusivePricing` through checkout, quotation saving, and UI totals.
3. **Quotation conversion race & discount loss (`PosViewModel.kt`, `PosRepository.kt`)**: Converting a quotation to cart no longer prematurely marks it `CANCELLED`; instead, `sourceQuotationId` closes the quotation atomically inside `completeSaleAtomic` while preserving cart discounts.
4. **Non-transactional financial mutations (`PosRepository.kt`, `AccountingEngine.kt`)**: Converted `recordCustomerCreditPayment`, `recordExpense`, `cashInOutSession`, and `closeCashSession` to `db.runTransaction`; credit settlements now post balanced `DR 1010 / CR 1200` `ADJUSTMENT` journals, and refunds update open cash sessions (`cashOutMinor`) and credit the right account (`1010`/`1200`/`1020`).
5. **Offline Room schema parity & fallback (`PosEntities.kt`, `PosDatabase.kt`, `PosRepository.kt`, `PosViewModel.kt`)**: Added pharmacy fields to `CachedProductEntity`, discount/notes/prescription/table metadata to `OfflineSaleQueueEntity` (Room v2), and Room product fallback when offline.
6. **Tenant `memberUids` propagation gap (`PosRepository.kt`)**: `saveStaffMember` now propagates updated `memberUids` in <=400-operation batches across mutable tenant subcollections (`branches`, `warehouses`, `members`, `products`, `customers`, `suppliers`, `accounts`, `tables`).
7. **Fail-closed Firestore Security Rules & expression budget (`firestore.rules`)**: Added server-side RBAC lookup (`members/{uid}` + `hasPermission`/`hasAnyPermission`), locked `expenses` immutable (`allow update, delete: if false`), added `isValidJournalLine` and quotation `paidMinor == 0` checks, and split `sales` update into three scoped rules with `memberAllows` helper to avoid Firestore's 1,000-expression limit for non-owner staff.
8. **RBAC UI guard, CSV quoting & stale labels (`SettingsScreen.kt`, `PosViewModel.kt`, `AuthScreen.kt`, `ReceiptAndExportHelper.kt`)**: Gated settings/branch creation on `MANAGE_SETTINGS`, replaced hardcoded `"2026-12-31"` expiry alert cutoff with dynamic `today + 90 days`, fixed `"14-Role RBAC"` label, and implemented RFC-4180 quote-aware CSV import/export with pharmacy fields.
9. **PostgreSQL DDL & OpenAPI contract gaps (`/infra/postgres/001_initial_schema.sql`, `/infra/openapi.yaml`)**: Added `stock_movements`, `idempotency_key` unique constraints across all financial tables, `change_due_minor`, append-only triggers, deferrable double-entry balance trigger, safe `NULLIF(..., '')::uuid` RLS with `WITH CHECK` + `businesses`/`users` policies, and full OpenAPI 3.0.3 `BearerAuth`/`X-Business-Id`/schemas/endpoints.

---

## 4. Verified Build, Test & Deployment Results (Observed)

- **`compile_applet`:** **SUCCEEDED** (Android Debug APK compilation with KSP Room v2 & Compose).
- **Unit & Robolectric JVM suite** (`gradle :app:testDebugUnitTest --tests 'com.example.domain.finance.*' --tests 'com.example.ExampleUnitTest' --tests 'com.example.ExampleRobolectricTest'`): **11 / 11 PASSED** (`PosCalculatorTest` including `calculateSaleTotals_taxInclusivePricing_extractsTaxAndBalancesJournal`, `ExampleUnitTest`, `ExampleRobolectricTest`).
- **Firebase Emulator Rules Suite** (`FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`): **12 / 12 PASSED** (including Cashier denial on refunds/accounts/expenses, immutable `expenses` & `journal_entries`, and non-owner `BRANCH_MANAGER` refund approval).
- **Android Repository Emulator Integration Suite** (`gradle :app:testDebugUnitTest --tests '*Rule*'`): **4 / 4 PASSED** (`PosRepositoryRuleTest`: workspace bootstrap/sale/idempotent replay/refund, cross-business isolation & unauthenticated rejection, inter-branch stock transfer, quotation conversion + transactional customer credit settlement).
- **Rules Deployment** (`rpc_action` `fax.DeployRules`): **SUCCEEDED** (deployed updated `firestore.rules` to Firebase project `gen-lang-client-0261395089`).

*Note: PostgreSQL DDL triggers/RLS (`/infra/postgres/001_initial_schema.sql`), Docker Compose, and OpenAPI server endpoints were inspected and statically authored/fixed, NOT runtime-executed (no PostgreSQL or Node.js backend process runs inside this Android build container).*

---

## 5. Component Readiness Classification

### Implemented (Verified in Android App + Emulator Tests)
- Google Sign-In authentication (`CredentialManager`), multi-business & multi-branch workspace bootstrap, and 14-role RBAC model (`RbacModels.kt`, `firestore.rules`).
- POS checkout with tax-exclusive & tax-inclusive VAT, line/cart discounts, split payments, held carts, quotations -> atomic sale conversion, refunds/exchanges, cash drawer shifts, and thermal/A4 receipt preview.
- Inventory catalog, atomic stock adjustments, inter-branch stock transfers, damage/expiry write-offs, pharmacy FEFO/quarantine flags, restaurant dining tables/KDS status, and CSV import/export.
- CRM customers, credit limits & transactional AR settlement, suppliers, purchase orders/GRNs, operating expenses, Chart of Accounts, immutable balanced double-entry journal postings, Trial Balance, Balance Sheet, P&L, and audit trail.
- Room v2 local catalog/customer cache, parked carts, and offline sale queue with idempotent replay.

### Incomplete (Target Hybrid Architecture / Integration Plumbing Missing)
- **PostgreSQL Backend Service & Sync API:** Node.js/TypeScript backend (`package.json`, `dist/server.js`, REST handlers matching `/infra/openapi.yaml`) and Android Retrofit/Moshi HTTP client (`app/build.gradle.kts` dependencies remain commented out).
- **Outbox Projection Worker:** Background worker polling PostgreSQL `outbox_events` to project read models into Cloud Firestore (currently the Android app writes directly to Firestore).
- **Real-time Thermal Printer & Barcode Hardware Drivers:** Receipt formatting (`ReceiptAndExportHelper.kt`) uses system share/print intent text output rather than direct ESC/POS Bluetooth/USB socket printing or CameraX ML Kit barcode scanning (camera dependencies remain commented out).

### Blocked (External Services / Environment Dependencies Outside Container)
- **PostgreSQL 16 + Redis Runtime Verification:** No PostgreSQL or Docker daemon runs in the AI Studio Android build container; `/infra/postgres/001_initial_schema.sql` triggers and RLS policies cannot be executed against a live Postgres instance here.
- **Live East Africa Mobile Money & Card Gateways:** Vodacom M-Pesa TZ, Airtel Money, Mixx by Yas, HaloPesa, and Card acquirers require merchant API keys/webhooks and server-side TLS callbacks (`PaymentGatewayRegistry` intentionally marks these `PENDING_VERIFICATION` / `gatewayConfigured = false`).
- **TRA EFD / VFD Fiscal Signing:** Tanzania Revenue Authority Virtual Fiscal Device / EFD certificate provisioning (`TRA_EFD_CERT_SERIAL`, `TRA_EFD_REG_ID`, `TRA_EFD_TIN`) requires external tax-authority credentials and server-side signing.
