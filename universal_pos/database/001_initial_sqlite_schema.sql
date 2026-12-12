-- UNIVERSAL POS Ultimate Enterprise — Offline-First SQLite Schema (Version 1)
-- Strict tenant isolation (business_id + branch_id) and idempotency keys.

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS products (
  id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  branch_id TEXT NOT NULL,
  sku TEXT NOT NULL,
  barcode TEXT NOT NULL DEFAULT '',
  name TEXT NOT NULL,
  category TEXT NOT NULL DEFAULT 'General',
  unit TEXT NOT NULL DEFAULT 'pcs',
  cost_minor INTEGER NOT NULL DEFAULT 0,
  price_minor INTEGER NOT NULL,
  tax_rate_bps INTEGER NOT NULL DEFAULT 1800,
  stock_qty INTEGER NOT NULL DEFAULT 0,
  min_stock_level INTEGER NOT NULL DEFAULT 5,
  is_active INTEGER NOT NULL DEFAULT 1,
  updated_at_ms INTEGER NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_products_tenant_sku
  ON products (business_id, branch_id, sku);

CREATE TABLE IF NOT EXISTS customers (
  id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  name TEXT NOT NULL,
  phone TEXT NOT NULL DEFAULT '',
  email TEXT NOT NULL DEFAULT '',
  loyalty_points INTEGER NOT NULL DEFAULT 0,
  credit_balance_minor INTEGER NOT NULL DEFAULT 0,
  updated_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS shifts (
  id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  branch_id TEXT NOT NULL,
  cashier_id TEXT NOT NULL,
  opening_float_minor INTEGER NOT NULL,
  expected_cash_minor INTEGER NOT NULL DEFAULT 0,
  closing_counted_minor INTEGER,
  variance_minor INTEGER DEFAULT 0,
  status TEXT NOT NULL CHECK (status IN ('OPEN', 'CLOSED')),
  opened_at_ms INTEGER NOT NULL,
  closed_at_ms INTEGER
);

CREATE TABLE IF NOT EXISTS pos_transactions (
  id TEXT PRIMARY KEY,
  idempotency_key TEXT NOT NULL UNIQUE,
  business_id TEXT NOT NULL,
  branch_id TEXT NOT NULL,
  shift_id TEXT NOT NULL,
  cashier_id TEXT NOT NULL,
  customer_id TEXT,
  lifecycle_stage TEXT NOT NULL,
  currency TEXT NOT NULL,
  subtotal_minor INTEGER NOT NULL,
  discount_minor INTEGER NOT NULL DEFAULT 0,
  tax_minor INTEGER NOT NULL,
  total_minor INTEGER NOT NULL,
  paid_minor INTEGER NOT NULL,
  balance_due_minor INTEGER NOT NULL DEFAULT 0,
  receipt_number TEXT NOT NULL,
  sync_status TEXT NOT NULL CHECK (sync_status IN ('LOCAL_ONLY', 'QUEUED', 'SYNCING', 'SYNCED', 'CONFLICT')),
  created_at_ms INTEGER NOT NULL,
  FOREIGN KEY (shift_id) REFERENCES shifts(id)
);

CREATE TABLE IF NOT EXISTS pos_transaction_lines (
  id TEXT PRIMARY KEY,
  transaction_id TEXT NOT NULL,
  product_id TEXT NOT NULL,
  sku TEXT NOT NULL,
  product_name TEXT NOT NULL,
  quantity INTEGER NOT NULL,
  unit_price_minor INTEGER NOT NULL,
  tax_minor INTEGER NOT NULL,
  line_total_minor INTEGER NOT NULL,
  FOREIGN KEY (transaction_id) REFERENCES pos_transactions(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS payment_allocations (
  id TEXT PRIMARY KEY,
  transaction_id TEXT NOT NULL,
  idempotency_key TEXT NOT NULL UNIQUE,
  method_code TEXT NOT NULL,
  amount_minor INTEGER NOT NULL,
  external_reference TEXT NOT NULL DEFAULT '',
  confirmed INTEGER NOT NULL DEFAULT 0,
  gateway_configured INTEGER NOT NULL DEFAULT 0,
  status TEXT NOT NULL,
  created_at_ms INTEGER NOT NULL,
  FOREIGN KEY (transaction_id) REFERENCES pos_transactions(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS journal_entries (
  id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  transaction_id TEXT NOT NULL,
  account_code TEXT NOT NULL,
  account_name TEXT NOT NULL,
  debit_minor INTEGER NOT NULL DEFAULT 0,
  credit_minor INTEGER NOT NULL DEFAULT 0,
  currency TEXT NOT NULL,
  posted_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS sync_outbox (
  id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  entity_type TEXT NOT NULL,
  entity_id TEXT NOT NULL,
  idempotency_key TEXT NOT NULL UNIQUE,
  payload_json TEXT NOT NULL,
  retry_count INTEGER NOT NULL DEFAULT 0,
  status TEXT NOT NULL CHECK (status IN ('QUEUED', 'UPLOADING', 'SYNCED', 'FAILED_RETRYABLE', 'CONFLICT')),
  last_error TEXT NOT NULL DEFAULT '',
  created_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS sync_conflict_log (
  id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  outbox_id TEXT NOT NULL,
  conflict_reason TEXT NOT NULL,
  local_snapshot_json TEXT NOT NULL,
  server_snapshot_json TEXT NOT NULL,
  resolution_status TEXT NOT NULL CHECK (resolution_status IN ('OPEN', 'RESOLVED_SERVER', 'RESOLVED_MANUAL')),
  created_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS security_audit_log (
  id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  actor_id TEXT NOT NULL,
  actor_role TEXT NOT NULL,
  action TEXT NOT NULL,
  resource TEXT NOT NULL,
  allowed INTEGER NOT NULL,
  detail TEXT NOT NULL,
  created_at_ms INTEGER NOT NULL
);


-- Durable payment-operation journal. Persist PREPARED before gateway I/O;
-- retain UNKNOWN on timeout so recovery can query/replay by provider idempotency key.
CREATE TABLE IF NOT EXISTS payment_operations (
  id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  branch_id TEXT NOT NULL,
  sale_id TEXT NOT NULL,
  idempotency_key TEXT NOT NULL,
  method_code TEXT NOT NULL,
  amount_minor INTEGER NOT NULL CHECK (amount_minor > 0),
  currency TEXT NOT NULL,
  state TEXT NOT NULL CHECK (state IN ('PREPARED', 'CONFIRMED', 'DECLINED', 'UNKNOWN')),
  gateway_configured INTEGER NOT NULL DEFAULT 0,
  external_reference TEXT NOT NULL DEFAULT '',
  response_message TEXT NOT NULL DEFAULT '',
  created_at_ms INTEGER NOT NULL,
  updated_at_ms INTEGER NOT NULL,
  UNIQUE (business_id, idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_payment_operations_recovery
  ON payment_operations (business_id, state, updated_at_ms);
