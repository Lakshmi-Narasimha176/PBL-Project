ALTER TABLE festival_events
    ADD COLUMN source_name VARCHAR(80) NULL AFTER notes,
    ADD COLUMN source_key VARCHAR(200) NULL AFTER source_name;

ALTER TABLE festival_events
    ADD COLUMN regional_name VARCHAR(150) NULL,
    ADD COLUMN source_revision VARCHAR(80) NULL,
    ADD COLUMN source_start_date DATE NULL,
    ADD COLUMN source_end_date DATE NULL,
    ADD COLUMN date_status VARCHAR(32) NOT NULL DEFAULT 'OWNER_ENTERED',
    ADD COLUMN date_tentative BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN date_scope VARCHAR(24) NOT NULL DEFAULT 'SHOP_LOCAL',
    ADD COLUMN calendar_date_notes VARCHAR(1000) NULL;

UPDATE festival_events
SET source_start_date = start_date,
    source_end_date = end_date,
    date_status = CASE WHEN source_name IS NULL THEN 'OWNER_ENTERED' ELSE 'PROVIDER_CANDIDATE' END,
    date_scope = CASE WHEN state IS NULL THEN 'NATIONAL' WHEN city IS NULL THEN 'STATE_UT' ELSE 'LOCALITY' END
WHERE source_start_date IS NULL;
