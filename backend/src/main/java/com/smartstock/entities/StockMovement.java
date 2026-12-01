package com.smartstock.entities;

import java.math.BigDecimal;
import java.time.Instant;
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
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "stock_movements")
public class StockMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, length = 16)
    private StockMovementType movementType;

    @NotNull
    @Digits(integer = 15, fraction = 4)
    @Column(name = "quantity_delta", nullable = false, precision = 19, scale = 4)
    private BigDecimal quantityDelta;

    @NotBlank
    @Size(max = 32)
    @Column(name = "unit", nullable = false, length = 32)
    private String unit;

    @Size(max = 255)
    @Column(name = "reason", length = 255)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "purchase_item_id")
    private PurchaseItem purchaseItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sale_item_id")
    private SaleItem saleItem;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    protected StockMovement() {
    }

    public StockMovement(
            Shop shop,
            Product product,
            StockMovementType movementType,
            BigDecimal quantityDelta,
            String unit,
            PurchaseItem purchaseItem,
            SaleItem saleItem) {
        this(shop, product, movementType, quantityDelta, unit, purchaseItem, saleItem, null);
    }

    public StockMovement(
            Shop shop,
            Product product,
            StockMovementType movementType,
            BigDecimal quantityDelta,
            String unit,
            PurchaseItem purchaseItem,
            SaleItem saleItem,
            String reason) {
        this.shop = shop;
        this.product = product;
        this.movementType = movementType;
        this.quantityDelta = quantityDelta;
        this.unit = unit;
        this.purchaseItem = purchaseItem;
        this.saleItem = saleItem;
        this.reason = reason;
    }

    @AssertTrue(message = "movement source and quantity must match the movement type")
    public boolean isSourceAndQuantityConsistent() {
        if (movementType == null || quantityDelta == null) {
            return false;
        }
        if (movementType == StockMovementType.OPENING) {
            return quantityDelta.signum() >= 0 && purchaseItem == null && saleItem == null
                    && reason != null && !reason.isBlank();
        }
        if (quantityDelta.signum() == 0) {
            return false;
        }
        return switch (movementType) {
            case PURCHASE -> quantityDelta.signum() > 0 && purchaseItem != null && saleItem == null;
            case SALE -> quantityDelta.signum() < 0 && purchaseItem == null && saleItem != null;
            case ADJUSTMENT -> purchaseItem == null && saleItem == null && reason != null && !reason.isBlank();
            case RETURN -> (quantityDelta.signum() < 0 && purchaseItem != null && saleItem == null)
                    || (quantityDelta.signum() > 0 && purchaseItem == null && saleItem != null);
            case OPENING -> false;
        };
    }

    public Long getId() {
        return id;
    }

    public Shop getShop() {
        return shop;
    }

    public Product getProduct() {
        return product;
    }

    public StockMovementType getMovementType() {
        return movementType;
    }

    public BigDecimal getQuantityDelta() {
        return quantityDelta;
    }

    public String getUnit() {
        return unit;
    }

    public String getReason() {
        return reason;
    }

    public PurchaseItem getPurchaseItem() {
        return purchaseItem;
    }

    public SaleItem getSaleItem() {
        return saleItem;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
