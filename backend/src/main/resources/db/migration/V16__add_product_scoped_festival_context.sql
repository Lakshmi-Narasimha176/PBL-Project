ALTER TABLE festival_events
    ADD COLUMN state VARCHAR(100) NULL,
    ADD COLUMN city VARCHAR(100) NULL,
    ADD UNIQUE KEY uq_festival_events_shop_id_id (shop_id, id);

CREATE TABLE festival_event_products (
    shop_id BIGINT NOT NULL,
    festival_event_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    PRIMARY KEY (shop_id, festival_event_id, product_id),
    KEY ix_festival_event_products_shop_product (shop_id, product_id),
    CONSTRAINT fk_festival_event_products_event FOREIGN KEY (shop_id, festival_event_id)
        REFERENCES festival_events (shop_id, id) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_festival_event_products_product FOREIGN KEY (shop_id, product_id)
        REFERENCES products (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
