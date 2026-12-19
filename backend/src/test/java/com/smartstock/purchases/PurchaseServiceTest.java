package com.smartstock.purchases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.PaymentStatus;
import com.smartstock.entities.Product;
import com.smartstock.entities.Purchase;
import com.smartstock.entities.PurchaseItem;
import com.smartstock.entities.PurchaseStatus;
import com.smartstock.entities.Shop;
import com.smartstock.entities.Supplier;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.PurchaseItemRepository;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.StockMovementRepository;
import com.smartstock.repositories.SupplierRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PurchaseServiceTest {
    private static final Long SHOP_ID = 8L;
    private static final Long PURCHASE_ID = 31L;
    private static final Long ITEM_ID = 71L;
    private static final Long PRODUCT_ID = 15L;

    @Mock private ShopRepository shops;
    @Mock private SupplierRepository suppliers;
    @Mock private ProductRepository products;
    @Mock private PurchaseRepository purchases;
    @Mock private PurchaseItemRepository items;
    @Mock private StockMovementRepository movements;

    private PurchaseService service;
    private Purchase purchase;
    private PurchaseItem item;
    private Product product;
    private Shop shop;

    @BeforeEach
    void setUp() {
        service = new PurchaseService(shops, suppliers, products, purchases, items, movements);
        shop = new Shop("Corner Shop", "Main street");
        product = new Product(shop, "Rice", "RICE-1", "Food", "kg",
                new BigDecimal("2.0000"), new BigDecimal("3.0000"), new BigDecimal("2.0000"));
        ReflectionTestUtils.setField(product, "id", PRODUCT_ID);
        purchase = new Purchase(shop, null, Instant.parse("2026-12-05T00:00:00Z"),
                "INV-001", LocalDate.of(2026, 12, 5), PaymentStatus.UNPAID, null, null,
                new BigDecimal("20.0000"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("20.0000"));
        ReflectionTestUtils.setField(purchase, "id", PURCHASE_ID);
        item = new PurchaseItem(shop, purchase, product, 1, new BigDecimal("10.0000"),
                "kg", new BigDecimal("2.0000"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("20.0000"));
        ReflectionTestUtils.setField(item, "id", ITEM_ID);

    }

    @Test
    void repeatedConfirmationOfSameCumulativeQuantityDoesNotAddStockTwice() {
        setUpReceiveMocks();
        ReceivePurchaseRequest request = new ReceivePurchaseRequest(
                List.of(new ReceivePurchaseRequest.Item(ITEM_ID, new BigDecimal("10.0000"))));
        ShopOwnerPrincipal owner = new ShopOwnerPrincipal(4L, SHOP_ID);

        PurchaseResponse first = service.receive(owner, PURCHASE_ID, request);
        PurchaseResponse retry = service.receive(owner, PURCHASE_ID, request);

        assertEquals(PurchaseStatus.RECEIVED, first.status());
        assertEquals(PurchaseStatus.RECEIVED, retry.status());
        assertEquals(new BigDecimal("10.0000"), item.getReceivedQuantity());
        verify(movements, times(1)).save(any());
        verify(products, times(1)).save(eq(product));
    }

    @Test
    void partialReceiptsAddOnlyTheNewlyReceivedDifference() {
        setUpReceiveMocks();
        ShopOwnerPrincipal owner = new ShopOwnerPrincipal(4L, SHOP_ID);

        service.receive(owner, PURCHASE_ID, new ReceivePurchaseRequest(
                List.of(new ReceivePurchaseRequest.Item(ITEM_ID, new BigDecimal("4.0000")))));
        PurchaseResponse result = service.receive(owner, PURCHASE_ID, new ReceivePurchaseRequest(
                List.of(new ReceivePurchaseRequest.Item(ITEM_ID, new BigDecimal("7.0000")))));

        assertEquals(PurchaseStatus.PARTIALLY_RECEIVED, result.status());
        assertEquals(new BigDecimal("7.0000"), item.getReceivedQuantity());
        verify(movements, times(2)).save(any());
        verify(products, times(2)).save(eq(product));
    }

    @Test
    void draftPurchaseCannotReceiveStock() {
        when(purchases.lockByShopIdAndPurchaseId(SHOP_ID, PURCHASE_ID)).thenReturn(Optional.of(purchase));
        ReceivePurchaseRequest request = new ReceivePurchaseRequest(
                List.of(new ReceivePurchaseRequest.Item(ITEM_ID, new BigDecimal("1.0000"))));

        org.junit.jupiter.api.Assertions.assertThrows(InvalidPurchaseException.class,
                () -> service.receive(new ShopOwnerPrincipal(4L, SHOP_ID), PURCHASE_ID, request));

        verifyNoInteractions(movements, products);
    }

    @Test
    void creatingDraftCalculatesTotalsAndDoesNotMoveStock() {
        when(shops.findByIdAndOwner_Id(SHOP_ID, 4L)).thenReturn(Optional.of(shop));
        when(products.lockByShopIdAndProductId(SHOP_ID, PRODUCT_ID)).thenReturn(Optional.of(product));
        when(movements.findAllByShop_IdAndPurchaseItem_Purchase_IdOrderByCreatedAtDesc(SHOP_ID, PURCHASE_ID))
                .thenReturn(List.of());
        AtomicReference<PurchaseItem> savedItem = new AtomicReference<>();
        when(purchases.save(any(Purchase.class))).thenAnswer(invocation -> {
            Purchase created = invocation.getArgument(0);
            ReflectionTestUtils.setField(created, "id", PURCHASE_ID);
            return created;
        });
        when(items.save(any(PurchaseItem.class))).thenAnswer(invocation -> {
            PurchaseItem created = invocation.getArgument(0);
            ReflectionTestUtils.setField(created, "id", ITEM_ID);
            savedItem.set(created);
            return created;
        });
        when(items.findAllByShop_IdAndPurchase_IdOrderByLineNumberAsc(SHOP_ID, PURCHASE_ID))
                .thenAnswer(invocation -> List.of(savedItem.get()));

        PurchaseResponse result = service.create(
                new ShopOwnerPrincipal(4L, SHOP_ID),
                new PurchaseRequest(
                        null,
                        Instant.parse("2026-12-05T00:00:00Z"),
                        "INV-002",
                        LocalDate.of(2026, 12, 5),
                        PaymentStatus.UNPAID,
                        "CASH",
                        null,
                        new BigDecimal("2.0000"),
                        List.of(new PurchaseRequest.Item(
                                PRODUCT_ID,
                                new BigDecimal("3.0000"),
                                new BigDecimal("2.0000"),
                                new BigDecimal("1.0000"),
                                new BigDecimal("5.0000"),
                                " LOT-27 ", LocalDate.of(2027, 6, 30)))));

        assertEquals(PurchaseStatus.DRAFT, result.status());
        assertEquals(new BigDecimal("6.0000"), result.subtotal());
        assertEquals(new BigDecimal("1.0000"), result.discountAmount());
        assertEquals(new BigDecimal("0.2500"), result.taxAmount());
        assertEquals(new BigDecimal("2.0000"), result.additionalCharges());
        assertEquals(new BigDecimal("7.2500"), result.totalAmount());
        assertEquals(0, result.items().getFirst().receivedQuantity().compareTo(BigDecimal.ZERO));
        assertEquals("LOT-27", savedItem.get().getSuggestedBatchNumber());
        assertEquals(LocalDate.of(2027, 6, 30), savedItem.get().getSuggestedExpiryDate());
        assertEquals("LOT-27", result.items().getFirst().suggestedBatchNumber());
        assertEquals(LocalDate.of(2027, 6, 30), result.items().getFirst().suggestedExpiryDate());
        verify(movements, never()).save(any());
    }

    @Test
    void deactivatedSupplierCannotBeSelectedForNewPurchase() {
        ShopOwnerPrincipal owner = new ShopOwnerPrincipal(4L, SHOP_ID);
        Supplier inactive = new Supplier(shop, "Seasonal Supplier");
        inactive.setActive(false);
        when(shops.findByIdAndOwner_Id(SHOP_ID, 4L)).thenReturn(Optional.of(shop));
        when(suppliers.findByShop_IdAndId(SHOP_ID, 77L)).thenReturn(Optional.of(inactive));

        org.junit.jupiter.api.Assertions.assertThrows(InvalidPurchaseException.class, () -> service.create(owner,
                new PurchaseRequest(77L, Instant.parse("2026-12-06T00:00:00Z"), null, null,
                        PaymentStatus.UNPAID, null, null, BigDecimal.ZERO,
                        List.of(new PurchaseRequest.Item(PRODUCT_ID, BigDecimal.ONE, BigDecimal.ONE,
                                BigDecimal.ZERO, BigDecimal.ZERO)))));

        verify(purchases, never()).save(any(Purchase.class));
        verifyNoInteractions(products);
    }

    private void setUpReceiveMocks() {
        purchase.markOrdered();
        when(purchases.lockByShopIdAndPurchaseId(SHOP_ID, PURCHASE_ID)).thenReturn(Optional.of(purchase));
        when(items.findAllByShop_IdAndPurchase_IdOrderByLineNumberAsc(SHOP_ID, PURCHASE_ID))
                .thenReturn(List.of(item));
        when(products.lockByShopIdAndProductId(SHOP_ID, PRODUCT_ID)).thenReturn(Optional.of(product));
        when(movements.findAllByShop_IdAndPurchaseItem_Purchase_IdOrderByCreatedAtDesc(SHOP_ID, PURCHASE_ID))
                .thenReturn(List.of());
        when(purchases.save(any(Purchase.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }
}
