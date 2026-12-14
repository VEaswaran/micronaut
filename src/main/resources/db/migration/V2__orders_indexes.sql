-- Secondary indexes for the Orders schema. Idempotent: safe to re-run.
-- The ER diagram has no index hints, so these cover foreign keys and likely lookup columns.

CREATE INDEX IF NOT EXISTS idx_orders_customer_id ON orders (customer_id);
CREATE INDEX IF NOT EXISTS idx_orders_order_number ON orders (order_number);
CREATE INDEX IF NOT EXISTS idx_line_fulfillment_groups_order_id ON line_fulfillment_groups (order_id);
CREATE INDEX IF NOT EXISTS idx_line_items_order_group ON line_items (order_id, fulfillment_group_id);
CREATE INDEX IF NOT EXISTS idx_order_adjustments_order_id ON order_adjustments (order_id);
CREATE INDEX IF NOT EXISTS idx_order_payments_order_id ON order_payments (order_id);
CREATE INDEX IF NOT EXISTS idx_order_payments_customer_id ON order_payments (customer_id);
