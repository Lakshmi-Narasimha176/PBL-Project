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
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "sales")
public class Sale {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @NotNull
    @Column(name = "sold_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant soldAt;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "subtotal", nullable = false, precision = 19, scale = 4)
    private BigDecimal subtotal;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal discountAmount;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 5, fraction = 4)
    @Column(name = "tax_rate", nullable = false, precision = 9, scale = 4)
    private BigDecimal taxRate;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount;

    @Column(name = "payment_method", length = 32)
    private String paymentMethod;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant updatedAt;

    protected Sale() {
    }

    public Sale(Shop shop, Instant soldAt, BigDecimal totalAmount) {
        this.shop = shop;
        this.soldAt = soldAt;
        this.totalAmount = totalAmount;
        this.subtotal = totalAmount;
        this.discountAmount = BigDecimal.ZERO;
        this.taxRate = BigDecimal.ZERO;
        this.taxAmount = BigDecimal.ZERO;
    }

    public Sale(Shop shop, Instant soldAt, BigDecimal subtotal, BigDecimal discountAmount,
            BigDecimal taxRate, BigDecimal taxAmount, BigDecimal totalAmount, String paymentMethod) {
        this.shop = shop; this.soldAt = soldAt; this.subtotal = subtotal;
        this.discountAmount = discountAmount; this.taxRate = taxRate; this.taxAmount = taxAmount;
        this.totalAmount = totalAmount; this.paymentMethod = paymentMethod;
    }

    public Long getId() {
        return id;
    }

    public Shop getShop() {
        return shop;
    }

    public Instant getSoldAt() {
        return soldAt;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxRate() { return taxRate; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public String getPaymentMethod() { return paymentMethod; }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
