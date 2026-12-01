package com.smartstock.repositories;

import java.math.BigDecimal;

public interface ProductStockTotal {
    Long getProductId();

    BigDecimal getQuantity();
}
