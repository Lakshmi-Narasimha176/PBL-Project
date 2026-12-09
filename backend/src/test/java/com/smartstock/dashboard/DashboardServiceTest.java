package com.smartstock.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.PaymentStatus;
import com.smartstock.entities.Product;
import com.smartstock.entities.PurchaseStatus;
import com.smartstock.entities.Shop;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ProductStockTotal;
import com.smartstock.repositories.PurchaseItemRepository;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.SaleRepository;
import com.smartstock.repositories.StockMovementRepository;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {
    private static final Long SHOP_ID = 8L;

    @Mock private ProductRepository products;
    @Mock private StockMovementRepository movements;
    @Mock private SaleRepository sales;
    @Mock private SaleItemRepository saleItems;
    @Mock private PurchaseRepository purchases;
    @Mock private PurchaseItemRepository purchaseItems;

    private DashboardService service;

    @BeforeEach
    void setUp() {
        service = new DashboardService(products, movements, sales, saleItems, purchases, purchaseItems);
    }

    @Test
    void inventoryValuationUsesRecordedCostAndSeparatesUnits() {
        Shop shop = new Shop("Shop", "Location");
        Product rice = new Product(shop, "Rice", "RICE", "Grocery", "kg",
                new BigDecimal("2.0000"), new BigDecimal("3.0000"), new BigDecimal("5.0000"));
        Product eggs = new Product(shop, "Eggs", "EGG", "Dairy", "each",
                null, new BigDecimal("1.0000"), new BigDecimal("1.0000"));
        ReflectionTestUtils.setField(rice, "id", 1L);
        ReflectionTestUtils.setField(eggs, "id", 2L);
        ProductStockTotal riceStock = stock(1L, new BigDecimal("3.0000"));
        ProductStockTotal eggStock = stock(2L, new BigDecimal("2.0000"));

        when(products.findAllByShop_IdOrderByNameAsc(SHOP_ID)).thenReturn(List.of(rice, eggs));
        when(movements.stockTotalsByShopId(SHOP_ID)).thenReturn(List.of(riceStock, eggStock));
        when(sales.summary(eq(SHOP_ID), any(), any()))
                .thenReturn(Collections.singletonList(new Object[] {
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("25.0000"), 2L
                }));
        when(sales.dailyTotals(eq(SHOP_ID), any(), any())).thenReturn(List.of());
        when(purchases.dailyTotals(eq(SHOP_ID), eq(PurchaseStatus.CANCELLED), any(), any())).thenReturn(List.of());
        when(purchases.countByShop_IdAndStatus(eq(SHOP_ID), any())).thenReturn(0L);
        when(purchases.countByShop_IdAndStatusNot(SHOP_ID, PurchaseStatus.CANCELLED)).thenReturn(0L);
        when(purchases.countUnpaid(SHOP_ID, PaymentStatus.PAID, PurchaseStatus.CANCELLED)).thenReturn(0L);
        when(purchases.sumAmount(eq(SHOP_ID), eq(PurchaseStatus.CANCELLED), any(), any())).thenReturn(BigDecimal.ZERO);
        when(purchases.sumAllAmounts(SHOP_ID, PurchaseStatus.CANCELLED)).thenReturn(BigDecimal.ZERO);
        when(purchases.findRecentByShop_IdAndStatusInOrderByPurchasedAtDesc(eq(SHOP_ID), anyList(), any(Pageable.class)))
                .thenReturn(List.of());
        when(sales.findAllByShop_IdOrderBySoldAtDesc(eq(SHOP_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(saleItems.topSelling(eq(SHOP_ID), any(), any(), any(Pageable.class))).thenReturn(List.of());
        DashboardResponse response = service.overview(new ShopOwnerPrincipal(4L, SHOP_ID), 30);

        assertEquals(2, response.inventory().totalProducts());
        assertEquals(new BigDecimal("5.0000"), response.inventory().totalAvailableStock());
        assertEquals(new BigDecimal("6.0000"), response.inventory().purchaseCostInventoryValue());
        assertEquals(new BigDecimal("11.0000"), response.inventory().sellingPricePotentialValue());
        assertEquals(1, response.inventory().lowStockProducts());
        assertEquals(0, response.inventory().outOfStockProducts());
        assertEquals(1, response.inventory().productsWithoutPurchaseCost());
        assertEquals(2, response.inventory().stockByUnit().size());
        assertEquals(1, response.lowStock().size());
        assertEquals(2, response.inventoryByCategory().size());
    }

    private static ProductStockTotal stock(Long productId, BigDecimal quantity) {
        ProductStockTotal total = mock(ProductStockTotal.class);
        when(total.getProductId()).thenReturn(productId);
        when(total.getQuantity()).thenReturn(quantity);
        return total;
    }
}
