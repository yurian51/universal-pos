# Offline-First Requirements & Operation Matrix

| Operation Category | Mode | Local Storage / Mechanism | Conflict / Idempotency Policy |
| --- | --- | --- | --- |
| Fast Cash / Credit Checkout | `FULL_OFFLINE` → `QUEUE_AND_SYNC` | Room `offline_sale_queue` + `cached_products` | Unique `idempotencyKey`; duplicate replay rejected |
| Held / Parked Bills | `FULL_OFFLINE` | Room `parked_carts` | Branch-scoped recovery after app restart |
| Customer Lookup & Debt Ledger | `FULL_OFFLINE` → `QUEUE_AND_SYNC` | Room `cached_customers` + `offlineDebtPayments` | Never marks debt paid on reminder send |
| Expenses | `QUEUE_AND_SYNC` | Room `offline_expense_queue` | Queued durability across restarts |
| Inventory Adjustments & Transfers | `QUEUE_AND_SYNC` | Room `outbox_events` + `stock_movements` | Reason code + actor audit required |
| Bulk Ops & ETL Import | `FULL_OFFLINE` | Room v32 batch/checkpoint/rollback JSON | Preview diffs + rollback snapshot |
| Stationery Ream → Sheet Logs | `FULL_OFFLINE` → `QUEUE_AND_SYNC` | Room paper lot tables | Tracks remaining sheets & exhaustion approval |
| Encrypted Device Backups | `FULL_OFFLINE` | `noBackupFilesDir/device-operational-backups/*.upos.enc` | AES-GCM + SHA-256 + `PRAGMA integrity_check` |
| **Live Gateway Payments (STK / Card / VFD)** | **`ONLINE_ONLY`** | Never fake success offline | Clearly labeled `PENDING_VERIFICATION` until verified |
| **Cloud SMS / Reseller Billing / WhatsApp** | **`ONLINE_ONLY`** (queued locally) | Room SMS queue (`SmsRepository`) | 3 retries max on retryable errors; refuses unknown-status resend for OTP |
| **Staff Invitations / Platform Admin / AI Copilot** | **`ONLINE_ONLY`** | Firebase Auth + Cloud Functions / AI Logic | Fail closed when offline |
