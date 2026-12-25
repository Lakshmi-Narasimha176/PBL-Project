ALTER TABLE festival_events
    ADD COLUMN source_name VARCHAR(80) NULL AFTER notes,
    ADD COLUMN source_key VARCHAR(200) NULL AFTER source_name;

ALTER TABLE festival_events
    ADD UNIQUE KEY uq_festival_events_shop_source (shop_id, source_key);
