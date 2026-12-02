package com.smartstock.desktop.api;

import java.math.BigDecimal;

public record SaleItemRequest(Long productId, BigDecimal quantity, BigDecimal unitPrice) {
}
