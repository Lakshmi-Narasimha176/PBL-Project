CREATE TABLE supplier_product_quotes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    supplier_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    unit_price DECIMAL(19, 4) NOT NULL,
    available_quantity DECIMAL(19, 4) NOT NULL,
    lead_time_days INT NOT NULL,
    quote_date DATE NOT NULL,
    valid_until DATE NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_supplier_quotes_shop_product_date (shop_id, product_id, quote_date),
    KEY ix_supplier_quotes_shop_supplier_date (shop_id, supplier_id, quote_date),
    CONSTRAINT chk_supplier_quotes_unit_price CHECK (unit_price >= 0),
    CONSTRAINT chk_supplier_quotes_available_quantity CHECK (available_quantity >= 0),
    CONSTRAINT chk_supplier_quotes_lead_time CHECK (lead_time_days BETWEEN 1 AND 365),
    CONSTRAINT chk_supplier_quotes_validity CHECK (valid_until IS NULL OR valid_until >= quote_date),
    CONSTRAINT fk_supplier_quotes_supplier FOREIGN KEY (shop_id, supplier_id)
        REFERENCES suppliers (shop_id, id),
    CONSTRAINT fk_supplier_quotes_product FOREIGN KEY (shop_id, product_id)
        REFERENCES products (shop_id, id)
);
