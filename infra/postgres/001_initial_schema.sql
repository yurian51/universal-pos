-- Universal POS v1.0 - Multi-Tenant Enterprise PostgreSQL Schema & Row-Level Security
-- Target: PostgreSQL 16+ (Cloud SQL or Self-Hosted Docker)
-- Monetary columns use BIGINT minor units (e.g., TZS / cents) for exact integer arithmetic.

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ---------------------------------------------------------------------------
-- 1. Core Tenant & Identity Tables
-- ---------------------------------------------------------------------------
CREATE TABLE businesses (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                    VARCHAR(120) NOT NULL,
    business_type           VARCHAR(60)  NOT NULL DEFAULT 'Retail',
    country                 VARCHAR(80)  NOT NULL DEFAULT 'Tanzania',
    currency                VARCHAR(10)  NOT NULL DEFAULT 'TZS',
    timezone                VARCHAR(80)  NOT NULL DEFAULT 'Africa/Dar_es_Salaam',
    tax_rate_bps            INTEGER      NOT NULL DEFAULT 1800 CHECK (tax_rate_bps BETWEEN 0 AND 5000),
    tin_number              VARCHAR(60)  NOT NULL DEFAULT '',
    vat_number              VARCHAR(60)  NOT NULL DEFAULT '',
    address                 VARCHAR(240) NOT NULL DEFAULT '',
    phone                   VARCHAR(40)  NOT NULL DEFAULT '',
    receipt_footer          VARCHAR(240) NOT NULL DEFAULT 'Thank you for your business! Karibu tena.',
    printer_width_mm        SMALLINT     NOT NULL DEFAULT 80 CHECK (printer_width_mm IN (58, 80)),
    enable_restaurant       BOOLEAN      NOT NULL DEFAULT FALSE,
    enable_pharmacy         BOOLEAN      NOT NULL DEFAULT FALSE,
    tax_inclusive_pricing   BOOLEAN      NOT NULL DEFAULT FALSE,
    allow_negative_stock    BOOLEAN      NOT NULL DEFAULT FALSE,
    owner_uid               VARCHAR(128) NOT NULL,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE branches (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    name                    VARCHAR(100) NOT NULL,
    code                    VARCHAR(20)  NOT NULL,
    address                 VARCHAR(240) NOT NULL DEFAULT '',
    phone                   VARCHAR(40)  NOT NULL DEFAULT '',
    manager_name            VARCHAR(100) NOT NULL DEFAULT '',
    is_main                 BOOLEAN      NOT NULL DEFAULT FALSE,
    is_active               BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, code)
);

