package com.smartstock.desktop.billing.service;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.CreateSaleRequest;
import com.smartstock.desktop.api.SaleItemResponse;
import com.smartstock.desktop.api.SaleItemRequest;
import com.smartstock.desktop.api.SaleResponse;
import com.smartstock.desktop.billing.model.BillingTotals;
import com.smartstock.desktop.billing.model.CartItem;
import com.smartstock.desktop.billing.model.Invoice;
import com.smartstock.desktop.billing.model.InvoiceItem;
import com.smartstock.desktop.billing.model.PaymentMethod;
import com.smartstock.desktop.billing.model.Product;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Builds sale requests and maps only validated, backend-persisted sale responses to invoices. */
public final class BillingSaleService {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final int SALE_SCALE = 4;

    private final BackendApi backendApi;

    public BillingSaleService(BackendApi backendApi) {
        this.backendApi = java.util.Objects.requireNonNull(backendApi);
    }

    public CreateSaleRequest createRequest(
            List<CartItem> cart, BillingTotals totals, BigDecimal taxRate, PaymentMethod paymentMethod) {
        if (cart == null || cart.isEmpty()) throw new IllegalArgumentException("The cart is empty.");
        if (totals == null || taxRate == null || paymentMethod == null) {
            throw new IllegalArgumentException("Sale totals, tax rate, and payment method are required.");
        }
        validateCart(cart);
        validateRate(taxRate, "Tax rate");
        requireMoney(totals.subtotal(), "Subtotal");
        requireMoney(totals.discount(), "Discount");
        requireMoney(totals.taxableAmount(), "Taxable amount");
        requireMoney(totals.tax(), "Tax amount");
        requireMoney(totals.grandTotal(), "Grand total");
        if (totals.discount().compareTo(totals.subtotal()) > 0) {
            throw new IllegalArgumentException("Discount cannot exceed subtotal.");
        }
        SaleAmounts amounts = calculateAmounts(cart, totals.discount(), taxRate);
        if (totals.subtotal().compareTo(amounts.subtotal()) != 0
                || totals.taxableAmount().compareTo(amounts.taxable()) != 0
                || totals.tax().compareTo(amounts.tax()) != 0
                || totals.grandTotal().compareTo(amounts.total()) != 0) {
            throw new IllegalArgumentException("Sale totals do not match the submitted cart and tax inputs.");
        }
        return new CreateSaleRequest(
                cart.stream().map(item -> new SaleItemRequest(
                        item.product().id(), item.quantity(), item.product().sellingPrice())).toList(),
                totals.discount(), taxRate, paymentMethod.name());
    }

    /** Validates locally, calls createSale once, and validates the persisted response against that request. */
    public CompletableFuture<Invoice> submitSale(
            CreateSaleRequest request,
            List<CartItem> submittedItems,
            PaymentMethod paymentMethod,
            BigDecimal amountReceived) {
        try {
            validatePaymentBeforeSubmission(request, submittedItems, paymentMethod, amountReceived);
        } catch (RuntimeException exception) {
            return CompletableFuture.failedFuture(new LocalSaleValidationException(exception.getMessage(), exception));
        }
        CompletableFuture<SaleResponse> saleFuture;
        try {
            saleFuture = backendApi.createSale(request);
        } catch (RuntimeException exception) {
            return CompletableFuture.failedFuture(exception);
        }
        if (saleFuture == null) {
            return CompletableFuture.failedFuture(new PersistedSaleResponseException(
                    "The sale request was sent but no response future was returned.", null));
        }
        return saleFuture.thenApply(response -> {
            try {
                return mapInvoice(response, request, submittedItems, paymentMethod, amountReceived);
            } catch (RuntimeException exception) {
                throw new CompletionException(new PersistedSaleResponseException(
                        "The backend accepted the sale but returned incomplete or inconsistent invoice data.", exception));
            }
        });
    }

