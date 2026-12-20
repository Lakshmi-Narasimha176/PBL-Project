-- Compatibility columns and allocation ledger for the release return service.
ALTER TABLE sale_returns
    ADD COLUMN IF NOT EXISTS reviewed_by_owner_id BIGINT NULL,
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMP(6) NULL,
    ADD COLUMN IF NOT EXISTS review_note VARCHAR(255) NULL;

ALTER TABLE sale_return_items
    ADD COLUMN IF NOT EXISTS requested_quantity DECIMAL(19,4) NULL,
    ADD COLUMN IF NOT EXISTS approved_quantity DECIMAL(19,4) NULL,
    ADD COLUMN IF NOT EXISTS subtotal_refunded DECIMAL(19,4) NULL,
    ADD COLUMN IF NOT EXISTS discount_reversed DECIMAL(19,4) NULL,
    ADD COLUMN IF NOT EXISTS tax_reversed DECIMAL(19,4) NULL;

CREATE TABLE IF NOT EXISTS sale_return_allocations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sale_return_item_id BIGINT NOT NULL,
    source_sale_batch_allocation_id BIGINT NOT NULL,
    inventory_batch_id BIGINT NULL,
    quantity DECIMAL(19,4) NOT NULL,
    unit_cost DECIMAL(19,4) NULL,
    disposition VARCHAR(20) NOT NULL,
    quarantine_reason VARCHAR(20) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_sale_return_allocations_source (shop_id, source_sale_batch_allocation_id),
    CONSTRAINT chk_sale_return_allocations_quantity CHECK (quantity > 0),
    CONSTRAINT chk_sale_return_allocations_disposition CHECK (disposition IN ('RESTOCKED', 'QUARANTINED')),
    CONSTRAINT fk_sale_return_allocations_item FOREIGN KEY (shop_id, sale_return_item_id)
        REFERENCES sale_return_items (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sale_return_allocations_source FOREIGN KEY (shop_id, source_sale_batch_allocation_id)
        REFERENCES sale_batch_allocations (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sale_return_allocations_batch FOREIGN KEY (shop_id, inventory_batch_id)
        REFERENCES inventory_batches (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE refund_transactions
    ADD COLUMN IF NOT EXISTS amount DECIMAL(19,4) NULL,
    ADD COLUMN IF NOT EXISTS failure_reason VARCHAR(255) NULL,
    ADD COLUMN IF NOT EXISTS approval_hash CHAR(64) NULL,
    ADD COLUMN IF NOT EXISTS settlement_key VARCHAR(100) NULL,
    ADD COLUMN IF NOT EXISTS settlement_hash CHAR(64) NULL,
    ADD COLUMN IF NOT EXISTS settled_by_owner_id BIGINT NULL,
    ADD COLUMN IF NOT EXISTS settled_at TIMESTAMP(6) NULL;

UPDATE refund_transactions SET amount = refund_amount WHERE amount IS NULL;
