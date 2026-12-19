package com.smartstock.entities;

import java.math.BigDecimal;
import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "purchase_items")
public class PurchaseItem {
    @Column(name = "suggested_batch_number", length = 100)
    private String suggestedBatchNumber;

    @Column(name = "suggested_expiry_date")
    private java.time.LocalDate suggestedExpiryDate;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_id", nullable = false)
    private Purchase purchase;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Min(1)
    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @NotNull
    @DecimalMin(value = "0.0000", inclusive = false)
    @Digits(integer = 15, fraction = 4)
    @Column(name = "quantity", nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "received_quantity", nullable = false, precision = 19, scale = 4)
    private BigDecimal receivedQuantity = BigDecimal.ZERO;

    @NotBlank
    @Size(max = 32)
    @Column(name = "unit", nullable = false, length = 32)
    private String unit;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "unit_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitCost;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 5, fraction = 4)
    @Column(name = "tax_rate", nullable = false, precision = 9, scale = 4)
    private BigDecimal taxRate = BigDecimal.ZERO;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "line_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal lineTotal;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant updatedAt;

    protected PurchaseItem() {
    }

    public void setLotSuggestion(String batchNumber, java.time.LocalDate expiryDate) {
        String normalizedBatch = batchNumber == null || batchNumber.isBlank() ? null : batchNumber.trim();
        if (normalizedBatch != null && normalizedBatch.length() > 100) {
            throw new IllegalArgumentException("Suggested batch number must be at most 100 characters.");
        }
        this.suggestedBatchNumber = normalizedBatch;
        this.suggestedExpiryDate = expiryDate;
    }

    public String getSuggestedBatchNumber() { return suggestedBatchNumber; }

    public java.time.LocalDate getSuggestedExpiryDate() { return suggestedExpiryDate; }

    public PurchaseItem(
            Shop shop,
            Purchase purchase,
            Product product,
            int lineNumber,
            BigDecimal quantity,
            String unit,
            BigDecimal unitCost,
            BigDecimal lineTotal) {
        this.shop = shop;
        this.purchase = purchase;
        this.product = product;
        this.lineNumber = lineNumber;
        this.quantity = quantity;
        this.unit = unit;
        this.unitCost = unitCost;
        this.lineTotal = lineTotal;
    }

    public PurchaseItem(
            Shop shop, Purchase purchase, Product product, int lineNumber, BigDecimal quantity,
            String unit, BigDecimal unitCost, BigDecimal discountAmount, BigDecimal taxRate,
            BigDecimal taxAmount, BigDecimal lineTotal) {
        this(shop, purchase, product, lineNumber, quantity, unit, unitCost, lineTotal);
        this.discountAmount = discountAmount;
        this.taxRate = taxRate;
        this.taxAmount = taxAmount;
    }

    public void receive(BigDecimal quantity) {
        if (quantity.signum() < 0 || receivedQuantity.add(quantity).compareTo(this.quantity) > 0) {
            throw new IllegalArgumentException("Received quantity must be between zero and the remaining quantity.");
        }
        receivedQuantity = receivedQuantity.add(quantity);
    }

    public Long getId() {
        return id;
    }

    public Shop getShop() {
        return shop;
    }

    public Purchase getPurchase() {
        return purchase;
    }

    public Product getProduct() {
        return product;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getReceivedQuantity() { return receivedQuantity; }
    public BigDecimal getRemainingQuantity() { return quantity.subtract(receivedQuantity); }
    public String getUnit() {
        return unit;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxRate() { return taxRate; }
    public BigDecimal getTaxAmount() { return taxAmount; }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
