-- Add standard composite parent keys only when an exact unique key is absent.
SET @smartstock_v24_sale_item_key_exists = (
    SELECT COUNT(*) FROM (
        SELECT index_name FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'sale_items' AND non_unique = 0
        GROUP BY index_name
        HAVING COUNT(*) = 2 AND GROUP_CONCAT(column_name ORDER BY seq_in_index SEPARATOR ',') = 'shop_id,id'
    ) AS matching_keys
);
SET @smartstock_v24_sale_item_key_sql = IF(@smartstock_v24_sale_item_key_exists > 0, 'SELECT 1',
    'ALTER TABLE sale_items ADD UNIQUE KEY uq_sale_items_shop_id (shop_id,id)');
PREPARE smartstock_v24_sale_item_key_stmt FROM @smartstock_v24_sale_item_key_sql;
EXECUTE smartstock_v24_sale_item_key_stmt;
DEALLOCATE PREPARE smartstock_v24_sale_item_key_stmt;

SET @smartstock_v24_batch_key_exists = (
    SELECT COUNT(*) FROM (
        SELECT index_name FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'inventory_batches' AND non_unique = 0
        GROUP BY index_name
        HAVING COUNT(*) = 2 AND GROUP_CONCAT(column_name ORDER BY seq_in_index SEPARATOR ',') = 'shop_id,id'
    ) AS matching_keys
);
SET @smartstock_v24_batch_key_sql = IF(@smartstock_v24_batch_key_exists > 0, 'SELECT 1',
    'ALTER TABLE inventory_batches ADD UNIQUE KEY uq_inventory_batches_shop_id (shop_id,id)');
PREPARE smartstock_v24_batch_key_stmt FROM @smartstock_v24_batch_key_sql;
EXECUTE smartstock_v24_batch_key_stmt;
DEALLOCATE PREPARE smartstock_v24_batch_key_stmt;

CREATE TABLE IF NOT EXISTS sale_batch_allocations (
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
