WITH plan AS (
    SELECT n,
           ('10000000-0000-4000-8000-' || lpad(to_hex(n), 12, '0'))::UUID AS oid,
           1 + abs(fnv64(n::STRING || ':store')) % 10000 AS store_num,
           1 + abs(fnv64(n::STRING || ':items')) % 100 AS item_count,
           1 + abs(fnv64(n::STRING || ':groups')) % 3 AS group_mode
    FROM generate_series({{LO}}, {{HI}}) AS g(n)
)
INSERT INTO orders (order_id, registered_customer, order_status, currency, locale, preferred_store_id,
                    fees_totals, shipping_charge, tax_lines_json)
SELECT oid, true, 'DRAFT', 'USD', 'en-US', CASE WHEN group_mode <> 2 THEN lpad(store_num::STRING, 5, '0') END, '{}'::JSONB, 0, '{"taxTotal":0.00}'::JSONB
FROM plan
ON CONFLICT (order_id) DO NOTHING;

WITH plan AS (
    SELECT n,
           ('10000000-0000-4000-8000-' || lpad(to_hex(n), 12, '0'))::UUID AS oid,
           1 + abs(fnv64(n::STRING || ':store')) % 10000 AS store_num,
           1 + abs(fnv64(n::STRING || ':items')) % 100 AS item_count,
           1 + abs(fnv64(n::STRING || ':groups')) % 3 AS group_mode
    FROM generate_series({{LO}}, {{HI}}) AS g(n)
)
INSERT INTO line_fulfillment_groups (order_id, fulfillment_group_id, group_type, pickup_store_id, pickup_info, shipping_json)
SELECT oid, ('30000000-0000-4000-8000-' || lpad(to_hex(n * 2), 12, '0'))::UUID, 'PICKUP',
       lpad(store_num::STRING, 5, '0'),
       jsonb_build_object('name', 'Store ' || lpad(store_num::STRING, 5, '0'),
                          'hoursMessage', 'Open daily 8:00 AM - 8:00 PM'),
       NULL
FROM plan
WHERE group_mode IN (1, 3)
ON CONFLICT (order_id, fulfillment_group_id) DO NOTHING;

WITH plan AS (
    SELECT n,
           ('10000000-0000-4000-8000-' || lpad(to_hex(n), 12, '0'))::UUID AS oid,
           1 + abs(fnv64(n::STRING || ':store')) % 10000 AS store_num,
           1 + abs(fnv64(n::STRING || ':items')) % 100 AS item_count,
           1 + abs(fnv64(n::STRING || ':groups')) % 3 AS group_mode
    FROM generate_series({{LO}}, {{HI}}) AS g(n)
)
INSERT INTO line_fulfillment_groups (order_id, fulfillment_group_id, group_type, pickup_store_id, pickup_info, shipping_json)
SELECT oid, ('30000000-0000-4000-8000-' || lpad(to_hex(n * 2 + 1), 12, '0'))::UUID, 'SHIPPING', NULL, NULL,
       jsonb_build_object('shippingAddress', jsonb_build_object('firstName', 'Test', 'lastName', 'Customer',
                                                                'line1', lpad(n::STRING, 4, '0') || ' Main St',
                                                                'city', 'Austin', 'region', 'TX',
                                                                'zipCode', '78701'),
                          'shippingMethod', jsonb_build_object('code', 'STANDARD'))
FROM plan
WHERE group_mode IN (2, 3)
ON CONFLICT (order_id, fulfillment_group_id) DO NOTHING;

WITH plan AS (
    SELECT n,
           ('10000000-0000-4000-8000-' || lpad(to_hex(n), 12, '0'))::UUID AS oid,
           1 + abs(fnv64(n::STRING || ':store')) % 10000 AS store_num,
           1 + abs(fnv64(n::STRING || ':items')) % 100 AS item_count,
           1 + abs(fnv64(n::STRING || ':groups')) % 3 AS group_mode
    FROM generate_series({{LO}}, {{HI}}) AS g(n)
),
items AS (
    SELECT p.n, p.oid, p.group_mode, s.i,
           CASE p.group_mode WHEN 1 THEN 0 WHEN 2 THEN 1 ELSE abs(fnv64(p.n::STRING || ':' || s.i::STRING)) % 2 END AS k,
           1 + abs(fnv64(p.n::STRING || ':' || s.i::STRING || ':qty')) % 100 AS qty
    FROM plan p
    CROSS JOIN LATERAL generate_series(1, p.item_count) AS s(i)
)
INSERT INTO line_items (order_id, item_id, fulfillment_group_id, item_type, part_number, line_code, quantity,
                        has_fee, product_json, created_at)
SELECT oid,
       ('20000000-0000-4000-8000-' || lpad(to_hex(n * 100 + i), 12, '0'))::UUID,
       ('30000000-0000-4000-8000-' || lpad(to_hex(n * 2 + k), 12, '0'))::UUID,
       'PRODUCT', 'BULK-' || lpad(i::STRING, 3, '0'), 'BLK', qty, 'false'::JSONB,
       jsonb_build_object('name', 'Bulk item ' || lpad(i::STRING, 3, '0')),
       now()
FROM items
ON CONFLICT (order_id, item_id) DO NOTHING;
