package com.smartstock.reports;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.PurchaseStatus;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.SaleRepository;
import com.smartstock.repositories.SaleReturnItemRepository;
import com.smartstock.repositories.SaleReturnRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

class ReportsServiceTest {
    private SaleRepository sales;
    private SaleItemRepository items;
    private PurchaseRepository purchases;
    private EntityManager entityManager;
    private ReportsService service;
    private final Instant from = Instant.parse("2026-12-01T00:00:00Z");
    private final Instant to = Instant.parse("2026-12-08T00:00:00Z");

    @SuppressWarnings("unchecked")
    @BeforeEach void setUp() {
        sales = mock(SaleRepository.class);
        items = mock(SaleItemRepository.class);
        purchases = mock(PurchaseRepository.class);
        entityManager = mock(EntityManager.class);
        TypedQuery<Object[]> query = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(Object[].class))).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.setMaxResults(anyInt())).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of());
        when(sales.summary(anyLong(), any(), any())).thenReturn(List.<Object[]>of(new Object[] {
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("12.34"), 2L }));
        when(sales.dailyTotals(anyLong(), any(), any())).thenReturn(List.of());
        when(items.topSelling(anyLong(), any(), any(), any(Pageable.class))).thenReturn(List.of());
        when(items.costSummary(anyLong(), any(), any())).thenReturn(java.util.Collections.singletonList(
                new Object[] { BigDecimal.ZERO, 0L, 0L }));
        when(items.restockedReturnCostSummary(anyLong(), any(), any())).thenReturn(java.util.Collections.singletonList(new Object[] { BigDecimal.ZERO, 0L, 0L }));
        when(items.returnsByProduct(anyLong(), any(), any())).thenReturn(List.of());
        when(items.profitabilityByProduct(anyLong(), any(), any(), any(Pageable.class))).thenReturn(List.of());
        when(purchases.sumAmount(anyLong(), any(), any(), any())).thenReturn(BigDecimal.ZERO);
        when(purchases.dailyTotals(anyLong(), any(), any(), any())).thenReturn(List.of());
        when(purchases.countForReport(anyLong(), any(), any(), any())).thenReturn(0L);
        service = new ReportsService(sales, items, purchases, entityManager);
    }

    @Test void aggregatesAreScopedToAuthenticatedShopAndUseHalfOpenDateRange() {
        var report = service.get(new ShopOwnerPrincipal(7L, 82L), from, to);
        assertEquals(new BigDecimal("12.34"), report.sales().revenue());
        assertEquals(2L, report.sales().transactionCount());
        assertTrue(report.costOfGoodsSoldAvailable());
        assertEquals(BigDecimal.ZERO, report.profitAndLoss().costOfGoodsSold());
        verify(sales).summary(82L, from, to);
        verify(sales).dailyTotals(82L, from, to);
        verify(items).topSelling(eq(82L), eq(from), eq(to), any(Pageable.class));
        verify(purchases).sumAmount(82L, PurchaseStatus.CANCELLED, from, to);
        verify(purchases).countForReport(82L, PurchaseStatus.CANCELLED, from, to);
        verify(entityManager).createQuery(contains("s.shop.id = :shop"), eq(Object[].class));
        verify(entityManager).createQuery(contains("p.shop.id = :shop"), eq(Object[].class));
    }

    @Test void rejectsEmptyReversedAndOverlongDateRangesBeforeQuerying() {
        assertThrows(InvalidReportRequestException.class,
                () -> service.get(new ShopOwnerPrincipal(7L, 82L), from, from));
        assertThrows(InvalidReportRequestException.class,
                () -> service.get(new ShopOwnerPrincipal(7L, 82L), to, from));
        assertThrows(InvalidReportRequestException.class,
                () -> service.get(new ShopOwnerPrincipal(7L, 82L), from, from.plusSeconds(367L * 86400)));
        assertThrows(InvalidReportRequestException.class, () -> service.get(null, from, to));
        verifyNoInteractions(sales, items, purchases);
    }

    @Test void calculatesGrossProfitAndMarginOnlyWhenEverySaleLineHasCost() {
        when(sales.summary(82L, from, to)).thenReturn(List.<Object[]>of(new Object[] {
                new BigDecimal("100.00"), new BigDecimal("5.00"), new BigDecimal("4.75"),
                new BigDecimal("99.75"), 2L }));
        when(items.costSummary(82L, from, to)).thenReturn(java.util.Collections.singletonList(new Object[] {
                new BigDecimal("18.00"), 2L, 2L }));
        when(items.profitabilityByProduct(eq(82L), eq(from), eq(to), any(Pageable.class)))
                .thenReturn(List.<Object[]>of(new Object[] { 3L, "Rice", "R-1", new BigDecimal("2"),
                        new BigDecimal("50"), new BigDecimal("12.50"), 1L, 1L }));

        var report = service.get(new ShopOwnerPrincipal(7L, 82L), from, to);

        assertTrue(report.costOfGoodsSoldAvailable());
        assertNull(report.profitUnavailableReason());
        assertEquals(new BigDecimal("95.00"), report.profitAndLoss().revenueExcludingTaxAndDiscount());
        assertEquals(new BigDecimal("18.00"), report.profitAndLoss().costOfGoodsSold());
        assertEquals(new BigDecimal("77.00"), report.profitAndLoss().grossProfit());
        assertEquals(new BigDecimal("81.05"), report.profitAndLoss().grossProfitMarginPercent());
        assertEquals(new BigDecimal("37.50"), report.profitAndLoss().byProduct().getFirst()
                .grossProfitBeforeInvoiceDiscount());
    }

    @Test void keepsHistoricalOrMissingSaleCostsUnavailableInsteadOfEstimating() {
        when(items.costSummary(82L, from, to)).thenReturn(java.util.Collections.singletonList(new Object[] {
                new BigDecimal("12.50"), 2L, 1L }));
        when(items.profitabilityByProduct(eq(82L), eq(from), eq(to), any(Pageable.class)))
                .thenReturn(List.<Object[]>of(new Object[] { 3L, "Rice", "R-1", new BigDecimal("2"),
                        new BigDecimal("50"), new BigDecimal("12.50"), 2L, 1L }));

        var report = service.get(new ShopOwnerPrincipal(7L, 82L), from, to);

        assertFalse(report.costOfGoodsSoldAvailable());
        assertNull(report.profitAndLoss().costOfGoodsSold());
        assertNull(report.profitAndLoss().grossProfit());
        assertNull(report.profitAndLoss().byProduct().getFirst().grossProfitBeforeInvoiceDiscount());
        assertTrue(report.profitUnavailableReason().contains("pre-date cost snapshots")
                || report.profitUnavailableReason().contains("predate cost snapshots"));
    }

    @Test void reversesRestockedKnownCostAndKeepsUnknownReturnCostUnavailable() {
        when(sales.summary(82L,from,to)).thenReturn(List.<Object[]>of(new Object[]{new BigDecimal("100"),BigDecimal.ZERO,BigDecimal.ZERO,new BigDecimal("100"),1L}));
        when(items.costSummary(82L,from,to)).thenReturn(java.util.Collections.singletonList(new Object[]{new BigDecimal("18"),1L,1L}));
        when(items.restockedReturnCostSummary(82L,from,to)).thenReturn(java.util.Collections.singletonList(new Object[]{new BigDecimal("5"),1L,1L}));
        when(items.returnsByProduct(82L,from,to)).thenReturn(List.<Object[]>of(new Object[]{3L,BigDecimal.ONE,new BigDecimal("10"),new BigDecimal("5"),1L,1L}));
        when(items.profitabilityByProduct(eq(82L),eq(from),eq(to),any(Pageable.class)))
                .thenReturn(List.<Object[]>of(new Object[]{3L,"Rice","R-1",new BigDecimal("2"),new BigDecimal("50"),new BigDecimal("18"),1L,1L}));

        var known=service.get(new ShopOwnerPrincipal(7L,82L),from,to);
        assertTrue(known.costOfGoodsSoldAvailable());
        assertEquals(new BigDecimal("13"),known.profitAndLoss().costOfGoodsSold());
        assertEquals(new BigDecimal("1"),known.profitAndLoss().byProduct().getFirst().quantity());
        assertEquals(new BigDecimal("40"),known.profitAndLoss().byProduct().getFirst().lineRevenueBeforeInvoiceDiscount());
        assertEquals(new BigDecimal("13"),known.profitAndLoss().byProduct().getFirst().costOfGoodsSold());

        when(items.restockedReturnCostSummary(82L,from,to)).thenReturn(java.util.Collections.singletonList(new Object[]{BigDecimal.ZERO,1L,0L}));
        when(items.returnsByProduct(82L,from,to)).thenReturn(List.<Object[]>of(new Object[]{3L,BigDecimal.ONE,new BigDecimal("10"),BigDecimal.ZERO,1L,0L}));
        var unknown=service.get(new ShopOwnerPrincipal(7L,82L),from,to);
        assertFalse(unknown.costOfGoodsSoldAvailable());
        assertNull(unknown.profitAndLoss().costOfGoodsSold());
        assertNull(unknown.profitAndLoss().byProduct().getFirst().costOfGoodsSold());
    }
}
