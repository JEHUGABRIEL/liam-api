CREATE TABLE restaurant_menu_item (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    category VARCHAR(50) NOT NULL,
    price DECIMAL(12,2) NOT NULL,
    image_url VARCHAR(500),
    available BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_restaurant_menu_item_price CHECK (price >= 0),
    CONSTRAINT chk_restaurant_menu_item_category CHECK (
        category IN ('PLAT', 'ENTREE', 'DESSERT', 'BOISSON', 'AUTRE')
    )
);

CREATE INDEX idx_restaurant_menu_item_available ON restaurant_menu_item (available);
CREATE INDEX idx_restaurant_menu_item_category ON restaurant_menu_item (category);

CREATE TABLE restaurant_order (
    id BIGSERIAL PRIMARY KEY,
    order_no VARCHAR(32) NOT NULL,
    user_id UUID,
    guest_name VARCHAR(100),
    guest_phone VARCHAR(20),
    table_number VARCHAR(10),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING_WHATSAPP',
    total_amount DECIMAL(12,2) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT idx_restaurant_order_order_no UNIQUE (order_no),
    CONSTRAINT chk_restaurant_order_status CHECK (
        status IN ('PENDING_WHATSAPP', 'CONFIRMED', 'PREPARING', 'READY', 'SERVED', 'CANCELLED')
    ),
    CONSTRAINT chk_restaurant_order_guest_or_user CHECK (
        (user_id IS NOT NULL)
        OR (user_id IS NULL AND guest_name IS NOT NULL AND guest_phone IS NOT NULL)
    ),
    CONSTRAINT chk_restaurant_order_total_positive CHECK (total_amount >= 0)
);

CREATE INDEX idx_restaurant_order_user_id ON restaurant_order (user_id);
CREATE INDEX idx_restaurant_order_status ON restaurant_order (status);
CREATE INDEX idx_restaurant_order_created_at ON restaurant_order (created_at);

CREATE TABLE restaurant_order_item (
    id BIGSERIAL PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES restaurant_order (id) ON DELETE CASCADE,
    menu_item_id BIGINT NOT NULL,
    item_name VARCHAR(200) NOT NULL,
    quantity INTEGER NOT NULL,
    unit_price DECIMAL(12,2) NOT NULL,
    CONSTRAINT chk_restaurant_order_item_quantity CHECK (quantity > 0),
    CONSTRAINT chk_restaurant_order_item_price CHECK (unit_price >= 0)
);

CREATE INDEX idx_restaurant_order_item_order_id ON restaurant_order_item (order_id);
