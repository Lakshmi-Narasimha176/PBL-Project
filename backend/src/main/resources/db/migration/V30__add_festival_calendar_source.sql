ALTER TABLE festival_events
    ADD UNIQUE KEY uq_festival_events_shop_source (shop_id, source_key);
