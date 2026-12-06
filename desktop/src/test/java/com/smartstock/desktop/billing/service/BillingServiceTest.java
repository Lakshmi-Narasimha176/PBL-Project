package com.smartstock.desktop.billing.service;

import com.smartstock.desktop.billing.model.BillingTotals;
import com.smartstock.desktop.billing.model.Invoice;
import com.smartstock.desktop.billing.model.PaymentMethod;
import com.smartstock.desktop.billing.model.Product;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BillingServiceTest {
    private final BillingService billingService = new BillingService();

    @Test
    void addingAndUpdatingProductsKeepsOneCartLineAndHonorsStock() {
        Product product = product("100.00", "3", "5", "0");
        billingService.addProduct(product);
        billingService.addProduct(product);
        billingService.setQuantity(product, decimal("3"));

        assertEquals(1, billingService.cartItems().size());
        assertEquals(decimal("3"), billingService.cartItems().get(0).quantity());
        assertThrows(IllegalArgumentException.class,
                () -> billingService.setQuantity(product, decimal("4")));
    }

    @Test
    void calculatesProductAndBillDiscountThenTaxWithBigDecimal() {
        Product product = product("100.00", "10", "5", "10");
        billingService.setQuantity(product, decimal("3"));

        BillingTotals totals = billingService.summarize(decimal("5"));
        Invoice invoice = billingService.createInvoice(
                "SS-TEST-0001",
                LocalDateTime.of(2026, 12, 1, 10, 0),
                decimal("5"),
                PaymentMethod.CASH,
                decimal("300"));

        assertEquals(decimal("300.00"), totals.subtotal());
        assertEquals(decimal("43.50"), totals.discount());
        assertEquals(decimal("256.50"), totals.taxableAmount());
        assertEquals(decimal("12.83"), totals.tax());
        assertEquals(decimal("269.33"), totals.grandTotal());
        assertEquals(decimal("30.67"), invoice.changeDue());
        assertEquals(decimal("12.83"), totals.taxByRate().get(decimal("5")));
    }

    @Test
    void calculatesTaxSeparatelyForDifferentProductRates() {
        billingService.addProduct(product("100.00", "10", "5", "0"));
        billingService.addProduct(new Product(
                2, "Higher tax product", "Test", "SKU-2", "each",
                decimal("200.00"), decimal("10"), decimal("18"), BigDecimal.ZERO));

        BillingTotals totals = billingService.summarize(BigDecimal.ZERO);

        assertEquals(decimal("5.00"), totals.taxByRate().get(decimal("5")));
        assertEquals(decimal("36.00"), totals.taxByRate().get(decimal("18")));
        assertEquals(decimal("41.00"), totals.tax());
        assertEquals(decimal("341.00"), totals.grandTotal());
    }

    @Test
    void removesProductsAndRejectsEmptyCartOrInsufficientPayment() {
        Product product = product("25.00", "5", "0", "0");
        assertThrows(IllegalStateException.class, () -> billingService.summarize(BigDecimal.ZERO));

        billingService.addProduct(product);
        assertThrows(IllegalArgumentException.class, () -> billingService.createInvoice(
                "SS-TEST-0002",
                LocalDateTime.now(),
                BigDecimal.ZERO,
                PaymentMethod.CASH,
                decimal("24")));

        billingService.removeProduct(product.id());
        assertEquals(0, billingService.cartItems().size());
    }

    @Test
    void calculatesAmountsUsingTheSalesApiFlatDiscountAndTaxRules() {
        billingService.addProduct(product("19.99", "4", "0", "0"));
        BillingTotals totals = billingService.summarizeSale(decimal("10"), decimal("5"));

        assertEquals(decimal("19.9900"), totals.subtotal());
        assertEquals(decimal("1.9990"), totals.discount());
        assertEquals(decimal("17.9910"), totals.taxableAmount());
        assertEquals(decimal("0.8996"), totals.tax());
        assertEquals(decimal("18.8906"), totals.grandTotal());
    }

    @Test
    void refusesToBillProductWithoutAnOwnerConfirmedSellingPrice() {
        Product product = new Product(2, "Unpriced", "Test", "SKU-2", "each",
                BigDecimal.ZERO, decimal("2"), BigDecimal.ZERO, BigDecimal.ZERO);

        assertThrows(IllegalArgumentException.class, () -> billingService.addProduct(product));
    }

    private static Product product(String price, String stock, String tax, String discount) {
        return new Product(1, "Test product", "Test", "SKU-1", "each",
                decimal(price), decimal(stock), decimal(tax), decimal(discount));
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
