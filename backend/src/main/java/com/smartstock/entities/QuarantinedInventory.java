package com.smartstock.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "quarantined_inventory")
public class QuarantinedInventory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_return_id", nullable = false)
    private SaleReturn saleReturn;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_return_item_id", nullable = false)
    private SaleReturnItem saleReturnItem;

    @Column(name = "inventory_batch_id")
    private Long inventoryBatchId;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Column(nullable = false, length = 32)
    private String unit;

    @Enumerated(EnumType.STRING)
    @Column(name = "quarantine_condition", nullable = false, length = 24)
    private SaleReturnItem.ReturnCondition condition;

    @Column(name = "unit_cost", precision = 19, scale = 4)
    private BigDecimal unitCost;

    @Column(nullable = false, length = 255)
    private String reason;

    @Column(name = "quarantined_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant quarantinedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    protected QuarantinedInventory() {
    }

    public QuarantinedInventory(
            Shop shop,
            Product product,
            SaleReturn saleReturn,
            SaleReturnItem saleReturnItem,
            Long inventoryBatchId,
            BigDecimal quantity,
            String unit,
            SaleReturnItem.ReturnCondition condition,
            BigDecimal unitCost,
            String reason,
            Instant quarantinedAt) {
        this.shop = shop;
        this.product = product;
        this.saleReturn = saleReturn;
        this.saleReturnItem = saleReturnItem;
        this.inventoryBatchId = inventoryBatchId;
        this.quantity = quantity;
        this.unit = unit;
        this.condition = condition;
        this.unitCost = unitCost;
        this.reason = reason;
        this.quarantinedAt = quarantinedAt;
    }

    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public Product getProduct() { return product; }
    public SaleReturn getSaleReturn() { return saleReturn; }
    public SaleReturnItem getSaleReturnItem() { return saleReturnItem; }
    public Long getInventoryBatchId() { return inventoryBatchId; }
    public BigDecimal getQuantity() { return quantity; }
    public String getUnit() { return unit; }
    public SaleReturnItem.ReturnCondition getCondition() { return condition; }
    public BigDecimal getUnitCost() { return unitCost; }
    public String getReason() { return reason; }
    public Instant getQuarantinedAt() { return quarantinedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
