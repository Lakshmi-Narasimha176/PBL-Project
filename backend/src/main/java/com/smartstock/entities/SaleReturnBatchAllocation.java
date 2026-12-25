package com.smartstock.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "sale_return_batch_allocations")
public class SaleReturnBatchAllocation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shop_id", nullable = false)
    private Long shopId;

    @Column(name = "sale_return_item_id", nullable = false)
    private Long saleReturnItemId;

    @Column(name = "sale_item_cost_allocation_id")
    private Long saleItemCostAllocationId;

    @Column(name = "inventory_batch_id")
    private Long inventoryBatchId;

    @Column(name = "allocated_quantity", nullable = false, precision = 19, scale = 4)
    private BigDecimal allocatedQuantity;

    @Column(nullable = false, length = 24)
    private String disposition;

    @Column(name = "unit_cost", precision = 19, scale = 4)
    private BigDecimal unitCost;

    @Column(name = "cogs_reversed", precision = 19, scale = 4)
    private BigDecimal cogsReversed;

    @Column(name = "cost_source", nullable = false, length = 32)
    private String costSource;

    @Column(name = "disposition_reason", length = 255)
    private String dispositionReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    protected SaleReturnBatchAllocation() {
    }

    public SaleReturnBatchAllocation(
            Long shopId,
            Long saleReturnItemId,
            Long saleItemCostAllocationId,
            Long inventoryBatchId,
            BigDecimal allocatedQuantity,
            String disposition,
            BigDecimal unitCost,
            BigDecimal cogsReversed,
            String costSource,
            String dispositionReason) {
        this.shopId = shopId;
        this.saleReturnItemId = saleReturnItemId;
        this.saleItemCostAllocationId = saleItemCostAllocationId;
        this.inventoryBatchId = inventoryBatchId;
        this.allocatedQuantity = allocatedQuantity;
        this.disposition = disposition;
        this.unitCost = unitCost;
        this.cogsReversed = cogsReversed;
        this.costSource = costSource;
        this.dispositionReason = dispositionReason;
    }

    public void updateDisposition(String disposition, String reason) {
        this.disposition = disposition;
        this.dispositionReason = reason;
    }

    public Long getId() { return id; }
    public Long getShopId() { return shopId; }
    public Long getSaleReturnItemId() { return saleReturnItemId; }
    public Long getSaleItemCostAllocationId() { return saleItemCostAllocationId; }
    public Long getInventoryBatchId() { return inventoryBatchId; }
    public BigDecimal getAllocatedQuantity() { return allocatedQuantity; }
    public String getDisposition() { return disposition; }
    public BigDecimal getUnitCost() { return unitCost; }
    public BigDecimal getCogsReversed() { return cogsReversed; }
    public String getCostSource() { return costSource; }
    public String getDispositionReason() { return dispositionReason; }
    public Instant getCreatedAt() { return createdAt; }
}
