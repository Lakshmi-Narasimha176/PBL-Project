-- MySQL requires a referenced composite key to have a matching index. The
-- existing batch indexes cover shop/product and shop/expiry, but not shop/id.
ALTER TABLE inventory_batches
    ADD KEY ix_inventory_batches_shop_id (shop_id, id);

CREATE TABLE sale_batch_allocations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sale_item_id BIGINT NOT NULL,
    inventory_batch_id BIGINT NULL,
    quantity DECIMAL(19,4) NOT NULL,
    unit_cost DECIMAL(19,4) NULL,
    allocation_type VARCHAR(24) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_sale_batch_allocations_line (shop_id, sale_item_id),
    CONSTRAINT fk_sale_batch_allocations_item FOREIGN KEY (shop_id, sale_item_id)
        REFERENCES sale_items (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sale_batch_allocations_batch FOREIGN KEY (shop_id, inventory_batch_id)
        REFERENCES inventory_batches (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_sale_batch_allocation_quantity CHECK (quantity > 0),
    CONSTRAINT chk_sale_batch_allocation_cost CHECK (unit_cost IS NULL OR unit_cost >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
