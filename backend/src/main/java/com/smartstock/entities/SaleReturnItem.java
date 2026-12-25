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
@Table(name = "sale_return_items")
public class SaleReturnItem {
    public enum ReturnCondition { SALEABLE, DAMAGED, EXPIRED, NON_SALEABLE }
    public enum ReturnDisposition { PENDING, RESTOCKED, QUARANTINED, MIXED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_return_id", nullable = false)
    private SaleReturn saleReturn;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_item_id", nullable = false)
    private SaleItem saleItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Column(nullable = false, length = 32)
    private String unit;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice;

    @Column(name = "gross_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal grossAmount;

    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal discountAmount;

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount;

    @Column(name = "refund_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal refundAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_condition", nullable = false, length = 24)
    private ReturnCondition condition;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ReturnDisposition disposition = ReturnDisposition.PENDING;

    @Column(name = "restocked_quantity", nullable = false, precision = 19, scale = 4)
    private BigDecimal restockedQuantity = BigDecimal.ZERO;

    @Column(name = "quarantined_quantity", nullable = false, precision = 19, scale = 4)
    private BigDecimal quarantinedQuantity = BigDecimal.ZERO;

    @Column(name = "cogs_reversed", precision = 19, scale = 4)
    private BigDecimal cogsReversed;

    @Column(name = "cost_complete", nullable = false)
    private boolean costComplete = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    protected SaleReturnItem() {
    }

    public SaleReturnItem(
            Shop shop,
            SaleReturn saleReturn,
            SaleItem saleItem,
            Product product,
            BigDecimal quantity,
            String unit,
            BigDecimal unitPrice,
            BigDecimal grossAmount,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal refundAmount,
            ReturnCondition condition,
            ReturnDisposition disposition,
            BigDecimal restockedQuantity,
            BigDecimal quarantinedQuantity,
            BigDecimal cogsReversed,
            boolean costComplete) {
        this.shop = shop;
        this.saleReturn = saleReturn;
        this.saleItem = saleItem;
        this.product = product;
        this.quantity = quantity;
        this.unit = unit;
        this.unitPrice = unitPrice;
        this.grossAmount = grossAmount;
        this.discountAmount = discountAmount;
        this.taxAmount = taxAmount;
        this.refundAmount = refundAmount;
        this.condition = condition;
        this.disposition = disposition;
        this.restockedQuantity = restockedQuantity;
        this.quarantinedQuantity = quarantinedQuantity;
        this.cogsReversed = cogsReversed;
        this.costComplete = costComplete;
    }

    public void applySettlementDisposition(
            ReturnDisposition disposition,
            BigDecimal restockedQuantity,
            BigDecimal quarantinedQuantity,
            BigDecimal cogsReversed,
            boolean costComplete) {
        this.disposition = disposition;
        this.restockedQuantity = restockedQuantity;
        this.quarantinedQuantity = quarantinedQuantity;
        this.cogsReversed = cogsReversed;
        this.costComplete = costComplete;
    }

    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public SaleReturn getSaleReturn() { return saleReturn; }
    public SaleItem getSaleItem() { return saleItem; }
    public Product getProduct() { return product; }
    public BigDecimal getQuantity() { return quantity; }
    public String getUnit() { return unit; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getGrossAmount() { return grossAmount; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getRefundAmount() { return refundAmount; }
    public ReturnCondition getCondition() { return condition; }
    public ReturnDisposition getDisposition() { return disposition; }
    public BigDecimal getRestockedQuantity() { return restockedQuantity; }
    public BigDecimal getQuarantinedQuantity() { return quarantinedQuantity; }
    public BigDecimal getCogsReversed() { return cogsReversed; }
    public boolean isCostComplete() { return costComplete; }
    public Instant getCreatedAt() { return createdAt; }
}
