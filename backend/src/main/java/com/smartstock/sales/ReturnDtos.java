package com.smartstock.sales;

import com.smartstock.entities.SaleReturn;
import com.smartstock.entities.SaleReturnItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class ReturnDtos {
    private ReturnDtos() {
    }

    public record CreateReturnRequest(
            Boolean fullReturn,
            SaleReturnItem.ReturnCondition defaultCondition,
            @NotBlank @Size(max = 255) String reason,
            @Size(max = 500) String notes,
            @Size(max = 32) String paymentMethod,
            @Size(max = 120) String externalReference,
            @Size(max = 128) String idempotencyKey,
            Boolean settleImmediately,
            List<@Valid ItemRequest> items) {

        public record ItemRequest(
                @NotNull Long saleItemId,
                @NotNull @DecimalMin(value = "0.0000", inclusive = false) @Digits(integer = 15, fraction = 4)
                BigDecimal quantity,
                SaleReturnItem.ReturnCondition condition) {
        }
    }

    public record RejectReturnRequest(@NotBlank @Size(max = 255) String reason) {
    }

    public record SettleReturnRequest(
            @Size(max = 32) String paymentMethod,
            @Size(max = 120) String externalReference) {
    }

    public record BatchAllocationResponse(
            Long id,
            Long saleItemCostAllocationId,
            Long inventoryBatchId,
            BigDecimal allocatedQuantity,
            String disposition,
            BigDecimal unitCost,
            BigDecimal cogsReversed,
            String costSource,
            String dispositionReason) {
    }

    public record ReturnItemResponse(
            Long id,
            Long saleItemId,
            Long productId,
            String productName,
            BigDecimal quantity,
            String unit,
            BigDecimal unitPrice,
            BigDecimal grossAmount,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal refundAmount,
            SaleReturnItem.ReturnCondition condition,
            SaleReturnItem.ReturnDisposition disposition,
            BigDecimal restockedQuantity,
            BigDecimal quarantinedQuantity,
            BigDecimal cogsReversed,
            boolean costComplete,
            List<BatchAllocationResponse> batchAllocations) {
    }

    public record RefundTransactionResponse(
            Long id,
            Long saleId,
            Long saleReturnId,
            Long ownerId,
            BigDecimal refundAmount,
            String paymentMethod,
            SaleReturn.ReturnStatus status,
            String reason,
            String externalReference,
            String idempotencyKey,
            Instant recordedAt,
            Long approvedByOwnerId,
            Instant approvedAt,
            Long rejectedByOwnerId,
            Instant rejectedAt,
            Long settledByOwnerId,
            Instant settledAt) {
    }

    public record QuarantinedItemResponse(
            Long id,
            Long productId,
            String productName,
            Long saleReturnId,
            Long saleReturnItemId,
            Long inventoryBatchId,
            BigDecimal quantity,
            String unit,
            SaleReturnItem.ReturnCondition condition,
            BigDecimal unitCost,
            String reason,
            Instant quarantinedAt) {
    }

    public record SaleReturnResponse(
            Long id,
            Long saleId,
            Long ownerId,
            SaleReturn.ReturnType returnType,
            SaleReturn.ReturnStatus status,
            String reason,
            String notes,
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalRefundAmount,
            BigDecimal cogsReversed,
            boolean costComplete,
            String idempotencyKey,
            Long approvedByOwnerId,
            Instant approvedAt,
            Long rejectedByOwnerId,
            Instant rejectedAt,
            String rejectionReason,
            Long settledByOwnerId,
            Instant settledAt,
            Instant createdAt,
            List<ReturnItemResponse> items,
            RefundTransactionResponse refundTransaction) {
    }
}
