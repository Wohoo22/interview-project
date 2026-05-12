-- V2__seed_data.sql: Sample flash sale data

INSERT INTO products (name, description, base_price) VALUES
('iPhone 15 Pro', 'Apple iPhone 15 Pro 256GB', 999.0000),
('Samsung Galaxy S24', 'Samsung Galaxy S24 Ultra 512GB', 1199.0000),
('Sony WH-1000XM5', 'Noise Cancelling Wireless Headphones', 349.0000),
('MacBook Air M3', 'Apple MacBook Air 13-inch M3 chip', 1099.0000),
('Nike Air Max 270', 'Nike Air Max 270 Running Shoes', 150.0000);

-- Flash sale session 1: Morning slot (06:00 - 09:00)
INSERT INTO flash_sale_sessions (name, start_time, end_time, status) VALUES
('Morning Flash Sale', '2026-05-08 06:00:00', '2026-05-08 09:00:00', 'ACTIVE'),
('Noon Flash Sale',    '2026-05-08 12:00:00', '2026-05-08 14:00:00', 'ACTIVE'),
('Evening Flash Sale', '2026-05-08 18:00:00', '2026-05-08 21:00:00', 'ACTIVE');

-- Morning session items
INSERT INTO flash_sale_items (session_id, product_id, quantity, sold_quantity, sale_price)
SELECT s.id, p.id,
    CASE p.name
        WHEN 'iPhone 15 Pro' THEN 50
        WHEN 'Samsung Galaxy S24' THEN 30
    END,
    0,
    CASE p.name
        WHEN 'iPhone 15 Pro' THEN 799.0000
        WHEN 'Samsung Galaxy S24' THEN 899.0000
    END
FROM flash_sale_sessions s, products p
WHERE s.name = 'Morning Flash Sale'
  AND p.name IN ('iPhone 15 Pro', 'Samsung Galaxy S24');

-- Noon session items
INSERT INTO flash_sale_items (session_id, product_id, quantity, sold_quantity, sale_price)
SELECT s.id, p.id,
    CASE p.name
        WHEN 'Sony WH-1000XM5' THEN 100
        WHEN 'Nike Air Max 270' THEN 200
    END,
    0,
    CASE p.name
        WHEN 'Sony WH-1000XM5' THEN 249.0000
        WHEN 'Nike Air Max 270' THEN 89.0000
    END
FROM flash_sale_sessions s, products p
WHERE s.name = 'Noon Flash Sale'
  AND p.name IN ('Sony WH-1000XM5', 'Nike Air Max 270');

-- Evening session items
INSERT INTO flash_sale_items (session_id, product_id, quantity, sold_quantity, sale_price)
SELECT s.id, p.id, 20, 0, 899.0000
FROM flash_sale_sessions s, products p
WHERE s.name = 'Evening Flash Sale'
  AND p.name = 'MacBook Air M3';

-- Initialize inventory (base stock)
INSERT INTO inventory (product_id, quantity)
SELECT id, 500 FROM products;
