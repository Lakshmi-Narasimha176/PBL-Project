ALTER TABLE inventory_batches
    MODIFY COLUMN expiry_date DATE NULL,
    ADD COLUMN unit_cost DECIMAL(19, 4) NULL,
    ADD UNIQUE KEY uq_inventory_batches_shop_id (shop_id, id);

ALTER TABLE sale_items
    ADD UNIQUE KEY uq_sale_items_shop_id (shop_id, id);

CREATE TABLE sale_item_cost_allocations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sale_item_id BIGINT NOT NULL,
    inventory_batch_id BIGINT NULL,
    allocated_quantity DECIMAL(19, 4) NOT NULL,
    unit_cost DECIMAL(19, 4) NULL,
    cost_source VARCHAR(32) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_sale_cost_allocations_item (shop_id, sale_item_id),
    CONSTRAINT chk_sale_cost_allocations_quantity CHECK (allocated_quantity > 0),
    CONSTRAINT chk_sale_cost_allocations_cost CHECK (unit_cost IS NULL OR unit_cost >= 0),
    CONSTRAINT fk_sale_cost_allocations_item FOREIGN KEY (shop_id, sale_item_id)
        REFERENCES sale_items (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sale_cost_allocations_batch FOREIGN KEY (shop_id, inventory_batch_id)
        REFERENCES inventory_batches (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