CREATE TABLE warehouses (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id               UUID         NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    name                    VARCHAR(100) NOT NULL,
    location                VARCHAR(200) NOT NULL DEFAULT '',
    is_default              BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE users (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    auth_uid                VARCHAR(128) NOT NULL UNIQUE,
    display_name            VARCHAR(100) NOT NULL,
    email                   VARCHAR(160) NOT NULL DEFAULT '',
    language                VARCHAR(8)   NOT NULL DEFAULT 'en' CHECK (language IN ('en', 'sw')),
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE business_members (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    user_id                 UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    branch_id               UUID         REFERENCES branches(id) ON DELETE SET NULL,
    role                    VARCHAR(40)  NOT NULL CHECK (role IN (
        'PLATFORM_SUPER_ADMIN', 'ORGANIZATION_OWNER', 'BUSINESS_OWNER',
        'GENERAL_MANAGER', 'BRANCH_MANAGER', 'ACCOUNTANT', 'FINANCE_MANAGER',
        'INVENTORY_MANAGER', 'WAREHOUSE_MANAGER', 'CASHIER', 'SALESPERSON',
        'PROCUREMENT_OFFICER', 'AUDITOR', 'CUSTOMER_SUPPORT'
    )),
    permissions             TEXT[]       NOT NULL DEFAULT '{}',
    is_active               BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, user_id)
);

-- ---------------------------------------------------------------------------
-- 2. Catalog, Inventory & Supply Chain
-- ---------------------------------------------------------------------------
CREATE TABLE products (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id               UUID         NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    warehouse_id            UUID         REFERENCES warehouses(id) ON DELETE SET NULL,
    name                    VARCHAR(160) NOT NULL,
    sku                     VARCHAR(64)  NOT NULL,
    barcode                 VARCHAR(64)  NOT NULL DEFAULT '',
    category                VARCHAR(80)  NOT NULL DEFAULT 'General',
    brand                   VARCHAR(80)  NOT NULL DEFAULT '',
    variant_name            VARCHAR(80)  NOT NULL DEFAULT '',
    unit                    VARCHAR(30)  NOT NULL DEFAULT 'Pcs',
    purchase_price_minor    BIGINT       NOT NULL DEFAULT 0 CHECK (purchase_price_minor >= 0),
    selling_price_minor     BIGINT       NOT NULL DEFAULT 0 CHECK (selling_price_minor >= 0),
    wholesale_price_minor   BIGINT       NOT NULL DEFAULT 0 CHECK (wholesale_price_minor >= 0),
    tax_rate_bps            INTEGER      NOT NULL DEFAULT 1800 CHECK (tax_rate_bps BETWEEN 0 AND 5000),
    stock_qty               BIGINT       NOT NULL DEFAULT 0 CHECK (stock_qty >= 0),
    min_stock_level         BIGINT       NOT NULL DEFAULT 5 CHECK (min_stock_level >= 0),
    damaged_qty             BIGINT       NOT NULL DEFAULT 0 CHECK (damaged_qty >= 0),
    expired_qty             BIGINT       NOT NULL DEFAULT 0 CHECK (expired_qty >= 0),
    batch_number            VARCHAR(64)  NOT NULL DEFAULT '',
    serial_number           VARCHAR(80)  NOT NULL DEFAULT '',
    expiry_date_iso         VARCHAR(32)  NOT NULL DEFAULT '',
    requires_prescription   BOOLEAN      NOT NULL DEFAULT FALSE,
    manufacturer            VARCHAR(120) NOT NULL DEFAULT '',
    registration_ref        VARCHAR(80)  NOT NULL DEFAULT '',
    is_quarantined          BOOLEAN      NOT NULL DEFAULT FALSE,
    is_active               BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, branch_id, sku)
);

