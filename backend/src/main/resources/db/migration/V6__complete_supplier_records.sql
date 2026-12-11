ALTER TABLE suppliers
    ADD COLUMN contact_person VARCHAR(150) NOT NULL DEFAULT '',
    ADD COLUMN phone_number VARCHAR(32) NOT NULL DEFAULT '',
    ADD COLUMN email_address VARCHAR(254) NOT NULL DEFAULT '',
    ADD COLUMN full_address VARCHAR(255) NOT NULL DEFAULT '',
    ADD COLUMN city VARCHAR(100) NOT NULL DEFAULT '',
    ADD COLUMN state VARCHAR(100) NOT NULL DEFAULT '',
    ADD COLUMN pin_code VARCHAR(16) NOT NULL DEFAULT '',
    ADD COLUMN products_supplied VARCHAR(500) NOT NULL DEFAULT '',
    ADD COLUMN payment_terms VARCHAR(64) NOT NULL DEFAULT '',
    ADD COLUMN additional_notes VARCHAR(1000) NOT NULL DEFAULT '',
    ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;

CREATE INDEX ix_suppliers_shop_active_name ON suppliers (shop_id, active, name);
CREATE INDEX ix_suppliers_shop_search ON suppliers (shop_id, phone_number, email_address);
