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

-- Photos Backblaze B2 (private bucket) me rehti hain; yahan sirf file ka key. Purani BYTEA table ho to server startup par apne aap migrate hoti hai.
CREATE TABLE IF NOT EXISTS images (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL,
    file_key    VARCHAR(255) NOT NULL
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
    category    VARCHAR(10) NOT NULL CHECK (category IN ('ORDER','PAYMENT','DELIVERY','PRODUCT','ACCOUNT','SHOP','OTHER')),
    order_code  VARCHAR(20),
    message     VARCHAR(1000) NOT NULL,
    status      VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','DONE')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_support_user ON support_messages (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_status ON support_messages (status, created_at DESC);

-- (optional) galat spelling wali search ke liye; na ho to bhi search chalti hai
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE IF NOT EXISTS admins (
    email      TEXT PRIMARY KEY,
    added_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ===== v2.4: reviews, stock quantity, block/suspend (main.py startup me bhi apne aap chalta hai) =====
CREATE TABLE IF NOT EXISTS reviews (
    id         BIGSERIAL PRIMARY KEY,
    order_id   BIGINT NOT NULL UNIQUE REFERENCES orders(id) ON DELETE CASCADE,
    store_id   BIGINT NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    user_id    BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    rating     SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment    VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_reviews_store ON reviews (store_id, created_at DESC);
ALTER TABLE store_inventory ADD COLUMN IF NOT EXISTS stock_qty INTEGER CHECK (stock_qty IS NULL OR stock_qty >= 0);
ALTER TABLE users  ADD COLUMN IF NOT EXISTS blocked BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users  ADD COLUMN IF NOT EXISTS blocked_reason VARCHAR(200);
ALTER TABLE stores ADD COLUMN IF NOT EXISTS suspended BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE stores ADD COLUMN IF NOT EXISTS suspended_reason VARCHAR(200);

-- ===== v2.5: order note, bulk price, favourites, khata, shop hours (main.py startup me bhi apne aap chalta hai) =====
ALTER TABLE orders ADD COLUMN IF NOT EXISTS note VARCHAR(200);
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_payment_pref_check;
ALTER TABLE orders ADD CONSTRAINT orders_payment_pref_check CHECK (payment_pref IS NULL OR payment_pref IN ('COD','UPI','KHATA'));
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_payment_method_check;
ALTER TABLE orders ADD CONSTRAINT orders_payment_method_check CHECK (payment_method IS NULL OR payment_method IN ('CASH','UPI','KHATA'));
ALTER TABLE stores ADD COLUMN IF NOT EXISTS opens_at TIME;
ALTER TABLE stores ADD COLUMN IF NOT EXISTS closes_at TIME;
ALTER TABLE stores ADD COLUMN IF NOT EXISTS prep_minutes INTEGER NOT NULL DEFAULT 15;
ALTER TABLE stores ADD COLUMN IF NOT EXISTS auto_closed_on DATE;
ALTER TABLE stores ADD COLUMN IF NOT EXISTS auto_opened_on DATE;
ALTER TABLE store_inventory ADD COLUMN IF NOT EXISTS bulk_qty INTEGER CHECK (bulk_qty IS NULL OR bulk_qty >= 2);
ALTER TABLE store_inventory ADD COLUMN IF NOT EXISTS bulk_price INTEGER CHECK (bulk_price IS NULL OR bulk_price >= 0);
CREATE TABLE IF NOT EXISTS favorite_stores (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    store_id BIGINT NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(), PRIMARY KEY (user_id, store_id));
CREATE TABLE IF NOT EXISTS khata_accounts (
    id BIGSERIAL PRIMARY KEY,
    store_id BIGINT NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(), UNIQUE (store_id, user_id));
CREATE TABLE IF NOT EXISTS khata_entries (
    id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES khata_accounts(id) ON DELETE CASCADE,
    kind VARCHAR(8) NOT NULL CHECK (kind IN ('CREDIT','PAYMENT')),
    amount INTEGER NOT NULL CHECK (amount > 0),
    order_id BIGINT REFERENCES orders(id) ON DELETE SET NULL,
    note VARCHAR(120), created_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE UNIQUE INDEX IF NOT EXISTS uq_khata_order ON khata_entries (order_id) WHERE order_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_khata_entries_acc ON khata_entries (account_id, created_at DESC);
CREATE TABLE IF NOT EXISTS app_state (key VARCHAR(40) PRIMARY KEY, value VARCHAR(200));
