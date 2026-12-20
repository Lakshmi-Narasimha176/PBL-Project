ALTER TABLE purchase_items
    ADD COLUMN suggested_batch_number VARCHAR(100) NULL,
    ADD COLUMN suggested_expiry_date DATE NULL;
ALTER TABLE inventory_batches MODIFY COLUMN expiry_date DATE NULL;
