CREATE TABLE inventory_batches (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    purchase_item_id BIGINT NULL,
    batch_number VARCHAR(100) NULL,
    expiry_date DATE NOT NULL,
    quantity DECIMAL(19, 4) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_inventory_batches_shop_expiry (shop_id, expiry_date),
    KEY ix_inventory_batches_shop_product (shop_id, product_id),
    UNIQUE KEY uq_inventory_batches_purchase_line (shop_id, purchase_item_id),
    CONSTRAINT chk_inventory_batches_quantity_positive CHECK (quantity > 0),
    CONSTRAINT fk_inventory_batches_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_inventory_batches_product FOREIGN KEY (shop_id, product_id) REFERENCES products (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_inventory_batches_purchase_item FOREIGN KEY (shop_id, purchase_item_id, product_id)
        REFERENCES purchase_items (shop_id, id, product_id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
