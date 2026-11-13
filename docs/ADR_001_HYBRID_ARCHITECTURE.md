# ADR-001: Hybrid Offline-First POS & Companion Blueprint Architecture

- **Status**: Accepted (Production Android Client + Blueprint Companion Backend)
- **Date**: 2026-11-13

## Context
East African and global multi-branch SMEs need instant offline-capable Android POS checkout, strict double-entry financial integrity, multi-tenant data isolation, AI-assisted business intelligence, and a clean migration path to a self-hosted PostgreSQL / Cloud Run companion server without rewriting domain logic.

## Decision
1. **Runtime Source of Truth (Current Build)**:
   - **Device Offline Layer**: Room SQLite (`PosLocalDatabase` v3 with non-destructive `MIGRATION_2_3`) stores cached catalog/customers, parked carts, transactional `OfflineSaleQueueEntity` states (`QUEUED`, `UPLOADING`, `SYNCED`, `FAILED_RETRYABLE`, `RECONCILIATION_REQUIRED`), and `OutboxEventEntity` logs.
   - **Cloud Synchronization Layer**: Cloud Firestore named database (`ai-studio-android-universa-d4177dc6-bd5f-404b-a6a1-3e3ce97006be`) executes atomic `db.runTransaction` operations for POS sales, stock transfers, refunds, purchases, credit payments, and production orders, guarded by zero-trust `firestore.rules` and `CredentialManager` Google Sign-In.
   - **Cloud AI Layer**: Firebase AI Logic (`Firebase.ai.generativeModel("gemini-3.8-flash")`) guarded by Firebase App Check (`AppCheckInit.kt`) handles grounded BI Q&A and bilingual Swahili/English voice disambiguation via structured JSON output with deterministic fallbacks.
2. **Companion Server Blueprint (`/infra`)**:
   - `/infra/postgres/001_initial_schema.sql` and `002_intelligence_and_engines.sql` define a normalized PostgreSQL 16 schema with `BIGINT` minor currency units, `idempotency_records`, `outbox_events`, append-only ledger triggers, and strict Row-Level Security (`app.current_business_id`).
   - `/infra/openapi.yaml` specifies the REST contract (`BearerAuth`, `X-Business-Id`, `Idempotency-Key`) for future server deployment.
   - This companion Node.js/PostgreSQL server is intentionally marked **Blueprint Only** until hosted externally.

## Consequences
- Every monetary figure uses `Long` minor units (`TZS` whole units or 2-decimal cents) with zero floating-point drift.
- External payment rails (`M-Pesa`, `Airtel Money`, `Mixx by Yas`, `HaloPesa`, `Card`, `Bank`) and external marketplace connectors never fabricate live settlement; unconfigured gateways cleanly surface `PENDING_VERIFICATION` / `CATALOG_ONLY` / `SANDBOX_TESTED`.
