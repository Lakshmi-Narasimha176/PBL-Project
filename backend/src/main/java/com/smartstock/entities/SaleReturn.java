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
@Table(name = "sale_returns")
public class SaleReturn {
    public enum ReturnType { FULL, PARTIAL }
    public enum ReturnStatus { PENDING, APPROVED, REJECTED, SETTLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_id", nullable = false)
    private Sale sale;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_type", nullable = false, length = 16)
    private ReturnType returnType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ReturnStatus status;

    @Column(nullable = false, length = 255)
    private String reason;

    @Column(length = 500)
    private String notes;

    @Column(name = "subtotal_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal subtotalAmount;

    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal discountAmount;

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount;

    @Column(name = "total_refund_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalRefundAmount;

    @Column(name = "cogs_reversed", precision = 19, scale = 4)
    private BigDecimal cogsReversed;

    @Column(name = "cost_complete", nullable = false)
    private boolean costComplete = true;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "request_hash", length = 64)
    private String requestHash;

    @Column(name = "approved_by_owner_id")
    private Long approvedByOwnerId;

    @Column(name = "approved_at", columnDefinition = "TIMESTAMP(6)")
    private Instant approvedAt;

    @Column(name = "rejected_by_owner_id")
    private Long rejectedByOwnerId;

    @Column(name = "rejected_at", columnDefinition = "TIMESTAMP(6)")
    private Instant rejectedAt;

    @Column(name = "rejection_reason", length = 255)
    private String rejectionReason;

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

    protected SaleReturn() {
    }

    public SaleReturn(
            Shop shop,
            Sale sale,
            Long ownerId,
            ReturnType returnType,
            ReturnStatus status,
            String reason,
            String notes,
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalRefundAmount,
            BigDecimal cogsReversed,
            boolean costComplete,
            String idempotencyKey,
            String requestHash) {
        this.shop = shop;
        this.sale = sale;
        this.ownerId = ownerId;
        this.returnType = returnType;
        this.status = status;
        this.reason = reason;
        this.notes = notes;
        this.subtotalAmount = subtotalAmount;
        this.discountAmount = discountAmount;
        this.taxAmount = taxAmount;
        this.totalRefundAmount = totalRefundAmount;
        this.cogsReversed = cogsReversed;
        this.costComplete = costComplete;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
    }

    public void approve(Long actingOwnerId, Instant at) {
        if (this.status != ReturnStatus.PENDING) {
            throw new IllegalStateException("Only PENDING returns can be approved.");
        }
        this.status = ReturnStatus.APPROVED;
        this.approvedByOwnerId = actingOwnerId;
        this.approvedAt = at;
    }

    public void reject(Long actingOwnerId, String rejectionReason, Instant at) {
        if (this.status != ReturnStatus.PENDING && this.status != ReturnStatus.APPROVED) {
            throw new IllegalStateException("Only PENDING or APPROVED returns can be rejected.");
        }
        this.status = ReturnStatus.REJECTED;
        this.rejectedByOwnerId = actingOwnerId;
        this.rejectedAt = at;
        this.rejectionReason = rejectionReason;
    }

    public void markSettled(Long actingOwnerId, Instant at) {
        if (this.status != ReturnStatus.PENDING && this.status != ReturnStatus.APPROVED) {
            throw new IllegalStateException("Only PENDING or APPROVED returns can be settled.");
        }
        if (this.approvedAt == null) {
            this.approvedByOwnerId = actingOwnerId;
            this.approvedAt = at;
        }
        this.status = ReturnStatus.SETTLED;
        this.settledByOwnerId = actingOwnerId;
        this.settledAt = at;
    }

    public void updateCostReversal(BigDecimal cogsReversed, boolean costComplete) {
        this.cogsReversed = cogsReversed;
        this.costComplete = costComplete;
    }

    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public Sale getSale() { return sale; }
    public Long getOwnerId() { return ownerId; }
    public ReturnType getReturnType() { return returnType; }
    public ReturnStatus getStatus() { return status; }
    public String getReason() { return reason; }
    public String getNotes() { return notes; }
    public BigDecimal getSubtotalAmount() { return subtotalAmount; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getTotalRefundAmount() { return totalRefundAmount; }
    public BigDecimal getCogsReversed() { return cogsReversed; }
    public boolean isCostComplete() { return costComplete; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public Long getApprovedByOwnerId() { return approvedByOwnerId; }
    public Instant getApprovedAt() { return approvedAt; }
    public Long getRejectedByOwnerId() { return rejectedByOwnerId; }
    public Instant getRejectedAt() { return rejectedAt; }
    public String getRejectionReason() { return rejectionReason; }
    public Long getSettledByOwnerId() { return settledByOwnerId; }
    public Instant getSettledAt() { return settledAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