    public Invoice mapInvoice(
            SaleResponse sale,
            CreateSaleRequest request,
            List<CartItem> submittedItems,
            PaymentMethod paymentMethod,
            BigDecimal amountReceived) {
        validateResponse(sale, request, submittedItems, paymentMethod, amountReceived);
        Map<Long, Product> productsById = new HashMap<>();
        for (CartItem item : submittedItems) productsById.put(item.product().id(), item.product());

        BigDecimal taxableSubtotal = sale.subtotal().subtract(sale.discountAmount());
        BigDecimal allocatedDiscount = ZERO;
        BigDecimal allocatedTax = ZERO;
        List<InvoiceItem> lines = new ArrayList<>(sale.items().size());
        for (int index = 0; index < sale.items().size(); index++) {
            SaleItemResponse line = sale.items().get(index);
            BigDecimal lineDiscount = index == sale.items().size() - 1
                    ? sale.discountAmount().subtract(allocatedDiscount)
            : allocate(sale.discountAmount(), line.lineTotal(), sale.subtotal());
            allocatedDiscount = allocatedDiscount.add(lineDiscount);
            BigDecimal lineTaxable = line.lineTotal().subtract(lineDiscount);
            BigDecimal lineTax = index == sale.items().size() - 1
                    ? sale.taxAmount().subtract(allocatedTax)
                    : allocate(sale.taxAmount(), lineTaxable, taxableSubtotal);
            allocatedTax = allocatedTax.add(lineTax);
            lines.add(new InvoiceItem(
                    persistedProduct(productsById.get(line.productId()), line), line.quantity(),
                    line.unitPrice(), line.lineTotal(),
                    ZERO, lineDiscount, lineTaxable, sale.taxRate(), lineTax, lineTaxable.add(lineTax)));
        }

        BigDecimal taxable = sale.subtotal().subtract(sale.discountAmount());
        return new Invoice(
                "SS-" + sale.id(),
                LocalDateTime.ofInstant(sale.soldAt(), ZoneId.systemDefault()),
                lines,
                sale.subtotal(),
                sale.discountAmount(),
                taxable,
                sale.taxAmount(),
                sale.totalAmount(),
                paymentMethod,
                amountReceived,
                amountReceived.subtract(sale.totalAmount()));
    }

    private static Product persistedProduct(Product submitted, SaleItemResponse line) {
        return new Product(submitted.id(), line.productName(), submitted.category(), submitted.sku(), line.unit(),
                line.unitPrice(), submitted.availableStock(), ZERO, ZERO);
    }

