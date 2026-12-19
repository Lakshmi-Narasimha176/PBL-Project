package com.smartstock.purchases;

import com.smartstock.entities.PaymentStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PurchaseRequest(
        @Positive Long supplierId,
        @NotNull Instant purchasedAt,
        @Size(max = 100) String invoiceNumber,
        LocalDate invoiceDate,
        @NotNull PaymentStatus paymentStatus,
        @Size(max = 32) String paymentMethod,
        @Size(max = 1000) String notes,
        @NotNull @DecimalMin("0.0000") @Digits(integer = 15, fraction = 4) BigDecimal additionalCharges,
        @NotEmpty @Size(max = 100) List<@Valid Item> items) {

    public record Item(
            @NotNull @Positive Long productId,
            @NotNull @DecimalMin(value = "0.0001") @Digits(integer = 15, fraction = 4) BigDecimal quantity,
            @NotNull @DecimalMin("0.0000") @Digits(integer = 15, fraction = 4) BigDecimal unitCost,
            @NotNull @DecimalMin("0.0000") @Digits(integer = 15, fraction = 4) BigDecimal discountAmount,
            @NotNull @DecimalMin("0.0000") @Digits(integer = 5, fraction = 4) BigDecimal taxRate,
            @Size(max = 100) String suggestedBatchNumber,
            LocalDate suggestedExpiryDate) {
        public Item(Long productId, BigDecimal quantity, BigDecimal unitCost,
                BigDecimal discountAmount, BigDecimal taxRate) {
            this(productId, quantity, unitCost, discountAmount, taxRate, null, null);
        }
    }
}
