-- Universal POS x FimiPay Payment Gateway PostgreSQL Schema (Idempotent & Multi-Tenant)
-- Matches queries executed by PostgresFimiPayStore in src/modules/fimipay/fimipay.store.ts

CREATE TABLE IF NOT EXISTS fimipay_configs (
  business_id TEXT PRIMARY KEY,
  payload JSONB NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS fimipay_transactions (
  business_id TEXT NOT NULL,
  id TEXT NOT NULL,
  idempotency_key TEXT NOT NULL,
  internal_reference TEXT NOT NULL,
  provider_reference TEXT,
  status TEXT NOT NULL,
  payload JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (business_id, id),
  UNIQUE (business_id, idempotency_key)
);

CREATE INDEX IF NOT EXISTS idx_fimipay_transactions_internal_ref
  ON fimipay_transactions (business_id, internal_reference);

CREATE INDEX IF NOT EXISTS idx_fimipay_transactions_provider_ref
  ON fimipay_transactions (business_id, provider_reference);

CREATE INDEX IF NOT EXISTS idx_fimipay_transactions_biz_created
  ON fimipay_transactions (business_id, created_at DESC);

CREATE TABLE IF NOT EXISTS fimipay_attempts (
  business_id TEXT NOT NULL,
  id TEXT NOT NULL,
  transaction_id TEXT NOT NULL,
  payload JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (business_id, id)
);

CREATE INDEX IF NOT EXISTS idx_fimipay_attempts_biz_tx
  ON fimipay_attempts (business_id, transaction_id, created_at DESC);

CREATE TABLE IF NOT EXISTS fimipay_webhook_events (
  business_id TEXT NOT NULL,
  provider_event_id TEXT NOT NULL,
  payload JSONB NOT NULL,
  received_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (business_id, provider_event_id)
);

CREATE TABLE IF NOT EXISTS fimipay_refunds (
  business_id TEXT NOT NULL,
  id TEXT NOT NULL,
  transaction_id TEXT NOT NULL,
  payload JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (business_id, id)
);

CREATE INDEX IF NOT EXISTS idx_fimipay_refunds_biz_tx
  ON fimipay_refunds (business_id, transaction_id, created_at DESC);

CREATE TABLE IF NOT EXISTS fimipay_settlements (
  business_id TEXT NOT NULL,
  id TEXT NOT NULL,
  payload JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (business_id, id)
);

CREATE INDEX IF NOT EXISTS idx_fimipay_settlements_biz_created
  ON fimipay_settlements (business_id, created_at DESC);

CREATE TABLE IF NOT EXISTS fimipay_audit_logs (
  business_id TEXT NOT NULL,
  id TEXT NOT NULL,
  payload JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (business_id, id)
);

CREATE INDEX IF NOT EXISTS idx_fimipay_audit_logs_biz_created
  ON fimipay_audit_logs (business_id, created_at DESC);
