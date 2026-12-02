package com.smartstock.sales;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public record SaleRequest(@NotEmpty @Size(max=100) List<@Valid Item> items,
        @NotNull @DecimalMin("0") @Digits(integer=15,fraction=4) BigDecimal discountAmount,
        @NotNull @DecimalMin("0") @Digits(integer=5,fraction=4) BigDecimal taxRate,
        @Size(max=32) String paymentMethod) {
    static final BigDecimal MAX_DECIMAL_19_4 = new BigDecimal("999999999999999.9999");

    @AssertTrue(message = "Sale amounts exceed supported decimal precision.")
    public boolean isWithinDecimalLimits() {
        if (items == null || discountAmount == null || taxRate == null) {
            return true;
        }
        BigDecimal subtotal = BigDecimal.ZERO;
        for (Item item : items) {
            if (item == null || item.quantity() == null || item.unitPrice() == null) {
                return true;
            }
            BigDecimal lineTotal = roundToFourDecimals(item.quantity().multiply(item.unitPrice()));
            if (lineTotal.compareTo(MAX_DECIMAL_19_4) > 0) {
                return false;
            }
            subtotal = subtotal.add(lineTotal);
            if (subtotal.compareTo(MAX_DECIMAL_19_4) > 0) {
                return false;
            }
        }
        if (discountAmount.compareTo(subtotal) > 0) {
            return true;
        }
        BigDecimal taxable = subtotal.subtract(discountAmount);
        BigDecimal tax = taxable.multiply(taxRate).divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
        if (tax.compareTo(MAX_DECIMAL_19_4) > 0) {
            return false;
        }
        BigDecimal total = roundToFourDecimals(taxable.add(tax));
        return total.compareTo(MAX_DECIMAL_19_4) <= 0;
    }

    static BigDecimal roundToFourDecimals(BigDecimal value) {
        return value.scale() > 4 ? value.setScale(4, RoundingMode.HALF_UP) : value;
    }

    public record Item(@NotNull @Positive Long productId,
            @NotNull @DecimalMin(value="0.0001") @Digits(integer=15,fraction=4) BigDecimal quantity,
            @NotNull @DecimalMin("0") @Digits(integer=15,fraction=4) BigDecimal unitPrice) {
        @AssertTrue(message = "Line total exceeds supported decimal precision.")
        public boolean isLineTotalWithinLimit() {
            if (quantity == null || unitPrice == null) {
                return true;
            }
            return roundToFourDecimals(quantity.multiply(unitPrice)).compareTo(MAX_DECIMAL_19_4) <= 0;
        }
    }
}
