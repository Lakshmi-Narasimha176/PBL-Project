package com.smartstock.entities;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class EntityValidationTest {
    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidatorFactory() {
        validatorFactory.close();
    }

    @Test
    void productMayHaveAnUnspecifiedSellingPrice() {
        Shop shop = new Shop("Corner Shop", "Main Street");
        Product product = new Product(shop, "Rice", null, "kg", null);

        assertTrue(validator.validate(product).isEmpty());
    }

    @Test
    void purchaseItemRejectsZeroQuantity() {
        Shop shop = new Shop("Corner Shop", "Main Street");
        Purchase purchase = new Purchase(shop, null, Instant.now(), BigDecimal.ZERO);
        Product product = new Product(shop, "Rice", null, "kg", null);
        PurchaseItem item = new PurchaseItem(
                shop, purchase, product, 1, BigDecimal.ZERO, "kg", BigDecimal.ONE, BigDecimal.ZERO);

        Set<ConstraintViolation<PurchaseItem>> violations = validator.validate(item);

        assertFalse(violations.stream().noneMatch(violation -> violation.getPropertyPath().toString().equals("quantity")));
    }

    @Test
    void stockMovementRejectsSourceAndDirectionMismatch() {
        Shop shop = new Shop("Corner Shop", "Main Street");
        Product product = new Product(shop, "Rice", null, "kg", null);
        StockMovement movement = new StockMovement(
                shop, product, StockMovementType.SALE, BigDecimal.ONE, "kg", null, null);

        Set<ConstraintViolation<StockMovement>> violations = validator.validate(movement);

        assertFalse(violations.stream().noneMatch(
                violation -> violation.getPropertyPath().toString().equals("sourceAndQuantityConsistent")));
    }

    @Test
    void zeroOpeningMovementIsValidAndPreservesOpeningHistory() {
        Shop shop = new Shop("Corner Shop", "Main Street");
        Product product = new Product(shop, "Rice", null, null, "kg", BigDecimal.ONE, null, BigDecimal.ZERO);
        StockMovement movement = new StockMovement(
                shop,
                product,
                StockMovementType.OPENING,
                BigDecimal.ZERO,
                "kg",
                null,
                null,
                "Opening stock");

        assertTrue(validator.validate(movement).isEmpty());
    }
}