CREATE TABLE stock_movements (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    product_id          UUID         NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    product_name        VARCHAR(160) NOT NULL,
    branch_id           UUID         NOT NULL REFERENCES branches(id),
    warehouse_id        UUID         REFERENCES warehouses(id) ON DELETE SET NULL,
    target_branch_id    UUID         REFERENCES branches(id) ON DELETE SET NULL,
    type                VARCHAR(24)  NOT NULL CHECK (type IN (
        'SALE', 'REFUND', 'PURCHASE_RECEIVE', 'ADJUSTMENT',
        'TRANSFER_OUT', 'TRANSFER_IN', 'DAMAGED', 'EXPIRED', 'STOCK_COUNT'
    )),
    quantity_delta      BIGINT       NOT NULL,
    previous_qty        BIGINT       NOT NULL CHECK (previous_qty >= 0),
    new_qty             BIGINT       NOT NULL CHECK (new_qty >= 0),
    reason              VARCHAR(240) NOT NULL,
    reference_id        VARCHAR(128) NOT NULL,
    batch_number        VARCHAR(64)  NOT NULL DEFAULT '',
    performed_by_uid    VARCHAR(128) NOT NULL,
    performed_by_name   VARCHAR(100) NOT NULL DEFAULT '',
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE customers (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id                 UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    name                        VARCHAR(120) NOT NULL,
    phone                       VARCHAR(40)  NOT NULL DEFAULT '',
    email                       VARCHAR(160) NOT NULL DEFAULT '',
    category                    VARCHAR(60)  NOT NULL DEFAULT 'Retail',
    price_tier                  VARCHAR(16)  NOT NULL DEFAULT 'RETAIL' CHECK (price_tier IN ('RETAIL', 'WHOLESALE')),
    credit_limit_minor          BIGINT       NOT NULL DEFAULT 0 CHECK (credit_limit_minor >= 0),
    outstanding_balance_minor   BIGINT       NOT NULL DEFAULT 0 CHECK (outstanding_balance_minor >= 0),
    loyalty_points              BIGINT       NOT NULL DEFAULT 0 CHECK (loyalty_points >= 0),
    total_spent_minor           BIGINT       NOT NULL DEFAULT 0 CHECK (total_spent_minor >= 0),
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE suppliers (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id                 UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    name                        VARCHAR(120) NOT NULL,
    contact_person              VARCHAR(100) NOT NULL DEFAULT '',
    phone                       VARCHAR(40)  NOT NULL DEFAULT '',
    email                       VARCHAR(160) NOT NULL DEFAULT '',
    address                     VARCHAR(240) NOT NULL DEFAULT '',
    outstanding_balance_minor   BIGINT       NOT NULL DEFAULT 0 CHECK (outstanding_balance_minor >= 0),
    total_purchased_minor       BIGINT       NOT NULL DEFAULT 0 CHECK (total_purchased_minor >= 0),
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE purchases (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    supplier_id         UUID         NOT NULL REFERENCES suppliers(id),
    supplier_name       VARCHAR(120) NOT NULL DEFAULT '',
    branch_id           UUID         NOT NULL REFERENCES branches(id),
    warehouse_id        UUID         REFERENCES warehouses(id),
    po_number           VARCHAR(64)  NOT NULL,
    idempotency_key     VARCHAR(128) NOT NULL,
    status              VARCHAR(20)  NOT NULL CHECK (status IN ('ORDERED', 'PARTIAL', 'RECEIVED', 'RETURNED', 'CANCELLED')),
    total_cost_minor    BIGINT       NOT NULL CHECK (total_cost_minor >= 0),
    paid_amount_minor   BIGINT       NOT NULL CHECK (paid_amount_minor >= 0 AND paid_amount_minor <= total_cost_minor),
    invoice_number      VARCHAR(80)  NOT NULL DEFAULT '',
    notes               VARCHAR(300) NOT NULL DEFAULT '',
    items_json          JSONB        NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, po_number),
    UNIQUE (business_id, idempotency_key)
);

-- ---------------------------------------------------------------------------
-- 3. POS Sales, Quotations, Payments, Refunds, Expenses, Cash Sessions & Hospitality
-- ---------------------------------------------------------------------------
CREATE TABLE sales (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id               UUID         NOT NULL REFERENCES branches(id),
    customer_id             UUID         REFERENCES customers(id) ON DELETE SET NULL,
    customer_name           VARCHAR(120) NOT NULL DEFAULT '',
    receipt_number          VARCHAR(64)  NOT NULL,
    idempotency_key         VARCHAR(128) NOT NULL,
    cashier_uid             VARCHAR(128) NOT NULL,
    cashier_name            VARCHAR(100) NOT NULL DEFAULT '',
    status                  VARCHAR(24)  NOT NULL CHECK (status IN ('HELD', 'QUOTATION', 'COMPLETED', 'PARTIALLY_REFUNDED', 'REFUNDED', 'CANCELLED')),
    subtotal_minor          BIGINT       NOT NULL CHECK (subtotal_minor >= 0),
    discount_minor          BIGINT       NOT NULL CHECK (discount_minor >= 0),
    tax_minor               BIGINT       NOT NULL CHECK (tax_minor >= 0),
    total_minor             BIGINT       NOT NULL CHECK (total_minor >= 0),
    paid_minor              BIGINT       NOT NULL CHECK (paid_minor >= 0),
    balance_minor           BIGINT       NOT NULL CHECK (balance_minor >= 0),
    change_due_minor        BIGINT       NOT NULL DEFAULT 0 CHECK (change_due_minor >= 0),
    refunded_minor          BIGINT       NOT NULL DEFAULT 0 CHECK (refunded_minor >= 0 AND refunded_minor <= total_minor),
    cost_of_goods_minor     BIGINT       NOT NULL DEFAULT 0 CHECK (cost_of_goods_minor >= 0),
    payment_summary         VARCHAR(200) NOT NULL DEFAULT '',
    sync_status             VARCHAR(32)  NOT NULL DEFAULT 'SYNCHRONIZED' CHECK (sync_status IN ('SYNCHRONIZED', 'PENDING', 'FAILED', 'RECONCILIATION_REQUIRED')),
    items_json              JSONB        NOT NULL,
    notes                   VARCHAR(300) NOT NULL DEFAULT '',
    prescription_ref        VARCHAR(120) NOT NULL DEFAULT '',
    table_name              VARCHAR(80)  NOT NULL DEFAULT '',
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, idempotency_key),
    UNIQUE (business_id, receipt_number)
);

CREATE TABLE payments (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    sale_id                 UUID         NOT NULL REFERENCES sales(id) ON DELETE RESTRICT,
    receipt_number          VARCHAR(64)  NOT NULL DEFAULT '',
    branch_id               UUID         NOT NULL REFERENCES branches(id),
    idempotency_key         VARCHAR(128) NOT NULL,
    method                  VARCHAR(32)  NOT NULL CHECK (method IN ('CASH', 'MPESA', 'AIRTEL_MONEY', 'MIXX_BY_YAS', 'HALOPESA', 'AZAMPESA', 'BANK_TRANSFER', 'CARD', 'CUSTOMER_CREDIT')),
    amount_minor            BIGINT       NOT NULL CHECK (amount_minor > 0),
    status                  VARCHAR(32)  NOT NULL CHECK (status IN ('CONFIRMED', 'PENDING_VERIFICATION', 'FAILED', 'RECONCILIATION_REQUIRED')),
    provider_ref            VARCHAR(128) NOT NULL,
    provider_tx_id          VARCHAR(128) NOT NULL DEFAULT '',
    gateway_configured      BOOLEAN      NOT NULL DEFAULT FALSE,
    is_offline_recorded     BOOLEAN      NOT NULL DEFAULT FALSE,
    cashier_uid             VARCHAR(128) NOT NULL,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, idempotency_key)
);

