ALTER TABLE purchases
    ADD COLUMN status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
    ADD COLUMN invoice_number VARCHAR(100) NULL,
    ADD COLUMN invoice_date DATE NULL,
    ADD COLUMN payment_status VARCHAR(16) NOT NULL DEFAULT 'UNPAID',
    ADD COLUMN payment_method VARCHAR(32) NULL,
    ADD COLUMN notes VARCHAR(1000) NULL,
    ADD COLUMN subtotal DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
    ADD COLUMN discount_amount DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
    ADD COLUMN tax_amount DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
    ADD COLUMN additional_charges DECIMAL(19, 4) NOT NULL DEFAULT 0.0000;

ALTER TABLE purchases
    ADD KEY ix_purchases_shop_status_date (shop_id, status, purchased_at),
    ADD KEY ix_purchases_shop_invoice (shop_id, invoice_number);

ALTER TABLE purchases
    ADD CONSTRAINT chk_purchases_status CHECK (status IN ('DRAFT', 'ORDERED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CANCELLED')),
    ADD CONSTRAINT chk_purchases_payment_status CHECK (payment_status IN ('UNPAID', 'PARTIAL', 'PAID')),
    ADD CONSTRAINT chk_purchases_subtotal_nonnegative CHECK (subtotal >= 0),
    ADD CONSTRAINT chk_purchases_discount_nonnegative CHECK (discount_amount >= 0),
    ADD CONSTRAINT chk_purchases_tax_nonnegative CHECK (tax_amount >= 0),
    ADD CONSTRAINT chk_purchases_charges_nonnegative CHECK (additional_charges >= 0);

ALTER TABLE purchase_items
    ADD COLUMN received_quantity DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
    ADD COLUMN discount_amount DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
    ADD COLUMN tax_rate DECIMAL(9, 4) NOT NULL DEFAULT 0.0000,
    ADD COLUMN tax_amount DECIMAL(19, 4) NOT NULL DEFAULT 0.0000;

ALTER TABLE purchase_items
    ADD CONSTRAINT chk_purchase_items_received_quantity CHECK (received_quantity >= 0 AND received_quantity <= quantity),
    ADD CONSTRAINT chk_purchase_items_discount_nonnegative CHECK (discount_amount >= 0),
    ADD CONSTRAINT chk_purchase_items_tax_rate_nonnegative CHECK (tax_rate >= 0),
    ADD CONSTRAINT chk_purchase_items_tax_nonnegative CHECK (tax_amount >= 0);
