package com.smartstock.inventory;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record StockAdjustmentRequest(
        @NotNull @Digits(integer = 15, fraction = 4) BigDecimal quantityDelta,
        @NotBlank @Size(max = 255) String reason) {
}
