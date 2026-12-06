package com.smartstock.reports;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.PurchaseStatus;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.SaleRepository;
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
        when(purchases.sumAmount(anyLong(), any(), any(), any())).thenReturn(BigDecimal.ZERO);
        when(purchases.dailyTotals(anyLong(), any(), any(), any())).thenReturn(List.of());
        when(purchases.countForReport(anyLong(), any(), any(), any())).thenReturn(0L);
        service = new ReportsService(sales, items, purchases, entityManager);
    }

    @Test void aggregatesAreScopedToAuthenticatedShopAndUseHalfOpenDateRange() {
        var report = service.get(new ShopOwnerPrincipal(7L, 82L), from, to);
        assertEquals(new BigDecimal("12.34"), report.sales().revenue());
        assertEquals(2L, report.sales().transactionCount());
        assertFalse(report.costOfGoodsSoldAvailable());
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
}
