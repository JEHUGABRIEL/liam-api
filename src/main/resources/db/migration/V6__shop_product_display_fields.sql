ALTER TABLE shop_product
    ADD COLUMN slug VARCHAR(200),
    ADD COLUMN category VARCHAR(100),
    ADD COLUMN domain VARCHAR(30);

CREATE UNIQUE INDEX idx_shop_product_slug ON shop_product (slug) WHERE slug IS NOT NULL;
