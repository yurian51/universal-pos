# Universal POS — System Architecture

## 1. Domain & Presentation Architecture (Android MVVM + Clean Domain)

```
+------------------------------------------------------------------------+
| Jetpack Compose UI (Material 3, Edge-to-Edge, Adaptive Compact/Tablet) |
|  PosScaffold + Notifications Center + 6 Navigation Destinations        |
+-----------------------------------+------------------------------------+
                                    | StateFlow<PosUiState>
                                    v
+------------------------------------------------------------------------+
| PosViewModel                                                           |
|  - Combines Local UI State + Firestore Streams + Room Offline Streams  |
|  - Enforces 14-Role RBAC + Industry Module Flags + Rx Verification     |
|  - Computes Dashboard KPIs, Trial Balance, Balance Sheet, Alerts       |
+-----------------+----------------------------------+-------------------+
                  |                                  |
                  v                                  v
+----------------------------------+  +----------------------------------+
| Domain Financial Engines         |  | PosRepository                    |
|  - PosCalculator (minor units)   |  |  - Atomic Firestore Transactions |
|  - AccountingEngine (DE == CR)   |  |  - Idempotency key deduplication |
|  - PaymentGatewayRegistry        |  |  - Room Offline Queue + Replay   |
+----------------------------------+  +--------+----------------+--------+
                                               |                |
                                               v                v
                                      +---------------+  +---------------+
                                      | Cloud         |  | Room SQLite   |
                                      | Firestore     |  | (Offline POS, |
                                      | (Multi-Tenant |  |  Parked Carts,|
                                      |  DB + Rules)  |  |  Catalog)     |
                                      +---------------+  +---------------+
```

## 2. Multi-Tenant Data & Security Model
Every tenant-owned document under `businesses/{businessId}` carries:
- `businessId` (matches parent path)
- `ownerId` (validated against `businessDoc(businessId).data.ownerId`)
- `memberUids` (array of authorized UIDs, queried with `.whereArrayContains("memberUids", uid)`)

### Immutable Financial & Audit Collections
In `firestore.rules`, the following subcollections enforce `allow update, delete: if false`:
1. `audit_logs`
2. `stock_movements`
3. `refunds`
4. `journal_entries` (additionally enforces `totalDebitMinor > 0 && totalDebitMinor == totalCreditMinor && lines.size() >= 2`)

Sales documents cannot be deleted and cannot transition out of terminal states (`REFUNDED`, `CANCELLED`). Quotations (`status = "QUOTATION"`) do not deduct stock or post journal entries until converted to a completed sale.

## 3. Double-Entry Ledger Flow
| Operational Event | Debit Account(s) | Credit Account(s) |
|---|---|---|
| **POS Sale** | `1010 Cash`, `1020 Clearing`, `1200 AR` + `5000 COGS` | `4000 Sales Revenue`, `2100 Output VAT` + `1300 Inventory` |
| **Refund** | `4000 Sales Revenue`, `2100 Output VAT` + `1300 Inventory` (if restored) | `1010 Cash` + `5000 COGS` (if restored) |
| **Purchase Receive (GRN)** | `1300 Inventory Asset` | `1010 Cash` (paid) + `2010 Accounts Payable` (credit) |
| **Operating Expense** | `6000 Operating Expenses` | `1010 Cash` or `1020 Clearing` |

Balance Sheet identity verified continuously:
$$\text{Assets} = \text{Liabilities} + (\text{Equity} + \text{Revenues} - \text{Expenses})$$

## 4. Hybrid Cloud & Self-Hosted Companion Blueprint (`/infra`)
For organizations deploying an internal server or Cloud Run companion gateway alongside Android terminals:
- **PostgreSQL 16** schema mirrors all Firestore tenant collections using `UUID` keys, `BIGINT` minor currency units, `CHECK` constraints, and mandatory Row-Level Security (`app.current_business_id`).
- **Outbox Pattern** (`outbox_events`) ensures reliable asynchronous synchronization with external ERPs, mobile money webhooks, and TRA fiscal devices once configured.
