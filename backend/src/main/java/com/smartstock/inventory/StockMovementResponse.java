package com.smartstock.inventory;

import com.smartstock.entities.StockMovementType;
import java.math.BigDecimal;
import java.time.Instant;

public record StockMovementResponse(
        Long id,
        Long productId,
        StockMovementType movementType,
        BigDecimal quantityDelta,
        String unit,
        String reason,
        Instant createdAt) {
}
