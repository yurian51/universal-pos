# OFFLINE-FIRST DATA ENGINE & SECURITY SPECIFICATION

## Offline-First SQLite Engine
- Defined in `database/001_initial_sqlite_schema.sql` and `lib/data/local/offline_sqlite_repository.dart`.
- **Tenant Isolation**: Every table carries `business_id` (and `branch_id` where branch-scoped).
- **Atomic Checkout**: `commitAtomicSaleAndQueue(...)` wraps stock validation & decrement, header insertion, line items, split payment allocations, balanced double-entry journal postings, and `sync_outbox` enqueue in a single ACID SQLite transaction.
- **Duplicate Prevention & Conflicts**: `idempotency_key` `UNIQUE` constraints on `pos_transactions`, `payment_allocations`, and `sync_outbox`; mismatches log into `sync_conflict_log`.

## Security Controls
- **RBAC**: Enforced before restricted operations (discounts, refunds/voids, settings, vault backups).
- **PCI-DSS Scope Protection**: Both `RbacGuard.assertNoRawCardSecrets` (Dart) and `AndroidPaymentTerminalBridge` / `AndroidNativeStorageBridge` (Kotlin) reject raw card PAN/CVV/track fields with `BridgeErrorCode.SECURITY_VIOLATION`.
- **Encrypted Storage**: Uses `AndroidKeyStore` AES-256-GCM keys and SHA-256 integrity checksums on backup envelopes.