CREATE TABLE refunds (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    sale_id             UUID         NOT NULL REFERENCES sales(id) ON DELETE RESTRICT,
    receipt_number      VARCHAR(64)  NOT NULL DEFAULT '',
    branch_id           UUID         NOT NULL REFERENCES branches(id),
    idempotency_key     VARCHAR(128) NOT NULL,
    processed_by_uid    VARCHAR(128) NOT NULL,
    reason              VARCHAR(240) NOT NULL,
    amount_minor        BIGINT       NOT NULL CHECK (amount_minor > 0),
    is_exchange         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, idempotency_key)
);

CREATE TABLE expenses (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id           UUID         NOT NULL REFERENCES branches(id),
    idempotency_key     VARCHAR(128) NOT NULL,
    title               VARCHAR(140) NOT NULL,
    category            VARCHAR(80)  NOT NULL,
    amount_minor        BIGINT       NOT NULL CHECK (amount_minor > 0),
    payment_method      VARCHAR(40)  NOT NULL,
    recorded_by_uid     VARCHAR(128) NOT NULL,
    notes               VARCHAR(300) NOT NULL DEFAULT '',
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, idempotency_key)
);

CREATE TABLE cash_sessions (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id               UUID         NOT NULL REFERENCES branches(id),
    idempotency_key         VARCHAR(128) NOT NULL,
    terminal_name           VARCHAR(60)  NOT NULL DEFAULT 'POS-01',
    cashier_uid             VARCHAR(128) NOT NULL,
    cashier_name            VARCHAR(100) NOT NULL DEFAULT '',
    status                  VARCHAR(16)  NOT NULL CHECK (status IN ('OPEN', 'CLOSED')),
    opening_balance_minor   BIGINT       NOT NULL CHECK (opening_balance_minor >= 0),
    cash_sales_minor        BIGINT       NOT NULL DEFAULT 0 CHECK (cash_sales_minor >= 0),
    cash_in_minor           BIGINT       NOT NULL DEFAULT 0 CHECK (cash_in_minor >= 0),
    cash_out_minor          BIGINT       NOT NULL DEFAULT 0 CHECK (cash_out_minor >= 0),
    expected_closing_minor  BIGINT       NOT NULL DEFAULT 0,
    actual_closing_minor    BIGINT       NOT NULL DEFAULT 0 CHECK (actual_closing_minor >= 0),
    variance_minor          BIGINT       NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, idempotency_key)
);

CREATE TABLE dining_tables (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id               UUID         NOT NULL REFERENCES branches(id) ON DELETE CASCADE,
    name                    VARCHAR(60)  NOT NULL,
    seats                   SMALLINT     NOT NULL DEFAULT 4 CHECK (seats BETWEEN 1 AND 40),
    status                  VARCHAR(16)  NOT NULL DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE', 'OCCUPIED', 'RESERVED')),
    active_order_summary    VARCHAR(300) NOT NULL DEFAULT '',
    waiter_name             VARCHAR(100) NOT NULL DEFAULT '',
    kitchen_status          VARCHAR(16)  NOT NULL DEFAULT 'SERVED' CHECK (kitchen_status IN ('QUEUED', 'PREPARING', 'READY', 'SERVED')),
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, branch_id, name)
);

