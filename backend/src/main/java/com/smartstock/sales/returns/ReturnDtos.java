package com.smartstock.sales.returns;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class ReturnDtos {
    private ReturnDtos() {}

    public record Request(@NotBlank @Size(max = 255) String reason,
            @NotEmpty @Size(max = 100) List<@Valid RequestedLine> items) {}
    public record RequestedLine(@NotNull @Positive Long saleItemId,
            @NotNull @DecimalMin(value = "0.0001") @Digits(integer = 15, fraction = 4) BigDecimal quantity) {}
    public record Approval(@NotBlank @Size(max = 32) String paymentMethod,
            @NotEmpty List<@Valid ApprovedLine> items) {}
    public record ApprovedLine(@NotNull @Positive Long saleItemId,
            @NotNull @DecimalMin("0.0000") @Digits(integer = 15, fraction = 4) BigDecimal approvedQuantity,
            @NotNull @DecimalMin("0.0000") @Digits(integer = 15, fraction = 4) BigDecimal restockQuantity,
            @Pattern(regexp = "DAMAGED|EXPIRED|NON_SALEABLE|UNTRACEABLE") String quarantineReason) {
        public ApprovedLine(Long saleItemId, BigDecimal approvedQuantity, BigDecimal restockQuantity) {
            this(saleItemId, approvedQuantity, restockQuantity, "DAMAGED");
        }
    }
    public record Decision(@NotBlank @Size(max = 255) String reason) {}
    public record Settlement(@Size(max = 128) String externalReference) {}

    public record ReturnLine(long saleItemId, String productName, BigDecimal requestedQuantity,
            BigDecimal approvedQuantity, BigDecimal subtotalRefunded, BigDecimal discountReversed,
            BigDecimal taxReversed, BigDecimal refundAmount, List<ReturnAllocation> allocations) {}
    public record ReturnAllocation(long sourceAllocationId, Long inventoryBatchId, BigDecimal quantity,
            BigDecimal unitCost, String disposition, String quarantineReason) {}
    public record Response(long id, long saleId, String status, String reason, Instant createdAt,
            List<ReturnLine> items, Refund refund) {}
    public record Refund(long id, BigDecimal amount, String paymentMethod, String status, String reason,
            String failureReason, String externalReference, Instant createdAt, Instant settledAt) {}
}
