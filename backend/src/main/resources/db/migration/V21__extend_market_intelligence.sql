-- TiDB compatibility: add columns individually without AFTER references
-- to columns introduced in the same ALTER TABLE statement.
ALTER TABLE market_prices ADD COLUMN min_price DECIMAL(19, 4) NULL;
ALTER TABLE market_prices ADD COLUMN max_price DECIMAL(19, 4) NULL;
ALTER TABLE market_prices ADD COLUMN arrival_quantity DECIMAL(19, 4) NULL;
ALTER TABLE market_prices ADD COLUMN arrival_unit VARCHAR(32) NULL;
ALTER TABLE market_prices ADD COLUMN product_type VARCHAR(32) NOT NULL DEFAULT 'COMMODITY';
ALTER TABLE market_prices ADD COLUMN brand VARCHAR(120) NULL;
ALTER TABLE market_prices ADD COLUMN pack_size VARCHAR(64) NULL;

CREATE INDEX ix_market_prices_shop_date ON market_prices (shop_id, price_date);

CREATE TABLE market_bulletins (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    commodity VARCHAR(150) NOT NULL,
    market_area VARCHAR(120) NOT NULL,
    market_name VARCHAR(150) NULL,
    bulletin_type VARCHAR(40) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    arrival_quantity DECIMAL(19, 4) NULL,
    arrival_change_percent DECIMAL(10, 2) NULL,
    summary VARCHAR(500) NOT NULL,
    source VARCHAR(150) NOT NULL,
    published_at TIMESTAMP(6) NOT NULL,
    dedup_key VARCHAR(200) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_market_bulletins_shop_dedup (shop_id, dedup_key),
    KEY ix_market_bulletins_shop_published (shop_id, published_at),
    CONSTRAINT fk_market_bulletins_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
);

CREATE TABLE market_price_predictions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    commodity VARCHAR(150) NOT NULL,
    market_area VARCHAR(120) NOT NULL,
    market_name VARCHAR(150) NULL,
    unit VARCHAR(32) NOT NULL,
    predicted_direction VARCHAR(20) NOT NULL,
    predicted_change_percent DECIMAL(10, 2) NOT NULL,
    baseline_price DECIMAL(19, 4) NOT NULL,
    predicted_price DECIMAL(19, 4) NOT NULL,
    estimated_days_to_increase INT NULL,
    expected_increase_date DATE NULL,
    target_horizon_date DATE NOT NULL,
    confidence VARCHAR(20) NOT NULL,
    freshness_hours INT NULL,
    sources_summary VARCHAR(255) NOT NULL,
    evidence_summary VARCHAR(1000) NOT NULL,
    validation_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    actual_price DECIMAL(19, 4) NULL,
    actual_change_percent DECIMAL(10, 2) NULL,
    prediction_error_percent DECIMAL(10, 2) NULL,
    direction_accurate BOOLEAN NULL,
    validated_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_market_predictions_shop_status (shop_id, validation_status, commodity, market_area),
    CONSTRAINT fk_market_predictions_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
);

CREATE TABLE market_sync_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    source_name VARCHAR(100) NOT NULL,
    sync_mode VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    records_imported INT NOT NULL DEFAULT 0,
    markets_discovered INT NOT NULL DEFAULT 0,
    products_matched INT NOT NULL DEFAULT 0,
    detail_message VARCHAR(500) NULL,
    synced_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY ix_market_sync_logs_shop_synced (shop_id, synced_at),
    CONSTRAINT fk_market_sync_logs_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
);
