package com.smartstock.entities;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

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
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Entity
@Table(name = "purchases")
public class Purchase {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    @NotNull
    @Column(name = "purchased_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant purchasedAt;

    @Column(name = "ordered_at", columnDefinition = "TIMESTAMP(6)")
    private Instant orderedAt;

    @Column(name = "received_at", columnDefinition = "TIMESTAMP(6)")
    private Instant receivedAt;

    @NotNull
    @DecimalMin("0.0000")
    @Digits(integer = 15, fraction = 4)
    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private PurchaseStatus status = PurchaseStatus.DRAFT;

    @Size(max = 100)
    @Column(name = "invoice_number", length = 100)
    private String invoiceNumber;

    @Column(name = "invoice_fingerprint", length = 64)
    private String invoiceFingerprint;

    @Column(name = "invoice_date")
    private LocalDate invoiceDate;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 16)
    private PaymentStatus paymentStatus = PaymentStatus.UNPAID;

    @Size(max = 32)
    @Column(name = "payment_method", length = 32)
    private String paymentMethod;

    @Size(max = 1000)
    @Column(name = "notes", length = 1000)
    private String notes;

    @NotNull
    @Column(name = "subtotal", nullable = false, precision = 19, scale = 4)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @NotNull
    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @NotNull
    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @NotNull
    @Column(name = "additional_charges", nullable = false, precision = 19, scale = 4)
    private BigDecimal additionalCharges = BigDecimal.ZERO;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant updatedAt;

    protected Purchase() {
    }

    public Purchase(Shop shop, Supplier supplier, Instant purchasedAt, BigDecimal totalAmount) {
        this.shop = shop;
        this.supplier = supplier;
        this.purchasedAt = purchasedAt;
        this.totalAmount = totalAmount;
        this.subtotal = totalAmount;
    }

    public Purchase(
            Shop shop,
            Supplier supplier,
            Instant purchasedAt,
            String invoiceNumber,
            LocalDate invoiceDate,
            PaymentStatus paymentStatus,
            String paymentMethod,
            String notes,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal additionalCharges,
            BigDecimal totalAmount) {
        this(shop, supplier, purchasedAt, totalAmount);
        this.invoiceNumber = invoiceNumber;
        this.invoiceDate = invoiceDate;
        this.paymentStatus = Objects.requireNonNull(paymentStatus);
        this.paymentMethod = paymentMethod;
        this.notes = notes;
        this.subtotal = subtotal;
        this.discountAmount = discountAmount;
        this.taxAmount = taxAmount;
        this.additionalCharges = additionalCharges;
    }

    public void updateDraft(
            Supplier supplier,
            Instant purchasedAt,
            String invoiceNumber,
            LocalDate invoiceDate,
            PaymentStatus paymentStatus,
            String paymentMethod,
            String notes,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal additionalCharges,
            BigDecimal totalAmount) {
        if (status != PurchaseStatus.DRAFT) {
            throw new IllegalStateException("Only a draft purchase can be edited.");
        }
        this.supplier = supplier;
        this.purchasedAt = purchasedAt;
        this.invoiceNumber = invoiceNumber;
        this.invoiceDate = invoiceDate;
        this.paymentStatus = paymentStatus;
        this.paymentMethod = paymentMethod;
        this.notes = notes;
        this.subtotal = subtotal;
        this.discountAmount = discountAmount;
        this.taxAmount = taxAmount;
        this.additionalCharges = additionalCharges;
        this.totalAmount = totalAmount;
    }

    public void markOrdered() {
        if (status != PurchaseStatus.DRAFT) {
            throw new IllegalStateException("Only a draft purchase can be ordered.");
        }
        status = PurchaseStatus.ORDERED;
        if (orderedAt == null) orderedAt = Instant.now();
    }

    public void markReceived(PurchaseStatus newStatus) {
        if (status != PurchaseStatus.ORDERED && status != PurchaseStatus.PARTIALLY_RECEIVED) {
            throw new IllegalStateException("Only an ordered purchase can receive stock.");
        }
        if (newStatus != PurchaseStatus.PARTIALLY_RECEIVED && newStatus != PurchaseStatus.RECEIVED) {
            throw new IllegalArgumentException("Invalid receiving status.");
        }
        status = newStatus;
        if (newStatus == PurchaseStatus.RECEIVED && receivedAt == null) receivedAt = Instant.now();
    }

    public void cancel() {
        if (status != PurchaseStatus.DRAFT && status != PurchaseStatus.ORDERED) {
            throw new IllegalStateException("Only a draft or ordered purchase can be cancelled.");
        }
        status = PurchaseStatus.CANCELLED;
    }

    public void updatePayment(PaymentStatus paymentStatus, String paymentMethod) {
        if (status == PurchaseStatus.CANCELLED) {
            throw new IllegalStateException("A cancelled purchase cannot be updated.");
        }
        this.paymentStatus = Objects.requireNonNull(paymentStatus);
        this.paymentMethod = paymentMethod;
    }

    public Long getId() {
        return id;
    }

    public Shop getShop() {
        return shop;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public Instant getPurchasedAt() {
        return purchasedAt;
    }

    public Instant getReceivedAt() { return receivedAt; }
    public Instant getOrderedAt() { return orderedAt; }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public PurchaseStatus getStatus() { return status; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public String getInvoiceFingerprint() { return invoiceFingerprint; }
    public void setInvoiceFingerprint(String fingerprint) { this.invoiceFingerprint = fingerprint; }
    public LocalDate getInvoiceDate() { return invoiceDate; }
    public PaymentStatus getPaymentStatus() { return paymentStatus; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getNotes() { return notes; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getAdditionalCharges() { return additionalCharges; }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
