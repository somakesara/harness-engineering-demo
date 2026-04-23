-- V2__seed_test_products.sql
-- Reference data for development and integration tests.

INSERT INTO products (id, sku, name, price_cents, stock) VALUES
    ('a1b2c3d4-0000-0000-0000-000000000001', 'WIDGET-001', 'Blue Widget',   1999, 100),
    ('a1b2c3d4-0000-0000-0000-000000000002', 'WIDGET-002', 'Red Widget',    2499, 50),
    ('a1b2c3d4-0000-0000-0000-000000000003', 'GADGET-001', 'Smart Gadget', 14999, 25);
