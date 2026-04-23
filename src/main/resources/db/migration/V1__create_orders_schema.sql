-- V1__create_orders_schema.sql
-- Flyway migration — Pillar 2 feedback loop validates this in Testcontainers before commit.
-- Never modify this file — add V2 for changes.

CREATE TABLE users (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email       VARCHAR(255) NOT NULL UNIQUE,
    full_name   VARCHAR(255) NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE TABLE products (
    id          UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    sku         VARCHAR(100)  NOT NULL UNIQUE,
    name        VARCHAR(255)  NOT NULL,
    price_cents BIGINT        NOT NULL CHECK (price_cents >= 0),
    stock       INT           NOT NULL DEFAULT 0 CHECK (stock >= 0),
    created_at  TIMESTAMP     NOT NULL DEFAULT now()
);

CREATE TABLE orders (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID        NOT NULL REFERENCES users(id),
    status       VARCHAR(50) NOT NULL DEFAULT 'PENDING'
                             CHECK (status IN ('PENDING','CONFIRMED','SHIPPED','CANCELLED')),
    total_cents  BIGINT      NOT NULL DEFAULT 0,
    created_at   TIMESTAMP   NOT NULL DEFAULT now(),
    updated_at   TIMESTAMP   NOT NULL DEFAULT now()
);

CREATE TABLE order_items (
    id          UUID   PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id    UUID   NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id  UUID   NOT NULL REFERENCES products(id),
    quantity    INT    NOT NULL CHECK (quantity > 0),
    unit_price_cents BIGINT NOT NULL CHECK (unit_price_cents >= 0)
);

CREATE INDEX idx_orders_user_id   ON orders(user_id);
CREATE INDEX idx_orders_status    ON orders(status);
CREATE INDEX idx_order_items_order ON order_items(order_id);
