ALTER TABLE sale_items ADD COLUMN cost_of_goods_sold DECIMAL(19, 4) NULL;

UPDATE sale_items
SET cost_of_goods_sold = ROUND(quantity * unit_cost_at_sale, 4)
WHERE unit_cost_at_sale IS NOT NULL;

ALTER TABLE sale_items
    ADD CONSTRAINT chk_sale_items_cost_of_goods_sold_nonnegative
    CHECK (cost_of_goods_sold IS NULL OR cost_of_goods_sold >= 0);
