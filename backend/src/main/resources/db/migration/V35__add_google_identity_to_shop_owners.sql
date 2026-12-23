ALTER TABLE shop_owners
    ADD COLUMN google_subject VARCHAR(255) NULL;

CREATE UNIQUE INDEX uq_shop_owners_google_subject
    ON shop_owners (google_subject);
