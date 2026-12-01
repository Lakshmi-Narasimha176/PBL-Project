ALTER TABLE products
    ADD COLUMN category VARCHAR(100) NULL,
    ADD COLUMN purchase_price DECIMAL(19, 4) NULL,
    ADD COLUMN low_stock_threshold DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
    ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE,
    ADD CONSTRAINT chk_products_purchase_price_nonnegative
        CHECK (purchase_price IS NULL OR purchase_price >= 0),
    ADD CONSTRAINT chk_products_low_stock_threshold_nonnegative
        CHECK (low_stock_threshold >= 0);

ALTER TABLE stock_movements
    ADD COLUMN reason VARCHAR(255) NULL,
    DROP CHECK chk_stock_movements_type,
    ADD CONSTRAINT chk_stock_movements_type
        CHECK (movement_type IN ('PURCHASE', 'SALE', 'ADJUSTMENT', 'RETURN', 'OPENING')),
    DROP CHECK chk_stock_movements_nonzero_delta,
    ADD CONSTRAINT chk_stock_movements_nonzero_delta
        CHECK (
            (movement_type = 'OPENING' AND quantity_delta >= 0)
            OR (movement_type <> 'OPENING' AND quantity_delta <> 0)
        ),
    DROP CHECK chk_stock_movements_source,
    ADD CONSTRAINT chk_stock_movements_source
        CHECK (
            (movement_type = 'PURCHASE' AND quantity_delta > 0
                AND purchase_item_id IS NOT NULL AND sale_item_id IS NULL)
            OR (movement_type = 'SALE' AND quantity_delta < 0
                AND purchase_item_id IS NULL AND sale_item_id IS NOT NULL)
            OR (movement_type = 'ADJUSTMENT'
                AND purchase_item_id IS NULL AND sale_item_id IS NULL)
            OR (movement_type = 'RETURN' AND (
                (quantity_delta < 0 AND purchase_item_id IS NOT NULL AND sale_item_id IS NULL)
                OR (quantity_delta > 0 AND purchase_item_id IS NULL AND sale_item_id IS NOT NULL)
            ))
            OR (movement_type = 'OPENING'
                AND purchase_item_id IS NULL AND sale_item_id IS NULL)
        );
