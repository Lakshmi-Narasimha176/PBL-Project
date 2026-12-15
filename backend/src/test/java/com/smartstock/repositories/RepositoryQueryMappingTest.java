package com.smartstock.repositories;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.List;
import com.smartstock.entities.MarketBulletin;
import com.smartstock.entities.MarketPrice;
import com.smartstock.entities.MarketPricePrediction;
import com.smartstock.entities.MarketSyncLog;
import com.smartstock.entities.Product;
import com.smartstock.entities.Purchase;
import com.smartstock.entities.PurchaseItem;
import com.smartstock.entities.QuarantinedInventory;
import com.smartstock.entities.RefundTransaction;
import com.smartstock.entities.Sale;
import com.smartstock.entities.SaleItem;
import com.smartstock.entities.SaleReturn;
import com.smartstock.entities.SaleReturnItem;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.query.parser.PartTree;
import org.springframework.data.jpa.repository.Query;

class RepositoryQueryMappingTest {
    @Test
    void repositoryFinderMethodsResolveAgainstEntityProperties() {
        List<RepositoryEntity> repositories = List.of(
                new RepositoryEntity(ShopRepository.class, Shop.class),
                new RepositoryEntity(ShopOwnerRepository.class, ShopOwner.class),
                new RepositoryEntity(ProductRepository.class, Product.class, true),
                new RepositoryEntity(SupplierRepository.class, Supplier.class, true),
                new RepositoryEntity(PurchaseRepository.class, Purchase.class, true),
                new RepositoryEntity(PurchaseItemRepository.class, PurchaseItem.class, true),
                new RepositoryEntity(SaleRepository.class, Sale.class, true),
                new RepositoryEntity(SaleItemRepository.class, SaleItem.class, true),
                new RepositoryEntity(StockMovementRepository.class, StockMovement.class, true),
                new RepositoryEntity(MarketPriceRepository.class, MarketPrice.class, true),
                new RepositoryEntity(MarketBulletinRepository.class, MarketBulletin.class, true),
                new RepositoryEntity(MarketPricePredictionRepository.class, MarketPricePrediction.class, true),
                new RepositoryEntity(MarketSyncLogRepository.class, MarketSyncLog.class, true),
                new RepositoryEntity(SaleReturnRepository.class, SaleReturn.class, true),
                new RepositoryEntity(SaleReturnItemRepository.class, SaleReturnItem.class, true),
                new RepositoryEntity(QuarantinedInventoryRepository.class, QuarantinedInventory.class, true),
                new RepositoryEntity(RefundTransactionRepository.class, RefundTransaction.class, true));

        for (RepositoryEntity repository : repositories) {
            for (Method method : repository.repositoryType().getDeclaredMethods()) {
                if ((method.getName().startsWith("find") || method.getName().startsWith("exists"))
                        && method.getAnnotation(Query.class) == null) {
                    assertDoesNotThrow(
                            () -> new PartTree(method.getName(), repository.entityType()),
                            repository.repositoryType().getSimpleName() + "." + method.getName());
                    if (repository.shopScoped()) {
                        assertTrue(
                                method.getName().contains("Shop_Id"),
                                repository.repositoryType().getSimpleName() + "." + method.getName()
                                        + " must scope reads to a shop");
                    }
                }
            }
        }
    }

    @Test
    void shopReadsRequireAnOwnerScope() {
        for (Method method : ShopRepository.class.getDeclaredMethods()) {
            if (method.getName().startsWith("find")) {
                assertTrue(
                        method.getName().contains("Owner_Id"),
                        "Shop reads must be scoped to the authenticated owner");
            }
        }
    }

    @Test
    void productAndStockAggregateQueriesAreScopedByShop() throws Exception {
        Query productLock = ProductRepository.class
                .getMethod("lockByShopIdAndProductId", Long.class, Long.class)
                .getAnnotation(Query.class);
        Query stockSum = StockMovementRepository.class
                .getMethod("sumQuantityByShopAndProduct", Long.class, Long.class)
                .getAnnotation(Query.class);
        Query stockTotals = StockMovementRepository.class
                .getMethod("stockTotalsByShopId", Long.class)
                .getAnnotation(Query.class);

        assertTrue(productLock.value().contains("product.shop.id = :shopId"));
        assertTrue(stockSum.value().contains("movement.shop.id = :shopId"));
        assertTrue(stockTotals.value().contains("movement.shop.id = :shopId"));
    }

    private record RepositoryEntity(Class<?> repositoryType, Class<?> entityType, boolean shopScoped) {
        private RepositoryEntity(Class<?> repositoryType, Class<?> entityType) {
            this(repositoryType, entityType, false);
        }
    }
}
