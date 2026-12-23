package com.smartstock.sales;

import static org.junit.jupiter.api.Assertions.*;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.*;
import com.smartstock.inventory.InsufficientStockException;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.repositories.*;
import com.smartstock.sales.returns.ReturnDtos;
import com.smartstock.sales.returns.ReturnRuleException;
import com.smartstock.sales.returns.ReturnService;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.context.ActiveProfiles;

@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@ActiveProfiles("mysql-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@Import(SalesMySqlIntegrationTest.MovementFailureHookConfig.class)
class SalesMySqlIntegrationTest {
    @Autowired ShopRepository shops;
    @Autowired ShopOwnerRepository shopOwners;
    @Autowired ProductRepository products;
    @Autowired StockMovementRepository movements;
    @Autowired SaleRepository sales;
    @Autowired SaleItemRepository items;
    @Autowired SalesService salesService;
    @Autowired ReturnService returnService;
    @Autowired InventoryBatchRepository batches;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    @TestConfiguration
    static class MovementFailureHookConfig {
        static final ThreadLocal<Consumer<StockMovement>> BEFORE_SAVE = new ThreadLocal<>();
        static final ThreadLocal<Consumer<SaleBatchAllocation>> BEFORE_ALLOCATION_SAVE = new ThreadLocal<>();

        @Bean
        static BeanPostProcessor stockMovementSaveHookPostProcessor() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (!(bean instanceof StockMovementRepository delegate)) {
                        return bean;
                    }
                    return Proxy.newProxyInstance(
                            StockMovementRepository.class.getClassLoader(),
                            new Class<?>[] { StockMovementRepository.class },
                            (proxy, method, args) -> {
                                if ("save".equals(method.getName()) && args != null && args.length == 1
                                        && args[0] instanceof StockMovement movement) {
                                    Consumer<StockMovement> hook = BEFORE_SAVE.get();
                                    if (hook != null) {
                                        hook.accept(movement);
                                    }
                                }
                                try {
                                    return method.invoke(delegate, args);
                                } catch (InvocationTargetException ex) {
                                    throw ex.getTargetException();
                                }
                            });
                }
            };
        }

        @Bean
        static BeanPostProcessor saleBatchAllocationSaveHookPostProcessor() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (!(bean instanceof SaleBatchAllocationRepository delegate)) {
                        return bean;
                    }
                    return Proxy.newProxyInstance(
                            SaleBatchAllocationRepository.class.getClassLoader(),
                            new Class<?>[] { SaleBatchAllocationRepository.class },
                            (proxy, method, args) -> {
                                if ("save".equals(method.getName()) && args != null && args.length == 1
                                        && args[0] instanceof SaleBatchAllocation allocation) {
                                    Consumer<SaleBatchAllocation> hook = BEFORE_ALLOCATION_SAVE.get();
                                    if (hook != null) hook.accept(allocation);
                                }
                                try {
                                    return method.invoke(delegate, args);
                                } catch (InvocationTargetException ex) {
                                    throw ex.getTargetException();
                                }
                            });
                }
            };
        }
    }

    private Shop shop;
    private Shop otherShop;
    private Product rice;
    private Product tea;
    private Product foreignProduct;
    private ShopOwnerPrincipal owner;

    @BeforeEach
    void setUp() {
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);
        shop = shops.save(new Shop("Billing test " + suffix, "Integration test"));
        otherShop = shops.save(new Shop("Foreign test " + suffix, "Integration test"));
        rice = product(shop, "Rice " + suffix, "RICE-" + suffix, "kg", "10");
        tea = product(shop, "Tea " + suffix, "TEA-" + suffix, "box", "6");
        foreignProduct = product(otherShop, "Foreign " + suffix, "FOREIGN-" + suffix, "ea", "8");
        opening(rice, "10");
        opening(tea, "6");
        opening(foreignProduct, "8");
        ShopOwner savedOwner = shopOwners.save(new ShopOwner(shop, "Integration owner", "owner-" + suffix + "@example.test", "test-only-hash"));
        owner = new ShopOwnerPrincipal(savedOwner.getId(), shop.getId());
    }

    @Test
    void multiProductSalePersistsLinesAndLinkedNegativeMovements() {
        SaleResponse response = salesService.create(owner, request(
                line(rice, "2", "3.50"), line(tea, "1.5", "4.00")));
        assertEquals(2, response.items().size());
        assertDecimalEquals("13.0000", response.subtotal(), "sale subtotal");
        assertEquals(2, items.findAllByShop_IdAndSale_IdOrderByLineNumberAsc(shop.getId(), response.id()).size());
        assertDecimalEquals("8.0000", movements.sumQuantityByShopAndProduct(shop.getId(), rice.getId()), "rice remaining stock");
        assertDecimalEquals("4.5000", movements.sumQuantityByShopAndProduct(shop.getId(), tea.getId()), "tea remaining stock");

        TransactionTemplate readTx = new TransactionTemplate(transactionManager);
        readTx.setReadOnly(true);
        readTx.executeWithoutResult(status -> {
            List<StockMovement> recorded = movements.findAllByShop_IdOrderByCreatedAtDesc(shop.getId());
            List<StockMovement> saleMovements = recorded.stream()
                    .filter(m -> m.getMovementType() == StockMovementType.SALE).toList();
            assertEquals(2, saleMovements.size());
            assertTrue(saleMovements.stream().allMatch(m -> m.getQuantityDelta().signum() < 0
                    && m.getSaleItem() != null && m.getSaleItem().getSale().getId().equals(response.id())));
        });
        SaleResponse fetched = salesService.get(owner, response.id());
        assertEquals(2, fetched.items().size());
        assertThrows(SaleNotFoundException.class,
                () -> salesService.get(new ShopOwnerPrincipal(101L, otherShop.getId()), response.id()));
        assertTrue(StockMovement.class.isAnnotationPresent(org.hibernate.annotations.Immutable.class));
    }

    @Test
    void saleConsumesNonExpiredBatchesByFefoAndLeavesExpiredQuantityUntouched() {
        LocalDate today = LocalDate.now(java.time.ZoneId.of(shop.getTimezone()));
        InventoryBatch soon = batches.save(new InventoryBatch(shop, rice, null, "SOON",
                today.plusDays(2), new BigDecimal("2.0000"), new BigDecimal("3.0000")));
        InventoryBatch later = batches.save(new InventoryBatch(shop, rice, null, "LATER",
                today.plusDays(20), new BigDecimal("5.0000"), new BigDecimal("5.0000")));
        InventoryBatch expired = batches.save(new InventoryBatch(shop, rice, null, "EXPIRED",
                today.minusDays(1), new BigDecimal("1.0000")));

        SaleResponse sale = salesService.create(owner, request(line(rice, "6", "3.50")));

        assertBatchQuantity(soon.getId(), "0.0000");
        assertBatchQuantity(later.getId(), "1.0000");
        assertBatchQuantity(expired.getId(), "1.0000");
        assertDecimalEquals("4.0000", movements.sumQuantityByShopAndProduct(shop.getId(), rice.getId()),
                "ledger stock after FEFO sale");
        List<java.util.Map<String, Object>> recorded = jdbc.queryForList(
                "SELECT a.quantity, a.unit_cost, a.allocation_type, b.id AS batch_id "
                        + "FROM sale_batch_allocations a JOIN sale_items i ON i.id = a.sale_item_id "
                        + "LEFT JOIN inventory_batches b ON b.id = a.inventory_batch_id "
                        + "WHERE a.shop_id = ? AND i.sale_id = ? ORDER BY a.id",
                shop.getId(), sale.id());
        assertEquals(2, recorded.size(), "each FEFO batch portion must have its own persisted allocation");
        assertDecimalEquals("2.0000", (BigDecimal) recorded.get(0).get("quantity"), "first batch allocation quantity");
        assertDecimalEquals("3.0000", (BigDecimal) recorded.get(0).get("unit_cost"), "first batch allocation cost");
        assertEquals("BATCH", recorded.get(0).get("allocation_type"));
        assertEquals(soon.getId().longValue(), ((Number) recorded.get(0).get("batch_id")).longValue());
        assertDecimalEquals("4.0000", (BigDecimal) recorded.get(1).get("quantity"), "second batch allocation quantity");
        assertDecimalEquals("5.0000", (BigDecimal) recorded.get(1).get("unit_cost"), "second batch allocation cost");
        BigDecimal saleCost = jdbc.queryForObject(
                "SELECT unit_cost_at_sale FROM sale_items WHERE shop_id = ? AND sale_id = ?",
                BigDecimal.class, shop.getId(), sale.id());
        assertDecimalEquals("4.3333", saleCost, "weighted per-unit cost snapshot across batches");
    }

    @Test
    void unbatchedLegacySalePersistsNullableCostAndDoesNotInventCogs() {
        SaleResponse sale = salesService.create(owner, request(line(rice, "1", "3.50")));

        List<java.util.Map<String, Object>> recorded = jdbc.queryForList(
                "SELECT inventory_batch_id, quantity, unit_cost, allocation_type FROM sale_batch_allocations "
                        + "WHERE shop_id = ? AND sale_item_id IN (SELECT id FROM sale_items WHERE shop_id = ? AND sale_id = ?)",
                shop.getId(), shop.getId(), sale.id());
        assertEquals(1, recorded.size());
        assertNull(recorded.getFirst().get("inventory_batch_id"));
        assertEquals("LEGACY", recorded.getFirst().get("allocation_type"));
        assertDecimalEquals("1.0000", (BigDecimal) recorded.getFirst().get("quantity"), "legacy allocation quantity");
        assertNull(recorded.getFirst().get("unit_cost"), "unknown legacy cost must remain unknown");
        assertNull(jdbc.queryForObject("SELECT unit_cost_at_sale FROM sale_items WHERE shop_id = ? AND sale_id = ?",
                BigDecimal.class, shop.getId(), sale.id()));
    }

    @Test
    void allocationPersistenceFailureRollsBackSaleLedgerAndBatchQuantities() {
        LocalDate today = LocalDate.now(java.time.ZoneId.of(shop.getTimezone()));
        InventoryBatch soon = batches.save(new InventoryBatch(shop, rice, null, "ROLLBACK-SOON",
                today.plusDays(1), new BigDecimal("2.0000"), new BigDecimal("2.0000")));
        InventoryBatch later = batches.save(new InventoryBatch(shop, rice, null, "ROLLBACK-LATER",
                today.plusDays(2), new BigDecimal("2.0000"), new BigDecimal("4.0000")));
        long saleCount = countSales(shop);
        long itemCount = countSaleItems(shop);
        long movementCount = countSaleMovements(shop);
        long allocationCount = countAllocations(shop);
        AtomicInteger saves = new AtomicInteger();
        MovementFailureHookConfig.BEFORE_ALLOCATION_SAVE.set(allocation -> {
            if (saves.incrementAndGet() == 2) {
                throw new DataIntegrityViolationException("simulated allocation persistence failure");
            }
        });
        try {
            assertThrows(DataIntegrityViolationException.class,
                    () -> salesService.create(owner, request(line(rice, "3", "3.50"))));
        } finally {
            MovementFailureHookConfig.BEFORE_ALLOCATION_SAVE.remove();
        }

        assertEquals(2, saves.get(), "failure must occur after the first allocation write was attempted");
        assertEquals(saleCount, countSales(shop));
        assertEquals(itemCount, countSaleItems(shop));
        assertEquals(movementCount, countSaleMovements(shop));
        assertEquals(allocationCount, countAllocations(shop));
        assertBatchQuantity(soon.getId(), "2.0000");
        assertBatchQuantity(later.getId(), "2.0000");
        assertDecimalEquals("10.0000", movements.sumQuantityByShopAndProduct(shop.getId(), rice.getId()),
                "ledger quantity after allocation rollback");
    }

    @Test
    void partialThenFullReturnReconcilesDiscountTaxRestocksOriginalBatchAndSettlesIdempotently() {
        LocalDate today=LocalDate.now(java.time.ZoneId.of(shop.getTimezone()));
        InventoryBatch batch=batches.save(new InventoryBatch(shop,rice,null,"RETURN-LOT",today.plusDays(30),new BigDecimal("4.0000"),new BigDecimal("3.0000")));
        SaleResponse sale=salesService.create(owner,new SaleRequest(List.of(line(rice,"2","10")),new BigDecimal("2"),new BigDecimal("5"),"CASH"));
        long saleItemId=sale.items().getFirst().saleItemId();
        ReturnDtos.Request firstRequest=new ReturnDtos.Request("Customer returned sealed item",List.of(new ReturnDtos.RequestedLine(saleItemId,new BigDecimal("1"))));
        ReturnDtos.Response first=returnService.request(owner,sale.id(),"return-part-1",firstRequest);
        assertEquals(first.id(),returnService.request(owner,sale.id(),"return-part-1",firstRequest).id(),"same idempotency key and payload replays the original request");
        ReturnDtos.Response approved=returnService.approve(owner,first.id(),new ReturnDtos.Approval("CASH",List.of(new ReturnDtos.ApprovedLine(saleItemId,new BigDecimal("1"),new BigDecimal("1")))),"refund-part-1");
        assertDecimalEquals("9.4500",approved.refund().amount(),"partial refund after proportional discount and tax");
        assertEquals("PENDING",approved.refund().status());
        assertDecimalEquals("9.0000",movements.sumQuantityByShopAndProduct(shop.getId(),rice.getId()),"sellable stock after first return");
        assertBatchQuantity(batch.getId(),"3.0000");

        ReturnDtos.Request secondRequest=new ReturnDtos.Request("Remaining quantity",List.of(new ReturnDtos.RequestedLine(saleItemId,new BigDecimal("1"))));
        ReturnDtos.Response second=returnService.request(owner,sale.id(),"return-part-2",secondRequest);
        ReturnDtos.Response finalReturn=returnService.approve(owner,second.id(),new ReturnDtos.Approval("CASH",List.of(new ReturnDtos.ApprovedLine(saleItemId,new BigDecimal("1"),new BigDecimal("1")))),"refund-part-2");
        assertDecimalEquals("9.4500",finalReturn.refund().amount(),"final partial refund");
        assertEquals(0,new BigDecimal("18.9000").compareTo(approved.refund().amount().add(finalReturn.refund().amount())),"all refund components reconcile to the original total");
        assertDecimalEquals("10.0000",movements.sumQuantityByShopAndProduct(shop.getId(),rice.getId()),"full return restores original stock");
        assertBatchQuantity(batch.getId(),"4.0000");
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM sale_return_allocations WHERE shop_id=? AND disposition='RESTOCKED'",Integer.class,shop.getId()));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM sale_return_allocations WHERE shop_id=? AND unit_cost<>3.0000",Integer.class,shop.getId()));
        ReturnDtos.Refund settled=returnService.settle(owner,finalReturn.refund().id(),new ReturnDtos.Settlement("PAY-REFERENCE"),"settle-part-2");
        assertEquals("SETTLED",settled.status());
        assertEquals("SETTLED",returnService.settle(owner,settled.id(),new ReturnDtos.Settlement("PAY-REFERENCE"),"settle-part-2").status());
        assertThrows(ReturnRuleException.class,()->returnService.request(owner,sale.id(),"return-too-many",
                new ReturnDtos.Request("Over return",List.of(new ReturnDtos.RequestedLine(saleItemId,new BigDecimal("0.1"))))));
    }

    @Test
    void legacyUnknownCostReturnIsQuarantinedAndCostRemainsUnknown() {
        SaleResponse sale=salesService.create(owner,request(line(rice,"1","10")));
        long saleItemId=sale.items().getFirst().saleItemId();
        ReturnDtos.Response requested=returnService.request(owner,sale.id(),"legacy-return",
                new ReturnDtos.Request("Legacy return",List.of(new ReturnDtos.RequestedLine(saleItemId,BigDecimal.ONE))));
        ReturnDtos.Response approved=returnService.approve(owner,requested.id(),new ReturnDtos.Approval("CASH",
                List.of(new ReturnDtos.ApprovedLine(saleItemId,BigDecimal.ONE,BigDecimal.ONE))),"legacy-refund");
        assertNull(jdbc.queryForObject("SELECT unit_cost FROM sale_return_allocations WHERE shop_id=?",BigDecimal.class,shop.getId()));
        assertEquals("QUARANTINED",jdbc.queryForObject("SELECT disposition FROM sale_return_allocations WHERE shop_id=?",String.class,shop.getId()));
        assertDecimalEquals("9.0000",movements.sumQuantityByShopAndProduct(shop.getId(),rice.getId()),"untraceable legacy goods do not return to sellable stock");
        assertNull(jdbc.queryForObject("SELECT unit_cost_at_sale FROM sale_items WHERE shop_id=? AND id=?",BigDecimal.class,shop.getId(),saleItemId));
        assertEquals("PENDING",approved.refund().status());
    }

    @Test
    void concurrentSalesAgainstTheSameStockCannotOversell() throws Exception {
        long saleCount = countSales(shop);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Boolean> sellSix = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("sale start timed out");
                try {
                    salesService.create(owner, request(line(rice, "6", "3.50")));
                    return true;
                } catch (InsufficientStockException expected) {
                    return false;
                }
            };
            var first = pool.submit(sellSix);
            var second = pool.submit(sellSix);
            assertTrue(ready.await(10, TimeUnit.SECONDS), "both sales should be ready before release");
            start.countDown();

            int committed = (first.get(30, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(30, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, committed, "only one six-unit sale may consume ten units of stock");
            assertEquals(saleCount + 1, countSales(shop));
            assertEquals(1, countSaleMovements(shop));
            assertEquals(1, countAllocations(shop));
            assertDecimalEquals("4.0000", movements.sumQuantityByShopAndProduct(shop.getId(), rice.getId()),
                    "stock after serialized concurrent sales");
        } finally {
            start.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS), "sale workers should terminate");
        }
    }

    @Test
    void saleCannotConsumeExpiredTrackedStockEvenWhenLedgerQuantityIsPositive() {
        LocalDate yesterday = LocalDate.now(java.time.ZoneId.of(shop.getTimezone())).minusDays(1);
        InventoryBatch expired = batches.save(new InventoryBatch(shop, rice, null, "EXPIRED-ALL",
                yesterday, new BigDecimal("10.0000")));
        long saleCount = countSales(shop);

        assertThrows(InsufficientStockException.class,
                () -> salesService.create(owner, request(line(rice, "1", "3.50"))));

        assertBatchQuantity(expired.getId(), "10.0000");
        assertEquals(saleCount, countSales(shop));
        assertDecimalEquals("10.0000", movements.sumQuantityByShopAndProduct(shop.getId(), rice.getId()),
                "ledger stock after rejected expired sale");
    }

    @Test
    void insufficientStockAndForeignShopProductCreateNoSale() {
        long before = countSales(shop);
        assertThrows(InsufficientStockException.class, () -> salesService.create(owner, request(line(rice, "11", "3.50"))));
        assertThrows(ProductNotFoundException.class, () -> salesService.create(owner, request(line(foreignProduct, "1", "8"))));
        assertEquals(before, countSales(shop));
        assertEquals(0, countSaleItems(shop));
        assertEquals(0, countSaleMovements(shop));
    }

    @Test
    void persistenceFailureAfterSaleWritesRollsBackSaleLinesAndMovements() {
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive(),
                "test must invoke SalesService.create() outside any outer test transaction");
        long saleCount = countSales(shop);
        long itemCount = countSaleItems(shop);
        long movementCount = countSaleMovements(shop);
        AtomicInteger saleMovementSaves = new AtomicInteger();
        AtomicBoolean writesObservedInTransaction = new AtomicBoolean();
        MovementFailureHookConfig.BEFORE_SAVE.set(movement -> {
            if (movement.getMovementType() == StockMovementType.SALE && saleMovementSaves.incrementAndGet() == 2) {
                assertTrue(TransactionSynchronizationManager.isActualTransactionActive(),
                        "failure must occur inside SalesService.create()'s own active transaction");
                assertEquals(saleCount + 1, countSales(shop));
                assertEquals(itemCount + 2, countSaleItems(shop));
                assertEquals(movementCount + 1, countSaleMovements(shop));
                writesObservedInTransaction.set(true);
                jdbc.update(
                        "INSERT INTO stock_movements (shop_id, product_id, movement_type, quantity_delta, unit, sale_item_id) "
                                + "VALUES (?, ?, 'SALE', -1, ?, 0)",
                        shop.getId(), tea.getId(), tea.getUnit());
            }
        });
        try {
            assertThrows(DataIntegrityViolationException.class,
                    () -> salesService.create(owner, request(line(rice, "1", "3.50"), line(tea, "1", "4.00"))));
        } finally {
            MovementFailureHookConfig.BEFORE_SAVE.remove();
        }
        assertTrue(writesObservedInTransaction.get(),
                "sale, line items, and first stock movement must have been written before mid-operation failure");
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        assertEquals(saleCount, countSales(shop));
        assertEquals(itemCount, countSaleItems(shop));
        assertEquals(movementCount, countSaleMovements(shop));
        assertDecimalEquals("10.0000", movements.sumQuantityByShopAndProduct(shop.getId(), rice.getId()), "rice stock after rollback");
        assertDecimalEquals("6.0000", movements.sumQuantityByShopAndProduct(shop.getId(), tea.getId()), "tea stock after rollback");
    }

    private static void assertDecimalEquals(String expected, BigDecimal actual, String label) {
        assertNotNull(actual, label + " should not be null");
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                label + " expected " + expected + " but was " + actual);
    }

    private Product product(Shop targetShop, String name, String sku, String unit, String price) {
        return products.save(new Product(targetShop, name, sku, unit, new BigDecimal(price)));
    }
    private void opening(Product product, String quantity) {
        movements.save(new StockMovement(product.getShop(), product, StockMovementType.OPENING,
                new BigDecimal(quantity), product.getUnit(), null, null, "Integration test opening"));
    }
    private SaleRequest.Item line(Product product, String quantity, String price) {
        return new SaleRequest.Item(product.getId(), new BigDecimal(quantity), new BigDecimal(price));
    }
    private SaleRequest request(SaleRequest.Item... lines) {
        return new SaleRequest(List.of(lines), BigDecimal.ZERO, BigDecimal.ZERO, "TEST");
    }
    private long countSales(Shop targetShop) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM sales WHERE shop_id = ?", Long.class, targetShop.getId());
    }
    private long countSaleItems(Shop targetShop) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM sale_items WHERE shop_id = ?", Long.class, targetShop.getId());
    }
    private long countSaleMovements(Shop targetShop) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM stock_movements WHERE shop_id = ? AND movement_type = 'SALE'",
                Long.class, targetShop.getId());
    }
    private long countAllocations(Shop targetShop) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM sale_batch_allocations WHERE shop_id = ?", Long.class,
                targetShop.getId());
    }
    private void assertBatchQuantity(Long batchId, String expected) {
        BigDecimal quantity = jdbc.queryForObject(
                "SELECT quantity FROM inventory_batches WHERE id = ? AND shop_id = ?",
                BigDecimal.class, batchId, shop.getId());
        assertDecimalEquals(expected, quantity, "batch " + batchId + " quantity");
    }
}
