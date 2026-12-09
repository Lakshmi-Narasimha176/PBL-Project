package com.smartstock.purchases;

import com.smartstock.entities.PaymentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdatePurchasePaymentRequest(
        @NotNull PaymentStatus paymentStatus,
        @Size(max = 32) String paymentMethod) {
}
