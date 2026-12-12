CREATE TABLE festival_events (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    event_name VARCHAR(120) NOT NULL,
    state VARCHAR(100) NULL,
    city VARCHAR(100) NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_festival_events_shop_id_id (shop_id, id),
    KEY ix_festival_events_shop_dates (shop_id, start_date, end_date),
    CONSTRAINT chk_festival_events_date_order CHECK (end_date >= start_date),
    CONSTRAINT fk_festival_events_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE festival_event_products (
    festival_event_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    PRIMARY KEY (festival_event_id, product_id),
    KEY ix_festival_event_products_product (product_id),
    CONSTRAINT fk_festival_event_products_event FOREIGN KEY (festival_event_id) REFERENCES festival_events (id)
        ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_festival_event_products_product FOREIGN KEY (product_id) REFERENCES products (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