    private static void validateResponse(
            SaleResponse sale,
            CreateSaleRequest request,
            List<CartItem> submittedItems,
            PaymentMethod paymentMethod,
            BigDecimal amountReceived) {
        if (request == null || request.discountAmount() == null || request.taxRate() == null
                || request.paymentMethod() == null || request.paymentMethod().isBlank()) {
            throw invalidResponse("Submitted sale request is incomplete.");
        }
        if (sale == null || sale.id() == null || sale.id() <= 0 || sale.soldAt() == null) {
            throw invalidResponse("Sale identity or timestamp is missing.");
        }
        requireNonNegative(sale.subtotal(), "Subtotal");
        requireNonNegative(sale.discountAmount(), "Discount");
        requireNonNegative(sale.taxRate(), "Tax rate");
        requireNonNegative(sale.taxAmount(), "Tax amount");
        requireNonNegative(sale.totalAmount(), "Total");
        if (sale.taxRate().compareTo(ONE_HUNDRED) > 0
                || sale.discountAmount().compareTo(sale.subtotal()) > 0) {
            throw invalidResponse("The backend returned an invalid tax rate or discount.");
        }
        if (sale.discountAmount().compareTo(request.discountAmount()) != 0
                || sale.taxRate().compareTo(request.taxRate()) != 0) {
            throw invalidResponse("Persisted discount or tax rate differs from the submitted request.");
        }
        if (submittedItems == null || submittedItems.isEmpty() || sale.items() == null
                || sale.items().size() != submittedItems.size()) {
            throw invalidResponse("Sale items do not match the submitted cart.");
        }

        Map<Long, CartItem> cartById = new HashMap<>();
        for (CartItem item : submittedItems) {
            if (item == null || cartById.put(item.product().id(), item) != null) {
                throw invalidResponse("Submitted cart contains a missing or duplicate product.");
            }
        }
        Set<Long> seenIds = new HashSet<>();
        BigDecimal summedLineTotals = ZERO;
        for (SaleItemResponse line : sale.items()) {
            if (line == null || line.productId() == null || line.productId() <= 0
                    || !seenIds.add(line.productId()) || line.productName() == null || line.productName().isBlank()
                    || line.unit() == null || line.unit().isBlank()) {
                throw invalidResponse("A sale item is missing its product identity or display details.");
            }
            requirePositive(line.quantity(), "Item quantity");
            requireMoney(line.quantity(), "Item quantity");
            requireNonNegative(line.unitPrice(), "Item price");
            requireNonNegative(line.lineTotal(), "Item line total");
            CartItem cartItem = cartById.get(line.productId());
            if (cartItem == null
                    || line.quantity().compareTo(cartItem.quantity()) != 0
                    || line.unitPrice().compareTo(cartItem.product().sellingPrice()) != 0
                    || line.lineTotal().compareTo(roundLine(line.quantity().multiply(line.unitPrice()))) != 0) {
                throw invalidResponse("Sale item values differ from the submitted cart.");
            }
            summedLineTotals = summedLineTotals.add(line.lineTotal());
        }
        if (summedLineTotals.compareTo(sale.subtotal()) != 0) {
            throw invalidResponse("Sale subtotal does not equal the rounded item line totals.");
        }

        BigDecimal taxable = sale.subtotal().subtract(sale.discountAmount());
        BigDecimal expectedTax = taxable.multiply(sale.taxRate()).divide(ONE_HUNDRED, SALE_SCALE, RoundingMode.HALF_UP);
        BigDecimal expectedTotal = taxable.add(expectedTax).setScale(SALE_SCALE, RoundingMode.HALF_UP);
        if (sale.taxAmount().compareTo(expectedTax) != 0 || sale.totalAmount().compareTo(expectedTotal) != 0) {
            throw invalidResponse("Tax or total does not reconcile with the sale subtotal and discount.");
        }
        if (paymentMethod == null || amountReceived == null || amountReceived.signum() < 0
                || amountReceived.compareTo(sale.totalAmount()) < 0) {
            throw invalidResponse("Payment details are missing or invalid.");
        }
        if (sale.paymentMethod() == null || sale.paymentMethod().isBlank()
                || !request.paymentMethod().equalsIgnoreCase(sale.paymentMethod())
                || !paymentMethod.name().equalsIgnoreCase(sale.paymentMethod())) {
            throw invalidResponse("Payment method differs from the submitted sale.");
        }
    }

    private static void validatePaymentBeforeSubmission(
            CreateSaleRequest request,
            List<CartItem> cart,
            PaymentMethod paymentMethod,
            BigDecimal amountReceived) {
        if (request == null || paymentMethod == null || cart == null || cart.isEmpty()) {
            throw new IllegalArgumentException("Sale request, cart, and payment method are required.");
        }
        validateCart(cart);
        requireMoney(request.discountAmount(), "Discount");
        validateRate(request.taxRate(), "Tax rate");
        if (request.discountAmount().signum() < 0 || request.paymentMethod() == null
                || !paymentMethod.name().equalsIgnoreCase(request.paymentMethod())) {
            throw new IllegalArgumentException("Sale request discount or payment method is invalid.");
        }
        List<SaleItemRequest> requestItems = request.items();
        if (requestItems == null || requestItems.size() != cart.size()) {
            throw new IllegalArgumentException("Sale request items do not match the cart.");
        }
        for (int index = 0; index < cart.size(); index++) {
            CartItem cartItem = cart.get(index);
            SaleItemRequest requestItem = requestItems.get(index);
            if (requestItem == null || requestItem.productId() == null
                    || requestItem.productId() != cartItem.product().id()
                    || requestItem.quantity() == null || requestItem.quantity().compareTo(cartItem.quantity()) != 0
                    || requestItem.unitPrice() == null
                    || requestItem.unitPrice().compareTo(cartItem.product().sellingPrice()) != 0) {
                throw new IllegalArgumentException("Sale request items do not match the cart.");
            }
        }
        SaleAmounts expected = calculateAmounts(cart, request.discountAmount(), request.taxRate());
        if (request.discountAmount().compareTo(expected.subtotal()) > 0) {
            throw new IllegalArgumentException("Discount cannot exceed subtotal.");
        }
        if (amountReceived == null || amountReceived.signum() < 0
                || amountReceived.compareTo(expected.total()) < 0) {
            throw new IllegalArgumentException("Amount received must be non-negative and cover the payable total.");
        }
    }

