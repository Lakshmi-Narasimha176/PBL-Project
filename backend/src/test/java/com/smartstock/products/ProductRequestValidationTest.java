package com.smartstock.products;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.math.BigDecimal;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ProductRequestValidationTest {
    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidatorFactory() {
        validatorFactory.close();
    }

    @Test
    void acceptsRequiredPurchasePriceAndOptionalSellingPrice() {
        CreateProductRequest request = new CreateProductRequest(
                "Rice", null, null, "kg", new BigDecimal("2.50"), null,
                BigDecimal.ZERO, BigDecimal.ZERO);

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void rejectsNegativePriceAndMissingPurchasePrice() {
        CreateProductRequest negativePrice = new CreateProductRequest(
                "Rice", null, null, "kg", BigDecimal.ONE, new BigDecimal("-0.01"),
                BigDecimal.ZERO, BigDecimal.ZERO);
        CreateProductRequest missingPurchasePrice = new CreateProductRequest(
                "Rice", null, null, "kg", null, null, BigDecimal.ZERO, BigDecimal.ZERO);

        assertFalse(validator.validate(negativePrice).isEmpty());
        assertFalse(validator.validate(missingPurchasePrice).isEmpty());
    }

    @Test
    void rejectsMoreThanFourFractionDigits() {
        CreateProductRequest request = new CreateProductRequest(
                "Rice", null, null, "kg", new BigDecimal("1.00001"), null,
                BigDecimal.ZERO, BigDecimal.ZERO);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void stockAdjustmentRequiresReasonAndValidQuantityPrecision() {
        com.smartstock.inventory.StockAdjustmentRequest withoutReason =
                new com.smartstock.inventory.StockAdjustmentRequest(BigDecimal.ONE, " ");
        com.smartstock.inventory.StockAdjustmentRequest excessPrecision =
                new com.smartstock.inventory.StockAdjustmentRequest(new BigDecimal("1.00001"), "Count");

        assertFalse(validator.validate(withoutReason).isEmpty());
        assertFalse(validator.validate(excessPrecision).isEmpty());
    }
}
