package com.smartstock.desktop.api;

import java.math.BigDecimal;

public record StockMovementInfo(
        Long id,
        Long productId,
        String movementType,
        BigDecimal quantityDelta,
        String unit,
        String reason,
        String createdAt) {
}
