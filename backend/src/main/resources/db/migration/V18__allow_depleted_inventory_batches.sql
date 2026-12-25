ALTER TABLE inventory_batches
    DROP CHECK chk_inventory_batches_quantity_positive;

ALTER TABLE inventory_batches
    ADD CONSTRAINT chk_inventory_batches_quantity_nonnegative CHECK (quantity >= 0);
