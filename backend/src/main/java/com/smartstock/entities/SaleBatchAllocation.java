package com.smartstock.entities;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "sale_batch_allocations")
public class SaleBatchAllocation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_item_id", nullable = false)
    private SaleItem saleItem;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inventory_batch_id")
    private InventoryBatch inventoryBatch;
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;
    @Column(name = "unit_cost", precision = 19, scale = 4)
    private BigDecimal unitCost;
    @Column(name = "allocation_type", nullable = false, length = 24)
    private String allocationType;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected SaleBatchAllocation() { }

    public SaleBatchAllocation(Shop shop, SaleItem saleItem, InventoryBatch batch,
            BigDecimal quantity, BigDecimal unitCost, String allocationType) {
        this.shop = shop;
        this.saleItem = saleItem;
        this.inventoryBatch = batch;
        this.quantity = quantity;
        this.unitCost = unitCost;
        this.allocationType = allocationType;
    }

    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getUnitCost() { return unitCost; }
}