-- ---------------------------------------------------------------------------
-- 4. Double-Entry Accounting Ledger, Audit Trail & Sync Outbox
-- ---------------------------------------------------------------------------
CREATE TABLE ledger_accounts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id     UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    code            VARCHAR(24)  NOT NULL,
    name            VARCHAR(120) NOT NULL,
    account_type    VARCHAR(16)  NOT NULL CHECK (account_type IN ('ASSET', 'LIABILITY', 'EQUITY', 'REVENUE', 'EXPENSE')),
    normal_side     VARCHAR(8)   NOT NULL CHECK (normal_side IN ('DEBIT', 'CREDIT')),
    is_system       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, code)
);

CREATE TABLE journal_entries (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id           UUID         REFERENCES branches(id) ON DELETE SET NULL,
    entry_number        VARCHAR(64)  NOT NULL,
    source_type         VARCHAR(24)  NOT NULL CHECK (source_type IN ('SALE', 'REFUND', 'PURCHASE', 'EXPENSE', 'ADJUSTMENT')),
    source_id           VARCHAR(128) NOT NULL,
    description         VARCHAR(240) NOT NULL,
    total_debit_minor   BIGINT       NOT NULL CHECK (total_debit_minor > 0),
    total_credit_minor  BIGINT       NOT NULL CHECK (total_credit_minor = total_debit_minor),
    created_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, entry_number)
);

CREATE TABLE journal_lines (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    journal_entry_id    UUID         NOT NULL REFERENCES journal_entries(id) ON DELETE RESTRICT,
    account_code        VARCHAR(24)  NOT NULL,
    account_name        VARCHAR(120) NOT NULL,
    debit_minor         BIGINT       NOT NULL DEFAULT 0 CHECK (debit_minor >= 0),
    credit_minor        BIGINT       NOT NULL DEFAULT 0 CHECK (credit_minor >= 0),
    CHECK ((debit_minor > 0 AND credit_minor = 0) OR (credit_minor > 0 AND debit_minor = 0))
);

CREATE TABLE audit_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id     UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id       UUID         REFERENCES branches(id) ON DELETE SET NULL,
    actor_uid       VARCHAR(128) NOT NULL,
    actor_name      VARCHAR(100) NOT NULL DEFAULT '',
    actor_role      VARCHAR(60)  NOT NULL DEFAULT '',
    action          VARCHAR(80)  NOT NULL,
    entity_type     VARCHAR(60)  NOT NULL,
    entity_id       VARCHAR(128) NOT NULL,
    details         VARCHAR(500) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE outbox_events (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id     UUID         NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    aggregate_type  VARCHAR(60)  NOT NULL,
    aggregate_id    VARCHAR(128) NOT NULL,
    event_type      VARCHAR(80)  NOT NULL,
    payload         JSONB        NOT NULL,
    status          VARCHAR(24)  NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'DISPATCHED', 'FAILED')),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    dispatched_at   TIMESTAMPTZ
);

-- ---------------------------------------------------------------------------
-- 5. Indexes
-- ---------------------------------------------------------------------------
CREATE INDEX idx_products_biz_branch    ON products (business_id, branch_id);
CREATE INDEX idx_products_barcode       ON products (business_id, barcode);
CREATE INDEX idx_movements_biz_created  ON stock_movements (business_id, created_at DESC);
CREATE INDEX idx_sales_biz_created      ON sales (business_id, created_at DESC);
CREATE INDEX idx_journal_biz_created    ON journal_entries (business_id, created_at DESC);
CREATE INDEX idx_audit_biz_created      ON audit_logs (business_id, created_at DESC);
CREATE INDEX idx_outbox_pending         ON outbox_events (status, created_at) WHERE status = 'PENDING';

-- ---------------------------------------------------------------------------
-- 6. Financial Integrity & Immutability Triggers
-- ---------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION prevent_append_only_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Table % is append-only; % operations are prohibited.', TG_TABLE_NAME, TG_OP;
END;
$$;

CREATE TRIGGER trg_immutable_journal_entries
    BEFORE UPDATE OR DELETE ON journal_entries
    FOR EACH ROW EXECUTE FUNCTION prevent_append_only_mutation();

