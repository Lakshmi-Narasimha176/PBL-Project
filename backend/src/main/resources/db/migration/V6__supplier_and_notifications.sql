ALTER TABLE suppliers
    ADD COLUMN contact_person VARCHAR(150) NULL,
    ADD COLUMN phone_number VARCHAR(32) NULL,
    ADD COLUMN email_address VARCHAR(255) NULL,
    ADD COLUMN full_address VARCHAR(255) NULL,
    ADD COLUMN city VARCHAR(100) NULL,
    ADD COLUMN state VARCHAR(100) NULL,
    ADD COLUMN pin_code VARCHAR(20) NULL,
    ADD COLUMN products_supplied VARCHAR(255) NULL,
    ADD COLUMN payment_terms VARCHAR(255) NULL,
    ADD COLUMN additional_notes VARCHAR(1000) NULL,
    ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE,
    ADD KEY ix_suppliers_shop_active_name (shop_id, active, name),
    ADD KEY ix_suppliers_shop_search (shop_id, phone_number, email_address);

CREATE TABLE notifications (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    type VARCHAR(32) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    severity VARCHAR(16) NOT NULL,
    related_entity_type VARCHAR(32) NULL,
    related_entity_id BIGINT NULL,
    deduplication_key VARCHAR(200) NULL,
    read_at TIMESTAMP(6) NULL,
    resolved_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_notifications_shop_created (shop_id, created_at),
    KEY ix_notifications_shop_read (shop_id, read_at),
    KEY ix_notifications_shop_type_resolved (shop_id, type, resolved_at),
    UNIQUE KEY uq_notifications_shop_dedup (shop_id, deduplication_key),
    CONSTRAINT fk_notifications_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
        ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT chk_notifications_severity CHECK (severity IN ('INFO', 'SUCCESS', 'WARNING', 'CRITICAL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
