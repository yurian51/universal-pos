-- Universal POS x UPESI SMS PostgreSQL Schema (Idempotent & Multi-Tenant)
CREATE TABLE IF NOT EXISTS sms_business_configs (
  business_id TEXT PRIMARY KEY,
  is_connected BOOLEAN NOT NULL DEFAULT FALSE,
  use_platform_fallback_key BOOLEAN NOT NULL DEFAULT FALSE,
  encrypted_api_key_json JSONB,
  provider_account_id TEXT NOT NULL DEFAULT '',
  provider_account_name TEXT NOT NULL DEFAULT '',
  default_sender_id VARCHAR(11) NOT NULL DEFAULT '',
  approved_sender_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
  low_credit_alert_threshold INTEGER NOT NULL DEFAULT 100,
  quiet_hours_enabled BOOLEAN NOT NULL DEFAULT TRUE,
  quiet_start_hour SMALLINT NOT NULL DEFAULT 21,
  quiet_end_hour SMALLINT NOT NULL DEFAULT 7,
  last_known_credits INTEGER,
  last_balance_checked_at_ms BIGINT,
  sending_paused_until_ms BIGINT,
  sending_paused_reason TEXT NOT NULL DEFAULT '',
  updated_by_uid TEXT NOT NULL,
  updated_at_ms BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS sms_records (
  id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  branch_id TEXT NOT NULL DEFAULT '',
  reference VARCHAR(128) NOT NULL,
  provider_message_id TEXT NOT NULL DEFAULT '',
  provider_batch_id TEXT NOT NULL DEFAULT '',
  recipient_raw TEXT NOT NULL,
  recipient_normalized VARCHAR(20) NOT NULL,
  customer_id TEXT NOT NULL DEFAULT '',
  customer_name TEXT NOT NULL DEFAULT '',
  sender_id VARCHAR(11) NOT NULL,
  category VARCHAR(40) NOT NULL,
  message_type VARCHAR(20) NOT NULL DEFAULT 'transactional',
  rendered_body TEXT NOT NULL,
  encoding VARCHAR(16) NOT NULL,
  parts_count INTEGER NOT NULL,
  credits_used INTEGER NOT NULL DEFAULT 0,
  status VARCHAR(32) NOT NULL,
  error_code TEXT NOT NULL DEFAULT '',
  error_message TEXT NOT NULL DEFAULT '',
  request_id TEXT NOT NULL DEFAULT '',
  retry_count INTEGER NOT NULL DEFAULT 0,
  next_attempt_at_ms BIGINT NOT NULL DEFAULT 0,
  created_by_uid TEXT NOT NULL,
  created_by_name TEXT NOT NULL DEFAULT '',
  source_entity_type TEXT NOT NULL DEFAULT '',
  source_entity_id TEXT NOT NULL DEFAULT '',
  duplicate_replay BOOLEAN NOT NULL DEFAULT FALSE,
  created_at_ms BIGINT NOT NULL,
  updated_at_ms BIGINT NOT NULL,
  sent_at_ms BIGINT,
  UNIQUE (business_id, reference)
);

CREATE INDEX IF NOT EXISTS idx_sms_records_biz_status_created
  ON sms_records (business_id, status, created_at_ms DESC);

CREATE INDEX IF NOT EXISTS idx_sms_records_biz_customer
  ON sms_records (business_id, customer_id, created_at_ms DESC);

CREATE TABLE IF NOT EXISTS sms_templates (
  id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  code VARCHAR(64) NOT NULL,
  title_en TEXT NOT NULL,
  title_sw TEXT NOT NULL,
  category VARCHAR(40) NOT NULL,
  body_en TEXT NOT NULL,
  body_sw TEXT NOT NULL,
  is_system_protected BOOLEAN NOT NULL DEFAULT FALSE,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  updated_by_uid TEXT NOT NULL,
  updated_at_ms BIGINT NOT NULL,
  UNIQUE (business_id, code)
);

CREATE TABLE IF NOT EXISTS sms_otp_audits (
  otp_id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  recipient_normalized VARCHAR(20) NOT NULL,
  purpose VARCHAR(64) NOT NULL,
  provider_message_id TEXT NOT NULL DEFAULT '',
  expires_at_ms BIGINT NOT NULL,
  verified BOOLEAN NOT NULL DEFAULT FALSE,
  created_by_uid TEXT NOT NULL,
  created_at_ms BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS sms_audit_logs (
  id TEXT PRIMARY KEY,
  business_id TEXT NOT NULL,
  actor_uid TEXT NOT NULL,
  action VARCHAR(64) NOT NULL,
  detail TEXT NOT NULL,
  created_at_ms BIGINT NOT NULL
);
