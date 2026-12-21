CREATE TABLE shop_order (
    id BIGSERIAL PRIMARY KEY,
    order_no VARCHAR(32) NOT NULL,
    user_id UUID,
    guest_name VARCHAR(100),
    guest_phone VARCHAR(20),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING_WHATSAPP',
    total_amount DECIMAL(12,2) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    whatsapp_sent_at TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT idx_shop_order_order_no UNIQUE (order_no),
    CONSTRAINT chk_shop_order_status CHECK (
        status IN ('PENDING_WHATSAPP', 'CONFIRMED', 'PREPARING', 'COMPLETED', 'CANCELLED')
    ),
    CONSTRAINT chk_shop_order_guest_or_user CHECK (
        (user_id IS NOT NULL)
        OR (user_id IS NULL AND guest_name IS NOT NULL AND guest_phone IS NOT NULL)
    ),
    CONSTRAINT chk_shop_order_total_positive CHECK (total_amount >= 0)
);

CREATE INDEX idx_shop_order_user_id ON shop_order (user_id);
CREATE INDEX idx_shop_order_status ON shop_order (status);
CREATE INDEX idx_shop_order_created_at ON shop_order (created_at);

CREATE TABLE shop_order_item (
    id BIGSERIAL PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES shop_order (id) ON DELETE CASCADE,
    product_id BIGINT NOT NULL,
    product_name VARCHAR(200) NOT NULL,
    quantity INTEGER NOT NULL,
    unit_price DECIMAL(12,2) NOT NULL,
    CONSTRAINT chk_shop_order_item_quantity CHECK (quantity > 0),
    CONSTRAINT chk_shop_order_item_price CHECK (unit_price >= 0)
);

CREATE INDEX idx_shop_order_item_order_id ON shop_order_item (order_id);

CREATE TABLE shop_product (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    price DECIMAL(12,2) NOT NULL,
    image_url VARCHAR(500),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_shop_product_price CHECK (price >= 0)
);

CREATE INDEX idx_shop_product_active ON shop_product (active);
