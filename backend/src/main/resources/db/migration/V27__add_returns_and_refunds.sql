ALTER TABLE sale_items
    ADD COLUMN returned_quantity DECIMAL(19, 4) NOT NULL DEFAULT 0.0000 AFTER quantity;

ALTER TABLE sale_items
    ADD CONSTRAINT chk_sale_items_returned_quantity_bounds CHECK (returned_quantity >= 0.0000 AND returned_quantity <= quantity);

CREATE TABLE sale_returns (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sale_id BIGINT NOT NULL,
    owner_id BIGINT NOT NULL,
    return_type VARCHAR(16) NOT NULL,
    status VARCHAR(24) NOT NULL,
    reason VARCHAR(255) NOT NULL,
    notes VARCHAR(500) NULL,
    subtotal_amount DECIMAL(19, 4) NOT NULL,
    discount_amount DECIMAL(19, 4) NOT NULL,
    tax_amount DECIMAL(19, 4) NOT NULL,
    total_refund_amount DECIMAL(19, 4) NOT NULL,
    cogs_reversed DECIMAL(19, 4) NULL,
    cost_complete BOOLEAN NOT NULL DEFAULT TRUE,
    idempotency_key VARCHAR(128) NULL,
    request_hash VARCHAR(64) NULL,
    approved_by_owner_id BIGINT NULL,
    approved_at TIMESTAMP(6) NULL,
    rejected_by_owner_id BIGINT NULL,
    rejected_at TIMESTAMP(6) NULL,
    rejection_reason VARCHAR(255) NULL,
    settled_by_owner_id BIGINT NULL,
    settled_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_sale_returns_shop_id_id (shop_id, id),
    UNIQUE KEY uq_sale_returns_shop_idempotency (shop_id, idempotency_key),
    KEY ix_sale_returns_shop_sale (shop_id, sale_id),
    KEY ix_sale_returns_shop_status_created (shop_id, status, created_at),
    CONSTRAINT chk_sale_returns_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'SETTLED')),
    CONSTRAINT chk_sale_returns_type CHECK (return_type IN ('FULL', 'PARTIAL')),
    CONSTRAINT chk_sale_returns_amounts CHECK (
        subtotal_amount >= 0 AND discount_amount >= 0 AND tax_amount >= 0
        AND total_refund_amount >= 0 AND (cogs_reversed IS NULL OR cogs_reversed >= 0)
    ),
    CONSTRAINT fk_sale_returns_sale FOREIGN KEY (shop_id, sale_id) REFERENCES sales (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sale_returns_owner FOREIGN KEY (owner_id) REFERENCES shop_owners (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sale_return_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sale_return_id BIGINT NOT NULL,
    sale_item_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    quantity DECIMAL(19, 4) NOT NULL,
    unit VARCHAR(32) NOT NULL,
    unit_price DECIMAL(19, 4) NOT NULL,
    gross_amount DECIMAL(19, 4) NOT NULL,
    discount_amount DECIMAL(19, 4) NOT NULL,
    tax_amount DECIMAL(19, 4) NOT NULL,
    refund_amount DECIMAL(19, 4) NOT NULL,
    item_condition VARCHAR(24) NOT NULL,
    disposition VARCHAR(24) NOT NULL,
    restocked_quantity DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
    quarantined_quantity DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
    cogs_reversed DECIMAL(19, 4) NULL,
    cost_complete BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_sale_return_items_shop_id_id (shop_id, id),
    UNIQUE KEY uq_sale_return_items_line (shop_id, sale_return_id, sale_item_id),
    KEY ix_sale_return_items_sale_item (shop_id, sale_item_id),
    CONSTRAINT chk_return_items_qty CHECK (quantity > 0 AND restocked_quantity >= 0 AND quarantined_quantity >= 0),
    CONSTRAINT chk_return_items_condition CHECK (item_condition IN ('SALEABLE', 'DAMAGED', 'EXPIRED', 'NON_SALEABLE')),
    CONSTRAINT chk_return_items_disposition CHECK (disposition IN ('PENDING', 'RESTOCKED', 'QUARANTINED', 'MIXED')),
    CONSTRAINT fk_return_items_return FOREIGN KEY (shop_id, sale_return_id) REFERENCES sale_returns (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_return_items_sale_item FOREIGN KEY (shop_id, sale_item_id, product_id)
        REFERENCES sale_items (shop_id, id, product_id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sale_return_batch_allocations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sale_return_item_id BIGINT NOT NULL,
    sale_item_cost_allocation_id BIGINT NULL,
    inventory_batch_id BIGINT NULL,
    allocated_quantity DECIMAL(19, 4) NOT NULL,
    disposition VARCHAR(24) NOT NULL,
    unit_cost DECIMAL(19, 4) NULL,
    cogs_reversed DECIMAL(19, 4) NULL,
    cost_source VARCHAR(32) NOT NULL,
    disposition_reason VARCHAR(255) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_return_batch_alloc_item (shop_id, sale_return_item_id),
    KEY ix_return_batch_alloc_sale_alloc (shop_id, sale_item_cost_allocation_id),
    CONSTRAINT chk_return_batch_alloc_qty CHECK (allocated_quantity > 0),
    CONSTRAINT chk_return_batch_alloc_cost CHECK (unit_cost IS NULL OR unit_cost >= 0),
    CONSTRAINT chk_return_batch_alloc_cogs CHECK (cogs_reversed IS NULL OR cogs_reversed >= 0),
    CONSTRAINT chk_return_batch_alloc_disposition CHECK (disposition IN ('PENDING', 'RESTOCKED', 'QUARANTINED')),
    CONSTRAINT fk_return_batch_alloc_item FOREIGN KEY (shop_id, sale_return_item_id)
        REFERENCES sale_return_items (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_return_batch_alloc_sale_alloc FOREIGN KEY (sale_item_cost_allocation_id)
        REFERENCES sale_item_cost_allocations (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_return_batch_alloc_batch FOREIGN KEY (shop_id, inventory_batch_id)
        REFERENCES inventory_batches (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE quarantined_inventory (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    sale_return_id BIGINT NOT NULL,
    sale_return_item_id BIGINT NOT NULL,
    inventory_batch_id BIGINT NULL,
    quantity DECIMAL(19, 4) NOT NULL,
    unit VARCHAR(32) NOT NULL,
    quarantine_condition VARCHAR(24) NOT NULL,
    unit_cost DECIMAL(19, 4) NULL,
    reason VARCHAR(255) NOT NULL,
    quarantined_at TIMESTAMP(6) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_quarantined_shop_product (shop_id, product_id, quarantined_at),
    CONSTRAINT chk_quarantined_qty CHECK (quantity > 0),
    CONSTRAINT chk_quarantined_condition CHECK (quarantine_condition IN ('DAMAGED', 'EXPIRED', 'NON_SALEABLE')),
    CONSTRAINT fk_quarantined_product FOREIGN KEY (shop_id, product_id) REFERENCES products (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_quarantined_return FOREIGN KEY (shop_id, sale_return_id) REFERENCES sale_returns (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_quarantined_return_item FOREIGN KEY (shop_id, sale_return_item_id)
        REFERENCES sale_return_items (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE refund_transactions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sale_id BIGINT NOT NULL,
    sale_return_id BIGINT NOT NULL,
    owner_id BIGINT NOT NULL,
    refund_amount DECIMAL(19, 4) NOT NULL,
    payment_method VARCHAR(32) NOT NULL,
    status VARCHAR(24) NOT NULL,
    reason VARCHAR(255) NOT NULL,
    external_reference VARCHAR(120) NULL,
    idempotency_key VARCHAR(128) NULL,
    recorded_at TIMESTAMP(6) NOT NULL,
    approved_by_owner_id BIGINT NULL,
    approved_at TIMESTAMP(6) NULL,
    rejected_by_owner_id BIGINT NULL,
    rejected_at TIMESTAMP(6) NULL,
    settled_by_owner_id BIGINT NULL,
    settled_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_refund_tx_shop_idempotency (shop_id, idempotency_key),
    KEY ix_refund_tx_shop_sale (shop_id, sale_id),
    KEY ix_refund_tx_shop_status (shop_id, status, recorded_at),
    CONSTRAINT chk_refund_tx_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'SETTLED')),
    CONSTRAINT chk_refund_tx_amount CHECK (refund_amount >= 0),
    CONSTRAINT fk_refund_tx_sale FOREIGN KEY (shop_id, sale_id) REFERENCES sales (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_refund_tx_return FOREIGN KEY (shop_id, sale_return_id) REFERENCES sale_returns (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_refund_tx_owner FOREIGN KEY (owner_id) REFERENCES shop_owners (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
