package com.smartstock.purchases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.Supplier;
import com.smartstock.entities.SupplierProductQuote;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.SupplierProductQuoteRepository;
import com.smartstock.repositories.SupplierRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SupplierQuoteServiceTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(1L, 20L);
    private final Shop shop = new Shop("Corner Store", "Market Road");
    private final Supplier supplier = new Supplier(shop, "Grain House");
    private final Product product = new Product(shop, "Rice", "R-1", "Grocery", "kg",
            new BigDecimal("8"), new BigDecimal("12"), BigDecimal.ONE);

    @Mock private SupplierProductQuoteRepository quotes;
    @Mock private SupplierRepository suppliers;
    @Mock private ProductRepository products;
    @Mock private ShopRepository shops;
    @Mock private PurchaseRepository purchases;
    private SupplierQuoteService service;

    @BeforeEach
    void setUp() { service = new SupplierQuoteService(quotes, suppliers, products, shops, purchases); }

    @Test
    void createsShopScopedQuoteAndReportsInsufficientReliabilityHistory() {
        when(shops.findByIdAndOwner_Id(20L, 1L)).thenReturn(Optional.of(shop));
        when(suppliers.findByShop_IdAndId(20L, 5L)).thenReturn(Optional.of(supplier));
        when(products.findByShop_IdAndId(20L, 7L)).thenReturn(Optional.of(product));
        when(quotes.save(any())).thenAnswer(call -> call.getArgument(0));
        when(purchases.countByShop_IdAndSupplier_IdAndStatusIn(20L, null,
                java.util.List.of(com.smartstock.entities.PurchaseStatus.RECEIVED))).thenReturn(0L);
        when(purchases.countByShop_IdAndSupplier_IdAndStatusIn(20L, null,
                java.util.List.of(com.smartstock.entities.PurchaseStatus.PARTIALLY_RECEIVED,
                        com.smartstock.entities.PurchaseStatus.CANCELLED))).thenReturn(0L);

        SupplierQuoteResponse response = service.create(OWNER, new SupplierQuoteRequest(5L, 7L,
                new BigDecimal("10.25"), new BigDecimal("40"), 3, LocalDate.now(), LocalDate.now().plusDays(5)));

        assertEquals("Grain House", response.supplierName());
        assertEquals(new BigDecimal("10.25"), response.unitPrice());
        assertEquals(false, response.stale());
        assertEquals(null, response.completeDeliveryRate());
        assertEquals(null, response.reliabilitySampleSize());
        verify(quotes).save(any(SupplierProductQuote.class));
    }

    @Test
    void marksExpiredQuoteStale() {
        when(shops.findByIdAndOwner_Id(20L, 1L)).thenReturn(Optional.of(shop));
        when(suppliers.findByShop_IdAndId(20L, 5L)).thenReturn(Optional.of(supplier));
        when(products.findByShop_IdAndId(20L, 7L)).thenReturn(Optional.of(product));
        when(quotes.save(any())).thenAnswer(call -> call.getArgument(0));
        when(purchases.countByShop_IdAndSupplier_IdAndStatusIn(20L, null,
                java.util.List.of(com.smartstock.entities.PurchaseStatus.RECEIVED))).thenReturn(0L);
        when(purchases.countByShop_IdAndSupplier_IdAndStatusIn(20L, null,
                java.util.List.of(com.smartstock.entities.PurchaseStatus.PARTIALLY_RECEIVED,
                        com.smartstock.entities.PurchaseStatus.CANCELLED))).thenReturn(0L);

        SupplierQuoteResponse response = service.create(OWNER, new SupplierQuoteRequest(5L, 7L,
                new BigDecimal("10.25"), new BigDecimal("40"), 3,
                LocalDate.now().minusDays(8), LocalDate.now().minusDays(1)));

        assertEquals(true, response.stale());
    }

    @Test
    void rejectsProductFromAnotherShop() {
        when(shops.findByIdAndOwner_Id(20L, 1L)).thenReturn(Optional.of(shop));
        when(suppliers.findByShop_IdAndId(20L, 5L)).thenReturn(Optional.of(supplier));
        when(products.findByShop_IdAndId(20L, 7L)).thenReturn(Optional.empty());

        assertThrows(ProductNotFoundException.class, () -> service.create(OWNER, new SupplierQuoteRequest(5L, 7L,
                BigDecimal.TEN, BigDecimal.TEN, 2, LocalDate.now(), null)));
    }
}
