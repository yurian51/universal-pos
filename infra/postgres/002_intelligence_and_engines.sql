-- Universal POS v2.0 - 10 Innovation Engines, Multi-Industry DNA & Outbox Hardening
-- Target: PostgreSQL 16+ (Companion Server / Self-Hosted Blueprint — NOT executed in Android container)
-- Builds upon /infra/postgres/001_initial_schema.sql

-- ---------------------------------------------------------------------------
-- 1. Core Table Extensions (Business DNA, FX, Extended Attributes, Outbox)
-- ---------------------------------------------------------------------------
ALTER TABLE businesses
    ADD COLUMN IF NOT EXISTS industry_profiles          TEXT[]       NOT NULL DEFAULT ARRAY['RETAIL'],
    ADD COLUMN IF NOT EXISTS base_currency              VARCHAR(10)  NOT NULL DEFAULT 'TZS',
    ADD COLUMN IF NOT EXISTS fx_rates_summary           VARCHAR(300) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS fiscal_period_label        VARCHAR(32)  NOT NULL DEFAULT 'FY2026',
    ADD COLUMN IF NOT EXISTS profit_alert_max_disc_pct  SMALLINT     NOT NULL DEFAULT 15 CHECK (profit_alert_max_disc_pct BETWEEN 1 AND 90),
    ADD COLUMN IF NOT EXISTS profit_alert_min_margin    SMALLINT     NOT NULL DEFAULT 5  CHECK (profit_alert_min_margin BETWEEN 0 AND 80),
    ADD COLUMN IF NOT EXISTS profit_alert_cash_var      BIGINT       NOT NULL DEFAULT 5000 CHECK (profit_alert_cash_var >= 0),
    ADD COLUMN IF NOT EXISTS logo_base64                TEXT         NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS receipt_header_note        VARCHAR(240) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS show_logo_on_receipt       BOOLEAN      NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS show_qr_on_receipt         BOOLEAN      NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS receipt_qr_size            VARCHAR(16)  NOT NULL DEFAULT 'COMPACT' CHECK (receipt_qr_size IN ('SMALL', 'COMPACT', 'STANDARD')),
    ADD COLUMN IF NOT EXISTS tra_vfd_enabled            BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS tra_vfd_reg_id             VARCHAR(80)  NOT NULL DEFAULT '';

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS size                       VARCHAR(40)  NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS color                      VARCHAR(40)  NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS weight_or_measure          VARCHAR(60)  NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS warranty_months            SMALLINT     NOT NULL DEFAULT 0 CHECK (warranty_months >= 0);

ALTER TABLE outbox_events
    ADD COLUMN IF NOT EXISTS branch_id                  UUID         REFERENCES branches(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS correlation_id             VARCHAR(128) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS payload_version            SMALLINT     NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS retry_count                INTEGER      NOT NULL DEFAULT 0 CHECK (retry_count >= 0),
    ADD COLUMN IF NOT EXISTS last_error                 VARCHAR(500) NOT NULL DEFAULT '';

-- ---------------------------------------------------------------------------
-- 2. Idempotency & Multi-Currency FX Rates
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS idempotency_records (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    idempotency_key     VARCHAR(128) NOT NULL,
    endpoint_or_op      VARCHAR(80)  NOT NULL,
    request_hash        CHAR(64)     NOT NULL,
    response_status     SMALLINT     NOT NULL DEFAULT 200,
    response_body_json  JSONB        NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, idempotency_key, endpoint_or_op)
);

CREATE TABLE IF NOT EXISTS fx_rates (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    base_currency       VARCHAR(10)  NOT NULL,
    quote_currency      VARCHAR(10)  NOT NULL,
    rate_micros         BIGINT       NOT NULL CHECK (rate_micros > 0),
    effective_date      DATE         NOT NULL DEFAULT CURRENT_DATE,
    source_note         VARCHAR(80)  NOT NULL DEFAULT 'MANUAL',
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, base_currency, quote_currency, effective_date)
);

