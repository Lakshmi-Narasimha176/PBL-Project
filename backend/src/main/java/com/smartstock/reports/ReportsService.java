package com.smartstock.reports;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.PurchaseStatus;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.SaleRepository;
import com.smartstock.repositories.SaleReturnItemRepository;
import com.smartstock.repositories.SaleReturnRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportsService {
    private static final int MAX_DAYS = 366;
    private final SaleRepository sales;
    private final SaleItemRepository saleItems;
    private final PurchaseRepository purchases;
    private final EntityManager entityManager;
    private final SaleReturnRepository saleReturns;
    private final SaleReturnItemRepository saleReturnItems;

    public ReportsService(SaleRepository sales, SaleItemRepository saleItems,
            PurchaseRepository purchases, EntityManager entityManager) {
        this(sales, saleItems, purchases, entityManager, null, null);
    }

    @Autowired
    public ReportsService(SaleRepository sales, SaleItemRepository saleItems,
            PurchaseRepository purchases, EntityManager entityManager,
            SaleReturnRepository saleReturns, SaleReturnItemRepository saleReturnItems) {
        this.sales = sales;
        this.saleItems = saleItems;
        this.purchases = purchases;
        this.entityManager = entityManager;
        this.saleReturns = saleReturns;
        this.saleReturnItems = saleReturnItems;
    }

    @Transactional(readOnly = true)
    public ReportsResponse get(ShopOwnerPrincipal owner, Instant from, Instant to) {
        if (owner == null || owner.shopId() == null) throw new InvalidReportRequestException("An authenticated shop is required.");
        if (from == null || to == null || !from.isBefore(to)
                || to.isAfter(from.plusSeconds(MAX_DAYS * 24L * 60 * 60))) {
            throw new InvalidReportRequestException("Provide a valid date range of at most 366 days.");
        }
        Object[] summary = sales.summary(owner.shopId(), from, to).get(0);
        Object[] costSummary = saleItems.costSummary(owner.shopId(), from, to).get(0);
        long saleLineCount = number(costSummary[1]);
        boolean saleCostsComplete = saleLineCount == number(costSummary[2]);

        BigDecimal refundedSubtotal = BigDecimal.ZERO;
        BigDecimal refundedDiscount = BigDecimal.ZERO;
        BigDecimal refundedTotal = BigDecimal.ZERO;
        BigDecimal cogsReversed = BigDecimal.ZERO;
        boolean returnCostsComplete = true;
        if (saleReturns != null) {
            List<Object[]> returnRows = saleReturns.settledSummary(owner.shopId(), from, to);
            if (!returnRows.isEmpty()) {
                Object[] ret = returnRows.get(0);
                refundedSubtotal = decimal(ret[0]);
                refundedDiscount = decimal(ret[1]);
                refundedTotal = decimal(ret[3]);
                cogsReversed = decimal(ret[4]);
                long returnCount = number(ret[5]);
                long knownReturnCostCount = number(ret[6]);
                returnCostsComplete = returnCount == knownReturnCostCount;
            }
        } else {
            List<Object[]> legacyReturnRows = saleItems.restockedReturnCostSummary(owner.shopId(), from, to);
            if (!legacyReturnRows.isEmpty()) {
                Object[] ret = legacyReturnRows.get(0);
                cogsReversed = decimal(ret[0]);
                returnCostsComplete = number(ret[1]) == number(ret[2]);
            }
        }

        boolean costsComplete = saleCostsComplete && returnCostsComplete;
        BigDecimal grossRevenueExTaxDiscount = decimal(summary[0]).subtract(decimal(summary[1]));
        BigDecimal netReturnExTaxDiscount = refundedSubtotal.subtract(refundedDiscount);
        BigDecimal revenueExcludingTaxAndDiscount = grossRevenueExTaxDiscount.subtract(netReturnExTaxDiscount);
        BigDecimal costOfGoodsSold = costsComplete ? decimal(costSummary[0]).subtract(cogsReversed) : null;
        BigDecimal grossProfit = costsComplete ? revenueExcludingTaxAndDiscount.subtract(costOfGoodsSold) : null;
        BigDecimal margin = costsComplete && revenueExcludingTaxAndDiscount.signum() != 0
                ? grossProfit.multiply(new BigDecimal("100")).divide(revenueExcludingTaxAndDiscount, 2,
                        java.math.RoundingMode.HALF_UP)
                : costsComplete ? BigDecimal.ZERO.setScale(2) : null;
        var dailySales = sales.dailyTotals(owner.shopId(), from, to).stream()
                .map(row -> new ReportsResponse.Daily(asDate(row[0]), decimal(row[1]), number(row[2]))).toList();
        List<ReportsResponse.Payment> payments = entityManager.createQuery(
                "select s.paymentMethod, sum(s.totalAmount), count(s) from Sale s "
                        + "where s.shop.id = :shop and s.soldAt >= :from and s.soldAt < :to "
                        + "group by s.paymentMethod order by sum(s.totalAmount) desc", Object[].class)
                .setParameter("shop", owner.shopId()).setParameter("from", from).setParameter("to", to)
                .getResultList().stream()
                .map(row -> new ReportsResponse.Payment(row[0] == null ? "Unspecified" : row[0].toString(),
                        decimal(row[1]), number(row[2]))).toList();
        List<ReportsResponse.ProductSales> bestSellers = saleItems.topSelling(owner.shopId(), from, to,
                        PageRequest.of(0, 20)).stream()
                .map(row -> new ReportsResponse.ProductSales(((Number) row[0]).longValue(), row[1].toString(),
                        row[2] == null ? "" : row[2].toString(), decimal(row[3]), decimal(row[4]))).toList();

        Map<Long, Object[]> returnsByProduct = new LinkedHashMap<>();
        if (saleReturnItems != null) {
            for (Object[] rRow : saleReturnItems.settledByProduct(owner.shopId(), from, to)) {
                returnsByProduct.put(((Number) rRow[0]).longValue(), rRow);
            }
        } else {
            for (Object[] rRow : saleItems.returnsByProduct(owner.shopId(), from, to)) {
                returnsByProduct.put(((Number) rRow[0]).longValue(), rRow);
            }
        }
        List<ReportsResponse.ProductProfitability> productProfitability = saleItems.profitabilityByProduct(
                        owner.shopId(), from, to, PageRequest.of(0, 20)).stream()
                .map(row -> {
                    Long productId = ((Number) row[0]).longValue();
                    Object[] retRow = returnsByProduct.get(productId);
                    boolean saleProductCostsComplete = number(row[6]) == number(row[7]);
                    boolean retProductCostsComplete = retRow == null || number(retRow[4]) == number(retRow[5]);
                    boolean productCostsComplete = saleProductCostsComplete && retProductCostsComplete;
                    BigDecimal retQty = retRow == null ? BigDecimal.ZERO : decimal(retRow[1]);
                    BigDecimal retNetRev = retRow == null ? BigDecimal.ZERO : decimal(retRow[2]);
                    BigDecimal retCogs = retRow == null ? BigDecimal.ZERO : decimal(retRow[3]);
                    BigDecimal productCost = productCostsComplete ? decimal(row[5]).subtract(retCogs) : null;
                    BigDecimal lineRevenue = decimal(row[4]).subtract(retNetRev);
                    return new ReportsResponse.ProductProfitability(productId,
                            row[1].toString(), row[2] == null ? "" : row[2].toString(), decimal(row[3]).subtract(retQty),
                            lineRevenue, productCost,
                            productCostsComplete ? lineRevenue.subtract(productCost) : null);
                }).toList();

        BigDecimal expenditure = purchases.sumAmount(owner.shopId(), PurchaseStatus.CANCELLED, from, to);
        List<ReportsResponse.Daily> dailyPurchases = purchases.dailyTotals(owner.shopId(),
                        PurchaseStatus.CANCELLED, from, to).stream()
                .map(row -> new ReportsResponse.Daily(asDate(row[0]), decimal(row[1]), number(row[2]))).toList();
        List<ReportsResponse.SupplierPurchases> supplierPurchases = entityManager.createQuery(
                "select coalesce(supplier.name, 'Unassigned'), sum(p.totalAmount), count(p) from Purchase p "
                        + "left join p.supplier supplier on supplier.shop.id = :shop "
                        + "where p.shop.id = :shop and p.status <> :cancelled "
                        + "and p.status <> com.smartstock.entities.PurchaseStatus.DRAFT and p.purchasedAt >= :from "
                        + "and p.purchasedAt < :to group by supplier.name order by sum(p.totalAmount) desc",
                Object[].class).setParameter("shop", owner.shopId()).setParameter("cancelled", PurchaseStatus.CANCELLED)
                .setParameter("from", from).setParameter("to", to).setMaxResults(20).getResultList().stream()
                .map(row -> new ReportsResponse.SupplierPurchases(row[0].toString(), decimal(row[1]), number(row[2])))
                .toList();
        return new ReportsResponse(from, to,
                new ReportsResponse.Sales(decimal(summary[3]).subtract(refundedTotal), number(summary[4]), dailySales, payments, bestSellers),
                new ReportsResponse.Purchases(expenditure, purchases.countForReport(owner.shopId(),
                        PurchaseStatus.CANCELLED, from, to), dailyPurchases, supplierPurchases),
                costsComplete, costsComplete ? null
                        : "One or more sold or returned lines in this range predate cost snapshots or have no recorded purchase cost; gross profit and margin are unavailable.",
                new ReportsResponse.ProfitAndLoss(revenueExcludingTaxAndDiscount, costOfGoodsSold, grossProfit,
                        margin, productProfitability));
    }

    private static BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO : value instanceof BigDecimal b ? b : new BigDecimal(value.toString());
    }
    private static long number(Object value) { return value == null ? 0 : ((Number) value).longValue(); }
    private static LocalDate asDate(Object value) {
        if (value instanceof LocalDate date) return date;
        if (value instanceof java.sql.Date date) return date.toLocalDate();
        return LocalDate.parse(value.toString());
    }
}
