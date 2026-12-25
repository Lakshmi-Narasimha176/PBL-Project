package com.smartstock.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Immutable cost evidence for the stock lots consumed by a sale line. */
@Entity
@Table(name = "sale_item_cost_allocations")
public class SaleItemCostAllocation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "shop_id", nullable = false) private Long shopId;
    @Column(name = "sale_item_id", nullable = false) private Long saleItemId;
    @Column(name = "inventory_batch_id") private Long inventoryBatchId;
    @Column(name = "allocated_quantity", nullable = false, precision = 19, scale = 4) private BigDecimal allocatedQuantity;
    @Column(name = "unit_cost", precision = 19, scale = 4) private BigDecimal unitCost;
    @Column(name = "cost_source", nullable = false, length = 32) private String costSource;
    protected SaleItemCostAllocation() { }
    public SaleItemCostAllocation(Long shopId, Long saleItemId, Long inventoryBatchId,
            BigDecimal allocatedQuantity, BigDecimal unitCost, String costSource) {
        this.shopId = shopId; this.saleItemId = saleItemId; this.inventoryBatchId = inventoryBatchId;
        this.allocatedQuantity = allocatedQuantity; this.unitCost = unitCost; this.costSource = costSource;
    }
    public Long getId() { return id; }
    public Long getShopId() { return shopId; }
    public Long getSaleItemId() { return saleItemId; }
    public Long getInventoryBatchId() { return inventoryBatchId; }
    public BigDecimal getAllocatedQuantity() { return allocatedQuantity; }
    public BigDecimal getUnitCost() { return unitCost; }
    public String getCostSource() { return costSource; }
}
