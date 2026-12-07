package com.smartstock.repositories;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.ActiveProfiles;

@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@ActiveProfiles("mysql-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@Transactional
class ProductRepositoryMySqlTest {
    @Autowired
    private ShopRepository shopRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private StockMovementRepository stockMovementRepository;

    @Test
    void productSearchAndStockQueriesStayWithinTheirShop() {
        Shop firstShop = shopRepository.save(new Shop("Repository Test One", "Test location"));
        Shop secondShop = shopRepository.save(new Shop("Repository Test Two", "Test location"));
        Product firstProduct = productRepository.save(new Product(
                firstShop, "Rice", "TEST-RICE", "Pantry", "kg",
                new BigDecimal("2.50"), null, BigDecimal.ONE));
        Product secondProduct = productRepository.save(new Product(
                secondShop, "Rice Flour", "TEST-FLOUR", "Pantry", "kg",
                new BigDecimal("3.00"), null, BigDecimal.ONE));
        stockMovementRepository.save(new StockMovement(
                firstShop, firstProduct, StockMovementType.OPENING, new BigDecimal("12.5"),
                "kg", null, null, "Opening stock"));

        assertEquals(
                List.of(firstProduct.getId()),
                productRepository.findAllByShop_IdAndNameContainingIgnoreCaseOrderByNameAsc(
                                firstShop.getId(), "RICE")
                        .stream()
                        .map(Product::getId)
                        .toList());
        assertTrue(productRepository.findByShop_IdAndId(secondShop.getId(), firstProduct.getId()).isEmpty());
        assertEquals(
                0,
                new BigDecimal("12.5").compareTo(
                        stockMovementRepository.sumQuantityByShopAndProduct(firstShop.getId(), firstProduct.getId())),
                "stock quantities should be numerically equal regardless of database scale");
        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(
                        stockMovementRepository.sumQuantityByShopAndProduct(secondShop.getId(), secondProduct.getId())),
                "empty stock should be numerically zero regardless of database scale");
        assertEquals(
                1,
                stockMovementRepository.findAllByShop_IdAndProduct_IdOrderByCreatedAtDescIdDesc(
                        firstShop.getId(), firstProduct.getId()).size());
        assertTrue(stockMovementRepository.findAllByShop_IdAndProduct_IdOrderByCreatedAtDescIdDesc(
                secondShop.getId(), firstProduct.getId()).isEmpty());
    }
}
