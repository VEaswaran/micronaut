CREATE UNIQUE INDEX IF NOT EXISTS uq_orders_open_draft_per_customer
    ON orders (customer_id) WHERE order_number IS NULL;
