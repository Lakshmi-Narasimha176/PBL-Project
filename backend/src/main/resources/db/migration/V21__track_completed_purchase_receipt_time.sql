ALTER TABLE purchases
    ADD COLUMN ordered_at TIMESTAMP(6) NULL AFTER purchased_at,
    ADD COLUMN received_at TIMESTAMP(6) NULL AFTER ordered_at;
