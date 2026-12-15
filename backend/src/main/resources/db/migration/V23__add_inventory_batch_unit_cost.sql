ALTER TABLE inventory_batches
    ADD COLUMN unit_cost DECIMAL(19, 4) NULL AFTER quantity;

-- Existing batches have no reliable receipt-line cost, so keep the value NULL.
-- Sales falling back to this legacy stock retain the catalogue cost snapshot.
