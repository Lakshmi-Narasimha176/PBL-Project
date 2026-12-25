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
@Table(name = "sale_items")
public class SaleItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_id", nullable = false)
    private Sale sale;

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
    @Column(name = "returned_quantity", nullable = false, precision = 19, scale = 4)
    private BigDecimal returnedQuantity = BigDecimal.ZERO.setScale(4);

    @NotBlank
    @Size(max = 32)
    @Column(name = "unit", nullable = false, length = 32)
    private String unit;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "line_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal lineTotal;

    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "unit_cost_at_sale", precision = 19, scale = 4)
    private BigDecimal unitCostAtSale;

    @Column(name = "cost_of_goods_sold", precision = 19, scale = 4)
    private BigDecimal costOfGoodsSold;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant updatedAt;

    protected SaleItem() {
    }

    public SaleItem(
            Shop shop,
            Sale sale,
            Product product,
            int lineNumber,
            BigDecimal quantity,
            String unit,
            BigDecimal unitPrice,
            BigDecimal lineTotal) {
        this(shop, sale, product, lineNumber, quantity, unit, unitPrice, lineTotal, null);
    }

    public SaleItem(
            Shop shop,
            Sale sale,
            Product product,
            int lineNumber,
            BigDecimal quantity,
            String unit,
            BigDecimal unitPrice,
            BigDecimal lineTotal,
            BigDecimal unitCostAtSale) {
        this.shop = shop;
        this.sale = sale;
        this.product = product;
        this.lineNumber = lineNumber;
        this.quantity = quantity;
        this.unit = unit;
        this.unitPrice = unitPrice;
        this.lineTotal = lineTotal;
        this.unitCostAtSale = unitCostAtSale;
        this.costOfGoodsSold = unitCostAtSale == null ? null : quantity.multiply(unitCostAtSale)
                .setScale(4, java.math.RoundingMode.HALF_UP);
    }

    public void setCostOfGoodsSold(BigDecimal value) { this.costOfGoodsSold = value; }

    public Long getId() {
        return id;
    }

    public Shop getShop() {
        return shop;
    }

    public Sale getSale() {
        return sale;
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

    public BigDecimal getReturnedQuantity() {
        return returnedQuantity == null ? BigDecimal.ZERO : returnedQuantity;
    }

    public void addReturnedQuantity(BigDecimal delta) {
        if (delta == null || delta.signum() <= 0) {
            throw new IllegalArgumentException("Returned quantity must be positive.");
        }
        BigDecimal updated = getReturnedQuantity().add(delta);
        if (updated.compareTo(quantity) > 0) {
            throw new IllegalArgumentException("Returned quantity cannot exceed original sold quantity.");
        }
        this.returnedQuantity = updated;
    }

    public String getUnit() {
        return unit;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }

    public BigDecimal getUnitCostAtSale() {
        return unitCostAtSale;
    }
    public BigDecimal getCostOfGoodsSold() { return costOfGoodsSold; }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
