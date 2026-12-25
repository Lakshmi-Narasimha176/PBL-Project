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
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "refund_transactions")
public class RefundTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_id", nullable = false)
    private Sale sale;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_return_id", nullable = false)
    private SaleReturn saleReturn;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(name = "refund_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal refundAmount;

    @Column(name = "payment_method", nullable = false, length = 32)
    private String paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private SaleReturn.ReturnStatus status;

    @Column(nullable = false, length = 255)
    private String reason;

    @Column(name = "external_reference", length = 120)
    private String externalReference;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "recorded_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant recordedAt;

    @Column(name = "approved_by_owner_id")
    private Long approvedByOwnerId;

    @Column(name = "approved_at", columnDefinition = "TIMESTAMP(6)")
    private Instant approvedAt;

    @Column(name = "rejected_by_owner_id")
    private Long rejectedByOwnerId;

    @Column(name = "rejected_at", columnDefinition = "TIMESTAMP(6)")
    private Instant rejectedAt;

    @Column(name = "settled_by_owner_id")
    private Long settledByOwnerId;

    @Column(name = "settled_at", columnDefinition = "TIMESTAMP(6)")
    private Instant settledAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant updatedAt;

    protected RefundTransaction() {
    }

    public RefundTransaction(
            Shop shop,
            Sale sale,
            SaleReturn saleReturn,
            Long ownerId,
            BigDecimal refundAmount,
            String paymentMethod,
            SaleReturn.ReturnStatus status,
            String reason,
            String externalReference,
            String idempotencyKey,
            Instant recordedAt) {
        this.shop = shop;
        this.sale = sale;
        this.saleReturn = saleReturn;
        this.ownerId = ownerId;
        this.refundAmount = refundAmount;
        this.paymentMethod = paymentMethod;
        this.status = status;
        this.reason = reason;
        this.externalReference = externalReference;
        this.idempotencyKey = idempotencyKey;
        this.recordedAt = recordedAt;
    }

    public void approve(Long actingOwnerId, Instant at) {
        this.status = SaleReturn.ReturnStatus.APPROVED;
        this.approvedByOwnerId = actingOwnerId;
        this.approvedAt = at;
    }

    public void reject(Long actingOwnerId, Instant at) {
        this.status = SaleReturn.ReturnStatus.REJECTED;
        this.rejectedByOwnerId = actingOwnerId;
        this.rejectedAt = at;
    }

    public void settle(Long actingOwnerId, String paymentMethod, String externalReference, Instant at) {
        if (this.approvedAt == null) {
            this.approvedByOwnerId = actingOwnerId;
            this.approvedAt = at;
        }
        if (paymentMethod != null && !paymentMethod.isBlank()) {
            this.paymentMethod = paymentMethod.trim();
        }
        if (externalReference != null && !externalReference.isBlank()) {
            this.externalReference = externalReference.trim();
        }
        this.status = SaleReturn.ReturnStatus.SETTLED;
        this.settledByOwnerId = actingOwnerId;
        this.settledAt = at;
    }

    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public Sale getSale() { return sale; }
    public SaleReturn getSaleReturn() { return saleReturn; }
    public Long getOwnerId() { return ownerId; }
    public BigDecimal getRefundAmount() { return refundAmount; }
    public String getPaymentMethod() { return paymentMethod; }
    public SaleReturn.ReturnStatus getStatus() { return status; }
    public String getReason() { return reason; }
    public String getExternalReference() { return externalReference; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getRecordedAt() { return recordedAt; }
    public Long getApprovedByOwnerId() { return approvedByOwnerId; }
    public Instant getApprovedAt() { return approvedAt; }
    public Long getRejectedByOwnerId() { return rejectedByOwnerId; }
    public Instant getRejectedAt() { return rejectedAt; }
    public Long getSettledByOwnerId() { return settledByOwnerId; }
    public Instant getSettledAt() { return settledAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
