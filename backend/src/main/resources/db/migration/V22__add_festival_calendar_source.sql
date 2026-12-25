-- TiDB compatibility: add columns separately; do not position a new
-- column after another column introduced in the same ALTER TABLE.
ALTER TABLE festival_events ADD COLUMN source_name VARCHAR(80) NULL;
ALTER TABLE festival_events ADD COLUMN source_key VARCHAR(200) NULL;

ALTER TABLE festival_events
    ADD UNIQUE KEY uq_festival_events_shop_source (shop_id, source_key);
