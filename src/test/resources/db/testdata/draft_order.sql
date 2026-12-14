INSERT INTO orders (order_id, customer_id, registered_customer, order_status, locale, currency, preferred_store_id,
                    estimated_zip_code, contact_email, contact_phone, fees_totals, shipping_charge, tax_lines_json,
                    grand_total)
VALUES ('7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77', 'CUST-SEED', true, 'DRAFT', 'en-US', 'USD', '0943',
        '75024', 'jane@example.com', '+15125550123',
        '{"items":{"5f1d9a20-3c4b-4e8f-9d21-7a6b5c4d3e2f":{"pricing":{"priceType":"STANDARD","listPrice":415.24,"unitPrice":244.99,"lineSubtotal":244.99,"adjustments":[{"source":"PROMOTION","type":"DEAL","id":"NPC-PRM-88120","description":"$10 off orders over $250","amount":9.04},{"source":"COUPON","type":"AMOUNT_OFF","id":"SAVE5","description":"$5 off your order","amount":4.52}],"lineTotal":231.43,"feeTotal":22.50},"fees":[{"id":"ITEM:5f1d9a20-3c4b-4e8f-9d21-7a6b5c4d3e2f:CORE","type":"CORE","description":"Core charge","quantity":1,"unitOfMeasure":"EACH","unitAmount":22.00,"amount":22.00,"taxable":true,"tax":1.78,"refundable":true,"refundCondition":"CORE_RETURN"},{"id":"ITEM:5f1d9a20-3c4b-4e8f-9d21-7a6b5c4d3e2f:BATTERY","type":"BATTERY","code":"MO_BATTERY_FEE","description":"Battery fee","quantity":1,"unitOfMeasure":"EACH","unitAmount":0.50,"amount":0.50,"taxable":false,"refundable":false}]},"0c7e2b11-9d4a-4f3e-8b6c-1a2b3c4d5e6f":{"pricing":{"priceType":"STANDARD","unitPrice":12.99,"lineSubtotal":25.98,"adjustments":[{"source":"PROMOTION","type":"DEAL","id":"NPC-PRM-88120","description":"$10 off orders over $250","amount":0.96},{"source":"COUPON","type":"AMOUNT_OFF","id":"SAVE5","description":"$5 off your order","amount":0.48}],"lineTotal":24.54,"feeTotal":0.00}}},"itemsSubtotal":270.97,"discountTotal":15.00,"feeTotal":22.50,"tipTotal":0.00,"grandTotal":310.75}'::JSONB,
        0.00, '{"taxTotal":0.00}'::JSONB, 310.75)
ON CONFLICT (order_id) DO UPDATE SET customer_id = EXCLUDED.customer_id, grand_total = EXCLUDED.grand_total;

INSERT INTO line_fulfillment_groups (order_id, fulfillment_group_id, group_type, pickup_store_id, pickup_info, shipping_json)
VALUES ('7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77', 'b3e8f0a2-6d1c-4a7e-9f05-2c8d4e1a7b93', 'PICKUP', '2356',
        '{"name":"Springcreek - W Batter St","address":{"line1":"28907600 W Batter St","city":"Springcreek","region":"TX","zipCode":"53457-1002"},"phone":"+140000003","hoursMessage":"Opens at 7:30 AM","pickupReadyBy":"2026-11-10T17:00:00Z","pickupContact":{"firstName":"Jane","lastName":"Doe","email":"jane@example.com","phone":"+15125550123","isAlternate":false}}'::JSONB,
        NULL),
       ('7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77', 'e1a5c7d9-2b4f-4e6a-8c3d-9f0e1b2a3c48', 'SHIPPING', NULL,
        NULL,
        '{"shippingAddress":{"firstName":"Jane","lastName":"Doe","line1":"500 Congress Ave","city":"Austin","region":"TX","zipCode":"78701-3214","validation":{"status":"VERIFIED"}},"shippingMethod":{"code":"STANDARD"}}'::JSONB)
ON CONFLICT (order_id, fulfillment_group_id) DO NOTHING;

INSERT INTO line_items (order_id, item_id, fulfillment_group_id, item_type, product_id, part_number, line_code,
                        quantity, vehicle_id, has_fee, product_json, created_at)
