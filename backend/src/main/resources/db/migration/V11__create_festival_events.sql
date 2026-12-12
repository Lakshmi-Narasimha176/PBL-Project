CREATE TABLE festival_events (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    name VARCHAR(150) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    demand_uplift DECIMAL(8,4) NOT NULL DEFAULT 0.0000,
    notes VARCHAR(1000) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_festival_events_shop_dates (shop_id, start_date, end_date),
    CONSTRAINT fk_festival_events_shop FOREIGN KEY (shop_id) REFERENCES shops (id),
    CONSTRAINT chk_festival_event_dates CHECK (end_date >= start_date),
    CONSTRAINT chk_festival_event_uplift CHECK (demand_uplift >= 0 AND demand_uplift <= 10)
);