-- ---------------------------------------------------------------------------
-- 3. Engines 01, 02, 03 & 09: Intelligence, Digital Twin, Profit Guard & Health
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS intelligence_insights (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    category            VARCHAR(40)  NOT NULL,
    severity            VARCHAR(16)  NOT NULL CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
    title               VARCHAR(160) NOT NULL,
    summary             TEXT         NOT NULL,
    metric_value        VARCHAR(80)  NOT NULL,
    calculation_note    TEXT         NOT NULL,
    source_ref_count    INTEGER      NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS simulation_scenarios (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    name                    VARCHAR(140) NOT NULL,
    scenario_type           VARCHAR(40)  NOT NULL,
    horizon_days            INTEGER      NOT NULL CHECK (horizon_days BETWEEN 7 AND 1095),
    parameters_json         JSONB        NOT NULL,
    base_projected_net      BIGINT       NOT NULL,
    best_projected_net      BIGINT       NOT NULL,
    worst_projected_net     BIGINT       NOT NULL,
    status                  VARCHAR(32)  NOT NULL DEFAULT 'SAVED_ESTIMATE',
    created_by_uid          VARCHAR(128) NOT NULL,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS risk_alerts (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id               UUID         REFERENCES branches(id) ON DELETE SET NULL,
    category                VARCHAR(40)  NOT NULL,
    severity                VARCHAR(16)  NOT NULL CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
    title                   VARCHAR(160) NOT NULL,
    explanation             TEXT         NOT NULL,
    evidence_summary        TEXT         NOT NULL,
    reference_type          VARCHAR(40)  NOT NULL DEFAULT '',
    reference_id            VARCHAR(128) NOT NULL DEFAULT '',
    estimated_impact_minor  BIGINT       NOT NULL DEFAULT 0,
    status                  VARCHAR(24)  NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'INVESTIGATING', 'RESOLVED', 'FALSE_POSITIVE')),
    resolution_note         VARCHAR(400) NOT NULL DEFAULT '',
    assigned_uid            VARCHAR(128) NOT NULL DEFAULT '',
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS business_health_snapshots (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id                 UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    overall_score               SMALLINT     CHECK (overall_score BETWEEN 0 AND 100),
    confidence_pct              SMALLINT     NOT NULL CHECK (confidence_pct BETWEEN 0 AND 100),
    grade_label                 VARCHAR(32)  NOT NULL,
    summary                     TEXT         NOT NULL,
    dimension_scores_summary    TEXT         NOT NULL,
    created_by_uid              VARCHAR(128) NOT NULL,
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- ---------------------------------------------------------------------------
-- 4. Engine 04: Manufacturing BOMs & Production Orders
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS production_boms (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id                 UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    finished_product_id         UUID         NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    finished_product_name       VARCHAR(160) NOT NULL,
    output_qty_per_batch        BIGINT       NOT NULL DEFAULT 1 CHECK (output_qty_per_batch > 0),
    components_json             JSONB        NOT NULL,
    unit_production_cost_minor  BIGINT       NOT NULL DEFAULT 0 CHECK (unit_production_cost_minor >= 0),
    notes                       VARCHAR(300) NOT NULL DEFAULT '',
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS production_orders (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    bom_id                  UUID         NOT NULL REFERENCES production_boms(id) ON DELETE RESTRICT,
    finished_product_id     UUID         NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    branch_id               UUID         NOT NULL REFERENCES branches(id),
    order_number            VARCHAR(64)  NOT NULL,
    planned_qty             BIGINT       NOT NULL CHECK (planned_qty > 0),
    produced_qty            BIGINT       NOT NULL DEFAULT 0 CHECK (produced_qty >= 0),
    waste_qty               BIGINT       NOT NULL DEFAULT 0 CHECK (waste_qty >= 0),
    estimated_cost_minor    BIGINT       NOT NULL DEFAULT 0 CHECK (estimated_cost_minor >= 0),
    status                  VARCHAR(24)  NOT NULL CHECK (status IN ('PLANNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    created_by_uid          VARCHAR(128) NOT NULL,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, order_number)
);

-- ---------------------------------------------------------------------------
-- 5. Engine 06: Universal Commerce Identity & Warranties
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS digital_identifiers (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    entity_type         VARCHAR(24)  NOT NULL CHECK (entity_type IN ('RECEIPT', 'PRODUCT', 'WARRANTY', 'BATCH')),
    entity_id           VARCHAR(128) NOT NULL,
    upi_code            VARCHAR(64)  NOT NULL,
    verification_hash   CHAR(64)     NOT NULL,
    public_payload      TEXT         NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, upi_code)
);

CREATE TABLE IF NOT EXISTS warranty_records (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    upi_code            VARCHAR(64)  NOT NULL,
    sale_id             UUID         REFERENCES sales(id) ON DELETE SET NULL,
    receipt_number      VARCHAR(64)  NOT NULL DEFAULT '',
    product_id          UUID         NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    product_name        VARCHAR(160) NOT NULL,
    serial_number       VARCHAR(100) NOT NULL,
    customer_name       VARCHAR(120) NOT NULL DEFAULT '',
    warranty_months     SMALLINT     NOT NULL CHECK (warranty_months > 0),
    expiry_iso          VARCHAR(64)  NOT NULL,
    verification_hash   CHAR(64)     NOT NULL,
    status              VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'CLAIMED', 'EXPIRED', 'VOIDED')),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, upi_code)
);

-- ---------------------------------------------------------------------------
-- 6. Engine 08 & 10: Command Center Messaging & Marketplace Integrations
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS conversations (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id               UUID         REFERENCES branches(id) ON DELETE SET NULL,
    name                    VARCHAR(100) NOT NULL,
    channel_type            VARCHAR(20)  NOT NULL CHECK (channel_type IN ('DM', 'GROUP', 'BRANCH', 'CHANNEL', 'ALERTS')),
    topic                   VARCHAR(240) NOT NULL DEFAULT '',
    pinned_message_preview  VARCHAR(240) NOT NULL DEFAULT '',
    last_message_preview    VARCHAR(240) NOT NULL DEFAULT '',
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS team_messages (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    conversation_id     UUID         NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    sender_uid          VARCHAR(128) NOT NULL,
    sender_name         VARCHAR(100) NOT NULL,
    sender_role         VARCHAR(60)  NOT NULL,
    body                TEXT         NOT NULL,
    reply_to_id         UUID         REFERENCES team_messages(id) ON DELETE SET NULL,
    linked_entity_type  VARCHAR(40)  NOT NULL DEFAULT '',
    linked_entity_id    VARCHAR(128) NOT NULL DEFAULT '',
    reactions_summary   VARCHAR(200) NOT NULL DEFAULT '',
    is_pinned           BOOLEAN      NOT NULL DEFAULT FALSE,
    is_bot_response     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_apps (
    app_key             VARCHAR(64) PRIMARY KEY,
    name                VARCHAR(120) NOT NULL,
    category            VARCHAR(40)  NOT NULL,
    short_description   TEXT         NOT NULL,
    required_scopes     TEXT[]       NOT NULL DEFAULT '{}'
);

CREATE TABLE IF NOT EXISTS integration_connections (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    app_key             VARCHAR(64)  NOT NULL,
    app_name            VARCHAR(120) NOT NULL,
    category            VARCHAR(40)  NOT NULL,
    status              VARCHAR(24)  NOT NULL DEFAULT 'CATALOG_ONLY' CHECK (status IN ('CATALOG_ONLY', 'CONFIGURED', 'SANDBOX_TESTED', 'DISABLED')),
    webhook_url         VARCHAR(400) NOT NULL DEFAULT '',
    masked_api_key      VARCHAR(120) NOT NULL DEFAULT '',
    last_test_result    VARCHAR(400) NOT NULL DEFAULT '',
    scopes_summary      VARCHAR(240) NOT NULL DEFAULT '',
    updated_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, app_key)
);

CREATE TABLE IF NOT EXISTS webhook_events (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    connection_id       UUID         NOT NULL REFERENCES integration_connections(id) ON DELETE CASCADE,
    event_type          VARCHAR(80)  NOT NULL,
    payload_json        JSONB        NOT NULL,
    delivery_status     VARCHAR(24)  NOT NULL DEFAULT 'PENDING' CHECK (delivery_status IN ('PENDING', 'DELIVERED', 'FAILED')),
    http_status         SMALLINT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS tra_fiscal_receipts (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    sale_id                 UUID         NOT NULL REFERENCES sales(id) ON DELETE RESTRICT,
    receipt_number          VARCHAR(64)  NOT NULL,
    fiscal_standard         VARCHAR(32)  NOT NULL,
    submission_status       VARCHAR(24)  NOT NULL DEFAULT 'NOT_CONFIGURED' CHECK (submission_status IN ('NOT_CONFIGURED', 'PENDING_SUBMISSION', 'FISCALIZED', 'REJECTED')),
    tax_exclusive_minor     BIGINT       NOT NULL CHECK (tax_exclusive_minor >= 0),
    tax_amount_minor        BIGINT       NOT NULL CHECK (tax_amount_minor >= 0),
    total_gross_minor       BIGINT       NOT NULL CHECK (total_gross_minor >= 0),
    verification_digest     CHAR(64)     NOT NULL,
    authority_receipt_code  VARCHAR(128) NOT NULL DEFAULT '',
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, sale_id)
);

-- ---------------------------------------------------------------------------
-- 7. Indexes & Row-Level Security on All New Tenant Tables
-- ---------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_risk_alerts_biz_status ON risk_alerts (business_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_team_messages_conv     ON team_messages (business_id, conversation_id, created_at);
CREATE INDEX IF NOT EXISTS idx_warranty_upi           ON warranty_records (business_id, upi_code);
CREATE INDEX IF NOT EXISTS idx_prod_orders_biz        ON production_orders (business_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_tra_fiscal_biz_sale    ON tra_fiscal_receipts (business_id, sale_id);

DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'idempotency_records', 'fx_rates', 'intelligence_insights', 'simulation_scenarios',
        'risk_alerts', 'business_health_snapshots', 'production_boms', 'production_orders',
        'digital_identifiers', 'warranty_records', 'conversations', 'team_messages',
        'integration_connections', 'webhook_events', 'tra_fiscal_receipts'
    ]
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY;', tbl);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY;', tbl);
        EXECUTE format(
            'DROP POLICY IF EXISTS tenant_isolation_%I ON %I; ' ||
            'CREATE POLICY tenant_isolation_%I ON %I ' ||
            'USING (business_id = NULLIF(current_setting(''app.current_business_id'', true), '''')::uuid) ' ||
            'WITH CHECK (business_id = NULLIF(current_setting(''app.current_business_id'', true), '''')::uuid);',
            tbl, tbl, tbl, tbl
        );
    END LOOP;
END $$;
