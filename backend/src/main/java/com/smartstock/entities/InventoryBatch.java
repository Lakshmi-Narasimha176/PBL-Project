package com.smartstock.entities;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "inventory_batches")
public class InventoryBatch {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;
    @Column(name = "purchase_item_id")
    private Long purchaseItemId;
    @Column(name = "batch_number", length = 100) private String batchNumber;
    @Column(name = "expiry_date") private LocalDate expiryDate;
    @Column(nullable = false, precision = 19, scale = 4) private BigDecimal quantity;
    @Column(name = "unit_cost", precision = 19, scale = 4) private BigDecimal unitCost;
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt = Instant.now();

    protected InventoryBatch() {}
    public InventoryBatch(Shop shop, Product product, Long purchaseItemId, String batchNumber,
            LocalDate expiryDate, BigDecimal quantity) {
        this.shop = shop; this.product = product; this.purchaseItemId = purchaseItemId;
        this.batchNumber = batchNumber; this.expiryDate = expiryDate; this.quantity = quantity;
    }
    public InventoryBatch(Shop shop, Product product, Long purchaseItemId, String batchNumber,
            LocalDate expiryDate, BigDecimal quantity, BigDecimal unitCost) {
        this(shop, product, purchaseItemId, batchNumber, expiryDate, quantity);
        this.unitCost = unitCost;
    }
    public void addQuantity(java.math.BigDecimal receivedQuantity) { quantity = quantity.add(receivedQuantity); }
    public void setUnitCost(BigDecimal cost) { this.unitCost = cost; }
    public void removeQuantity(BigDecimal soldQuantity) {
        if (soldQuantity == null || soldQuantity.signum() <= 0 || soldQuantity.compareTo(quantity) > 0) {
            throw new IllegalArgumentException("Batch deduction must be positive and cannot exceed the batch quantity.");
        }
        quantity = quantity.subtract(soldQuantity);
    }
    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public Product getProduct() { return product; }
    public String getBatchNumber() { return batchNumber; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getUnitCost() { return unitCost; }
}
