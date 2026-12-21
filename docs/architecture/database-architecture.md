# Database Architecture — Room v32 + Firestore + PostgreSQL Draft

## 1. On-Device Operational Database (Room — Active Primary)
- **Class:** `space.altavox.data.local.AppDatabase`
- **Schema Version:** **`32`** (`app/schemas/space.altavox.data.local.AppDatabase/32.json`)
- **Entities:** **77** Room entities
- **DAOs:** **28** DAOs
- **Migrations:** **30** contiguous additive migrations (`MIGRATION_2_3` .. `MIGRATION_31_32`); zero destructive fallbacks in production.
- **Core Operational Tables:** `cached_products`, `cached_customers`, `offline_sale_queue`, `offline_expense_queue`, `parked_carts`, `outbox_events`, `simulation_scenarios`, `bi_csv_datasets`, `service_orders`, `products`, paper lot tables, Trust tables, V4 P1/P2 Bulk/Import/Command/PDPC/Plugin audit tables.

## 2. Cloud Database (Cloud Firestore — Active Sync)
- **Database ID:** Configured in `functions/index.js:11` (`DEFAULT_DATABASE_ID` / `process.env.FIRESTORE_DATABASE_ID`).
- **Collections Matched in `firestore.rules`:** **91** collection names spanning `businesses`, `branches`, `warehouses`, `members`, `products`, `sales`, `payments`, `refunds`, `expenses`, `cash_sessions`, `accounts`, `journal_entries`, `customers`, `suppliers`, `purchases`, `stock_movements`, `stock_transfers`, `stocktakes`, `trust_*`, `support_sessions`, `platform_releases`, `global_announcements`.
- **Notable Gap:** SMS collections are **currently absent** from `firestore.rules` (`HAS_SMS_RULES = False`) after external edits.

## 3. PostgreSQL Reference Draft (`infra/postgres/`)
- Status: **REFERENCE DRAFT ONLY** (not deployed or wired to Android runtime).
- Recommended future use: Double-entry SMS reseller wallets, TRA VFD signing journal, and automated SaaS subscription billing ledger.
