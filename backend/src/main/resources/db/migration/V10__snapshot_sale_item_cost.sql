ALTER TABLE sale_items
    ADD COLUMN unit_cost_at_sale DECIMAL(19, 4) NULL;

ALTER TABLE sale_items
    ADD CONSTRAINT chk_sale_items_unit_cost_at_sale_nonnegative
        CHECK (unit_cost_at_sale IS NULL OR unit_cost_at_sale >= 0);