VALUES ('7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77', '5f1d9a20-3c4b-4e8f-9d21-7a6b5c4d3e2f',
        'b3e8f0a2-6d1c-4a7e-9f05-2c8d4e1a7b93', 'PRODUCT', NULL, '983314', 'DSL',
        1, '"3682-29397-476"'::JSONB, 'true'::JSONB,
        '{"name":"Super Start Extreme Standard Flooded Top Post Battery Group Size 90","imageUrl":"https://images-prod.df.com/parts/img/small/ttf/uxtfr_front.jpg","productUrl":"/detail/c/extreme/super-start-extreme-standard-flooded-top-post-battery-group-size-90-t5-600-cca-90-minute-rc/ttf7/uxtfr","allowableQuantity":{"min":1,"max":99,"incrementBy":1},"availability":{"status":"AVAILABLE","isEstimate":true,"message":"Pick up today"}}'::JSONB,
        '2026-11-10 10:00:00+00'),
       ('7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77', '0c7e2b11-9d4a-4f3e-8b6c-1a2b3c4d5e6f',
        'e1a5c7d9-2b4f-4e6a-8c3d-9f0e1b2a3c48', 'PRODUCT', 'SKU-100234', 'S10234', 'STP',
        2, NULL, 'false'::JSONB,
        '{"name":"STP Extended Life Oil Filter S10234","imageUrl":"https://images-prod.df.com/parts/img/small/stp/s10234_front.jpg","productUrl":"/detail/c/stp/stp-extended-life-oil-filter/stp0/s10234","allowableQuantity":{"min":1,"max":99,"incrementBy":1},"availability":{"status":"AVAILABLE","isEstimate":false,"message":"Arrives Nov 13 - Nov 17"}}'::JSONB,
        '2026-11-10 10:05:00+00')
ON CONFLICT (order_id, item_id) DO NOTHING;

INSERT INTO line_fulfillment_groups (order_id, fulfillment_group_id, group_type, pickup_store_id, pickup_info, shipping_json)
SELECT order_id, 'a7c1e5d3-4b2f-4f8e-9c6a-0d1e2f3a4b5c'::UUID, group_type, pickup_store_id, pickup_info, shipping_json
FROM line_fulfillment_groups
WHERE order_id = '7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77' AND fulfillment_group_id = 'b3e8f0a2-6d1c-4a7e-9f05-2c8d4e1a7b93'
UNION ALL
SELECT order_id, 'f2d4b6a8-1c3e-4a5f-8b7d-9e0c1a2b3d4f'::UUID, group_type, pickup_store_id, pickup_info, shipping_json
FROM line_fulfillment_groups
WHERE order_id = '7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77' AND fulfillment_group_id = 'e1a5c7d9-2b4f-4e6a-8c3d-9f0e1b2a3c48'
ON CONFLICT (order_id, fulfillment_group_id) DO NOTHING;

INSERT INTO line_items (order_id, item_id, fulfillment_group_id, item_type, part_number, line_code,
                        quantity, has_fee, product_json, created_at)
SELECT '7b0c2f3e-8a51-4c9e-9a1f-3c2d1e0b9a77'::UUID,
       ('00000000-0000-4000-8000-' || lpad(to_hex(n), 12, '0'))::UUID,
       CASE WHEN n % 2 = 1 THEN 'a7c1e5d3-4b2f-4f8e-9c6a-0d1e2f3a4b5c'::UUID
            ELSE 'f2d4b6a8-1c3e-4a5f-8b7d-9e0c1a2b3d4f'::UUID END,
       'PRODUCT', 'BULK-' || lpad(n::STRING, 3, '0'), 'BLK', 1, 'false'::JSONB,
       jsonb_build_object('name', 'Bulk test item ' || lpad(n::STRING, 3, '0'),
                          'allowableQuantity', jsonb_build_object('min', 1, 'max', 99, 'incrementBy', 1),
                          'availability', jsonb_build_object('status', 'AVAILABLE', 'isEstimate', false,
                                                             'message', 'Bulk test availability')),
       '2026-11-10 11:00:00+00'::TIMESTAMPTZ + (n::STRING || ' seconds')::INTERVAL
FROM generate_series(1, 50) AS g(n)
ON CONFLICT (order_id, item_id) DO NOTHING;

INSERT INTO orders (order_id, customer_id, registered_customer, order_status, locale, currency, grand_total, tax_lines_json)
VALUES ('c4a2e6f8-1b3d-4e5f-9a7c-0b2d4f6a8c1e', 'CUST-OTHER', false, 'DRAFT', 'en-US', 'USD', 19.99, '{"taxTotal":0.00}'::JSONB)
ON CONFLICT (order_id) DO UPDATE SET customer_id = EXCLUDED.customer_id;
