CREATE TABLE market_prices (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    commodity VARCHAR(150) NOT NULL,
    market_area VARCHAR(120) NOT NULL,
    market_name VARCHAR(150) NOT NULL,
    price DECIMAL(19,4) NOT NULL,
    unit VARCHAR(32) NOT NULL,
    price_date DATE NOT NULL,
    source VARCHAR(150) NOT NULL,
    source_timestamp TIMESTAMP(6) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_market_prices_shop_commodity_area_date (shop_id, commodity, market_area, price_date),
    CONSTRAINT fk_market_prices_shop FOREIGN KEY (shop_id) REFERENCES shops (id),
    CONSTRAINT chk_market_price_positive CHECK (price >= 0)
);
