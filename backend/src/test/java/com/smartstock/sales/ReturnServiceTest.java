package com.smartstock.sales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.InventoryBatch;
import com.smartstock.entities.Product;
import com.smartstock.entities.QuarantinedInventory;
import com.smartstock.entities.RefundTransaction;
import com.smartstock.entities.Sale;
import com.smartstock.entities.SaleItem;
import com.smartstock.entities.SaleItemCostAllocation;
import com.smartstock.entities.SaleReturn;
import com.smartstock.entities.SaleReturnBatchAllocation;
import com.smartstock.entities.SaleReturnItem;
import com.smartstock.entities.Shop;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.notifications.NotificationService;
import com.smartstock.repositories.InventoryBatchRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.QuarantinedInventoryRepository;
import com.smartstock.repositories.RefundTransactionRepository;
import com.smartstock.repositories.SaleItemCostAllocationRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.SaleRepository;
import com.smartstock.repositories.SaleReturnBatchAllocationRepository;
import com.smartstock.repositories.SaleReturnItemRepository;
import com.smartstock.repositories.SaleReturnRepository;
import com.smartstock.repositories.StockMovementRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReturnServiceTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(10L, 100L);

    @Mock private SaleRepository sales;
    @Mock private SaleItemRepository saleItems;
    @Mock private SaleItemCostAllocationRepository saleCostAllocations;
    @Mock private SaleReturnRepository saleReturns;
    @Mock private SaleReturnItemRepository saleReturnItems;
    @Mock private SaleReturnBatchAllocationRepository returnBatchAllocations;
    @Mock private QuarantinedInventoryRepository quarantinedInventory;
    @Mock private RefundTransactionRepository refundTransactions;
    @Mock private ProductRepository products;
    @Mock private InventoryBatchRepository batches;
    @Mock private StockMovementRepository movements;
    @Mock private NotificationService notifications;

    private ReturnService service;
    private Shop shop;
    private Product rice;
    private Product milk;
    private Sale sale;
    private SaleItem riceLine;
    private SaleItem milkLine;

    @BeforeEach
    void setUp() {
        shop = new Shop("Corner Mart", "MG Road");
        ReflectionTestUtils.setField(shop, "id", 100L);

        rice = new Product(shop, "Basmati Rice", "RICE-1", "Staples", "kg",
                new BigDecimal("40.0000"), new BigDecimal("50.0000"), new BigDecimal("5.0000"));
        ReflectionTestUtils.setField(rice, "id", 7L);

        milk = new Product(shop, "Fresh Milk", "MILK-1", "Dairy", "pack",
                new BigDecimal("25.0000"), new BigDecimal("33.3300"), new BigDecimal("5.0000"));
        ReflectionTestUtils.setField(milk, "id", 8L);

        // Multi-line discounted & taxed sale with repeating decimals:
        // Rice: 1 * 33.33 = 33.33, Milk: 2 * 33.33 = 66.66 -> subtotal 99.99
        // discount 10.00 -> taxable 89.99, tax 5% = 4.4995 -> total = 94.4895
        sale = new Sale(shop, Instant.parse("2026-12-14T10:00:00Z"),
                new BigDecimal("99.9900"), new BigDecimal("10.0000"), new BigDecimal("5.0000"),
                new BigDecimal("4.4995"), new BigDecimal("94.4895"), "UPI");
        ReflectionTestUtils.setField(sale, "id", 501L);

        riceLine = new SaleItem(shop, sale, rice, 1, new BigDecimal("1.0000"), "kg",
                new BigDecimal("33.3300"), new BigDecimal("33.3300"), new BigDecimal("20.0000"));
        ReflectionTestUtils.setField(riceLine, "id", 1001L);

        milkLine = new SaleItem(shop, sale, milk, 2, new BigDecimal("2.0000"), "pack",
                new BigDecimal("33.3300"), new BigDecimal("66.6600"), new BigDecimal("25.0000"));
        ReflectionTestUtils.setField(milkLine, "id", 1002L);

        when(sales.lockByShopIdAndSaleId(100L, 501L)).thenReturn(Optional.of(sale));
        when(sales.findByShop_IdAndId(100L, 501L)).thenReturn(Optional.of(sale));
        when(saleItems.findAllByShop_IdAndSale_IdOrderByLineNumberAsc(100L, 501L))
                .thenReturn(List.of(riceLine, milkLine));
        when(products.lockByShopIdAndProductId(100L, 7L)).thenReturn(Optional.of(rice));
        when(products.lockByShopIdAndProductId(100L, 8L)).thenReturn(Optional.of(milk));
        when(movements.sumQuantityByShopAndProduct(eq(100L), any())).thenReturn(new BigDecimal("10.0000"));

        AtomicLong ids = new AtomicLong(1);
        org.mockito.Mockito.doAnswer(inv -> {
            SaleReturn r = inv.getArgument(0);
            if (r.getId() == null) ReflectionTestUtils.setField(r, "id", ids.getAndIncrement());
            return r;
        }).when(saleReturns).save(any());
        org.mockito.Mockito.doAnswer(inv -> {
            SaleReturnItem item = inv.getArgument(0);
            if (item.getId() == null) ReflectionTestUtils.setField(item, "id", ids.getAndIncrement());
            return item;
        }).when(saleReturnItems).save(any());
        org.mockito.Mockito.doAnswer(inv -> {
            SaleReturnBatchAllocation a = inv.getArgument(0);
            if (a.getId() == null) ReflectionTestUtils.setField(a, "id", ids.getAndIncrement());
            return a;
        }).when(returnBatchAllocations).save(any());
        org.mockito.Mockito.doAnswer(inv -> {
            RefundTransaction tx = inv.getArgument(0);
            if (tx.getId() == null) ReflectionTestUtils.setField(tx, "id", ids.getAndIncrement());
            return tx;
        }).when(refundTransactions).save(any());
        org.mockito.Mockito.doAnswer(inv -> inv.getArgument(0)).when(quarantinedInventory).save(any());
        org.mockito.Mockito.doAnswer(inv -> inv.getArgument(0)).when(saleItems).save(any());

        service = new ReturnService(sales, saleItems, saleCostAllocations, saleReturns, saleReturnItems,
                returnBatchAllocations, quarantinedInventory, refundTransactions, products, batches, movements, notifications);
    }

    @Test
    void sequentialPartialReturnsReconcileExactDiscountTaxAndTotalsWithoutDrift() {
        List<SaleReturn> storedReturns = new ArrayList<>();
        List<SaleReturnItem> storedReturnItems = new ArrayList<>();
        when(saleReturns.findAllByShop_IdAndSale_IdAndStatusNot(100L, 501L, SaleReturn.ReturnStatus.REJECTED))
                .thenAnswer(inv -> storedReturns);
        when(saleReturnItems.findAllByShop_IdAndSaleItem_IdAndSaleReturn_StatusNot(eq(100L), eq(1001L), eq(SaleReturn.ReturnStatus.REJECTED)))
                .thenAnswer(inv -> storedReturnItems.stream().filter(i -> i.getSaleItem().getId().equals(1001L)).toList());
        when(saleReturnItems.findAllByShop_IdAndSaleItem_IdAndSaleReturn_StatusNot(eq(100L), eq(1002L), eq(SaleReturn.ReturnStatus.REJECTED)))
                .thenAnswer(inv -> storedReturnItems.stream().filter(i -> i.getSaleItem().getId().equals(1002L)).toList());
        org.mockito.Mockito.doAnswer(inv -> {
            SaleReturn r = inv.getArgument(0);
            if (r.getId() == null) ReflectionTestUtils.setField(r, "id", (long) (storedReturns.size() + 1));
            if (!storedReturns.contains(r)) storedReturns.add(r);
            return r;
        }).when(saleReturns).save(any());
        org.mockito.Mockito.doAnswer(inv -> {
            SaleReturnItem item = inv.getArgument(0);
            if (item.getId() == null) ReflectionTestUtils.setField(item, "id", (long) (storedReturnItems.size() + 10));
            if (!storedReturnItems.contains(item)) storedReturnItems.add(item);
            return item;
        }).when(saleReturnItems).save(any());

        // Partial 1: Return riceLine (33.33 of 99.99)
        ReturnDtos.SaleReturnResponse part1 = service.createReturn(OWNER, 501L,
                new ReturnDtos.CreateReturnRequest(false, null, "Wrong pack", null, "UPI", "RRN-1", "k1", true,
                        List.of(new ReturnDtos.CreateReturnRequest.ItemRequest(1001L, new BigDecimal("1.0000"),
                                SaleReturnItem.ReturnCondition.SALEABLE))),
                null);
        assertEquals(SaleReturn.ReturnType.PARTIAL, part1.returnType());
        assertEquals(SaleReturn.ReturnStatus.SETTLED, part1.status());

        // Partial 2: Return milkLine (remaining 66.66, completing full sale)
        ReturnDtos.SaleReturnResponse part2 = service.createReturn(OWNER, 501L,
                new ReturnDtos.CreateReturnRequest(false, null, "Also returning milk", null, "UPI", "RRN-2", "k2", true,
                        List.of(new ReturnDtos.CreateReturnRequest.ItemRequest(1002L, new BigDecimal("2.0000"),
                                SaleReturnItem.ReturnCondition.SALEABLE))),
                null);

        // Cumulative totals must exactly match original Sale down to 0.0001
        assertEquals(sale.getSubtotal(), part1.subtotalAmount().add(part2.subtotalAmount()));
        assertEquals(sale.getDiscountAmount(), part1.discountAmount().add(part2.discountAmount()));
        assertEquals(sale.getTaxAmount(), part1.taxAmount().add(part2.taxAmount()));
        assertEquals(sale.getTotalAmount(), part1.totalRefundAmount().add(part2.totalRefundAmount()));
        assertEquals(new BigDecimal("1.0000"), riceLine.getReturnedQuantity());
        assertEquals(new BigDecimal("2.0000"), milkLine.getReturnedQuantity());
        assertEquals("RRN-1", part1.refundTransaction().externalReference());
        assertEquals("UPI", part1.refundTransaction().paymentMethod());
    }

    @Test
    void rejectsReturningMoreThanOriginalSoldQuantity() {
        assertThrows(InvalidReturnException.class, () -> service.createReturn(OWNER, 501L,
                new ReturnDtos.CreateReturnRequest(false, null, "Too many", null, "CASH", null, null, true,
                        List.of(new ReturnDtos.CreateReturnRequest.ItemRequest(1002L, new BigDecimal("3.0000"), null))),
                null));
        verify(refundTransactions, never()).save(any());
        verify(movements, never()).save(any());
    }

    @Test
    void preservesImmutableSaleBatchAllocationsRestocksEligibleAndReversesBatchLevelCogs() {
        InventoryBatch batchA = new InventoryBatch(shop, milk, 11L, "BATCH-A",
                LocalDate.now().plusDays(15), BigDecimal.ZERO, new BigDecimal("22.0000"));
        ReflectionTestUtils.setField(batchA, "id", 201L);
        InventoryBatch batchB = new InventoryBatch(shop, milk, 12L, "BATCH-B",
                LocalDate.now().plusDays(30), BigDecimal.ZERO, new BigDecimal("28.0000"));
        ReflectionTestUtils.setField(batchB, "id", 202L);

        // Original sale consumed 1 unit from Batch A (₹22) and 1 unit from Batch B (₹28)
        SaleItemCostAllocation allocA = new SaleItemCostAllocation(100L, 1002L, 201L,
                new BigDecimal("1.0000"), new BigDecimal("22.0000"), "TRACKED_BATCH");
        ReflectionTestUtils.setField(allocA, "id", 301L);
        SaleItemCostAllocation allocB = new SaleItemCostAllocation(100L, 1002L, 202L,
                new BigDecimal("1.0000"), new BigDecimal("28.0000"), "TRACKED_BATCH");
        ReflectionTestUtils.setField(allocB, "id", 302L);

        when(saleCostAllocations.findAllByShopIdAndSaleItemIdOrderByIdAsc(100L, 1002L))
                .thenReturn(List.of(allocA, allocB));
        when(batches.lockByShopIdAndBatchId(100L, 201L)).thenReturn(Optional.of(batchA));
        when(batches.lockByShopIdAndBatchId(100L, 202L)).thenReturn(Optional.of(batchB));
        when(batches.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Return both packs of milk in SALEABLE condition -> restocks Batch B (1) and Batch A (1)
        ReturnDtos.SaleReturnResponse res = service.createReturn(OWNER, 501L,
                new ReturnDtos.CreateReturnRequest(false, null, "Customer changed mind", null, "CASH", null, null, true,
                        List.of(new ReturnDtos.CreateReturnRequest.ItemRequest(1002L, new BigDecimal("2.0000"),
                                SaleReturnItem.ReturnCondition.SALEABLE))),
                null);

        assertEquals(new BigDecimal("1.0000"), batchA.getQuantity());
        assertEquals(new BigDecimal("1.0000"), batchB.getQuantity());
        // Total COGS reversed = 22 + 28 = 50.0000
        assertEquals(new BigDecimal("50.0000"), res.cogsReversed());
        assertTrue(res.costComplete());
        assertEquals(2, res.items().getFirst().batchAllocations().size());
        // Original SaleItemCostAllocation rows must never be mutated/saved by ReturnService
        verify(saleCostAllocations, never()).save(any());
        ArgumentCaptor<StockMovement> moveCaptor = ArgumentCaptor.forClass(StockMovement.class);
        verify(movements).save(moveCaptor.capture());
        assertEquals(StockMovementType.RETURN, moveCaptor.getValue().getMovementType());
        assertEquals(new BigDecimal("2.0000"), moveCaptor.getValue().getQuantityDelta());
    }

    @Test
    void quarantinesDamagedOrExpiredBatchGoodsWithoutAddingSellableStock() {
        InventoryBatch expiredBatch = new InventoryBatch(shop, rice, 13L, "OLD-LOT",
                LocalDate.now().minusDays(2), BigDecimal.ZERO, new BigDecimal("40.0000"));
        ReflectionTestUtils.setField(expiredBatch, "id", 205L);
        SaleItemCostAllocation allocExpired = new SaleItemCostAllocation(100L, 1001L, 205L,
                new BigDecimal("1.0000"), new BigDecimal("40.0000"), "TRACKED_BATCH");
        ReflectionTestUtils.setField(allocExpired, "id", 305L);

        when(saleCostAllocations.findAllByShopIdAndSaleItemIdOrderByIdAsc(100L, 1001L))
                .thenReturn(List.of(allocExpired));
        when(batches.lockByShopIdAndBatchId(100L, 205L)).thenReturn(Optional.of(expiredBatch));

        // Even if caller marks SALEABLE, expired batch MUST be auto-quarantined instead of restocked!
        ReturnDtos.SaleReturnResponse res = service.createReturn(OWNER, 501L,
                new ReturnDtos.CreateReturnRequest(false, null, "Returned pack", null, "CASH", null, null, true,
                        List.of(new ReturnDtos.CreateReturnRequest.ItemRequest(1001L, new BigDecimal("1.0000"),
                                SaleReturnItem.ReturnCondition.SALEABLE))),
                null);

        assertEquals(0, expiredBatch.getQuantity().signum());
        assertEquals(SaleReturnItem.ReturnDisposition.QUARANTINED, res.items().getFirst().disposition());
        assertEquals(BigDecimal.ZERO.setScale(4), res.items().getFirst().restockedQuantity());
        assertEquals(new BigDecimal("1.0000"), res.items().getFirst().quarantinedQuantity());
        verify(quarantinedInventory).save(any(QuarantinedInventory.class));
        verify(movements, never()).save(any());
    }

    @Test
    void preservesUnknownOriginalCostsAsNullInsteadOfAssumingZero() {
        SaleItemCostAllocation unknownCostAlloc = new SaleItemCostAllocation(100L, 1001L, null,
                new BigDecimal("1.0000"), null, "COST_UNKNOWN");
        ReflectionTestUtils.setField(unknownCostAlloc, "id", 309L);
        when(saleCostAllocations.findAllByShopIdAndSaleItemIdOrderByIdAsc(100L, 1001L))
                .thenReturn(List.of(unknownCostAlloc));

        ReturnDtos.SaleReturnResponse res = service.createReturn(OWNER, 501L,
                new ReturnDtos.CreateReturnRequest(false, null, "Damaged bag", null, "CASH", null, null, true,
                        List.of(new ReturnDtos.CreateReturnRequest.ItemRequest(1001L, new BigDecimal("1.0000"),
                                SaleReturnItem.ReturnCondition.DAMAGED))),
                null);

        assertFalse(res.costComplete());
        assertNull(res.cogsReversed());
        assertFalse(res.items().getFirst().costComplete());
        assertNull(res.items().getFirst().cogsReversed());
        assertNull(res.items().getFirst().batchAllocations().getFirst().cogsReversed());
    }

    @Test
    void idempotencyKeyReplaysSamePayloadAndRejectsDifferentPayloadWithConflict() {
        SaleReturn existing = new SaleReturn(shop, sale, 10L, SaleReturn.ReturnType.FULL, SaleReturn.ReturnStatus.SETTLED,
                "Full return", null, new BigDecimal("99.9900"), new BigDecimal("10.0000"),
                new BigDecimal("4.4995"), new BigDecimal("94.4895"), new BigDecimal("70.0000"), true,
                "idem-123", null);
        // Create authentic return first to capture its exact requestHash
        when(saleReturns.findByShop_IdAndIdempotencyKey(100L, "idem-123")).thenReturn(Optional.empty());
        ReturnDtos.CreateReturnRequest req = new ReturnDtos.CreateReturnRequest(
                true, SaleReturnItem.ReturnCondition.SALEABLE, "Full return", null, "CASH", "EXT-1", null, true, null);
        ReturnDtos.SaleReturnResponse first = service.createReturn(OWNER, 501L, req, "idem-123");
        assertNotNull(first.id());

        // Capture saved SaleReturn to stub replay
        ArgumentCaptor<SaleReturn> retCaptor = ArgumentCaptor.forClass(SaleReturn.class);
        verify(saleReturns, org.mockito.Mockito.atLeastOnce()).save(retCaptor.capture());
        SaleReturn saved = retCaptor.getValue();
        when(saleReturns.findByShop_IdAndIdempotencyKey(100L, "idem-123")).thenReturn(Optional.of(saved));
        when(saleReturnItems.findAllByShop_IdAndSaleReturn_IdOrderByIdAsc(100L, saved.getId())).thenReturn(List.of());

        ReturnDtos.SaleReturnResponse replayed = service.createReturn(OWNER, 501L, req, "idem-123");
        assertEquals(first.id(), replayed.id());

        // Same key with DIFFERENT payload throws 409 IdempotencyConflictException
        ReturnDtos.CreateReturnRequest differentReq = new ReturnDtos.CreateReturnRequest(
                true, SaleReturnItem.ReturnCondition.DAMAGED, "Changed reason", null, "CASH", "EXT-1", null, true, null);
        assertThrows(IdempotencyConflictException.class,
                () -> service.createReturn(OWNER, 501L, differentReq, "idem-123"));
    }

    @Test
    void supportsPendingApprovedRejectedAndSettledLifecycleAndFreesRejectedReservation() {
        List<SaleReturn> storedReturns = new ArrayList<>();
        List<SaleReturnItem> storedReturnItems = new ArrayList<>();
        RefundTransaction[] storedTx = new RefundTransaction[1];

        org.mockito.Mockito.doAnswer(inv -> {
            SaleReturn r = inv.getArgument(0);
            if (r.getId() == null) ReflectionTestUtils.setField(r, "id", 900L);
            if (!storedReturns.contains(r)) storedReturns.add(r);
            return r;
        }).when(saleReturns).save(any());
        org.mockito.Mockito.doAnswer(inv -> {
            SaleReturnItem i = inv.getArgument(0);
            if (i.getId() == null) ReflectionTestUtils.setField(i, "id", 910L);
            if (!storedReturnItems.contains(i)) storedReturnItems.add(i);
            return i;
        }).when(saleReturnItems).save(any());
        org.mockito.Mockito.doAnswer(inv -> {
            RefundTransaction tx = inv.getArgument(0);
            if (tx.getId() == null) ReflectionTestUtils.setField(tx, "id", 920L);
            storedTx[0] = tx;
            return tx;
        }).when(refundTransactions).save(any());
        when(saleReturns.lockByShopIdAndReturnId(100L, 900L)).thenAnswer(inv -> Optional.of(storedReturns.getFirst()));
        when(saleReturns.findByShop_IdAndId(100L, 900L)).thenAnswer(inv -> Optional.of(storedReturns.getFirst()));
        when(saleReturnItems.findAllByShop_IdAndSaleReturn_IdOrderByIdAsc(100L, 900L)).thenReturn(storedReturnItems);
        when(refundTransactions.findByShop_IdAndSaleReturn_Id(100L, 900L)).thenAnswer(inv -> Optional.ofNullable(storedTx[0]));

        // 1. Create as PENDING
        ReturnDtos.SaleReturnResponse pending = service.createReturn(OWNER, 501L,
                new ReturnDtos.CreateReturnRequest(false, null, "Inspect first", null, "UPI", null, null, false,
                        List.of(new ReturnDtos.CreateReturnRequest.ItemRequest(1001L, new BigDecimal("1.0000"),
                                SaleReturnItem.ReturnCondition.SALEABLE))),
                null);
        assertEquals(SaleReturn.ReturnStatus.PENDING, pending.status());
        assertEquals(SaleReturn.ReturnStatus.PENDING, pending.refundTransaction().status());
        verify(movements, never()).save(any());

        // 2. Approve
        ReturnDtos.SaleReturnResponse approved = service.approve(OWNER, 900L);
        assertEquals(SaleReturn.ReturnStatus.APPROVED, approved.status());
        assertNotNull(approved.approvedAt());

        // 3. Reject clears reservation
        ReturnDtos.SaleReturnResponse rejected = service.reject(OWNER, 900L, new ReturnDtos.RejectReturnRequest("No receipt"));
        assertEquals(SaleReturn.ReturnStatus.REJECTED, rejected.status());
        assertEquals("No receipt", rejected.rejectionReason());
        assertEquals(0, riceLine.getReturnedQuantity().compareTo(BigDecimal.ZERO));

        // Because rejected is excluded, another valid return on riceLine can now succeed & settle!
        when(saleReturnItems.findAllByShop_IdAndSaleItem_IdAndSaleReturn_StatusNot(100L, 1001L, SaleReturn.ReturnStatus.REJECTED))
                .thenReturn(List.of());
        ReturnDtos.SaleReturnResponse settled = service.createReturn(OWNER, 501L,
                new ReturnDtos.CreateReturnRequest(false, null, "Receipt verified", null, "CARD", "AUTH-99", null, true,
                        List.of(new ReturnDtos.CreateReturnRequest.ItemRequest(1001L, new BigDecimal("1.0000"),
                                SaleReturnItem.ReturnCondition.SALEABLE))),
                null);
        assertEquals(SaleReturn.ReturnStatus.SETTLED, settled.status());
        assertEquals("AUTH-99", settled.refundTransaction().externalReference());
        verify(movements).save(any(StockMovement.class));
    }
}
