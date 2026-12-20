package com.smartstock.sales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.InventoryBatch;
import com.smartstock.entities.Product;
import com.smartstock.entities.Sale;
import com.smartstock.entities.SaleItem;
import com.smartstock.entities.SaleReturn;
import com.smartstock.entities.SaleReturnItem;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.products.ProductCatalogService;
import com.smartstock.repositories.InventoryBatchRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.QuarantinedInventoryRepository;
import com.smartstock.repositories.RefundTransactionRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.SaleRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.StockMovementRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.jdbc.core.JdbcTemplate;

@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@ActiveProfiles("mysql-test")
@SpringBootTest
class ReturnsMySqlIntegrationTest {
    @Autowired private ShopRepository shops;
    @Autowired private ShopOwnerRepository owners;
    @Autowired private ProductRepository products;
    @Autowired private StockMovementRepository movements;
    @Autowired private InventoryBatchRepository batches;
    @Autowired private SalesService salesService;
    @Autowired private ReturnService returnService;
    @Autowired private SaleItemRepository saleItems;
    @Autowired private RefundTransactionRepository refundTransactions;
    @Autowired private QuarantinedInventoryRepository quarantinedInventory;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void concurrentDuplicateSubmissionWithSameIdempotencyKeyReplaysOneTransaction() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Shop shop = shops.save(new Shop("Idempotent " + suffix, "Main"));
        ShopOwner owner = owners.saveAndFlush(new ShopOwner(shop, "Owner " + suffix,
                "idem-" + suffix + "@example.test", "hash"));
        ShopOwnerPrincipal principal = new ShopOwnerPrincipal(owner.getId(), shop.getId());
        Product product = products.save(new Product(shop, "Rice " + suffix, "RICE-" + suffix, "Staples", "kg",
                new BigDecimal("20.0000"), new BigDecimal("30.0000"), new BigDecimal("1.0000")));
        movements.save(new StockMovement(shop, product, StockMovementType.OPENING,
                new BigDecimal("3.0000"), "kg", null, null, "Opening stock"));
        InventoryBatch batch = batches.save(new InventoryBatch(shop, product, null, "ID-" + suffix,
                LocalDate.now().plusDays(60), new BigDecimal("3.0000"), new BigDecimal("20.0000")));
        SaleResponse sale = salesService.create(principal, new SaleRequest(
                List.of(new SaleRequest.Item(product.getId(), new BigDecimal("1.0000"), new BigDecimal("30.0000"))),
                BigDecimal.ZERO, BigDecimal.ZERO, "CASH"));
        SaleItem line = saleItems.findAllByShop_IdAndSale_IdOrderByLineNumberAsc(shop.getId(), sale.id()).getFirst();
        var request = new ReturnDtos.CreateReturnRequest(false, null, "Duplicate tap", null, "CASH", null, null, true,
                List.of(new ReturnDtos.CreateReturnRequest.ItemRequest(line.getId(), new BigDecimal("1.0000"),
                        SaleReturnItem.ReturnCondition.SALEABLE)));
        String key = "retry-" + suffix;
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<ReturnDtos.SaleReturnResponse> first = pool.submit(() -> {
                ready.countDown(); start.await();
                return returnService.createReturn(principal, sale.id(), request, key);
            });
            Future<ReturnDtos.SaleReturnResponse> second = pool.submit(() -> {
                ready.countDown(); start.await();
                return returnService.createReturn(principal, sale.id(), request, key);
            });
            ready.await();
            start.countDown();
            var firstResponse = first.get();
            var secondResponse = second.get();

