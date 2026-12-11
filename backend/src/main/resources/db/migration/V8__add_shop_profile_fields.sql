-- V8: extend shop_owners with phone/email and shops with category, city, state, pin_code
-- These fields support the persistent shop profile settings.

ALTER TABLE shops
    ADD COLUMN phone_number VARCHAR(20) NULL AFTER location,
    ADD COLUMN email_address VARCHAR(254) NULL AFTER phone_number,
    ADD COLUMN shop_category VARCHAR(100) NULL AFTER email_address,
    ADD COLUMN full_address VARCHAR(500) NULL AFTER shop_category,
    ADD COLUMN city VARCHAR(100) NULL AFTER full_address,
    ADD COLUMN state VARCHAR(100) NULL AFTER city,
    ADD COLUMN pin_code VARCHAR(10) NULL AFTER state;
