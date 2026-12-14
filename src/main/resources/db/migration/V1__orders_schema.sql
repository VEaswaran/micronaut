-- Orders schema for CockroachDB (translated from "Orders ER Diagram").
-- Idempotent: safe to re-run.

CREATE TABLE IF NOT EXISTS orders (
    order_id UUID NOT NULL PRIMARY KEY,
    customer_id STRING(128),
    registered_customer BOOL,
    order_status STRING,
    order_number STRING(20),
    currency STRING,
    locale STRING,
    preferred_store_id STRING,
    estimated_zip_code STRING,
    contact_email STRING,
    contact_phone STRING,
    etag INT8,
    fees_totals JSONB,
    grand_total DECIMAL,
    shipping_charge DECIMAL,
    tax_lines_json JSONB,
    attributes_json JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS line_fulfillment_groups (
    order_id UUID NOT NULL,
    fulfillment_group_id UUID NOT NULL,
    group_type STRING(8),
    address_json JSONB,
    pickup_store_id STRING(16),
    pickup_info JSONB,
    shipping_json JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (order_id, fulfillment_group_id),
    CONSTRAINT fk_group_order FOREIGN KEY (order_id) REFERENCES orders (order_id)
);

CREATE TABLE IF NOT EXISTS line_items (
    order_id UUID NOT NULL,
    item_id UUID NOT NULL,
    fulfillment_group_id UUID,
    item_type STRING(16),
    product_id STRING(32),
    part_number STRING(32),
    line_code STRING(8),
    quantity INT8,
    vehicle_id JSONB,
    product_json JSONB,
    has_fee JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (order_id, item_id),
    CONSTRAINT fk_item_order FOREIGN KEY (order_id) REFERENCES orders (order_id),
    CONSTRAINT fk_item_group FOREIGN KEY (order_id, fulfillment_group_id)
        REFERENCES line_fulfillment_groups (order_id, fulfillment_group_id)
);

CREATE TABLE IF NOT EXISTS order_adjustments (
    order_id UUID NOT NULL,
    adjustment_id UUID NOT NULL,
    adjustment_type STRING(12),
    promotion_code STRING(64),
    description STRING(200),
    barcode STRING(64),
    calculation_required BOOL,
    details_json JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (order_id, adjustment_id),
    CONSTRAINT fk_adjustment_order FOREIGN KEY (order_id) REFERENCES orders (order_id)
);

CREATE TABLE IF NOT EXISTS order_payments (
    order_id UUID NOT NULL,
    payment_id UUID NOT NULL,
    customer_id STRING(128),
    payment_type STRING(10),
    payment_state STRING(16),
    balance DECIMAL,
    max_amount DECIMAL,
    authorized_amount DECIMAL,
    gateway_details_json JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (order_id, payment_id),
    CONSTRAINT fk_payment_order FOREIGN KEY (order_id) REFERENCES orders (order_id)
);
