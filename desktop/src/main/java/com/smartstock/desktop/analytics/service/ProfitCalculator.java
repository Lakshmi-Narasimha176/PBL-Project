package com.smartstock.desktop.analytics.service;

import com.smartstock.desktop.analytics.model.Product;
import com.smartstock.desktop.analytics.model.ProductPerformance;
import com.smartstock.desktop.analytics.model.SalesTransaction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ProfitCalculator {
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    public List<ProductPerformance> calculate(
            List<Product> products,
            List<SalesTransaction> sales,
            LocalDate startDate,
            LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("Start date must not be after end date.");
        }
        Map<Long, Product> productsById = products.stream()
                .collect(java.util.stream.Collectors.toMap(Product::id, product -> product));
        Map<Long, MutablePerformance> selected = new HashMap<>();
        Map<Long, LocalDate> latestSale = new HashMap<>();
        for (Product product : products) {
            selected.put(product.id(), new MutablePerformance());
        }
        for (SalesTransaction sale : sales) {
            Product product = productsById.get(sale.productId());
            if (product == null || sale.transactionDate().isAfter(endDate)) {
                continue;
            }
            latestSale.merge(product.id(), sale.transactionDate(),
                    (previous, next) -> previous.isAfter(next) ? previous : next);
            if (sale.transactionDate().isBefore(startDate)) {
                continue;
            }
            MutablePerformance performance = selected.get(product.id());
            int netUnits = sale.unitsSold() - sale.returnedUnits();
            BigDecimal netRevenue = product.sellingPrice()
                    .multiply(BigDecimal.valueOf(netUnits))
                    .subtract(sale.discountAmount()
                            .multiply(BigDecimal.valueOf(netUnits))
                            .divide(BigDecimal.valueOf(sale.unitsSold()), 8, RoundingMode.HALF_UP));
            performance.units += netUnits;
            performance.revenue = performance.revenue.add(netRevenue);
            performance.cost = performance.cost.add(
                    product.purchasePrice().multiply(BigDecimal.valueOf(netUnits)));
            performance.saleDays.add(sale.transactionDate());
        }

        long periodDays = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        return products.stream().map(product -> {
            MutablePerformance totals = selected.get(product.id());
            BigDecimal profit = totals.revenue.subtract(totals.cost);
            BigDecimal margin = totals.revenue.signum() == 0
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : profit.multiply(BigDecimal.valueOf(100))
                            .divide(totals.revenue, 2, RoundingMode.HALF_UP);
            BigDecimal average = BigDecimal.valueOf(totals.units)
                    .divide(BigDecimal.valueOf(periodDays), 4, RoundingMode.HALF_UP);
            LocalDate lastSaleDate = latestSale.get(product.id());
            long daysSince = lastSaleDate == null
                    ? 90
                    : ChronoUnit.DAYS.between(lastSaleDate, endDate);
            return new ProductPerformance(
                    product,
                    totals.units,
                    totals.saleDays.size(),
                    totals.revenue.setScale(2, RoundingMode.HALF_UP),
                    totals.cost.setScale(2, RoundingMode.HALF_UP),
                    profit.setScale(2, RoundingMode.HALF_UP),
                    margin,
                    average,
                    lastSaleDate,
                    daysSince);
        }).toList();
    }

    private static final class MutablePerformance {
        private int units;
        private BigDecimal revenue = ZERO;
        private BigDecimal cost = ZERO;
        private final Set<LocalDate> saleDays = new HashSet<>();
    }
}
