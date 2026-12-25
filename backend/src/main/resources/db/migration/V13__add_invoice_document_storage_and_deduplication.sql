ALTER TABLE purchases
    ADD COLUMN invoice_fingerprint CHAR(64) NULL;

ALTER TABLE purchases
    ADD UNIQUE KEY uq_purchases_shop_invoice_fingerprint (shop_id, invoice_fingerprint);

CREATE TABLE invoice_documents (
    id BIGINT NOT NULL AUTO_INCREMENT,
    shop_id BIGINT NOT NULL,
    purchase_id BIGINT NOT NULL,
    storage_key CHAR(36) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(64) NOT NULL,
    file_size BIGINT NOT NULL,
    sha256 CHAR(64) NOT NULL,
    uploaded_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_invoice_document_shop_purchase (shop_id, purchase_id),
    UNIQUE KEY uq_invoice_document_storage_key (storage_key),
    KEY ix_invoice_document_shop_hash (shop_id, sha256),
    CONSTRAINT fk_invoice_document_shop FOREIGN KEY (shop_id) REFERENCES shops (id),
    CONSTRAINT fk_invoice_document_purchase FOREIGN KEY (shop_id, purchase_id) REFERENCES purchases (shop_id, id)
);