            assertEquals(firstResponse.id(), secondResponse.id());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sale_returns WHERE shop_id = ? AND idempotency_key = ?",
                    Integer.class, shop.getId(), key));
            assertEquals(1, refundTransactions.findAllByShop_IdAndSale_IdOrderByRecordedAtDescIdDesc(shop.getId(), sale.id()).size());
            assertEquals(0, batches.findByShop_IdAndId(shop.getId(), batch.getId()).orElseThrow().getQuantity()
                    .compareTo(new BigDecimal("3.0000")));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentReturnRequestsSerializeUnderLockWithoutOverRefunding() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        Shop shop = shops.save(new Shop("Returns MySQL " + s, "Main"));
        ShopOwner owner = owners.saveAndFlush(new ShopOwner(shop, "Owner " + s, "ret-" + s + "@example.test", "hash"));
        ShopOwnerPrincipal principal = new ShopOwnerPrincipal(owner.getId(), shop.getId());

        Product product = products.save(new Product(shop, "Sugar " + s, "SUG-" + s, "Staples", "kg",
                new BigDecimal("30.0000"), new BigDecimal("40.0000"), new BigDecimal("2.0000")));
        movements.save(new StockMovement(shop, product, StockMovementType.OPENING,
                new BigDecimal("5.0000"), "kg", null, null, "Opening stock"));
        InventoryBatch batch = batches.save(new InventoryBatch(shop, product, null, "B-" + s,
                LocalDate.now().plusDays(60), new BigDecimal("5.0000"), new BigDecimal("30.0000")));

        SaleResponse sale = salesService.create(principal, new SaleRequest(
                List.of(new SaleRequest.Item(product.getId(), new BigDecimal("2.0000"), new BigDecimal("40.0000"))),
                BigDecimal.ZERO, BigDecimal.ZERO, "CASH"));
        SaleItem soldLine = saleItems.findAllByShop_IdAndSale_IdOrderByLineNumberAsc(shop.getId(), sale.id()).getFirst();

        // Fire two concurrent full returns for all 2.0000 sold units: exactly one must succeed, one must fail!
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var req = new ReturnDtos.CreateReturnRequest(false, null, "Duplicate tap", null, "CASH", null, null, true,
                    List.of(new ReturnDtos.CreateReturnRequest.ItemRequest(soldLine.getId(),
                            new BigDecimal("2.0000"), SaleReturnItem.ReturnCondition.SALEABLE)));

            Future<Boolean> f1 = pool.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    returnService.createReturn(principal, sale.id(), req, null);
                    return true;
                } catch (InvalidReturnException expected) {
                    return false;
                }
            });
            Future<Boolean> f2 = pool.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    returnService.createReturn(principal, sale.id(), req, null);
                    return true;
                } catch (InvalidReturnException expected) {
                    return false;
                }
            });
            ready.await();
            start.countDown();
            boolean r1 = f1.get();
            boolean r2 = f2.get();
            assertEquals(1, (r1 ? 1 : 0) + (r2 ? 1 : 0), "Exactly one concurrent return may succeed");
        } finally {
            pool.shutdownNow();
        }

        // Batch quantity must be restored back to 5.0000 (not 7.0000!)
        InventoryBatch reloadedBatch = batches.findByShop_IdAndId(shop.getId(), batch.getId()).orElseThrow();
        assertEquals(0, reloadedBatch.getQuantity().compareTo(new BigDecimal("5.0000")));
        assertEquals(0, movements.sumQuantityByShopAndProduct(shop.getId(), product.getId())
                .compareTo(new BigDecimal("5.0000")));
        assertEquals(1, refundTransactions.findAllByShop_IdAndSale_IdOrderByRecordedAtDescIdDesc(shop.getId(), sale.id()).size());
    }

    @Test
    void settlementFailureRollsBackReturnRefundAndStockChanges() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Shop shop = shops.save(new Shop("Rollback " + suffix, "Main"));
        ShopOwner owner = owners.saveAndFlush(new ShopOwner(shop, "Owner " + suffix,
                "rollback-" + suffix + "@example.test", "hash"));
        ShopOwnerPrincipal principal = new ShopOwnerPrincipal(owner.getId(), shop.getId());
        Product product = products.save(new Product(shop, "Oil " + suffix, "OIL-" + suffix, "Grocery", "litre",
                new BigDecimal("80.0000"), new BigDecimal("100.0000"), new BigDecimal("1.0000")));
        movements.save(new StockMovement(shop, product, StockMovementType.OPENING,
                new BigDecimal("3.0000"), "litre", null, null, "Opening stock"));
        InventoryBatch batch = batches.save(new InventoryBatch(shop, product, null, "RB-" + suffix,
                LocalDate.now().plusDays(60), new BigDecimal("3.0000"), new BigDecimal("80.0000")));
        SaleResponse sale = salesService.create(principal, new SaleRequest(
                List.of(new SaleRequest.Item(product.getId(), new BigDecimal("1.0000"), new BigDecimal("100.0000"))),
                BigDecimal.ZERO, BigDecimal.ZERO, "CASH"));
        SaleItem line = saleItems.findAllByShop_IdAndSale_IdOrderByLineNumberAsc(shop.getId(), sale.id()).getFirst();

        // Settlement computes the shop's local date after audit rows are written. An invalid
        // timezone forces a runtime persistence-workflow failure and exercises transaction rollback.
        jdbc.update("UPDATE shops SET timezone = ? WHERE id = ?", "Invalid/Timezone", shop.getId());
        ReturnDtos.CreateReturnRequest request = new ReturnDtos.CreateReturnRequest(false, null,
                "Rollback validation", null, "CASH", null, null, true,
                List.of(new ReturnDtos.CreateReturnRequest.ItemRequest(line.getId(), new BigDecimal("1.0000"),
                        SaleReturnItem.ReturnCondition.SALEABLE)));

        assertThrows(java.time.DateTimeException.class, () -> returnService.createReturn(principal, sale.id(), request, null));

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sale_returns WHERE shop_id = ?", Integer.class, shop.getId()));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM refund_transactions WHERE shop_id = ?", Integer.class, shop.getId()));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sale_return_items WHERE shop_id = ?", Integer.class, shop.getId()));
        assertEquals(0, saleItems.findAllByShop_IdAndSale_IdOrderByLineNumberAsc(shop.getId(), sale.id())
                .getFirst().getReturnedQuantity().compareTo(BigDecimal.ZERO));
        assertEquals(0, batches.findByShop_IdAndId(shop.getId(), batch.getId()).orElseThrow().getQuantity()
                .compareTo(new BigDecimal("2.0000")));
    }
}
