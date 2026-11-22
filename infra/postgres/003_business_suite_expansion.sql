-- Universal POS v3 business-suite expansion.
-- Apply after 001_initial_schema.sql and 002_intelligence_and_engines.sql.
-- PostgreSQL 16+. All money is integer minor units; quantities use scaled integers.
-- This is the companion-server schema blueprint; it is not a Room migration.

BEGIN;

-- ---------------------------------------------------------------------------
-- 1. User and business preferences (user preferences are not tenant settings)
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_preferences (
    auth_uid            VARCHAR(128) PRIMARY KEY,
    language            VARCHAR(8) NOT NULL DEFAULT 'en' CHECK (language IN ('en','sw')),
    theme_mode          VARCHAR(12) NOT NULL DEFAULT 'SYSTEM' CHECK (theme_mode IN ('SYSTEM','LIGHT','DARK','CUSTOM')),
    theme_primary_hex   CHAR(7) NOT NULL DEFAULT '#2563EB',
    font_scale_milli    INTEGER NOT NULL DEFAULT 1000 CHECK (font_scale_milli BETWEEN 850 AND 1300),
    button_style        VARCHAR(16) NOT NULL DEFAULT 'ROUNDED' CHECK (button_style IN ('ROUNDED','PILL','SQUARE')),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS business_preferences (
    business_id                 UUID PRIMARY KEY REFERENCES businesses(id) ON DELETE CASCADE,
    date_format                 VARCHAR(16) NOT NULL DEFAULT 'DD/MM/YYYY',
    decimal_separator           CHAR(1) NOT NULL DEFAULT '.',
    grouping_separator          CHAR(1) NOT NULL DEFAULT ',',
    quantity_precision          SMALLINT NOT NULL DEFAULT 2 CHECK (quantity_precision BETWEEN 0 AND 4),
    money_precision             SMALLINT NOT NULL DEFAULT 2 CHECK (money_precision BETWEEN 0 AND 4),
    rounding_mode               VARCHAR(16) NOT NULL DEFAULT 'HALF_UP' CHECK (rounding_mode IN ('HALF_UP','HALF_EVEN','DOWN','UP')),
    rounding_increment_minor    BIGINT NOT NULL DEFAULT 1 CHECK (rounding_increment_minor > 0),
    default_sale_mode           VARCHAR(20) NOT NULL DEFAULT 'RETAIL',
    default_purchase_mode       VARCHAR(20) NOT NULL DEFAULT 'STANDARD',
    default_warehouse_id        UUID REFERENCES warehouses(id) ON DELETE SET NULL,
    default_payment_mode        VARCHAR(24) NOT NULL DEFAULT 'CASH',
    default_due_days            SMALLINT NOT NULL DEFAULT 0 CHECK (default_due_days BETWEEN 0 AND 3650),
    auto_print_after_save       BOOLEAN NOT NULL DEFAULT FALSE,
    confirm_before_delete       BOOLEAN NOT NULL DEFAULT TRUE,
    block_negative_stock        BOOLEAN NOT NULL DEFAULT TRUE,
    default_item_columns        JSONB NOT NULL DEFAULT '["code","name","qty","unit","price","discount","tax","amount"]',
    item_column_order           JSONB NOT NULL DEFAULT '["code","name","qty","unit","price","discount","tax","amount"]',
    transaction_terms           TEXT NOT NULL DEFAULT '',
    updated_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS registered_devices (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    auth_uid            VARCHAR(128) NOT NULL,
    device_key          VARCHAR(128) NOT NULL,
    device_name         VARCHAR(120) NOT NULL DEFAULT '',
    platform            VARCHAR(16) NOT NULL CHECK (platform IN ('ANDROID','WINDOWS','WEB','OTHER')),
    last_seen_at        TIMESTAMPTZ,
    revoked_at          TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, device_key)
);

-- ---------------------------------------------------------------------------
-- 2. Tax master data and tax groups
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS tax_rates (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    code                VARCHAR(32) NOT NULL,
    name                VARCHAR(80) NOT NULL,
    rate_bps            INTEGER NOT NULL DEFAULT 0 CHECK (rate_bps BETWEEN 0 AND 10000),
    tax_type            VARCHAR(20) NOT NULL CHECK (tax_type IN ('VAT','EXEMPT','ZERO_RATED','WITHHOLDING','OTHER')),
    is_compound         BOOLEAN NOT NULL DEFAULT FALSE,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, code)
);

CREATE TABLE IF NOT EXISTS tax_groups (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    code                VARCHAR(32) NOT NULL,
    name                VARCHAR(100) NOT NULL,
    description         VARCHAR(240) NOT NULL DEFAULT '',
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (business_id, code)
);

CREATE TABLE IF NOT EXISTS tax_group_rates (
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    tax_group_id        UUID NOT NULL REFERENCES tax_groups(id) ON DELETE CASCADE,
    tax_rate_id         UUID NOT NULL REFERENCES tax_rates(id) ON DELETE RESTRICT,
    sequence_no         SMALLINT NOT NULL DEFAULT 1,
    PRIMARY KEY (tax_group_id, tax_rate_id),
    UNIQUE (tax_group_id, sequence_no)
);

CREATE TABLE IF NOT EXISTS product_tax_assignments (
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    product_id          UUID NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    tax_group_id        UUID NOT NULL REFERENCES tax_groups(id) ON DELETE RESTRICT,
    effective_from      DATE NOT NULL DEFAULT CURRENT_DATE,
    PRIMARY KEY (business_id, product_id, effective_from)
);

