package com.smartstock.desktop.analytics.service;

import com.smartstock.desktop.analytics.data.MockDataset;
import com.smartstock.desktop.analytics.model.AnalyticsSummary;
import com.smartstock.desktop.analytics.model.DailyTrend;
import com.smartstock.desktop.analytics.model.DateRange;
import com.smartstock.desktop.analytics.model.InventoryValuation;
import com.smartstock.desktop.analytics.model.Product;
import com.smartstock.desktop.analytics.model.ProductPerformance;
import com.smartstock.desktop.analytics.model.PurchaseTransaction;
import com.smartstock.desktop.analytics.model.SalesTransaction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class SalesAnalyticsService {
    private final ProfitCalculator profitCalculator = new ProfitCalculator();

    public AnalyticsSummary summarize(MockDataset data, DateRange range, String category, String search) {
        LocalDate end = data.asOfDate();
        LocalDate start = range.startDate(end);
        LocalDate previousEnd = start.minusDays(1);
        LocalDate previousStart = previousEnd.minusDays(range.numberOfDays() - 1L);
        Predicate<Product> matches = product -> matches(product, category, search);
        List<Product> products = data.products().stream().filter(matches).toList();
        Map<Long, Product> productsById = products.stream()
                .collect(java.util.stream.Collectors.toMap(Product::id, product -> product));

        BigDecimal sales = salesAmount(data.sales(), productsById, start, end, data.productsById());
        BigDecimal purchases = purchaseAmount(data.purchases(), productsById, start, end);
        BigDecimal previousSales = salesAmount(data.sales(), productsById, previousStart, previousEnd, data.productsById());
        BigDecimal previousPurchases = purchaseAmount(data.purchases(), productsById, previousStart, previousEnd);
        List<ProductPerformance> performance =
                profitCalculator.calculate(products, data.sales(), start, end);
        BigDecimal grossProfit = performance.stream()
                .map(ProductPerformance::grossProfit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal margin = sales.signum() == 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : grossProfit.multiply(BigDecimal.valueOf(100))
                        .divide(sales, 2, RoundingMode.HALF_UP);
        BigDecimal previousGrossProfit = profitCalculator.calculate(
                        products, data.sales(), previousStart, previousEnd)
                .stream()
                .map(ProductPerformance::grossProfit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        InventoryValuation valuation = inventoryValuation(products);
        long lowStock = products.stream()
                .filter(product -> product.availableQuantity().compareTo(product.minimumStock()) < 0)
                .count();

        return new AnalyticsSummary(
                sales,
                purchases,
                grossProfit,
                margin,
                valuation.totalStock(),
                valuation.inventoryCostValue(),
                valuation.inventorySellingValue(),
                valuation.potentialGrossProfit(),
                lowStock,
                valuation.categoryCostValue(),
                dailyTrends(data, productsById, start, end),
                previousSales,
                previousPurchases,
                previousGrossProfit);
    }

    public List<ProductPerformance> productPerformance(
            MockDataset data,
            DateRange range,
            String category,
            String search) {
        List<Product> products = data.products().stream()
                .filter(product -> matches(product, category, search))
                .toList();
        return profitCalculator.calculate(
                products, data.sales(), range.startDate(data.asOfDate()), data.asOfDate());
    }

    public InventoryValuation inventoryValuation(List<Product> products) {
        BigDecimal stock = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        BigDecimal selling = BigDecimal.ZERO;
        Map<String, BigDecimal> categories = new java.util.TreeMap<>();
        for (Product product : products) {
            BigDecimal costValue = product.availableQuantity().multiply(product.purchasePrice());
            stock = stock.add(product.availableQuantity());
            cost = cost.add(costValue);
            selling = selling.add(product.availableQuantity().multiply(product.sellingPrice()));
            categories.merge(product.category(), costValue, BigDecimal::add);
        }
        return new InventoryValuation(
                stock,
                money(cost),
                money(selling),
                money(selling.subtract(cost)),
                categories.entrySet().stream().collect(LinkedHashMap::new,
                        (map, entry) -> map.put(entry.getKey(), money(entry.getValue())),
                        LinkedHashMap::putAll));
    }

    public List<DailyTrend> dailyTrends(
            MockDataset data,
            Map<Long, Product> products,
            LocalDate start,
            LocalDate end) {
        Map<LocalDate, BigDecimal[]> totals = new LinkedHashMap<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            totals.put(day, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        }
        for (SalesTransaction transaction : data.sales()) {
            BigDecimal[] daily = totals.get(transaction.transactionDate());
            Product product = products.get(transaction.productId());
            if (daily != null && product != null) {
                BigDecimal netSales = product.sellingPrice()
                        .multiply(BigDecimal.valueOf(transaction.unitsSold() - transaction.returnedUnits()))
                        .subtract(transaction.discountAmount()
                                .multiply(BigDecimal.valueOf(transaction.unitsSold() - transaction.returnedUnits()))
                                .divide(BigDecimal.valueOf(transaction.unitsSold()), 8, RoundingMode.HALF_UP));
                daily[0] = daily[0].add(netSales);
            }
        }
        for (PurchaseTransaction transaction : data.purchases()) {
            BigDecimal[] daily = totals.get(transaction.purchaseDate());
            if (daily != null && products.containsKey(transaction.productId())) {
                daily[1] = daily[1].add(transaction.amount());
            }
        }
        List<DailyTrend> trends = new ArrayList<>();
        totals.forEach((date, amounts) -> trends.add(new DailyTrend(date, money(amounts[0]), money(amounts[1]))));
        return List.copyOf(trends);
    }

    private BigDecimal salesAmount(
            List<SalesTransaction> sales,
            Map<Long, Product> filteredProducts,
            LocalDate start,
            LocalDate end,
            Map<Long, Product> allProducts) {
        return sales.stream()
                .filter(transaction -> !transaction.transactionDate().isBefore(start)
                        && !transaction.transactionDate().isAfter(end)
                        && filteredProducts.containsKey(transaction.productId()))
                .map(transaction -> {
                    Product product = allProducts.get(transaction.productId());
                    int netUnits = transaction.unitsSold() - transaction.returnedUnits();
                    return product.sellingPrice()
                            .multiply(BigDecimal.valueOf(netUnits))
                            .subtract(transaction.discountAmount()
                                    .multiply(BigDecimal.valueOf(netUnits))
                                    .divide(BigDecimal.valueOf(transaction.unitsSold()), 8, RoundingMode.HALF_UP));
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal purchaseAmount(
            List<PurchaseTransaction> purchases,
            Map<Long, Product> products,
            LocalDate start,
            LocalDate end) {
        return purchases.stream()
                .filter(purchase -> !purchase.purchaseDate().isBefore(start)
                        && !purchase.purchaseDate().isAfter(end)
                        && products.containsKey(purchase.productId()))
                .map(PurchaseTransaction::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private boolean matches(Product product, String category, String search) {
        boolean categoryMatches = category == null || category.isBlank() || "All categories".equals(category)
                || product.category().equals(category);
        String query = search == null ? "" : search.trim().toLowerCase(java.util.Locale.ROOT);
        boolean searchMatches = query.isBlank()
                || product.name().toLowerCase(java.util.Locale.ROOT).contains(query)
                || product.sku().toLowerCase(java.util.Locale.ROOT).contains(query);
        return categoryMatches && searchMatches;
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
