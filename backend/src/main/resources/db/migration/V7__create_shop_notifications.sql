CREATE TABLE notifications (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    notification_type VARCHAR(40) NOT NULL,
    title VARCHAR(180) NOT NULL,
    message VARCHAR(1200) NOT NULL,
    severity VARCHAR(16) NOT NULL,
    related_entity_type VARCHAR(32) NULL,
    related_entity_id BIGINT NULL,
    deduplication_key VARCHAR(150) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    read_at TIMESTAMP(6) NULL,
    resolved_at TIMESTAMP(6) NULL,
    PRIMARY KEY (id),
    KEY ix_notifications_shop_created (shop_id, created_at, id),
    KEY ix_notifications_shop_unread (shop_id, read_at, resolved_at),
    UNIQUE KEY uq_notifications_shop_dedupe (shop_id, deduplication_key),
    CONSTRAINT fk_notifications_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_notifications_type CHECK (notification_type IN
        ('LOW_STOCK','OUT_OF_STOCK','EXPIRY_WARNING','PURCHASE_CREATED','PURCHASE_STATUS',
         'SUPPLIER_ALERT','STOCK_ADJUSTMENT','AI_RECOMMENDATION','SYSTEM')),
    CONSTRAINT chk_notifications_severity CHECK (severity IN ('CRITICAL','WARNING','INFORMATION')),
    CONSTRAINT chk_notifications_title_nonblank CHECK (CHAR_LENGTH(TRIM(title)) > 0),
    CONSTRAINT chk_notifications_message_nonblank CHECK (CHAR_LENGTH(TRIM(message)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
