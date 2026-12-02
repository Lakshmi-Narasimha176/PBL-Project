ALTER TABLE sales
    ADD COLUMN subtotal DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
    ADD COLUMN discount_amount DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
    ADD COLUMN tax_rate DECIMAL(9, 4) NOT NULL DEFAULT 0.0000,
    ADD COLUMN tax_amount DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
    ADD COLUMN payment_method VARCHAR(32) NULL;

ALTER TABLE sales
    ADD CONSTRAINT chk_sales_subtotal_nonnegative CHECK (subtotal >= 0),
    ADD CONSTRAINT chk_sales_discount_nonnegative CHECK (discount_amount >= 0),
    ADD CONSTRAINT chk_sales_tax_rate_nonnegative CHECK (tax_rate >= 0),
    ADD CONSTRAINT chk_sales_tax_amount_nonnegative CHECK (tax_amount >= 0);
