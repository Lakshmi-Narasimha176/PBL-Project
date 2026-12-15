-- Strengthen tenant isolation for audit records created by V27.
-- Existing V27 records are expected to refer to the owning shop's owner and allocations.
ALTER TABLE shop_owners
    ADD UNIQUE KEY uq_shop_owners_shop_owner (shop_id, id);

ALTER TABLE sale_item_cost_allocations
    ADD UNIQUE KEY uq_sale_cost_allocations_shop_id (shop_id, id);

ALTER TABLE sale_returns
    DROP FOREIGN KEY fk_sale_returns_owner,
    ADD CONSTRAINT fk_sale_returns_owner_tenant FOREIGN KEY (shop_id, owner_id)
        REFERENCES shop_owners (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    ADD CONSTRAINT fk_sale_returns_approved_owner_tenant FOREIGN KEY (shop_id, approved_by_owner_id)
        REFERENCES shop_owners (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    ADD CONSTRAINT fk_sale_returns_rejected_owner_tenant FOREIGN KEY (shop_id, rejected_by_owner_id)
        REFERENCES shop_owners (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    ADD CONSTRAINT fk_sale_returns_settled_owner_tenant FOREIGN KEY (shop_id, settled_by_owner_id)
        REFERENCES shop_owners (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    ADD CONSTRAINT chk_sale_return_item_totals CHECK (
        discount_amount <= subtotal_amount
        AND total_refund_amount = subtotal_amount - discount_amount + tax_amount
    );

ALTER TABLE sale_return_items
    ADD CONSTRAINT chk_return_items_disposition_qty CHECK (
        restocked_quantity + quarantined_quantity <= quantity
    ),
    ADD CONSTRAINT chk_return_items_amounts CHECK (
        unit_price >= 0 AND gross_amount >= 0 AND discount_amount >= 0
        AND discount_amount <= gross_amount AND tax_amount >= 0 AND refund_amount >= 0
        AND refund_amount = gross_amount - discount_amount + tax_amount
        AND (cogs_reversed IS NULL OR cogs_reversed >= 0)
    );

ALTER TABLE sale_return_batch_allocations
    DROP FOREIGN KEY fk_return_batch_alloc_sale_alloc,
    ADD UNIQUE KEY uq_return_batch_alloc_original_lot (shop_id, sale_return_item_id, sale_item_cost_allocation_id),
    ADD CONSTRAINT fk_return_batch_alloc_sale_alloc_tenant FOREIGN KEY (shop_id, sale_item_cost_allocation_id)
        REFERENCES sale_item_cost_allocations (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT;

ALTER TABLE quarantined_inventory
    ADD CONSTRAINT chk_quarantined_unit_cost CHECK (unit_cost IS NULL OR unit_cost >= 0),
    ADD CONSTRAINT fk_quarantined_batch FOREIGN KEY (shop_id, inventory_batch_id)
        REFERENCES inventory_batches (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT;

ALTER TABLE refund_transactions
    DROP FOREIGN KEY fk_refund_tx_owner,
    ADD UNIQUE KEY uq_refund_tx_shop_return (shop_id, sale_return_id),
    ADD CONSTRAINT fk_refund_tx_owner_tenant FOREIGN KEY (shop_id, owner_id)
        REFERENCES shop_owners (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    ADD CONSTRAINT fk_refund_tx_approved_owner_tenant FOREIGN KEY (shop_id, approved_by_owner_id)
        REFERENCES shop_owners (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    ADD CONSTRAINT fk_refund_tx_rejected_owner_tenant FOREIGN KEY (shop_id, rejected_by_owner_id)
        REFERENCES shop_owners (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    ADD CONSTRAINT fk_refund_tx_settled_owner_tenant FOREIGN KEY (shop_id, settled_by_owner_id)
        REFERENCES shop_owners (shop_id, id) ON DELETE RESTRICT ON UPDATE RESTRICT;
