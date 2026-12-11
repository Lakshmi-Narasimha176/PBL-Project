package com.smartstock.desktop.billing.service;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.CreateSaleRequest;
import com.smartstock.desktop.api.SaleItemResponse;
import com.smartstock.desktop.api.SaleResponse;
import com.smartstock.desktop.billing.model.BillingTotals;
import com.smartstock.desktop.billing.model.CartItem;
import com.smartstock.desktop.billing.model.Invoice;
import com.smartstock.desktop.billing.model.PaymentMethod;
import com.smartstock.desktop.billing.model.Product;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BillingSaleServiceTest {
    private final List<CartItem> cart = List.of(
            new CartItem(product(10, "Beans", "30.00"), decimal("1")),
            new CartItem(product(11, "Lentils", "35.00"), decimal("2")));

    @Test
    void constructsRequestFromConfirmedProductsAndFlatSaleTotals() {
        BillingService calculations = new BillingService();
        cart.forEach(item -> calculations.setQuantity(item.product(), item.quantity()));
        BillingTotals totals = calculations.summarizeSale(decimal("5"), decimal("5"));
        BillingSaleService service = new BillingSaleService(apiFor(saleResponse(), new AtomicInteger()));

        CreateSaleRequest request = service.createRequest(cart, totals, decimal("5"), PaymentMethod.CASH);

        assertEquals(List.of(10L, 11L), request.items().stream().map(i -> i.productId()).toList());
        assertEquals(List.of(decimal("1"), decimal("2")), request.items().stream().map(i -> i.quantity()).toList());
        assertEquals(List.of(decimal("30.00"), decimal("35.00")), request.items().stream().map(i -> i.unitPrice()).toList());
        assertEquals(decimal("5.0000"), request.discountAmount());
        assertEquals(decimal("5"), request.taxRate());
        assertEquals("CASH", request.paymentMethod());
    }

    @Test
    void mapsPersistedDiscountAndTaxSoInvoiceLinesAndTotalsReconcile() {
        BillingSaleService service = new BillingSaleService(apiFor(saleResponse(), new AtomicInteger()));

        Invoice invoice = service.mapInvoice(
                saleResponse(), request(decimal("5"), decimal("5")), cart, PaymentMethod.CASH, decimal("100"));

        assertEquals(decimal("100.0000"), invoice.subtotal());
        assertEquals(decimal("5.0000"), invoice.discount());
        assertEquals(decimal("95.0000"), invoice.taxableAmount());
        assertEquals(decimal("4.7500"), invoice.tax());
        assertEquals(decimal("99.7500"), invoice.grandTotal());
        assertEquals(invoice.discount(), invoice.items().stream().map(i -> i.totalDiscount())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(invoice.taxableAmount(), invoice.items().stream().map(i -> i.taxableAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(invoice.tax(), invoice.items().stream().map(i -> i.taxAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(invoice.grandTotal(), invoice.items().stream().map(i -> i.lineTotal())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    void rejectsIncompleteOrInconsistentBackendTotals() {
        BillingSaleService service = new BillingSaleService(apiFor(saleResponse(), new AtomicInteger()));
        SaleResponse incomplete = new SaleResponse(45L, null, decimal("100"), decimal("5"),
                decimal("5"), decimal("4.75"), decimal("99.75"), "CASH", saleResponse().items());

        assertThrows(IllegalArgumentException.class,
                () -> service.mapInvoice(incomplete, request(decimal("5"), decimal("5")),
                        cart, PaymentMethod.CASH, decimal("100")));

        SaleResponse wrongTax = new SaleResponse(45L, Instant.parse("2026-12-05T10:00:00Z"),
                decimal("100"), decimal("5"), decimal("5"), decimal("4.70"), decimal("99.75"),
                "CASH", saleResponse().items());
        assertThrows(IllegalArgumentException.class,
                () -> service.mapInvoice(wrongTax, request(decimal("5"), decimal("5")),
                        cart, PaymentMethod.CASH, decimal("100")));
    }

    @Test
    void malformedSuccessResponseDoesNotResubmitAndRequiresVerification() {
        AtomicInteger submissions = new AtomicInteger();
        SaleResponse incomplete = new SaleResponse(45L, null, decimal("100"), decimal("5"),
                decimal("5"), decimal("4.75"), decimal("99.75"), "CASH", saleResponse().items());
        BillingSaleService service = new BillingSaleService(apiFor(incomplete, submissions));
        CreateSaleRequest request = service.createRequest(cart, totals(), decimal("5"), PaymentMethod.CASH);

        CompletionException failure = assertThrows(CompletionException.class,
                () -> service.submitSale(request, cart, PaymentMethod.CASH, decimal("100")).join());

        assertInstanceOf(BillingSaleService.PersistedSaleResponseException.class, failure.getCause());
        assertEquals(1, submissions.get());
    }

    @Test
    void usesRoundedFourDecimalLineTotalsToBuildSubtotal() {
        Product fractional = product(12, "Fractional", "1.23");
        BillingService calculations = new BillingService();
        calculations.setQuantity(fractional, decimal("1.3333"));

        BillingTotals totals = calculations.summarizeSale(BigDecimal.ZERO, BigDecimal.ZERO);

        assertEquals(decimal("1.6400"), totals.subtotal());
    }

    @Test
    void persistedDiscountAndTaxRateMustMatchOriginalRequest() {
        SaleResponse discountMismatch = new SaleResponse(45L, saleResponse().soldAt(), decimal("100"),
                decimal("4"), decimal("5"), decimal("4.8"), decimal("100.8"), "CASH", saleResponse().items());
        SaleResponse taxRateMismatch = new SaleResponse(45L, saleResponse().soldAt(), decimal("100"),
                decimal("5"), decimal("4"), decimal("3.8"), decimal("98.8"), "CASH", saleResponse().items());

        assertPersistedResponseError(discountMismatch);
        assertPersistedResponseError(taxRateMismatch);
    }

    @Test
    void insufficientNegativeAndMissingPaymentAreRejectedBeforeApiCall() {
        AtomicInteger submissions = new AtomicInteger();
        BillingSaleService service = new BillingSaleService(apiFor(saleResponse(), submissions));
        CreateSaleRequest request = request(decimal("5"), decimal("5"));

        CompletionException insufficient = assertThrows(CompletionException.class,
                () -> service.submitSale(request, cart, PaymentMethod.CASH, decimal("90")).join());
        CompletionException negative = assertThrows(CompletionException.class,
                () -> service.submitSale(request, cart, PaymentMethod.CASH, decimal("-1")).join());
        CompletionException missing = assertThrows(CompletionException.class,
                () -> service.submitSale(request, cart, PaymentMethod.CASH, null).join());

        assertInstanceOf(BillingSaleService.LocalSaleValidationException.class, insufficient.getCause());
        assertInstanceOf(BillingSaleService.LocalSaleValidationException.class, negative.getCause());
        assertInstanceOf(BillingSaleService.LocalSaleValidationException.class, missing.getCause());
        assertEquals(0, submissions.get());
    }

    @Test
    void requestBuilderRejectsDuplicateNullAndUnpricedCartEntries() {
        BillingSaleService service = new BillingSaleService(apiFor(saleResponse(), new AtomicInteger()));
        List<CartItem> duplicate = List.of(cart.get(0), cart.get(0));
        List<CartItem> withNull = java.util.Arrays.asList(cart.get(0), null);
        Product unpriced = product(12, "Unpriced", "0");
        List<CartItem> noPrice = List.of(new CartItem(unpriced, decimal("1")));

        assertThrows(IllegalArgumentException.class,
                () -> service.createRequest(duplicate, totals(), decimal("5"), PaymentMethod.CASH));
        assertThrows(IllegalArgumentException.class,
                () -> service.createRequest(withNull, totals(), decimal("5"), PaymentMethod.CASH));
        assertThrows(IllegalArgumentException.class,
                () -> service.createRequest(noPrice, totals(), decimal("5"), PaymentMethod.CASH));
    }

    @Test
    void singleLineZeroTaxAndFullDiscountReconcileExactly() {
        Product product = product(12, "Single", "12.3456");
        List<CartItem> single = List.of(new CartItem(product, decimal("1")));
        SaleResponse noTax = new SaleResponse(46L, Instant.parse("2026-12-05T10:00:00Z"),
                decimal("12.3456"), decimal("0"), decimal("0"), decimal("0"), decimal("12.3456"),
                "CASH", List.of(new SaleItemResponse(12L, "Single", 1, decimal("1"), "kg",
                        decimal("12.3456"), decimal("12.3456"))));
        BillingSaleService service = new BillingSaleService(apiFor(noTax, new AtomicInteger()));

        Invoice invoice = service.mapInvoice(noTax, request(decimal("0"), decimal("0")),
                single, PaymentMethod.CASH, decimal("12.3456"));
        assertEquals(0, invoice.tax().compareTo(BigDecimal.ZERO));
        assertEquals(decimal("12.3456"), invoice.items().get(0).taxableAmount());

        SaleResponse fullDiscount = new SaleResponse(47L, noTax.soldAt(), decimal("12.3456"),
                decimal("12.3456"), decimal("5"), decimal("0.0000"), decimal("0.0000"), "CASH",
                noTax.items());
        CreateSaleRequest fullDiscountRequest = new CreateSaleRequest(
                List.of(new com.smartstock.desktop.api.SaleItemRequest(12L, decimal("1"), decimal("12.3456"))),
                decimal("12.3456"), decimal("5"), "CASH");
        Invoice freeInvoice = service.mapInvoice(fullDiscount, fullDiscountRequest, single,
                PaymentMethod.CASH, BigDecimal.ZERO);
        assertEquals(decimal("12.3456"), freeInvoice.items().get(0).totalDiscount());
        assertEquals(0, freeInvoice.grandTotal().compareTo(BigDecimal.ZERO));
    }

    @Test
    void fractionalLineAllocationRemaindersSumToPersistedTotals() {
        List<CartItem> fractional = List.of(
                new CartItem(product(20, "One", "1.0001"), decimal("1")),
                new CartItem(product(21, "Two", "1.0002"), decimal("1")),
                new CartItem(product(22, "Three", "1.0003"), decimal("1")));
        SaleResponse response = new SaleResponse(48L, Instant.parse("2026-12-05T10:00:00Z"),
                decimal("3.0006"), decimal("1.0001"), decimal("7.5"), decimal("0.1500"), decimal("2.1505"),
                "CASH", List.of(
                new SaleItemResponse(20L, "One", 1, decimal("1"), "kg", decimal("1.0001"), decimal("1.0001")),
                new SaleItemResponse(21L, "Two", 2, decimal("1"), "kg", decimal("1.0002"), decimal("1.0002")),
                new SaleItemResponse(22L, "Three", 3, decimal("1"), "kg", decimal("1.0003"), decimal("1.0003"))));
        CreateSaleRequest request = new CreateSaleRequest(fractional.stream().map(item ->
                new com.smartstock.desktop.api.SaleItemRequest(item.product().id(), item.quantity(),
                        item.product().sellingPrice())).toList(), decimal("1.0001"), decimal("7.5"), "CASH");
        BillingSaleService service = new BillingSaleService(apiFor(response, new AtomicInteger()));

        Invoice invoice = service.mapInvoice(response, request, fractional, PaymentMethod.CASH, decimal("3"));

        assertEquals(invoice.discount(), invoice.items().stream().map(i -> i.totalDiscount())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(invoice.tax(), invoice.items().stream().map(i -> i.taxAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(invoice.grandTotal(), invoice.items().stream().map(i -> i.lineTotal())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private BillingTotals totals() {
        BillingService calculations = new BillingService();
        cart.forEach(item -> calculations.setQuantity(item.product(), item.quantity()));
        return calculations.summarizeSale(decimal("5"), decimal("5"));
    }

    private CreateSaleRequest request(BigDecimal discount, BigDecimal taxRate) {
        return new CreateSaleRequest(cart.stream().map(item ->
                new com.smartstock.desktop.api.SaleItemRequest(item.product().id(), item.quantity(),
                        item.product().sellingPrice())).toList(), discount, taxRate, "CASH");
    }

    private void assertPersistedResponseError(SaleResponse response) {
        BillingSaleService responseService = new BillingSaleService(apiFor(response, new AtomicInteger()));
        CompletionException failure = assertThrows(CompletionException.class,
                () -> responseService.submitSale(request(decimal("5"), decimal("5")), cart,
                        PaymentMethod.CASH, decimal("100")).join());
        assertInstanceOf(BillingSaleService.PersistedSaleResponseException.class, failure.getCause());
    }

    private static BackendApi apiFor(SaleResponse response, AtomicInteger submissions) {
        return (BackendApi) Proxy.newProxyInstance(BackendApi.class.getClassLoader(), new Class<?>[]{BackendApi.class},
                (proxy, method, args) -> {
                    if ("createSale".equals(method.getName())) {
                        submissions.incrementAndGet();
                        return CompletableFuture.completedFuture(response);
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private static SaleResponse saleResponse() {
        return new SaleResponse(45L, Instant.parse("2026-12-05T10:00:00Z"),
                decimal("100.0000"), decimal("5.0000"), decimal("5"), decimal("4.7500"),
                decimal("99.7500"), "CASH", List.of(
                new SaleItemResponse(10L, "Beans", 1, decimal("1"), "kg", decimal("30.00"), decimal("30.0000")),
                new SaleItemResponse(11L, "Lentils", 2, decimal("2"), "kg", decimal("35.00"), decimal("70.0000"))));
    }

    private static Product product(long id, String name, String price) {
        return new Product(id, name, "Pantry", "SKU-" + id, "kg", decimal(price),
                decimal("10"), BigDecimal.ZERO, BigDecimal.ZERO);
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