    private static void validateCart(List<CartItem> cart) {
        Set<Long> ids = new HashSet<>();
        for (CartItem item : cart) {
            if (item == null || item.product() == null || item.product().id() <= 0
                    || !ids.add(item.product().id())) {
                throw new IllegalArgumentException("Cart contains a null, invalid, or duplicate product.");
            }
            requirePositive(item.quantity(), "Item quantity");
            requireMoney(item.quantity(), "Item quantity");
            requireMoney(item.product().sellingPrice(), "Selling price");
            if (item.product().sellingPrice().signum() <= 0) {
                throw new IllegalArgumentException("Confirm a selling price greater than zero before billing.");
            }
            if (item.quantity().compareTo(item.product().availableStock()) > 0) {
                throw new IllegalArgumentException("Quantity exceeds available stock for " + item.product().name() + ".");
            }
        }
    }

    private static SaleAmounts calculateAmounts(List<CartItem> cart, BigDecimal discount, BigDecimal taxRate) {
        BigDecimal subtotal = ZERO;
        for (CartItem item : cart) {
            subtotal = subtotal.add(roundLine(item.quantity().multiply(item.product().sellingPrice())));
        }
        requireMoney(subtotal, "Subtotal");
        BigDecimal taxable = subtotal.subtract(discount);
        if (taxable.signum() < 0) throw new IllegalArgumentException("Discount cannot exceed subtotal.");
        BigDecimal tax = taxable.multiply(taxRate).divide(ONE_HUNDRED, SALE_SCALE, RoundingMode.HALF_UP);
        BigDecimal total = taxable.add(tax).setScale(SALE_SCALE, RoundingMode.HALF_UP);
        return new SaleAmounts(subtotal, taxable, tax, total);
    }

    private static void validateRate(BigDecimal rate, String label) {
        requireMoney(rate, label);
        if (rate.signum() < 0 || rate.compareTo(ONE_HUNDRED) > 0) {
            throw new IllegalArgumentException(label + " must be between 0 and 100%.");
        }
    }

    private static void requireMoney(BigDecimal value, String label) {
        if (value == null || value.signum() < 0 || value.scale() > SALE_SCALE
                || value.precision() - value.scale() > 15) {
            throw new IllegalArgumentException(label + " is missing, negative, or exceeds sale precision.");
        }
    }

    private static BigDecimal allocate(BigDecimal total, BigDecimal weight, BigDecimal divisor) {
        if (total.signum() == 0 || divisor.signum() == 0 || weight.signum() == 0) return ZERO.setScale(SALE_SCALE);
        return total.multiply(weight).divide(divisor, SALE_SCALE, RoundingMode.DOWN);
    }

    private static BigDecimal roundLine(BigDecimal value) {
        return value.setScale(SALE_SCALE, RoundingMode.HALF_UP);
    }

    private static void requireNonNegative(BigDecimal value, String label) {
        if (value == null || value.signum() < 0 || value.scale() > SALE_SCALE
                || value.precision() - value.scale() > 15) {
            throw invalidResponse(label + " is missing, negative, or exceeds sale precision.");
        }
    }

    private static void requirePositive(BigDecimal value, String label) {
        if (value == null || value.signum() <= 0) throw invalidResponse(label + " is missing or not positive.");
    }

    private static IllegalArgumentException invalidResponse(String message) {
        return new IllegalArgumentException(message);
    }

    private record SaleAmounts(BigDecimal subtotal, BigDecimal taxable, BigDecimal tax, BigDecimal total) {
    }

    public static final class PersistedSaleResponseException extends RuntimeException {
        public PersistedSaleResponseException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static final class LocalSaleValidationException extends IllegalArgumentException {
        public LocalSaleValidationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
