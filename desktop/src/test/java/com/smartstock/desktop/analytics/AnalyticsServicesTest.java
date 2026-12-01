package com.smartstock.desktop.analytics;

import com.smartstock.desktop.analytics.data.MockDataGenerator;
import com.smartstock.desktop.analytics.data.MockDataset;
import com.smartstock.desktop.analytics.model.DateRange;
import com.smartstock.desktop.analytics.model.InventoryRisk;
import com.smartstock.desktop.analytics.model.InventorySnapshot;
import com.smartstock.desktop.analytics.model.Product;
import com.smartstock.desktop.analytics.model.PurchaseTransaction;
import com.smartstock.desktop.analytics.model.SalesTransaction;
import com.smartstock.desktop.analytics.model.ProductPerformance;
import com.smartstock.desktop.analytics.service.InventoryRiskAnalyzer;
import com.smartstock.desktop.analytics.service.ProfitCalculator;
import com.smartstock.desktop.analytics.service.SalesAnalyticsService;
import com.smartstock.desktop.analytics.service.StockMovementAnalyzer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnalyticsServicesTest {
    private final SalesAnalyticsService analytics = new SalesAnalyticsService();
    private final LocalDate today = LocalDate.of(2026, 12, 1);
    private final Product profitable = product(
            1, "Rice", "Pantry", "10.00", "20.00", "20", "3", "4", null);
    private final Product lossMaking = product(
            2, "Milk", "Dairy", "20.00", "15.00", "0", "4", "3", today.plusDays(5));

    @Test
    void mockDataUsesOneNinetyDayDatasetForSalesAndPurchases() {
        MockDataset generated = new MockDataGenerator().generate(today);

        assertTrue(generated.products().size() >= 30);
        assertTrue(generated.sales().stream().map(SalesTransaction::transactionDate).distinct().count() > 60);
        assertFalse(generated.purchases().isEmpty());
        assertEquals(generated.products().size(), generated.inventory().size());
        assertEquals(generated.sales().size(), new MockDataGenerator().generate(today).sales().size());
        generated.inventory().forEach(snapshot -> {
            BigDecimal sold = generated.sales().stream()
                    .filter(sale -> sale.productId() == snapshot.productId())
                    .map(sale -> BigDecimal.valueOf(sale.unitsSold() - sale.returnedUnits()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal purchased = generated.purchases().stream()
                    .filter(purchase -> purchase.productId() == snapshot.productId())
                    .map(PurchaseTransaction::quantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(snapshot.availableQuantity(), snapshot.openingQuantity().add(purchased).subtract(sold));
        });
    }

    @Test
    void salesReturnsDiscountsPurchasesAndRealizedProfitAreCalculatedSeparately() {
        MockDataset data = fixture(List.of(
                sale("today", today, profitable, 10, 1, "10.00"),
                sale("loss", today, lossMaking, 1, 0, "0.00")),
                List.of(purchase("po-today", today, profitable, "10", "10.00")));

        var summary = analytics.summarize(data, DateRange.TODAY, "All categories", "");

        assertEquals(decimal("186.00"), summary.sales());
        assertEquals(decimal("100.00"), summary.purchases());
        assertEquals(decimal("76.00"), summary.grossProfit());
        assertEquals(decimal("40.86"), summary.grossMarginPercent());
        List<ProductPerformance> productPerformance = analytics.productPerformance(
                data, DateRange.TODAY, "All categories", "");
        assertEquals(decimal("81.00"), productPerformance.stream()
                .filter(item -> item.product().id() == profitable.id())
                .findFirst().orElseThrow().grossProfit());
        assertEquals(decimal("-5.00"), productPerformance.stream()
                .filter(item -> item.product().id() == lossMaking.id())
                .findFirst().orElseThrow().grossProfit());
    }

    @Test
    void categoryAndDateFiltersUseTheSelectedEquivalentPeriods() {
        MockDataset data = fixture(List.of(
                sale("today", today, profitable, 2, 0, "0.00"),
                sale("previous", today.minusDays(1), lossMaking, 1, 0, "0.00")),
                List.of(
                        purchase("po-today", today, profitable, "2", "10.00"),
                        purchase("po-previous", today.minusDays(1), lossMaking, "4", "20.00")));

        var summary = analytics.summarize(data, DateRange.TODAY, "Pantry", "");

        assertEquals(decimal("40.00"), summary.sales());
        assertEquals(decimal("20.00"), summary.purchases());
        assertEquals(decimal("0.00"), summary.previousSales());
        assertEquals(decimal("0.00"), summary.previousPurchases());
        assertEquals(1, analytics.productPerformance(data, DateRange.DAYS_7, "Pantry", "rice").size());
        assertEquals(1, summary.dailyTrends().size());
        assertEquals(today, summary.dailyTrends().get(0).date());
        assertEquals(summary.sales(), summary.dailyTrends().stream()
                .map(com.smartstock.desktop.analytics.model.DailyTrend::sales)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(summary.purchases(), summary.dailyTrends().stream()
                .map(com.smartstock.desktop.analytics.model.DailyTrend::purchases)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    void inventoryValuationSeparatesCostSellingValueAndPotentialProfit() {
        MockDataset data = fixture(List.of(), List.of());

        var valuation = analytics.inventoryValuation(data.products());

        assertEquals(decimal("20"), valuation.totalStock());
        assertEquals(decimal("200.00"), valuation.inventoryCostValue());
        assertEquals(decimal("400.00"), valuation.inventorySellingValue());
        assertEquals(decimal("200.00"), valuation.potentialGrossProfit());
        assertEquals(decimal("200.00"), valuation.categoryCostValue().get("Pantry"));
    }

    @Test
    void movementRulesUseVelocityAndDaysSinceLastSale() {
        MockDataset data = fixture(List.of(
                sale("fast-a", today.minusDays(2), profitable, 10, 0, "0"),
                sale("fast-b", today.minusDays(1), profitable, 10, 0, "0"),
                sale("slow-old", today.minusDays(40), lossMaking, 1, 0, "0")),
                List.of());
        StockMovementAnalyzer analyzer = new StockMovementAnalyzer();

        var fast = analyzer.fastMoving(data, DateRange.DAYS_30, "All categories", "");
        var slow = analyzer.slowMoving(data, DateRange.DAYS_30, "All categories", "");

        assertTrue(fast.stream().anyMatch(item -> item.product().id() == profitable.id()));
        assertTrue(slow.stream().anyMatch(item -> item.product().id() == lossMaking.id()));
    }

    @Test
    void inventoryRisksIncludeLowStockStockoutSlowMovementAndExpirySignals() {
        MockDataset data = fixture(List.of(
                sale("milk-old", today.minusDays(40), lossMaking, 1, 0, "0"),
                sale("rice", today.minusDays(1), profitable, 20, 0, "0")),
                List.of());
        List<InventoryRisk> risks = new InventoryRiskAnalyzer().analyze(data, "All categories", "");

        assertTrue(risks.stream().anyMatch(risk -> risk.product().id() == lossMaking.id()
                && risk.riskType().equals("Low stock")));
        assertTrue(risks.stream().anyMatch(risk -> risk.product().id() == lossMaking.id()
                && risk.riskType().equals("Expiry")));
        assertTrue(risks.stream().anyMatch(risk -> risk.product().id() == lossMaking.id()
                && risk.riskType().equals("Slow moving")));
        assertTrue(risks.stream().anyMatch(risk -> risk.product().id() == lossMaking.id()
                && risk.riskType().equals("Stockout")));
        risks.forEach(risk -> assertNotNull(risk.level()));
    }

    @Test
    void overstockRiskUsesStockCoverageRelativeToSalesVelocity() {
        Product highStock = product(
                3, "Slow cereal", "Pantry", "5.00", "12.00", "500", "10", "5", null);
        MockDataset data = fixtureWithProducts(
                List.of(profitable, lossMaking, highStock),
                List.of(sale("cereal", today.minusDays(1), highStock, 1, 0, "0")),
                List.of());

        assertTrue(new InventoryRiskAnalyzer().analyze(data, "Pantry", "").stream()
                .anyMatch(risk -> risk.product().id() == highStock.id()
                        && risk.riskType().equals("Overstock")));
    }

    @Test
    void zeroRevenueHasZeroMarginAndNoDivisionByZero() {
        MockDataset data = fixture(List.of(), List.of());

        var performance = new ProfitCalculator().calculate(
                data.products(), data.sales(), today.minusDays(6), today);

        assertEquals(decimal("0.00"), performance.get(0).grossMarginPercent());
        assertEquals(decimal("0.0000"), performance.get(0).averageDailySales());
    }

    private MockDataset fixture(List<SalesTransaction> sales, List<PurchaseTransaction> purchases) {
        List<Product> products = List.of(profitable, lossMaking);
        return fixtureWithProducts(products, sales, purchases);
    }

    private MockDataset fixtureWithProducts(
            List<Product> products,
            List<SalesTransaction> sales,
            List<PurchaseTransaction> purchases) {
        return new MockDataset(
                products,
                sales,
                purchases,
                products.stream().map(product -> new InventorySnapshot(
                        product.id(), product.availableQuantity())).toList(),
                today);
    }

    private static Product product(
            long id,
            String name,
            String category,
            String cost,
            String price,
            String stock,
            String minimum,
            String leadTime,
            LocalDate expiry) {
        return new Product(
                id,
                name,
                "SKU-" + id,
                category,
                decimal(cost),
                decimal(price),
                decimal(stock),
                decimal(minimum),
                Integer.parseInt(leadTime),
                decimal("2"),
                expiry);
    }

    private static SalesTransaction sale(
            String id,
            LocalDate date,
            Product product,
            int units,
            int returns,
            String discount) {
        return new SalesTransaction(id, date, product.id(), units, returns, decimal(discount));
    }

    private static PurchaseTransaction purchase(
            String id,
            LocalDate date,
            Product product,
            String quantity,
            String cost) {
        return new PurchaseTransaction(id, date, product.id(), decimal(quantity), decimal(cost));
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