-- ---------------------------------------------------------------------------
-- 3. Catalog: categories, units, conversion, variants and images
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS product_categories (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    parent_id           UUID REFERENCES product_categories(id) ON DELETE SET NULL,
    code                VARCHAR(40) NOT NULL,
    name                VARCHAR(100) NOT NULL,
    description         VARCHAR(240) NOT NULL DEFAULT '',
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (business_id, code)
);

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS category_id UUID REFERENCES product_categories(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS hsn_code VARCHAR(40) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS mrp_minor BIGINT NOT NULL DEFAULT 0 CHECK (mrp_minor >= 0),
    ADD COLUMN IF NOT EXISTS image_storage_key TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS tax_group_id UUID REFERENCES tax_groups(id) ON DELETE SET NULL;

ALTER TABLE customers
    ADD COLUMN IF NOT EXISTS address VARCHAR(240) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS tin_number VARCHAR(60) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS tax_group_id UUID REFERENCES tax_groups(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS credit_days SMALLINT NOT NULL DEFAULT 0 CHECK (credit_days BETWEEN 0 AND 3650),
    ADD COLUMN IF NOT EXISTS opening_balance_minor BIGINT NOT NULL DEFAULT 0 CHECK (opening_balance_minor >= 0);

ALTER TABLE suppliers
    ADD COLUMN IF NOT EXISTS tin_number VARCHAR(60) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS tax_group_id UUID REFERENCES tax_groups(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS credit_days SMALLINT NOT NULL DEFAULT 0 CHECK (credit_days BETWEEN 0 AND 3650),
    ADD COLUMN IF NOT EXISTS opening_balance_minor BIGINT NOT NULL DEFAULT 0 CHECK (opening_balance_minor >= 0);

ALTER TABLE sales
    ADD COLUMN IF NOT EXISTS extra_charges_minor BIGINT NOT NULL DEFAULT 0 CHECK (extra_charges_minor >= 0),
    ADD COLUMN IF NOT EXISTS round_off_minor BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS due_date DATE,
    ADD COLUMN IF NOT EXISTS invoice_notes TEXT NOT NULL DEFAULT '';

ALTER TABLE purchases
    ADD COLUMN IF NOT EXISTS subtotal_minor BIGINT NOT NULL DEFAULT 0 CHECK (subtotal_minor >= 0),
    ADD COLUMN IF NOT EXISTS discount_minor BIGINT NOT NULL DEFAULT 0 CHECK (discount_minor >= 0),
    ADD COLUMN IF NOT EXISTS tax_minor BIGINT NOT NULL DEFAULT 0 CHECK (tax_minor >= 0),
    ADD COLUMN IF NOT EXISTS extra_charges_minor BIGINT NOT NULL DEFAULT 0 CHECK (extra_charges_minor >= 0),
    ADD COLUMN IF NOT EXISTS round_off_minor BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS due_date DATE;

CREATE TABLE IF NOT EXISTS units (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    code                VARCHAR(24) NOT NULL,
    name                VARCHAR(60) NOT NULL,
    symbol              VARCHAR(16) NOT NULL,
    quantity_scale      SMALLINT NOT NULL DEFAULT 0 CHECK (quantity_scale BETWEEN 0 AND 4),
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (business_id, code)
);

CREATE TABLE IF NOT EXISTS product_unit_conversions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    product_id          UUID NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    from_unit_id        UUID NOT NULL REFERENCES units(id) ON DELETE RESTRICT,
    to_unit_id          UUID NOT NULL REFERENCES units(id) ON DELETE RESTRICT,
    factor_numerator    BIGINT NOT NULL CHECK (factor_numerator > 0),
    factor_denominator  BIGINT NOT NULL DEFAULT 1 CHECK (factor_denominator > 0),
    is_purchase_default BOOLEAN NOT NULL DEFAULT FALSE,
    is_sale_default     BOOLEAN NOT NULL DEFAULT FALSE,
    UNIQUE (business_id, product_id, from_unit_id, to_unit_id),
    CHECK (from_unit_id <> to_unit_id)
);

CREATE TABLE IF NOT EXISTS product_variants (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    product_id          UUID NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    variant_code        VARCHAR(64) NOT NULL,
    name                VARCHAR(100) NOT NULL,
    size                VARCHAR(40) NOT NULL DEFAULT '',
    color               VARCHAR(40) NOT NULL DEFAULT '',
    barcode             VARCHAR(64) NOT NULL DEFAULT '',
    sku                 VARCHAR(64) NOT NULL DEFAULT '',
    price_delta_minor   BIGINT NOT NULL DEFAULT 0,
    stock_qty_scaled    BIGINT NOT NULL DEFAULT 0,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (business_id, variant_code)
);

CREATE TABLE IF NOT EXISTS product_images (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    product_id          UUID NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    storage_key         TEXT NOT NULL,
    mime_type           VARCHAR(80) NOT NULL DEFAULT 'image/jpeg',
    sort_order          SMALLINT NOT NULL DEFAULT 0,
    is_primary          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ---------------------------------------------------------------------------
-- 4. Parties and opening balances
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS party_groups (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    party_type          VARCHAR(16) NOT NULL CHECK (party_type IN ('CUSTOMER','SUPPLIER','BOTH')),
    code                VARCHAR(32) NOT NULL,
    name                VARCHAR(100) NOT NULL,
    credit_days         SMALLINT NOT NULL DEFAULT 0 CHECK (credit_days BETWEEN 0 AND 3650),
    default_credit_limit_minor BIGINT NOT NULL DEFAULT 0 CHECK (default_credit_limit_minor >= 0),
    UNIQUE (business_id, party_type, code)
);

CREATE TABLE IF NOT EXISTS party_group_members (
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    party_group_id      UUID NOT NULL REFERENCES party_groups(id) ON DELETE CASCADE,
    party_type          VARCHAR(16) NOT NULL CHECK (party_type IN ('CUSTOMER','SUPPLIER')),
    party_id            UUID NOT NULL,
    added_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (party_group_id, party_type, party_id)
);

CREATE TABLE IF NOT EXISTS party_opening_balances (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    party_type          VARCHAR(16) NOT NULL CHECK (party_type IN ('CUSTOMER','SUPPLIER')),
    party_id            UUID NOT NULL,
    balance_direction   VARCHAR(8) NOT NULL CHECK (balance_direction IN ('DR','CR')),
    amount_minor        BIGINT NOT NULL CHECK (amount_minor >= 0),
    effective_date      DATE NOT NULL,
    reference_note      VARCHAR(160) NOT NULL DEFAULT '',
    created_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ---------------------------------------------------------------------------
-- 5. Document numbering, print layouts and line snapshots
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS document_sequences (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id           UUID REFERENCES branches(id) ON DELETE CASCADE,
    financial_year_id   UUID,
    document_type       VARCHAR(32) NOT NULL,
    prefix              VARCHAR(24) NOT NULL DEFAULT '',
    next_number         BIGINT NOT NULL DEFAULT 1 CHECK (next_number > 0),
    padding             SMALLINT NOT NULL DEFAULT 5 CHECK (padding BETWEEN 1 AND 12),
    reset_rule          VARCHAR(16) NOT NULL DEFAULT 'NEVER' CHECK (reset_rule IN ('NEVER','YEARLY','MONTHLY')),
    UNIQUE NULLS NOT DISTINCT (business_id, branch_id, financial_year_id, document_type)
);

CREATE TABLE IF NOT EXISTS print_profiles (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    name                VARCHAR(80) NOT NULL,
    paper_type          VARCHAR(16) NOT NULL CHECK (paper_type IN ('A4','A5','THERMAL_58','THERMAL_80')),
    theme               VARCHAR(24) NOT NULL DEFAULT 'PROFESSIONAL',
    language_mode       VARCHAR(16) NOT NULL DEFAULT 'BILINGUAL' CHECK (language_mode IN ('ENGLISH','SWAHILI','BILINGUAL')),
    logo_storage_key    TEXT NOT NULL DEFAULT '',
    header_text         VARCHAR(500) NOT NULL DEFAULT '',
    footer_text         VARCHAR(500) NOT NULL DEFAULT '',
    show_barcode        BOOLEAN NOT NULL DEFAULT FALSE,
    show_qr             BOOLEAN NOT NULL DEFAULT TRUE,
    copies              SMALLINT NOT NULL DEFAULT 1 CHECK (copies BETWEEN 1 AND 10),
    is_default          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS item_table_preferences (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    user_auth_uid       VARCHAR(128) NOT NULL,
    screen_code         VARCHAR(32) NOT NULL,
    visible_columns     JSONB NOT NULL,
    column_order        JSONB NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, user_auth_uid, screen_code)
);

CREATE TABLE IF NOT EXISTS sales_lines (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    sale_id                 UUID NOT NULL REFERENCES sales(id) ON DELETE RESTRICT,
    product_id              UUID REFERENCES products(id) ON DELETE SET NULL,
    product_name_snapshot   VARCHAR(160) NOT NULL,
    sku_snapshot            VARCHAR(64) NOT NULL DEFAULT '',
    hsn_snapshot            VARCHAR(40) NOT NULL DEFAULT '',
    barcode_snapshot        VARCHAR(64) NOT NULL DEFAULT '',
    unit_snapshot           VARCHAR(32) NOT NULL,
    quantity_scaled         BIGINT NOT NULL CHECK (quantity_scaled > 0),
    quantity_scale          SMALLINT NOT NULL DEFAULT 0 CHECK (quantity_scale BETWEEN 0 AND 4),
    conversion_num          BIGINT NOT NULL DEFAULT 1 CHECK (conversion_num > 0),
    conversion_den          BIGINT NOT NULL DEFAULT 1 CHECK (conversion_den > 0),
    unit_price_minor        BIGINT NOT NULL CHECK (unit_price_minor >= 0),
    unit_cost_minor         BIGINT NOT NULL DEFAULT 0 CHECK (unit_cost_minor >= 0),
    discount_minor          BIGINT NOT NULL DEFAULT 0 CHECK (discount_minor >= 0),
    tax_rate_bps            INTEGER NOT NULL DEFAULT 0 CHECK (tax_rate_bps BETWEEN 0 AND 10000),
    tax_method              VARCHAR(16) NOT NULL DEFAULT 'PERCENTAGE' CHECK (tax_method IN ('PERCENTAGE','FIXED_AMOUNT','EXEMPT','ZERO_RATED')),
    fixed_tax_minor_per_unit BIGINT NOT NULL DEFAULT 0 CHECK (fixed_tax_minor_per_unit >= 0),
    tax_minor               BIGINT NOT NULL DEFAULT 0 CHECK (tax_minor >= 0),
    line_total_minor        BIGINT NOT NULL CHECK (line_total_minor >= 0),
    batch_number            VARCHAR(64) NOT NULL DEFAULT '',
    serial_numbers          JSONB NOT NULL DEFAULT '[]',
    expiry_date             DATE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS purchase_lines (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id             UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    purchase_id             UUID NOT NULL REFERENCES purchases(id) ON DELETE RESTRICT,
    product_id              UUID REFERENCES products(id) ON DELETE SET NULL,
    product_name_snapshot   VARCHAR(160) NOT NULL,
    sku_snapshot            VARCHAR(64) NOT NULL DEFAULT '',
    unit_snapshot           VARCHAR(32) NOT NULL,
    quantity_scaled         BIGINT NOT NULL CHECK (quantity_scaled > 0),
    quantity_scale          SMALLINT NOT NULL DEFAULT 0 CHECK (quantity_scale BETWEEN 0 AND 4),
    conversion_num          BIGINT NOT NULL DEFAULT 1 CHECK (conversion_num > 0),
    conversion_den          BIGINT NOT NULL DEFAULT 1 CHECK (conversion_den > 0),
    unit_cost_minor         BIGINT NOT NULL CHECK (unit_cost_minor >= 0),
    discount_minor          BIGINT NOT NULL DEFAULT 0 CHECK (discount_minor >= 0),
    tax_rate_bps            INTEGER NOT NULL DEFAULT 0 CHECK (tax_rate_bps BETWEEN 0 AND 10000),
    tax_method              VARCHAR(16) NOT NULL DEFAULT 'PERCENTAGE' CHECK (tax_method IN ('PERCENTAGE','FIXED_AMOUNT','EXEMPT','ZERO_RATED')),
    fixed_tax_minor_per_unit BIGINT NOT NULL DEFAULT 0 CHECK (fixed_tax_minor_per_unit >= 0),
    tax_minor               BIGINT NOT NULL DEFAULT 0 CHECK (tax_minor >= 0),
    line_total_minor        BIGINT NOT NULL CHECK (line_total_minor >= 0),
    batch_number            VARCHAR(64) NOT NULL DEFAULT '',
    expiry_date             DATE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS sale_documents (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id           UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    document_type       VARCHAR(24) NOT NULL CHECK (document_type IN ('QUOTATION','SALES_ORDER','TAX_INVOICE','PROFORMA','DELIVERY_CHALLAN')),
    document_number     VARCHAR(64) NOT NULL,
    customer_id         UUID REFERENCES customers(id) ON DELETE SET NULL,
    source_sale_id      UUID REFERENCES sales(id) ON DELETE SET NULL,
    status              VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
    issue_date          DATE NOT NULL DEFAULT CURRENT_DATE,
    due_date            DATE,
    subtotal_minor      BIGINT NOT NULL DEFAULT 0,
    discount_minor      BIGINT NOT NULL DEFAULT 0,
    tax_minor           BIGINT NOT NULL DEFAULT 0,
    extra_charges_minor BIGINT NOT NULL DEFAULT 0,
    round_off_minor     BIGINT NOT NULL DEFAULT 0,
    total_minor         BIGINT NOT NULL DEFAULT 0,
    notes               TEXT NOT NULL DEFAULT '',
    created_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, document_type, document_number)
);

CREATE TABLE IF NOT EXISTS sale_document_lines (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    sale_document_id    UUID NOT NULL REFERENCES sale_documents(id) ON DELETE CASCADE,
    product_id          UUID REFERENCES products(id) ON DELETE SET NULL,
    product_name_snapshot VARCHAR(160) NOT NULL,
    sku_snapshot        VARCHAR(64) NOT NULL DEFAULT '',
    unit_snapshot       VARCHAR(32) NOT NULL,
    quantity_scaled     BIGINT NOT NULL CHECK (quantity_scaled > 0),
    quantity_scale      SMALLINT NOT NULL DEFAULT 0 CHECK (quantity_scale BETWEEN 0 AND 4),
    unit_price_minor    BIGINT NOT NULL CHECK (unit_price_minor >= 0),
    discount_minor      BIGINT NOT NULL DEFAULT 0 CHECK (discount_minor >= 0),
    tax_rate_bps        INTEGER NOT NULL DEFAULT 0 CHECK (tax_rate_bps BETWEEN 0 AND 10000),
    tax_method          VARCHAR(16) NOT NULL DEFAULT 'PERCENTAGE',
    fixed_tax_minor_per_unit BIGINT NOT NULL DEFAULT 0 CHECK (fixed_tax_minor_per_unit >= 0),
    tax_minor           BIGINT NOT NULL DEFAULT 0 CHECK (tax_minor >= 0),
    line_total_minor    BIGINT NOT NULL CHECK (line_total_minor >= 0)
);

CREATE TABLE IF NOT EXISTS purchase_documents (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id           UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    document_type       VARCHAR(24) NOT NULL CHECK (document_type IN ('PURCHASE_ORDER','GOODS_RECEIVED','PURCHASE_INVOICE','PURCHASE_RETURN')),
    document_number     VARCHAR(64) NOT NULL,
    supplier_id         UUID REFERENCES suppliers(id) ON DELETE SET NULL,
    source_purchase_id  UUID REFERENCES purchases(id) ON DELETE SET NULL,
    status              VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
    issue_date          DATE NOT NULL DEFAULT CURRENT_DATE,
    due_date            DATE,
    subtotal_minor      BIGINT NOT NULL DEFAULT 0,
    discount_minor      BIGINT NOT NULL DEFAULT 0,
    tax_minor           BIGINT NOT NULL DEFAULT 0,
    extra_charges_minor BIGINT NOT NULL DEFAULT 0,
    round_off_minor     BIGINT NOT NULL DEFAULT 0,
    total_minor         BIGINT NOT NULL DEFAULT 0,
    notes               TEXT NOT NULL DEFAULT '',
    created_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, document_type, document_number)
);

CREATE TABLE IF NOT EXISTS purchase_document_lines (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    purchase_document_id UUID NOT NULL REFERENCES purchase_documents(id) ON DELETE CASCADE,
    product_id          UUID REFERENCES products(id) ON DELETE SET NULL,
    product_name_snapshot VARCHAR(160) NOT NULL,
    sku_snapshot        VARCHAR(64) NOT NULL DEFAULT '',
    unit_snapshot       VARCHAR(32) NOT NULL,
    quantity_scaled     BIGINT NOT NULL CHECK (quantity_scaled > 0),
    quantity_scale      SMALLINT NOT NULL DEFAULT 0 CHECK (quantity_scale BETWEEN 0 AND 4),
    unit_cost_minor     BIGINT NOT NULL CHECK (unit_cost_minor >= 0),
    discount_minor      BIGINT NOT NULL DEFAULT 0 CHECK (discount_minor >= 0),
    tax_rate_bps        INTEGER NOT NULL DEFAULT 0 CHECK (tax_rate_bps BETWEEN 0 AND 10000),
    tax_method          VARCHAR(16) NOT NULL DEFAULT 'PERCENTAGE',
    fixed_tax_minor_per_unit BIGINT NOT NULL DEFAULT 0 CHECK (fixed_tax_minor_per_unit >= 0),
    tax_minor           BIGINT NOT NULL DEFAULT 0 CHECK (tax_minor >= 0),
    line_total_minor    BIGINT NOT NULL CHECK (line_total_minor >= 0),
    batch_number        VARCHAR(64) NOT NULL DEFAULT '',
    expiry_date         DATE
);

-- ---------------------------------------------------------------------------
-- 6. Inventory control and warehouse operations
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS stock_adjustments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id           UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    warehouse_id        UUID NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,
    adjustment_number   VARCHAR(64) NOT NULL,
    reason_code         VARCHAR(32) NOT NULL,
    status              VARCHAR(16) NOT NULL DEFAULT 'POSTED' CHECK (status IN ('DRAFT','POSTED','VOIDED')),
    notes               VARCHAR(300) NOT NULL DEFAULT '',
    created_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, adjustment_number)
);

CREATE TABLE IF NOT EXISTS stock_adjustment_lines (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    adjustment_id       UUID NOT NULL REFERENCES stock_adjustments(id) ON DELETE CASCADE,
    product_id          UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    quantity_delta_scaled BIGINT NOT NULL CHECK (quantity_delta_scaled <> 0),
    quantity_scale      SMALLINT NOT NULL DEFAULT 0 CHECK (quantity_scale BETWEEN 0 AND 4),
    unit_cost_minor     BIGINT NOT NULL DEFAULT 0 CHECK (unit_cost_minor >= 0),
    notes               VARCHAR(200) NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS stock_transfers (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    transfer_number     VARCHAR(64) NOT NULL,
    from_branch_id      UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    from_warehouse_id   UUID NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,
    to_branch_id        UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    to_warehouse_id     UUID NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,
    status              VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','APPROVED','DISPATCHED','IN_TRANSIT','RECEIVED','CANCELLED','DISPUTED')),
    dispatched_at       TIMESTAMPTZ,
    received_at         TIMESTAMPTZ,
    created_by_uid      VARCHAR(128) NOT NULL,
    received_by_uid     VARCHAR(128) NOT NULL DEFAULT '',
    notes               VARCHAR(300) NOT NULL DEFAULT '',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, transfer_number),
    CHECK (from_warehouse_id <> to_warehouse_id)
);

CREATE TABLE IF NOT EXISTS stock_transfer_lines (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    transfer_id         UUID NOT NULL REFERENCES stock_transfers(id) ON DELETE CASCADE,
    product_id          UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    quantity_sent_scaled BIGINT NOT NULL CHECK (quantity_sent_scaled > 0),
    quantity_received_scaled BIGINT CHECK (quantity_received_scaled >= 0),
    quantity_scale      SMALLINT NOT NULL DEFAULT 0 CHECK (quantity_scale BETWEEN 0 AND 4),
    discrepancy_note    VARCHAR(240) NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS stock_counts (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id           UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    warehouse_id        UUID NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,
    count_number        VARCHAR(64) NOT NULL,
    status              VARCHAR(16) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','COUNTED','POSTED','CANCELLED')),
    started_by_uid      VARCHAR(128) NOT NULL,
    posted_by_uid       VARCHAR(128) NOT NULL DEFAULT '',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, count_number)
);

CREATE TABLE IF NOT EXISTS stock_count_lines (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    stock_count_id      UUID NOT NULL REFERENCES stock_counts(id) ON DELETE CASCADE,
    product_id          UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    expected_qty_scaled BIGINT NOT NULL,
    counted_qty_scaled  BIGINT,
    quantity_scale      SMALLINT NOT NULL DEFAULT 0 CHECK (quantity_scale BETWEEN 0 AND 4),
    counted_by_uid      VARCHAR(128) NOT NULL DEFAULT '',
    notes               VARCHAR(200) NOT NULL DEFAULT ''
);

-- ---------------------------------------------------------------------------
-- 7. Cash, bank, mobile money, cheques and loans
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS bank_accounts (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    account_type        VARCHAR(20) NOT NULL CHECK (account_type IN ('CASH','BANK','MPESA','AIRTEL_MONEY','MIXX_BY_YAS','HALOPESA','AZAMPESA','OTHER')),
    account_name        VARCHAR(100) NOT NULL,
    provider_name       VARCHAR(100) NOT NULL DEFAULT '',
    account_number_masked VARCHAR(80) NOT NULL DEFAULT '',
    currency            VARCHAR(10) NOT NULL DEFAULT 'TZS',
    opening_balance_minor BIGINT NOT NULL DEFAULT 0,
    current_balance_minor BIGINT NOT NULL DEFAULT 0,
    ledger_account_id   UUID REFERENCES ledger_accounts(id) ON DELETE SET NULL,
    is_default          BOOLEAN NOT NULL DEFAULT FALSE,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS account_transfers (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    transfer_number     VARCHAR(64) NOT NULL,
    from_account_id     UUID NOT NULL REFERENCES bank_accounts(id) ON DELETE RESTRICT,
    to_account_id       UUID NOT NULL REFERENCES bank_accounts(id) ON DELETE RESTRICT,
    amount_minor        BIGINT NOT NULL CHECK (amount_minor > 0),
    fee_minor           BIGINT NOT NULL DEFAULT 0 CHECK (fee_minor >= 0),
    reference_no        VARCHAR(100) NOT NULL DEFAULT '',
    status              VARCHAR(16) NOT NULL DEFAULT 'POSTED' CHECK (status IN ('PENDING','POSTED','REVERSED')),
    created_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, transfer_number),
    CHECK (from_account_id <> to_account_id)
);

CREATE TABLE IF NOT EXISTS bank_statement_lines (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    bank_account_id     UUID NOT NULL REFERENCES bank_accounts(id) ON DELETE CASCADE,
    external_reference  VARCHAR(128) NOT NULL DEFAULT '',
    transaction_date   DATE NOT NULL,
    description         VARCHAR(300) NOT NULL DEFAULT '',
    debit_minor         BIGINT NOT NULL DEFAULT 0 CHECK (debit_minor >= 0),
    credit_minor        BIGINT NOT NULL DEFAULT 0 CHECK (credit_minor >= 0),
    balance_minor       BIGINT,
    matched_payment_id  UUID REFERENCES payments(id) ON DELETE SET NULL,
    reconciliation_id   UUID,
    import_hash         CHAR(64) NOT NULL,
    UNIQUE (business_id, bank_account_id, import_hash),
    CHECK ((debit_minor = 0) <> (credit_minor = 0))
);

CREATE TABLE IF NOT EXISTS bank_reconciliations (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    bank_account_id     UUID NOT NULL REFERENCES bank_accounts(id) ON DELETE RESTRICT,
    statement_from      DATE NOT NULL,
    statement_to        DATE NOT NULL,
    statement_closing_minor BIGINT NOT NULL,
    book_closing_minor  BIGINT NOT NULL,
    difference_minor    BIGINT NOT NULL,
    status              VARCHAR(16) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','RECONCILED','REOPENED')),
    reconciled_by_uid   VARCHAR(128) NOT NULL DEFAULT '',
    reconciled_at       TIMESTAMPTZ,
    CHECK (statement_to >= statement_from)
);

CREATE TABLE IF NOT EXISTS cheques (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    cheque_number       VARCHAR(80) NOT NULL,
    direction           VARCHAR(12) NOT NULL CHECK (direction IN ('RECEIVED','ISSUED')),
    party_type          VARCHAR(16) NOT NULL CHECK (party_type IN ('CUSTOMER','SUPPLIER','OTHER')),
    party_id            UUID,
    bank_account_id     UUID REFERENCES bank_accounts(id) ON DELETE SET NULL,
    bank_name           VARCHAR(100) NOT NULL DEFAULT '',
    amount_minor        BIGINT NOT NULL CHECK (amount_minor > 0),
    due_date            DATE NOT NULL,
    status              VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','CLEARED','BOUNCED','CANCELLED')),
    reference_note      VARCHAR(200) NOT NULL DEFAULT '',
    created_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, direction, cheque_number)
);

CREATE TABLE IF NOT EXISTS loan_accounts (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    lender_name         VARCHAR(120) NOT NULL,
    account_name        VARCHAR(100) NOT NULL,
    principal_minor     BIGINT NOT NULL CHECK (principal_minor > 0),
    outstanding_minor   BIGINT NOT NULL CHECK (outstanding_minor >= 0),
    interest_rate_bps   INTEGER NOT NULL DEFAULT 0 CHECK (interest_rate_bps BETWEEN 0 AND 10000),
    start_date          DATE NOT NULL,
    maturity_date       DATE,
    status              VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','CLOSED','DEFAULTED')),
    created_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS loan_repayments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    loan_account_id     UUID NOT NULL REFERENCES loan_accounts(id) ON DELETE RESTRICT,
    due_date            DATE NOT NULL,
    paid_date           DATE,
    principal_minor     BIGINT NOT NULL DEFAULT 0 CHECK (principal_minor >= 0),
    interest_minor      BIGINT NOT NULL DEFAULT 0 CHECK (interest_minor >= 0),
    fee_minor           BIGINT NOT NULL DEFAULT 0 CHECK (fee_minor >= 0),
    status              VARCHAR(16) NOT NULL DEFAULT 'SCHEDULED' CHECK (status IN ('SCHEDULED','PAID','LATE','WAIVED')),
    payment_id          UUID REFERENCES payments(id) ON DELETE SET NULL
);

-- ---------------------------------------------------------------------------
-- 8. Expense workflow and attachments
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS expense_categories (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    code                VARCHAR(32) NOT NULL,
    name                VARCHAR(100) NOT NULL,
    ledger_account_id   UUID REFERENCES ledger_accounts(id) ON DELETE SET NULL,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (business_id, code)
);

CREATE TABLE IF NOT EXISTS recurring_expense_rules (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    category_id         UUID REFERENCES expense_categories(id) ON DELETE SET NULL,
    title               VARCHAR(140) NOT NULL,
    amount_minor        BIGINT NOT NULL CHECK (amount_minor >= 0),
    frequency           VARCHAR(16) NOT NULL CHECK (frequency IN ('WEEKLY','MONTHLY','QUARTERLY','YEARLY')),
    next_due_date       DATE NOT NULL,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_by_uid      VARCHAR(128) NOT NULL
);

CREATE TABLE IF NOT EXISTS expense_attachments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    expense_id          UUID NOT NULL REFERENCES expenses(id) ON DELETE CASCADE,
    storage_key         TEXT NOT NULL,
    file_name           VARCHAR(180) NOT NULL,
    mime_type           VARCHAR(100) NOT NULL,
    file_size_bytes     BIGINT NOT NULL CHECK (file_size_bytes >= 0),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS expense_approvals (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    expense_id          UUID NOT NULL REFERENCES expenses(id) ON DELETE CASCADE,
    requested_by_uid    VARCHAR(128) NOT NULL,
    approver_uid        VARCHAR(128) NOT NULL DEFAULT '',
    status              VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    decision_note       VARCHAR(300) NOT NULL DEFAULT '',
    requested_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    decided_at          TIMESTAMPTZ
);

-- ---------------------------------------------------------------------------
-- 9. Storefront, import utilities, recycle bin and fiscal year close
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS store_settings (
    business_id         UUID PRIMARY KEY REFERENCES businesses(id) ON DELETE CASCADE,
    public_slug         VARCHAR(80) NOT NULL UNIQUE,
    is_published        BOOLEAN NOT NULL DEFAULT FALSE,
    business_hours      JSONB NOT NULL DEFAULT '{}',
    delivery_areas      JSONB NOT NULL DEFAULT '[]',
    delivery_fee_minor  BIGINT NOT NULL DEFAULT 0 CHECK (delivery_fee_minor >= 0),
    payment_options     JSONB NOT NULL DEFAULT '["CASH_ON_DELIVERY","MOBILE_MONEY","BANK_TRANSFER"]',
    whatsapp_number     VARCHAR(40) NOT NULL DEFAULT '',
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS store_catalogue_items (
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    product_id          UUID NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    is_published        BOOLEAN NOT NULL DEFAULT TRUE,
    public_description  TEXT NOT NULL DEFAULT '',
    display_order       INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (business_id, product_id)
);

CREATE TABLE IF NOT EXISTS store_orders (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id           UUID REFERENCES branches(id) ON DELETE SET NULL,
    order_number        VARCHAR(64) NOT NULL,
    customer_name       VARCHAR(120) NOT NULL,
    customer_phone      VARCHAR(40) NOT NULL,
    delivery_address    TEXT NOT NULL DEFAULT '',
    fulfilment_type     VARCHAR(16) NOT NULL CHECK (fulfilment_type IN ('PICKUP','DELIVERY')),
    status              VARCHAR(20) NOT NULL DEFAULT 'NEW' CHECK (status IN ('NEW','CONFIRMED','PACKED','DISPATCHED','DELIVERED','CONVERTED','CANCELLED')),
    subtotal_minor      BIGINT NOT NULL DEFAULT 0,
    delivery_fee_minor  BIGINT NOT NULL DEFAULT 0,
    total_minor         BIGINT NOT NULL DEFAULT 0,
    payment_status      VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
    converted_sale_id   UUID REFERENCES sales(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, order_number)
);

CREATE TABLE IF NOT EXISTS store_order_lines (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    store_order_id      UUID NOT NULL REFERENCES store_orders(id) ON DELETE CASCADE,
    product_id          UUID REFERENCES products(id) ON DELETE SET NULL,
    product_name        VARCHAR(160) NOT NULL,
    sku                 VARCHAR(64) NOT NULL DEFAULT '',
    quantity_scaled     BIGINT NOT NULL CHECK (quantity_scaled > 0),
    unit_price_minor    BIGINT NOT NULL CHECK (unit_price_minor >= 0),
    line_total_minor    BIGINT NOT NULL CHECK (line_total_minor >= 0)
);

CREATE TABLE IF NOT EXISTS store_order_events (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    store_order_id      UUID NOT NULL REFERENCES store_orders(id) ON DELETE CASCADE,
    old_status          VARCHAR(20) NOT NULL DEFAULT '',
    new_status          VARCHAR(20) NOT NULL,
    actor_uid           VARCHAR(128) NOT NULL DEFAULT '',
    note                VARCHAR(240) NOT NULL DEFAULT '',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS import_batches (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    import_type         VARCHAR(24) NOT NULL CHECK (import_type IN ('ITEMS','CUSTOMERS','SUPPLIERS','STOCK')),
    source_file_name    VARCHAR(180) NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'PREVIEW' CHECK (status IN ('PREVIEW','VALIDATED','COMMITTED','FAILED','CANCELLED')),
    total_rows          INTEGER NOT NULL DEFAULT 0,
    valid_rows          INTEGER NOT NULL DEFAULT 0,
    invalid_rows        INTEGER NOT NULL DEFAULT 0,
    mapping_json        JSONB NOT NULL DEFAULT '{}',
    created_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS import_rows (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    import_batch_id     UUID NOT NULL REFERENCES import_batches(id) ON DELETE CASCADE,
    row_number          INTEGER NOT NULL,
    raw_data            JSONB NOT NULL,
    normalized_data     JSONB NOT NULL DEFAULT '{}',
    validation_errors   JSONB NOT NULL DEFAULT '[]',
    status              VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','VALID','INVALID','IMPORTED','SKIPPED')),
    UNIQUE (import_batch_id, row_number)
);

CREATE TABLE IF NOT EXISTS bulk_update_jobs (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    update_type         VARCHAR(24) NOT NULL,
    filter_json         JSONB NOT NULL,
    changes_json        JSONB NOT NULL,
    preview_json        JSONB NOT NULL DEFAULT '{}',
    status              VARCHAR(16) NOT NULL DEFAULT 'PREVIEW' CHECK (status IN ('PREVIEW','APPLIED','CANCELLED')),
    created_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    applied_at          TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS barcode_label_jobs (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    label_type          VARCHAR(12) NOT NULL CHECK (label_type IN ('CODE128','EAN13')),
    label_size          VARCHAR(24) NOT NULL,
    product_ids         JSONB NOT NULL,
    copies_per_item     SMALLINT NOT NULL DEFAULT 1 CHECK (copies_per_item BETWEEN 1 AND 500),
    status              VARCHAR(16) NOT NULL DEFAULT 'QUEUED',
    created_by_uid      VARCHAR(128) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS recycle_bin_entries (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    entity_type         VARCHAR(32) NOT NULL,
    entity_id           VARCHAR(128) NOT NULL,
    snapshot_json       JSONB NOT NULL,
    deleted_by_uid      VARCHAR(128) NOT NULL,
    deleted_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    purge_after         TIMESTAMPTZ NOT NULL,
    restored_at         TIMESTAMPTZ,
    restored_by_uid     VARCHAR(128) NOT NULL DEFAULT '',
    UNIQUE (business_id, entity_type, entity_id, deleted_at)
);

CREATE TABLE IF NOT EXISTS financial_years (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    label               VARCHAR(32) NOT NULL,
    start_date          DATE NOT NULL,
    end_date            DATE NOT NULL,
    status              VARCHAR(16) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','CLOSING','CLOSED','LOCKED')),
    closed_by_uid       VARCHAR(128) NOT NULL DEFAULT '',
    closed_at           TIMESTAMPTZ,
    UNIQUE (business_id, label),
    CHECK (end_date >= start_date)
);

CREATE TABLE IF NOT EXISTS year_closings (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    financial_year_id   UUID NOT NULL REFERENCES financial_years(id) ON DELETE RESTRICT,
    next_year_id        UUID REFERENCES financial_years(id) ON DELETE RESTRICT,
    closing_journal_id  UUID REFERENCES journal_entries(id) ON DELETE RESTRICT,
    opening_journal_id  UUID REFERENCES journal_entries(id) ON DELETE RESTRICT,
    stock_snapshot_json JSONB NOT NULL DEFAULT '{}',
    balance_snapshot_json JSONB NOT NULL DEFAULT '{}',
    status              VARCHAR(16) NOT NULL DEFAULT 'PREVIEW' CHECK (status IN ('PREVIEW','POSTED','ROLLED_BACK')),
    approved_by_uid     VARCHAR(128) NOT NULL DEFAULT '',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS scheduled_reports (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    report_type         VARCHAR(48) NOT NULL,
    frequency           VARCHAR(16) NOT NULL CHECK (frequency IN ('DAILY','WEEKLY','MONTHLY')),
    format              VARCHAR(8) NOT NULL CHECK (format IN ('PDF','XLSX','CSV')),
    filters_json        JSONB NOT NULL DEFAULT '{}',
    delivery_channels   JSONB NOT NULL DEFAULT '[]',
    recipient_refs      JSONB NOT NULL DEFAULT '[]',
    next_run_at         TIMESTAMPTZ NOT NULL,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_by_uid      VARCHAR(128) NOT NULL
);

CREATE TABLE IF NOT EXISTS report_delivery_attempts (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    scheduled_report_id UUID NOT NULL REFERENCES scheduled_reports(id) ON DELETE CASCADE,
    channel             VARCHAR(16) NOT NULL CHECK (channel IN ('EMAIL','WHATSAPP')),
    status              VARCHAR(16) NOT NULL CHECK (status IN ('QUEUED','SENT','FAILED','UNCONFIGURED')),
    provider_reference  VARCHAR(160) NOT NULL DEFAULT '',
    error_summary       VARCHAR(300) NOT NULL DEFAULT '',
    attempted_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS sync_conflicts (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id         UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    device_id           UUID REFERENCES registered_devices(id) ON DELETE SET NULL,
    event_id            UUID NOT NULL,
    aggregate_type      VARCHAR(40) NOT NULL,
    aggregate_id        VARCHAR(128) NOT NULL,
    local_version       BIGINT NOT NULL,
    server_version      BIGINT NOT NULL,
    conflict_payload    JSONB NOT NULL,
    resolution          VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (resolution IN ('PENDING','KEEP_LOCAL','KEEP_SERVER','MERGED','REJECTED')),
    resolved_by_uid     VARCHAR(128) NOT NULL DEFAULT '',
    resolved_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, event_id)
);

-- Resolve references whose target tables are introduced later in this additive migration.
ALTER TABLE payments
    ADD COLUMN IF NOT EXISTS account_id UUID REFERENCES bank_accounts(id) ON DELETE SET NULL;

ALTER TABLE document_sequences
    ADD CONSTRAINT fk_document_sequences_financial_year
    FOREIGN KEY (financial_year_id) REFERENCES financial_years(id) ON DELETE SET NULL;

ALTER TABLE bank_statement_lines
    ADD CONSTRAINT fk_bank_statement_reconciliation
    FOREIGN KEY (reconciliation_id) REFERENCES bank_reconciliations(id) ON DELETE SET NULL;

-- ---------------------------------------------------------------------------
-- 10. Query indexes and tenant isolation
-- ---------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_product_categories_parent ON product_categories (business_id, parent_id, name);
CREATE INDEX IF NOT EXISTS idx_party_groups_type ON party_groups (business_id, party_type, name);
CREATE INDEX IF NOT EXISTS idx_product_variants_product ON product_variants (business_id, product_id, is_active);
CREATE INDEX IF NOT EXISTS idx_sales_lines_sale ON sales_lines (business_id, sale_id);
CREATE INDEX IF NOT EXISTS idx_purchase_lines_purchase ON purchase_lines (business_id, purchase_id);
CREATE INDEX IF NOT EXISTS idx_sale_documents_date ON sale_documents (business_id, issue_date DESC, document_type);
CREATE INDEX IF NOT EXISTS idx_purchase_documents_date ON purchase_documents (business_id, issue_date DESC, document_type);
CREATE INDEX IF NOT EXISTS idx_store_orders_status ON store_orders (business_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_recycle_bin_purge ON recycle_bin_entries (business_id, purge_after) WHERE restored_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_import_rows_batch ON import_rows (business_id, import_batch_id, row_number);
CREATE INDEX IF NOT EXISTS idx_bank_statement_unmatched ON bank_statement_lines (business_id, bank_account_id, transaction_date) WHERE reconciliation_id IS NULL;
CREATE INDEX IF NOT EXISTS idx_sync_conflicts_pending ON sync_conflicts (business_id, created_at DESC) WHERE resolution = 'PENDING';
CREATE INDEX IF NOT EXISTS idx_cheques_due ON cheques (business_id, due_date) WHERE status = 'PENDING';
CREATE INDEX IF NOT EXISTS idx_loan_repayments_due ON loan_repayments (business_id, due_date) WHERE status IN ('SCHEDULED','LATE');

DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'registered_devices','tax_rates','tax_groups','tax_group_rates','product_tax_assignments',
        'product_categories','units','product_unit_conversions','product_variants','product_images',
        'party_groups','party_group_members','party_opening_balances','document_sequences',
        'print_profiles','item_table_preferences','sales_lines','purchase_lines','sale_documents','sale_document_lines',
        'purchase_documents','purchase_document_lines','stock_adjustments','stock_adjustment_lines','stock_transfers',
        'stock_transfer_lines','stock_counts','stock_count_lines','bank_accounts','account_transfers',
        'bank_statement_lines','bank_reconciliations','cheques','loan_accounts','loan_repayments',
        'expense_categories','recurring_expense_rules','expense_attachments','expense_approvals',
        'store_settings','store_catalogue_items','store_orders','store_order_lines','store_order_events',
        'import_batches','import_rows','bulk_update_jobs','barcode_label_jobs','recycle_bin_entries',
        'financial_years','year_closings','scheduled_reports','report_delivery_attempts','sync_conflicts'
    ]
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY;', tbl);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY;', tbl);
        EXECUTE format(
            'CREATE POLICY tenant_isolation_%I ON %I USING (business_id = NULLIF(current_setting(''app.current_business_id'', true), '''')::uuid) WITH CHECK (business_id = NULLIF(current_setting(''app.current_business_id'', true), '''')::uuid);',
            tbl, tbl
        );
    END LOOP;
END $$;

ALTER TABLE business_preferences ENABLE ROW LEVEL SECURITY;
ALTER TABLE business_preferences FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_business_preferences ON business_preferences
    USING (business_id = NULLIF(current_setting('app.current_business_id', true), '')::uuid)
    WITH CHECK (business_id = NULLIF(current_setting('app.current_business_id', true), '')::uuid);

ALTER TABLE user_preferences ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_preferences FORCE ROW LEVEL SECURITY;
CREATE POLICY user_isolation_preferences ON user_preferences
    USING (auth_uid = NULLIF(current_setting('app.current_user_uid', true), ''))
    WITH CHECK (auth_uid = NULLIF(current_setting('app.current_user_uid', true), ''));

COMMIT;
