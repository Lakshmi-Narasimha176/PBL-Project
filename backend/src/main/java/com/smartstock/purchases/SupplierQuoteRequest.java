package com.smartstock.purchases;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record SupplierQuoteRequest(
        @NotNull Long supplierId,
        @NotNull Long productId,
        @NotNull @DecimalMin("0.0000") @Digits(integer = 15, fraction = 4) BigDecimal unitPrice,
        @NotNull @DecimalMin("0.0000") @Digits(integer = 15, fraction = 4) BigDecimal availableQuantity,
        @Min(1) @Max(365) int leadTimeDays,
        @NotNull LocalDate quoteDate,
        LocalDate validUntil) { }
