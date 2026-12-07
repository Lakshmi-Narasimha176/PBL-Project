package com.smartstock.desktop.reports.service;

import com.smartstock.desktop.api.ProductInfo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public final class InventoryValuation {
    private InventoryValuation() {}

    public static Result calculate(List<ProductInfo> products) {
        BigDecimal totalStock = BigDecimal.ZERO;
        BigDecimal knownValue = BigDecimal.ZERO;
        int missingCosts = 0;
        for (ProductInfo product : products) {
            if (!product.active()) continue;
            BigDecimal stock = product.currentStock() == null ? BigDecimal.ZERO : product.currentStock();
            totalStock = totalStock.add(stock);
            if (product.purchasePrice() == null) {
                missingCosts++;
            } else {
                knownValue = knownValue.add(stock.multiply(product.purchasePrice())
                        .setScale(2, RoundingMode.HALF_UP));
            }
        }
        return new Result(totalStock, knownValue.setScale(2, RoundingMode.HALF_UP), missingCosts);
    }

    public record Result(BigDecimal totalStock, BigDecimal knownStockValue, int productsMissingCost) {
        public boolean complete() { return productsMissingCost == 0; }
    }
}
