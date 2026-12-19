ALTER TABLE festival_events
    ADD COLUMN date_confidence VARCHAR(12) NOT NULL DEFAULT 'UNRATED' AFTER date_status;

UPDATE festival_events
SET date_confidence = CASE
    WHEN date_status = 'OWNER_OVERRIDE' THEN 'HIGH'
    WHEN date_status = 'TENTATIVE' OR date_tentative = TRUE THEN 'LOW'
    WHEN source_name IS NOT NULL THEN 'MEDIUM'
    ELSE 'UNRATED'
END;
