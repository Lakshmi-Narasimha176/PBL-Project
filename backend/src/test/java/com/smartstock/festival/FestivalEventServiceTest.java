package com.smartstock.festival;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.FestivalEvent;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.ShopRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FestivalEventServiceTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(3L, 7L);
    @Mock FestivalEventRepository events;
    @Mock ProductRepository products;
    @Mock SaleItemRepository saleItems;
    @Mock ShopRepository shops;
    private FestivalEventService service;

    @BeforeEach
    void setUp() { service = new FestivalEventService(events, products, saleItems, shops); }

    @Test
    void createStoresExplicitShopRegionDatesAndOnlyOwnedProducts() {
        Shop shop = new Shop("Shop", "Address");
        Product product = new Product(shop, "Rice", "R1", "kg", BigDecimal.TEN);
        when(events.countByShop_Id(7L)).thenReturn(0L);
        when(shops.findByIdAndOwner_Id(7L, 3L)).thenReturn(Optional.of(shop));
        when(products.findAllByShop_IdAndIdInOrderByNameAsc(7L, List.of(12L))).thenReturn(List.of(product));
        when(events.save(any(FestivalEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(OWNER, new FestivalEventService.FestivalEventRequest("Ugadi", "Karnataka",
                "Bengaluru", LocalDate.parse("2027-04-01"), LocalDate.parse("2027-04-02"), List.of(12L)));

        assertEquals("Ugadi", response.eventName());
        assertEquals("Karnataka", response.state());
        assertEquals(List.of(12L), response.productIds());
        verify(events).save(argThat(event -> event.getShop() == shop && event.getProductIds().equals(Set.of(12L))));
    }

    @Test
    void createRejectsProductOutsideAuthenticatedShop() {
        when(products.findAllByShop_IdAndIdInOrderByNameAsc(7L, List.of(99L))).thenReturn(List.of());
        assertThrows(ProductNotFoundException.class, () -> service.create(OWNER,
                new FestivalEventService.FestivalEventRequest("Diwali", null, null,
                        LocalDate.parse("2027-10-20"), LocalDate.parse("2027-10-20"), List.of(99L))));
        verify(events, never()).save(any());
    }

    @Test
    void createRejectsInvalidOrExcessiveDateRange() {
        var request = new FestivalEventService.FestivalEventRequest("Harvest", null, null,
                LocalDate.parse("2027-01-01"), LocalDate.parse("2027-06-01"), List.of());
        assertThrows(InvalidFestivalEventException.class, () -> service.create(OWNER, request));
        verifyNoInteractions(events, products, shops);
    }

    @Test
    void analyzeDoesNotInventDemandWithoutTwoComparableEventPeriods() {
        Shop shop = new Shop("Shop", "Address");
        Product product = new Product(shop, "Rice", "R1", "kg", BigDecimal.TEN);
        FestivalEvent target = new FestivalEvent(shop, "Diwali", "Karnataka", "Bengaluru",
                LocalDate.parse("2027-10-20"), LocalDate.parse("2027-10-21"), Set.of(12L));
        when(events.findByShop_IdAndId(7L, 44L)).thenReturn(Optional.of(target));
        when(events.previousOccurrences(eq(7L), eq("Diwali"), eq("Karnataka"), eq("Bengaluru"),
                eq(LocalDate.parse("2027-10-20")), nullable(Long.class))).thenReturn(List.of());
        when(products.findAllByShop_IdAndIdInOrderByNameAsc(7L, List.of(12L))).thenReturn(List.of(product));

        var analysis = service.analyze(OWNER, 44L);

        assertEquals("INSUFFICIENT_HISTORY", analysis.dataSufficiency());
        assertEquals(0, analysis.historicalOccurrencesUsed());
        assertEquals("INSUFFICIENT_HISTORY", analysis.products().get(0).direction());
        assertNull(analysis.products().get(0).demandChangePercent());
        assertNull(analysis.products().get(0).suggestedAdditionalQuantity());
        verifyNoInteractions(saleItems);
    }

    @Test
    void analyzeCalculatesDemandLiftFromRepeatedHistoricalEvents() {
        Shop shop = new Shop("Shop", "Address");
        Product product = new Product(shop, "Rice", "R1", "kg", BigDecimal.TEN);
        FestivalEvent target = new FestivalEvent(shop, "Diwali", "Karnataka", "Bengaluru",
                LocalDate.parse("2027-10-20"), LocalDate.parse("2027-10-21"), Set.of(12L));
        FestivalEvent prior1 = new FestivalEvent(shop, "Diwali", "Karnataka", "Bengaluru",
                LocalDate.parse("2025-10-20"), LocalDate.parse("2025-10-21"), Set.of(12L));
        FestivalEvent prior2 = new FestivalEvent(shop, "DIWALI", "Karnataka", "Bengaluru",
                LocalDate.parse("2026-10-20"), LocalDate.parse("2026-10-21"), Set.of(12L));
        when(events.findByShop_IdAndId(7L, 44L)).thenReturn(Optional.of(target));
        when(events.previousOccurrences(eq(7L), eq("Diwali"), eq("Karnataka"), eq("Bengaluru"),
                eq(LocalDate.parse("2027-10-20")), nullable(Long.class))).thenReturn(List.of(prior1, prior2));
        when(products.findAllByShop_IdAndIdInOrderByNameAsc(7L, List.of(12L))).thenReturn(List.of(product));
        when(saleItems.quantitiesByProductAndPeriod(eq(7L), any(), any(), eq(List.of(12L))))
                .thenReturn(List.<Object[]>of(new Object[]{12L, new BigDecimal("12")}),
                        List.<Object[]>of(new Object[]{12L, new BigDecimal("28")}),
                        List.<Object[]>of(new Object[]{12L, new BigDecimal("12")}),
                        List.<Object[]>of(new Object[]{12L, new BigDecimal("28")}));

        var signal = service.analyze(OWNER, 44L).products().get(0);

        assertEquals(new BigDecimal("1.000000"), signal.normalDailyQuantity());
        assertEquals(new BigDecimal("6.000000"), signal.eventDailyQuantity());
        assertEquals(new BigDecimal("500.00"), signal.demandChangePercent());
        assertEquals("INCREASE", signal.direction());
        assertEquals(new BigDecimal("10.0000"), signal.suggestedAdditionalQuantity());
    }

    @Test
    void repeatedAssociationAloneDoesNotCreateFestivalUpliftWhenSalesMatchBaseline() {
        // Synthetic test quantities demonstrate a misleading association without claiming shop evidence.
        Shop shop = new Shop("Shop", "Address");
        Product product = new Product(shop, "Rice", "R1", "kg", BigDecimal.TEN);
        FestivalEvent target = new FestivalEvent(shop, "Local fair", "Karnataka", "Mysuru",
                LocalDate.parse("2027-10-20"), LocalDate.parse("2027-10-21"), Set.of(12L));
        FestivalEvent prior1 = new FestivalEvent(shop, "Local fair", "Karnataka", "Mysuru",
                LocalDate.parse("2025-10-20"), LocalDate.parse("2025-10-21"), Set.of(12L));
        FestivalEvent prior2 = new FestivalEvent(shop, "Local fair", "Karnataka", "Mysuru",
                LocalDate.parse("2026-10-20"), LocalDate.parse("2026-10-21"), Set.of(12L));
        when(events.findByShop_IdAndId(7L, 45L)).thenReturn(Optional.of(target));
        when(events.previousOccurrences(eq(7L), eq("Local fair"), eq("Karnataka"), eq("Mysuru"),
                eq(LocalDate.parse("2027-10-20")), nullable(Long.class))).thenReturn(List.of(prior1, prior2));
        when(products.findAllByShop_IdAndIdInOrderByNameAsc(7L, List.of(12L))).thenReturn(List.of(product));
        when(saleItems.quantitiesByProductAndPeriod(eq(7L), any(), any(), eq(List.of(12L))))
                .thenReturn(List.<Object[]>of(new Object[]{12L, new BigDecimal("4")} ),
                        List.<Object[]>of(new Object[]{12L, new BigDecimal("56")} ),
                        List.<Object[]>of(new Object[]{12L, new BigDecimal("4")} ),
                        List.<Object[]>of(new Object[]{12L, new BigDecimal("56")} ));

        var signal = service.analyze(OWNER, 45L).products().get(0);

        assertEquals(new BigDecimal("2.000000"), signal.normalDailyQuantity());
        assertEquals(new BigDecimal("2.000000"), signal.eventDailyQuantity());
        assertEquals(new BigDecimal("0.00"), signal.demandChangePercent());
        assertEquals("STABLE", signal.direction());
        assertEquals(BigDecimal.ZERO.setScale(4), signal.suggestedAdditionalQuantity());
    }
}
