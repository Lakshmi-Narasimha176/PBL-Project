package com.smartstock.dashboard;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.dashboard.DashboardResponse.Alert;
import com.smartstock.dashboard.DashboardResponse.BusinessSummary;
import com.smartstock.dashboard.DashboardResponse.CategoryStock;
import com.smartstock.dashboard.DashboardResponse.DailyMetric;
import com.smartstock.dashboard.DashboardResponse.InventoryOverview;
import com.smartstock.dashboard.DashboardResponse.LowStockItem;
import com.smartstock.dashboard.DashboardResponse.PurchaseOverview;
import com.smartstock.dashboard.DashboardResponse.RecentPurchase;
import com.smartstock.dashboard.DashboardResponse.RecentTransaction;
import com.smartstock.dashboard.DashboardResponse.SalesOverview;
import com.smartstock.dashboard.DashboardResponse.TopProduct;
import com.smartstock.dashboard.DashboardResponse.UnitStock;
import com.smartstock.entities.PaymentStatus;
import com.smartstock.entities.Product;
import com.smartstock.entities.Purchase;
import com.smartstock.entities.PurchaseItem;
import com.smartstock.entities.PurchaseStatus;
import com.smartstock.entities.Sale;
import com.smartstock.entities.SaleItem;
import com.smartstock.entities.Supplier;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.PurchaseItemRepository;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.SaleRepository;
import com.smartstock.repositories.StockMovementRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {
    private final ProductRepository products;
    private final StockMovementRepository movements;
    private final SaleRepository sales;
    private final SaleItemRepository saleItems;
    private final PurchaseRepository purchases;
    private final PurchaseItemRepository purchaseItems;

    public DashboardService(
            ProductRepository products,
            StockMovementRepository movements,
            SaleRepository sales,
            SaleItemRepository saleItems,
            PurchaseRepository purchases,
            PurchaseItemRepository purchaseItems) {
        this.products = products;
        this.movements = movements;
        this.sales = sales;
        this.saleItems = saleItems;
        this.purchases = purchases;
        this.purchaseItems = purchaseItems;
    }

    @Transactional(readOnly = true)
    public DashboardResponse overview(ShopOwnerPrincipal owner, int days) {
        Long shopId = owner.shopId();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Instant todayStart = today.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant tomorrow = today.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant monthStart = today.withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant previousMonthStart = today.withDayOfMonth(1).minusMonths(1)
                .atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant trendStart = today.minusDays(days - 1L).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant trendEnd = tomorrow;

        List<Product> shopProducts = products.findAllByShop_IdOrderByNameAsc(shopId).stream()
                .filter(Product::isActive)
                .toList();
        Map<Long, BigDecimal> quantities = new HashMap<>();
        movements.stockTotalsByShopId(shopId).forEach(total ->
                quantities.put(total.getProductId(), zero(total.getQuantity())));

        BigDecimal totalStock = BigDecimal.ZERO;
        BigDecimal costValue = BigDecimal.ZERO;
        BigDecimal sellingPotential = BigDecimal.ZERO;
        long noCostProducts = 0;
        List<LowStockItem> lowStock = new ArrayList<>();
        Map<String, Long> categories = new LinkedHashMap<>();
        Map<String, BigDecimal> quantitiesByUnit = new LinkedHashMap<>();
        for (Product product : shopProducts) {
            BigDecimal quantity = quantities.getOrDefault(product.getId(), BigDecimal.ZERO);
            totalStock = totalStock.add(quantity);
            quantitiesByUnit.merge(product.getUnit(), quantity, BigDecimal::add);
            if (product.getPurchasePrice() == null) {
                if (quantity.signum() > 0) noCostProducts++;
            } else {
                costValue = costValue.add(quantity.multiply(product.getPurchasePrice()));
            }
            if (product.getSellingPrice() != null) {
                sellingPotential = sellingPotential.add(quantity.multiply(product.getSellingPrice()));
            }
            if (quantity.compareTo(product.getLowStockThreshold()) <= 0) {
                lowStock.add(new LowStockItem(
                        product.getId(),
                        product.getName(),
                        product.getSku(),
                        quantity,
                        product.getLowStockThreshold(),
                        quantity.signum() <= 0,
                        product.getLowStockThreshold().subtract(quantity).max(BigDecimal.ZERO)));
            }
            String category = product.getCategory() == null || product.getCategory().isBlank()
                    ? "Uncategorized" : product.getCategory();
            categories.merge(category, 1L, Long::sum);
        }
        lowStock.sort(Comparator.comparing(LowStockItem::outOfStock).reversed()
                .thenComparing(LowStockItem::availableQuantity)
                .thenComparing(LowStockItem::name, String.CASE_INSENSITIVE_ORDER));

        SalesOverview salesOverview = salesOverview(shopId, todayStart, tomorrow, monthStart, previousMonthStart);
        PurchaseOverview purchaseOverview = purchaseOverview(shopId, todayStart, tomorrow, monthStart);
        List<DailyMetric> salesTrend = dailySeries(
                today.minusDays(days - 1L), today, sales.dailyTotals(shopId, trendStart, trendEnd));
        List<DailyMetric> purchaseTrend = dailySeries(
                today.minusDays(days - 1L), today,
                purchases.dailyTotals(shopId, PurchaseStatus.CANCELLED, trendStart, trendEnd));
        List<TopProduct> topProducts = topProducts(shopId, monthStart, tomorrow);

        List<RecentTransaction> transactions = recentTransactions(shopId);
        List<Alert> alerts = alerts(lowStock, purchaseOverview);
        String salesInsight = salesOverview.todayTransactions() == 0
                ? "No completed sales have been recorded today."
                : "Today: " + salesOverview.todayTransactions() + " completed transactions totaling "
                        + salesOverview.todaySales().toPlainString() + ".";
        String inventoryInsight = noCostProducts == 0
                ? "Purchase-cost valuation uses the latest recorded purchase cost for stocked products."
                : noCostProducts + " stocked product(s) have no purchase cost; their cost valuation is excluded.";
        String purchaseInsight = purchaseOverview.pendingReceipts() == 0
                ? "No purchases are waiting for stock receipt."
                : purchaseOverview.pendingReceipts() + " purchase(s) are awaiting full stock receipt.";
        String bestSellerInsight = topProducts.isEmpty()
                ? "Best-selling products will appear when completed sales are recorded."
                : "Top seller this month: " + topProducts.getFirst().name() + " ("
                        + topProducts.getFirst().quantitySold().toPlainString() + " sold).";

        return new DashboardResponse(
                new InventoryOverview(
                        shopProducts.size(),
                        totalStock,
                        scale(costValue),
                        scale(sellingPotential),
                        lowStock.size(),
                        lowStock.stream().filter(LowStockItem::outOfStock).count(),
                        noCostProducts,
                        quantitiesByUnit.entrySet().stream()
                                .sorted(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER))
                                .map(entry -> new UnitStock(entry.getKey(), entry.getValue()))
                                .toList()),
                salesOverview,
                purchaseOverview,
                lowStock,
                transactions,
                alerts,
                new BusinessSummary(salesInsight, inventoryInsight, purchaseInsight, bestSellerInsight),
                salesTrend,
                purchaseTrend,
                topProducts,
                categories.entrySet().stream()
                        .sorted(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER))
                        .map(entry -> new CategoryStock(entry.getKey(), entry.getValue()))
                        .toList());
    }

    private SalesOverview salesOverview(
            Long shopId, Instant todayStart, Instant tomorrow, Instant monthStart, Instant previousMonthStart) {
        List<Object[]> today = sales.summary(shopId, todayStart, tomorrow);
        List<Object[]> month = sales.summary(shopId, monthStart, tomorrow);
        List<Object[]> previous = sales.summary(shopId, previousMonthStart, monthStart);
        BigDecimal todayTotal = value(today.getFirst()[3]);
        long todayCount = ((Number) today.getFirst()[4]).longValue();
        BigDecimal monthlyTotal = value(month.getFirst()[3]);
        BigDecimal previousTotal = value(previous.getFirst()[3]);
        BigDecimal average = todayCount == 0 ? BigDecimal.ZERO
                : todayTotal.divide(BigDecimal.valueOf(todayCount), 4, RoundingMode.HALF_UP);
        return new SalesOverview(scale(todayTotal), todayCount, scale(monthlyTotal), average, scale(previousTotal));
    }

    private PurchaseOverview purchaseOverview(
            Long shopId, Instant todayStart, Instant tomorrow, Instant monthStart) {
        long pending = purchases.countByShop_IdAndStatus(shopId, PurchaseStatus.ORDERED)
                + purchases.countByShop_IdAndStatus(shopId, PurchaseStatus.PARTIALLY_RECEIVED);
        List<Purchase> recent = purchases.findRecentByShop_IdAndStatusInOrderByPurchasedAtDesc(
                shopId,
                List.of(PurchaseStatus.PARTIALLY_RECEIVED, PurchaseStatus.RECEIVED),
                PageRequest.of(0, 5));
        List<RecentPurchase> recentResponse = recent.stream().map(purchase -> {
            Supplier supplier = purchase.getSupplier();
            return new RecentPurchase(
                    purchase.getId(),
                    supplier == null ? null : supplier.getName(),
                    purchase.getTotalAmount(),
                    purchase.getPurchasedAt(),
                    purchase.getStatus().name());
        }).toList();
        return new PurchaseOverview(
                scale(purchases.sumAmount(shopId, PurchaseStatus.CANCELLED, todayStart, tomorrow)),
                scale(purchases.sumAmount(shopId, PurchaseStatus.CANCELLED, monthStart, tomorrow)),
                scale(purchases.sumAllAmounts(shopId, PurchaseStatus.CANCELLED)),
                purchases.countByShop_IdAndStatusNot(shopId, PurchaseStatus.CANCELLED),
                pending,
                purchases.countUnpaid(shopId, PaymentStatus.PAID, PurchaseStatus.CANCELLED),
                recentResponse);
    }

    private List<RecentTransaction> recentTransactions(Long shopId) {
        List<Sale> recentSales = sales.findAllByShop_IdOrderBySoldAtDesc(shopId, PageRequest.of(0, 5)).getContent();
        List<Purchase> recentPurchases = purchases.findRecentByShop_IdAndStatusInOrderByPurchasedAtDesc(
                shopId,
                List.of(PurchaseStatus.DRAFT, PurchaseStatus.ORDERED, PurchaseStatus.PARTIALLY_RECEIVED,
                        PurchaseStatus.RECEIVED),
                PageRequest.of(0, 5));
        Map<Long, List<SaleItem>> saleLines = new HashMap<>();
        if (!recentSales.isEmpty()) {
            saleItems.findAllByShop_IdAndSale_IdInOrderBySale_IdAscLineNumberAsc(
                            shopId, recentSales.stream().map(Sale::getId).toList())
                    .forEach(item -> saleLines.computeIfAbsent(item.getSale().getId(), ignored -> new ArrayList<>()).add(item));
        }
        Map<Long, List<PurchaseItem>> purchaseLines = new HashMap<>();
        if (!recentPurchases.isEmpty()) {
            purchaseItems.findAllByShop_IdAndPurchase_IdInOrderByPurchase_IdAscLineNumberAsc(
                            shopId, recentPurchases.stream().map(Purchase::getId).toList())
                    .forEach(item -> purchaseLines.computeIfAbsent(item.getPurchase().getId(), ignored -> new ArrayList<>()).add(item));
        }
        List<RecentTransaction> result = new ArrayList<>();
        recentSales.forEach(sale -> {
            List<SaleItem> lines = saleLines.getOrDefault(sale.getId(), List.of());
            result.add(new RecentTransaction(
                    sale.getId(),
                    "SALE",
                    sale.getSoldAt(),
                    lines.stream().map(item -> item.getProduct().getName()).distinct().limit(3)
                            .reduce((first, second) -> first + ", " + second).orElse("Sale"),
                    lines.stream().map(SaleItem::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add),
                    sale.getTotalAmount(),
                    "COMPLETED"));
        });
        recentPurchases.forEach(purchase -> {
            List<PurchaseItem> lines = purchaseLines.getOrDefault(purchase.getId(), List.of());
            result.add(new RecentTransaction(
                    purchase.getId(),
                    "PURCHASE",
                    purchase.getPurchasedAt(),
                    lines.stream().map(item -> item.getProduct().getName()).distinct().limit(3)
                            .reduce((first, second) -> first + ", " + second).orElse("Purchase"),
                    lines.stream().map(PurchaseItem::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add),
                    purchase.getTotalAmount(),
                    purchase.getStatus().name()));
        });
        return result.stream().sorted(Comparator.comparing(RecentTransaction::occurredAt).reversed())
                .limit(10).toList();
    }

    private List<TopProduct> topProducts(Long shopId, Instant from, Instant to) {
        return saleItems.topSelling(shopId, from, to, PageRequest.of(0, 5)).stream()
                .map(row -> new TopProduct(
                        ((Number) row[0]).longValue(),
                        (String) row[1],
                        (String) row[2],
                        value(row[3]),
                        value(row[4])))
                .toList();
    }

    private static List<DailyMetric> dailySeries(LocalDate first, LocalDate last, List<Object[]> rows) {
        Map<LocalDate, DailyMetric> byDate = new HashMap<>();
        for (Object[] row : rows) {
            LocalDate date = row[0] instanceof Date sqlDate ? sqlDate.toLocalDate()
                    : row[0] instanceof LocalDate localDate ? localDate : LocalDate.parse(row[0].toString());
            byDate.put(date, new DailyMetric(date, value(row[1]), ((Number) row[2]).longValue()));
        }
        List<DailyMetric> result = new ArrayList<>();
        for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
            result.add(byDate.getOrDefault(day, new DailyMetric(day, BigDecimal.ZERO, 0)));
        }
        return result;
    }

    private static List<Alert> alerts(List<LowStockItem> lowStock, PurchaseOverview purchases) {
        List<Alert> alerts = new ArrayList<>();
        lowStock.forEach(item -> alerts.add(new Alert(
                "stock-" + item.productId(),
                item.outOfStock() ? "HIGH" : "MEDIUM",
                item.outOfStock() ? "Out of stock: " + item.name() : "Low stock: " + item.name(),
                "Available " + item.availableQuantity().toPlainString() + "; minimum threshold "
                        + item.threshold().toPlainString() + ".",
                "View product",
                "/#low-stock")));
        if (purchases.pendingReceipts() > 0) {
            alerts.add(new Alert(
                    "purchase-receipts",
                    "MEDIUM",
                    "Purchases awaiting receipt",
                    purchases.pendingReceipts() + " purchase(s) are not fully received.",
                    "Review purchases",
                    "/purchases"));
        }
        if (purchases.unpaidInvoices() > 0) {
            alerts.add(new Alert(
                    "supplier-invoices",
                    "LOW",
                    "Supplier invoices need payment",
                    purchases.unpaidInvoices() + " non-cancelled invoice(s) are not marked paid.",
                    "Review invoices",
                    "/purchases?paymentStatus=UNPAID"));
        }
        return alerts;
    }

    private static BigDecimal value(Object value) {
        if (value == null) return BigDecimal.ZERO;
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }

    private static BigDecimal zero(BigDecimal value) {
        return Objects.requireNonNullElse(value, BigDecimal.ZERO);
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP);
    }
}