CREATE TRIGGER trg_immutable_journal_lines
    BEFORE UPDATE OR DELETE ON journal_lines
    FOR EACH ROW EXECUTE FUNCTION prevent_append_only_mutation();

CREATE TRIGGER trg_immutable_refunds
    BEFORE UPDATE OR DELETE ON refunds
    FOR EACH ROW EXECUTE FUNCTION prevent_append_only_mutation();

CREATE TRIGGER trg_immutable_expenses
    BEFORE UPDATE OR DELETE ON expenses
    FOR EACH ROW EXECUTE FUNCTION prevent_append_only_mutation();

CREATE TRIGGER trg_immutable_stock_movements
    BEFORE UPDATE OR DELETE ON stock_movements
    FOR EACH ROW EXECUTE FUNCTION prevent_append_only_mutation();

CREATE TRIGGER trg_immutable_audit_logs
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_append_only_mutation();

CREATE OR REPLACE FUNCTION enforce_journal_entry_balance()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    entry_id UUID;
    hdr RECORD;
    agg RECORD;
BEGIN
    entry_id := COALESCE(NEW.journal_entry_id, NEW.id);
    SELECT id, total_debit_minor, total_credit_minor
      INTO hdr
      FROM journal_entries
     WHERE id = entry_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Missing parent journal_entry % for double-entry verification.', entry_id;
    END IF;

    SELECT COUNT(*) AS line_count,
           COALESCE(SUM(debit_minor), 0) AS sum_debit,
           COALESCE(SUM(credit_minor), 0) AS sum_credit
      INTO agg
      FROM journal_lines
     WHERE journal_entry_id = entry_id;

    IF agg.line_count < 2 THEN
        RAISE EXCEPTION 'Journal entry % requires at least 2 lines (found %).', entry_id, agg.line_count;
    END IF;

    IF agg.sum_debit <> agg.sum_credit
       OR agg.sum_debit <> hdr.total_debit_minor
       OR agg.sum_credit <> hdr.total_credit_minor THEN
        RAISE EXCEPTION 'Unbalanced journal entry %: lines(D=%, C=%) header(D=%, C=%).',
            entry_id, agg.sum_debit, agg.sum_credit, hdr.total_debit_minor, hdr.total_credit_minor;
    END IF;

    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER trg_journal_entry_balanced
    AFTER INSERT ON journal_entries
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION enforce_journal_entry_balance();

CREATE CONSTRAINT TRIGGER trg_journal_line_balanced
    AFTER INSERT ON journal_lines
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION enforce_journal_entry_balance();

-- ---------------------------------------------------------------------------
-- 7. PostgreSQL Multi-Tenant Row-Level Security (RLS)
-- ---------------------------------------------------------------------------
ALTER TABLE businesses ENABLE ROW LEVEL SECURITY;
ALTER TABLE businesses FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_businesses ON businesses
    USING (
        id = NULLIF(current_setting('app.current_business_id', true), '')::uuid
        OR owner_uid = NULLIF(current_setting('app.current_user_uid', true), '')
    )
    WITH CHECK (
        owner_uid = NULLIF(current_setting('app.current_user_uid', true), '')
    );

ALTER TABLE users ENABLE ROW LEVEL SECURITY;
ALTER TABLE users FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_users ON users
    USING (auth_uid = NULLIF(current_setting('app.current_user_uid', true), ''))
    WITH CHECK (auth_uid = NULLIF(current_setting('app.current_user_uid', true), ''));

DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'branches', 'warehouses', 'business_members', 'products', 'stock_movements',
        'customers', 'suppliers', 'purchases', 'sales', 'payments',
        'refunds', 'expenses', 'cash_sessions', 'dining_tables',
        'ledger_accounts', 'journal_entries', 'journal_lines',
        'audit_logs', 'outbox_events'
    ]
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY;', tbl);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY;', tbl);
        EXECUTE format(
            'CREATE POLICY tenant_isolation_%I ON %I ' ||
            'USING (business_id = NULLIF(current_setting(''app.current_business_id'', true), '''')::uuid) ' ||
            'WITH CHECK (business_id = NULLIF(current_setting(''app.current_business_id'', true), '''')::uuid);',
            tbl, tbl
        );
    END LOOP;
END $$;
