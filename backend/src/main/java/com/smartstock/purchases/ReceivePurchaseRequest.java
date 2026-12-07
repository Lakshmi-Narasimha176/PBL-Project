package com.smartstock.purchases;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record ReceivePurchaseRequest(@NotEmpty @Size(max = 100) List<@Valid Item> items) {
    public record Item(
            @NotNull @Positive Long purchaseItemId,
            @NotNull @DecimalMin("0.0000") @Digits(integer = 15, fraction = 4) BigDecimal receivedQuantity) {
    }
}
