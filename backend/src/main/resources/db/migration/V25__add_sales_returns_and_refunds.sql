CREATE TABLE sale_returns (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sale_id BIGINT NOT NULL,
    owner_id BIGINT NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    reason VARCHAR(255) NOT NULL,
    review_note VARCHAR(255) NULL,
    reviewed_by_owner_id BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    reviewed_at TIMESTAMP(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_sale_returns_shop_id (shop_id, id),
    UNIQUE KEY uq_sale_returns_idempotency (shop_id, idempotency_key),
    KEY ix_sale_returns_sale_status (shop_id, sale_id, status),
    CONSTRAINT chk_sale_returns_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT fk_sale_returns_sale FOREIGN KEY (shop_id, sale_id) REFERENCES sales (shop_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sale_return_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sale_return_id BIGINT NOT NULL,
    sale_item_id BIGINT NOT NULL,
    requested_quantity DECIMAL(19,4) NOT NULL,
    approved_quantity DECIMAL(19,4) NULL,
    subtotal_refunded DECIMAL(19,4) NULL,
    discount_reversed DECIMAL(19,4) NULL,
    tax_reversed DECIMAL(19,4) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_sale_return_items_shop_id (shop_id, id),
    UNIQUE KEY uq_sale_return_items_line (shop_id, sale_return_id, sale_item_id),
    KEY ix_sale_return_items_sale_line (shop_id, sale_item_id),
    CONSTRAINT chk_sale_return_items_requested CHECK (requested_quantity > 0),
    CONSTRAINT chk_sale_return_items_approved CHECK (approved_quantity IS NULL OR approved_quantity >= 0),
    CONSTRAINT fk_sale_return_items_return FOREIGN KEY (shop_id, sale_return_id)
        REFERENCES sale_returns (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sale_return_items_sale_line FOREIGN KEY (shop_id, sale_item_id)
        REFERENCES sale_items (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE sale_batch_allocations
    ADD UNIQUE KEY uq_sale_batch_allocations_shop_id (shop_id, id);

CREATE TABLE sale_return_allocations (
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
    CONSTRAINT chk_sale_return_allocations_quarantine CHECK (
        (disposition = 'RESTOCKED' AND quarantine_reason IS NULL)
        OR (disposition = 'QUARANTINED' AND quarantine_reason IN ('DAMAGED','EXPIRED','NON_SALEABLE','UNTRACEABLE'))
    ),
    CONSTRAINT fk_sale_return_allocations_item FOREIGN KEY (shop_id, sale_return_item_id)
        REFERENCES sale_return_items (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sale_return_allocations_source FOREIGN KEY (shop_id, source_sale_batch_allocation_id)
        REFERENCES sale_batch_allocations (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sale_return_allocations_batch FOREIGN KEY (shop_id, inventory_batch_id)
        REFERENCES inventory_batches (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE refund_transactions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    sale_return_id BIGINT NOT NULL,
    owner_id BIGINT NOT NULL,
    amount DECIMAL(19,4) NOT NULL,
    payment_method VARCHAR(32) NOT NULL,
    status VARCHAR(16) NOT NULL,
    reason VARCHAR(255) NOT NULL,
    external_reference VARCHAR(128) NULL,
    idempotency_key VARCHAR(100) NOT NULL,
    approval_hash CHAR(64) NOT NULL,
    settlement_key VARCHAR(100) NULL,
    settlement_hash CHAR(64) NULL,
    failure_reason VARCHAR(255) NULL,
    failed_by_owner_id BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    settled_at TIMESTAMP(6) NULL,
    settled_by_owner_id BIGINT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_refund_transactions_shop_id (shop_id, id),
    UNIQUE KEY uq_refund_transactions_return (shop_id, sale_return_id),
    UNIQUE KEY uq_refund_transactions_idempotency (shop_id, idempotency_key),
    UNIQUE KEY uq_refund_transactions_settlement_key (shop_id, settlement_key),
    CONSTRAINT chk_refund_transactions_amount CHECK (amount >= 0),
    CONSTRAINT chk_refund_transactions_status CHECK (status IN ('PENDING', 'SETTLED', 'FAILED')),
    CONSTRAINT fk_refund_transactions_return FOREIGN KEY (shop_id, sale_return_id)
        REFERENCES sale_returns (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
