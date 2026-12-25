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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "products")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @NotBlank
    @Size(max = 150)
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Size(max = 100)
    @Column(name = "sku", length = 100)
    private String sku;

    @Size(max = 100)
    @Column(name = "category", length = 100)
    private String category;

    @jakarta.validation.constraints.Size(max = 150)
    @Column(name = "market_commodity", length = 150)
    private String marketCommodity;

    @NotBlank
    @Size(max = 32)
    @Column(name = "unit", nullable = false, length = 32)
    private String unit;

    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "purchase_price", precision = 19, scale = 4)
    private BigDecimal purchasePrice;

    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "selling_price", precision = 19, scale = 4)
    private BigDecimal sellingPrice;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "low_stock_threshold", nullable = false, precision = 19, scale = 4)
    private BigDecimal lowStockThreshold;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant updatedAt;

    protected Product() {
    }

    public Product(Shop shop, String name, String sku, String unit, BigDecimal sellingPrice) {
        this(shop, name, sku, null, unit, null, sellingPrice, BigDecimal.ZERO);
    }

    public Product(
            Shop shop,
            String name,
            String sku,
            String category,
            String unit,
            BigDecimal purchasePrice,
            BigDecimal sellingPrice,
            BigDecimal lowStockThreshold) {
        this.shop = shop;
        this.name = name;
        this.sku = sku;
        this.category = category;
        this.unit = unit;
        this.purchasePrice = purchasePrice;
        this.sellingPrice = sellingPrice;
        this.lowStockThreshold = lowStockThreshold;
        this.active = true;
    }

    public void updateDetails(
            String name,
            String sku,
            String category,
            String unit,
            BigDecimal purchasePrice,
            BigDecimal sellingPrice,
            BigDecimal lowStockThreshold) {
        this.name = name;
        this.sku = sku;
        this.category = category;
        this.unit = unit;
        this.purchasePrice = purchasePrice;
        this.sellingPrice = sellingPrice;
        this.lowStockThreshold = lowStockThreshold;
    }

    public void deactivate() {
        active = false;
    }

    public void updatePurchasePrice(BigDecimal purchasePrice) {
        this.purchasePrice = purchasePrice;
    }

    public Long getId() {
        return id;
    }

    public Shop getShop() {
        return shop;
    }

    public String getName() {
        return name;
    }

    public String getSku() {
        return sku;
    }

    public String getCategory() {
        return category;
    }

    public String getMarketCommodity() { return marketCommodity; }

    public void mapMarketCommodity(String marketCommodity) { this.marketCommodity = marketCommodity; }

    public String getUnit() {
        return unit;
    }

    public BigDecimal getPurchasePrice() {
        return purchasePrice;
    }

    public BigDecimal getSellingPrice() {
        return sellingPrice;
    }

    public BigDecimal getLowStockThreshold() {
        return lowStockThreshold;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
