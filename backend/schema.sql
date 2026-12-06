-- MohallaMart v2 schema (Neon PostgreSQL). Safe to re-run (IF NOT EXISTS).
-- Agar purana (v1) schema chala chuke ho to PEHLE reset_old.sql chalao.

CREATE TABLE IF NOT EXISTS users (
    id            BIGSERIAL PRIMARY KEY,
    google_sub    VARCHAR(64) NOT NULL UNIQUE,
    email         VARCHAR(160),
    name          VARCHAR(80),
    phone         VARCHAR(10),
    photo_url     TEXT,
    area_name     VARCHAR(80),
    landmark      VARCHAR(150),
    full_address  TEXT,
    latitude      DOUBLE PRECISION,
    longitude     DOUBLE PRECISION,
    fcm_token     TEXT,
    lang          VARCHAR(2) NOT NULL DEFAULT 'en',   -- 'en' | 'hi' (push notification isi bhasha me jata hai)
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
ALTER TABLE users ADD COLUMN IF NOT EXISTS lang VARCHAR(2) NOT NULL DEFAULT 'en';

-- Small compressed photos only (<=150KB each, app resizes to ~600px). Shop/owner/product photos.
CREATE TABLE IF NOT EXISTS images (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT REFERENCES users(id) ON DELETE SET NULL,
    mime        VARCHAR(20) NOT NULL,
    data        BYTEA NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_images_user ON images (user_id);

CREATE TABLE IF NOT EXISTS master_products (
    id          BIGSERIAL PRIMARY KEY,
    barcode     VARCHAR(32) NOT NULL UNIQUE,
    name        VARCHAR(150) NOT NULL,
    brand       VARCHAR(80),
    unit        VARCHAR(40) NOT NULL,
    category    VARCHAR(40) NOT NULL DEFAULT 'Anya',
    mrp         INT NOT NULL DEFAULT 0 CHECK (mrp >= 0),
    image_url   TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_master_category ON master_products (category);

-- One row per store-owner application. status: PENDING -> APPROVED / REJECTED
CREATE TABLE IF NOT EXISTS stores (
    id                    BIGSERIAL PRIMARY KEY,
    user_id               BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    shop_name             VARCHAR(100) NOT NULL,
    shop_photo_url        TEXT NOT NULL,
    owner_photo_url       TEXT NOT NULL,
    phone                 VARCHAR(10) NOT NULL,
    address               TEXT NOT NULL,
    famous_place          VARCHAR(120),
    area_name             VARCHAR(80),
    latitude              DOUBLE PRECISION NOT NULL,
    longitude             DOUBLE PRECISION NOT NULL,
    upi_id                VARCHAR(80),
    status                VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    reject_reason         VARCHAR(200),
    -- delivery charge = base + ceil(distance / step_km) * step_charge
    delivery_base_charge  INT NOT NULL DEFAULT 0 CHECK (delivery_base_charge >= 0),
    delivery_step_km      DOUBLE PRECISION NOT NULL DEFAULT 1.0 CHECK (delivery_step_km > 0),
    delivery_step_charge  INT NOT NULL DEFAULT 10 CHECK (delivery_step_charge >= 0),
    max_delivery_km       DOUBLE PRECISION NOT NULL DEFAULT 5.0 CHECK (max_delivery_km > 0),
    min_order_amount      INT NOT NULL DEFAULT 0 CHECK (min_order_amount >= 0),
    cod_enabled           BOOLEAN NOT NULL DEFAULT TRUE,
    online_qr_enabled     BOOLEAN NOT NULL DEFAULT FALSE,
    is_open               BOOLEAN NOT NULL DEFAULT FALSE,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    approved_at           TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_stores_geo ON stores (latitude, longitude);
CREATE INDEX IF NOT EXISTS idx_stores_status ON stores (status);

CREATE TABLE IF NOT EXISTS store_inventory (
    id                 BIGSERIAL PRIMARY KEY,
    store_id           BIGINT NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    master_product_id  BIGINT NOT NULL REFERENCES master_products(id) ON DELETE CASCADE,
    custom_name        VARCHAR(150),
    custom_price       INT NOT NULL CHECK (custom_price >= 0),
    in_stock           BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (store_id, master_product_id)
);
CREATE INDEX IF NOT EXISTS idx_inv_store ON store_inventory (store_id, in_stock);

CREATE SEQUENCE IF NOT EXISTS order_code_seq START 1024;

CREATE TABLE IF NOT EXISTS orders (
    id                   BIGSERIAL PRIMARY KEY,
    order_code           VARCHAR(20) NOT NULL UNIQUE DEFAULT ('#ORD-' || nextval('order_code_seq')),
    user_id              BIGINT NOT NULL REFERENCES users(id),
    store_id             BIGINT NOT NULL REFERENCES stores(id),
    items_json           JSONB NOT NULL,
    subtotal             INT NOT NULL CHECK (subtotal >= 0),
    delivery_charge      INT NOT NULL CHECK (delivery_charge >= 0),
    total_amount         INT NOT NULL CHECK (total_amount >= 0),
    delivery_distance_km DOUBLE PRECISION,
    payment_pref         VARCHAR(10) CHECK (payment_pref IN ('COD','UPI')),   -- customer ki pasand (hint)
    payment_method       VARCHAR(10) CHECK (payment_method IN ('CASH','UPI')), -- asli, delivery par store ne chuna
    payment_status       VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (payment_status IN ('PENDING','PAID')),
    utr_number           VARCHAR(12),
    order_status         VARCHAR(20) NOT NULL DEFAULT 'PLACED'
                         CHECK (order_status IN ('PLACED','ACCEPTED','OUT_FOR_DELIVERY','DELIVERED','CANCELLED')),
    cancel_reason        VARCHAR(100),
    -- order ke waqt customer ki detail (baad me profile badle to bhi order sahi rahe)
    customer_name        VARCHAR(80),
    customer_phone       VARCHAR(10),
    customer_address     TEXT,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_orders_store ON orders (store_id, order_status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_orders_user  ON orders (user_id, created_at DESC);

-- Support messages (customer / dukaandaar -> admin). Server start par ye apne aap bhi ban jata hai.
CREATE TABLE IF NOT EXISTS support_messages (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category    VARCHAR(10) NOT NULL CHECK (category IN ('ORDER','PAYMENT','OTHER')),
    order_code  VARCHAR(20),
    message     VARCHAR(1000) NOT NULL,
    status      VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','DONE')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_support_user ON support_messages (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_status ON support_messages (status, created_at DESC);

-- (optional) galat spelling wali search ke liye; na ho to bhi search chalti hai
CREATE EXTENSION IF NOT EXISTS pg_trgm;
