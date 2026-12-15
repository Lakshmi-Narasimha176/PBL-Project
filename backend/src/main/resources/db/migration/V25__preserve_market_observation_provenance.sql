ALTER TABLE market_prices
    ADD COLUMN normalized_price DECIMAL(19, 4) NULL,
    ADD COLUMN normalized_unit VARCHAR(32) NULL,
    ADD COLUMN normalization_factor DECIMAL(19, 8) NULL,
    ADD COLUMN normalization_rule_version VARCHAR(40) NULL,
    ADD COLUMN source_record_id VARCHAR(200) NULL,
    ADD COLUMN price_definition VARCHAR(64) NULL,
    ADD COLUMN state_name VARCHAR(100) NULL,
    ADD COLUMN currency VARCHAR(3) NOT NULL DEFAULT 'INR';

CREATE INDEX ix_market_prices_source_record ON market_prices (shop_id, source, source_record_id);
