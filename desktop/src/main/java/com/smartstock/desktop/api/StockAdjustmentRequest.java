package com.smartstock.desktop.api;

import java.math.BigDecimal;

public record StockAdjustmentRequest(BigDecimal quantityDelta, String reason) {
}
