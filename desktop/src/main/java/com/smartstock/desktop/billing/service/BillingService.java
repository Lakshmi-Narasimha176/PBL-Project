package com.smartstock.desktop.billing.service;

import com.smartstock.desktop.billing.model.CartItem;
import com.smartstock.desktop.billing.model.BillingTotals;
import com.smartstock.desktop.billing.model.Invoice;
import com.smartstock.desktop.billing.model.InvoiceItem;
import com.smartstock.desktop.billing.model.PaymentMethod;
import com.smartstock.desktop.billing.model.Product;
import com.smartstock.desktop.billing.model.SaleAmounts;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

public final class BillingService {
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");
    private final Map<Long, CartItem> items = new LinkedHashMap<>();

    public void addProduct(Product product) {
        Objects.requireNonNull(product, "Product is required.");
        CartItem current = items.get(product.id());
        BigDecimal nextQuantity = current == null
                ? BigDecimal.ONE
                : current.quantity().add(BigDecimal.ONE);
        setQuantity(product, nextQuantity);
    }

    public void setQuantity(Product product, BigDecimal quantity) {
        Objects.requireNonNull(product, "Product is required.");
        Objects.requireNonNull(quantity, "Quantity is required.");
        if (product.sellingPrice().signum() <= 0) {
            throw new IllegalArgumentException("Confirm a selling price greater than zero before billing this product.");
        }
        requireSaleDecimal(product.sellingPrice(), "Selling price");
        requireSaleDecimal(quantity, "Quantity");
        if (quantity.signum() <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero.");
        }
        if (quantity.stripTrailingZeros().scale() > 4) {
            throw new IllegalArgumentException("Quantity supports at most four decimal places.");
        }
        if (quantity.compareTo(product.availableStock()) > 0) {
            throw new IllegalArgumentException(
                    "Only " + product.availableStock().stripTrailingZeros().toPlainString()
                            + " " + product.unit() + " available for " + product.name() + ".");
        }
        items.put(product.id(), new CartItem(product, quantity));
    }

    public void removeProduct(long productId) {
        items.remove(productId);
    }

    public void clearCart() {
        items.clear();
    }

    public List<CartItem> cartItems() {
        return List.copyOf(items.values());
    }

    /** Calculates the values using the backend SalesService's four-decimal rules. */
    public SaleAmounts saleAmounts(BigDecimal billDiscountRatePercent, BigDecimal taxRatePercent) {
        if (items.isEmpty()) throw new IllegalStateException("Add at least one product before calculating a bill.");
        validatePercentage(billDiscountRatePercent, "Bill discount");
        validatePercentage(taxRatePercent, "Tax rate");
        BigDecimal subtotal = items.values().stream()
                .map(item -> roundFour(item.product().sellingPrice().multiply(item.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal discount = subtotal.multiply(billDiscountRatePercent)
                .divide(ONE_HUNDRED, 4, RoundingMode.HALF_UP);
        BigDecimal taxable = subtotal.subtract(discount);
        BigDecimal tax = taxable.multiply(taxRatePercent)
                .divide(ONE_HUNDRED, 4, RoundingMode.HALF_UP);
        BigDecimal total = roundFour(taxable.add(tax));
        return new SaleAmounts(subtotal, discount, taxable, tax, total);
    }

    private static void validatePercentage(BigDecimal value, String label) {
        Objects.requireNonNull(value, label + " is required.");
        if (value.signum() < 0 || value.compareTo(ONE_HUNDRED) > 0 || value.stripTrailingZeros().scale() > 4) {
            throw new IllegalArgumentException(label + " must be between 0 and 100 with at most four decimals.");
        }
    }

    private static BigDecimal roundFour(BigDecimal amount) {
        return amount.setScale(4, RoundingMode.HALF_UP);
    }

    public Invoice createInvoice(
            String invoiceNumber,
            LocalDateTime createdAt,
            BigDecimal billDiscountRatePercent,
            PaymentMethod paymentMethod,
            BigDecimal amountReceived) {
        Objects.requireNonNull(paymentMethod, "Payment method is required.");
        Objects.requireNonNull(amountReceived, "Amount received is required.");
        if (amountReceived.signum() < 0) {
            throw new IllegalArgumentException("Amount received cannot be negative.");
        }

        BillingTotals totals = summarize(billDiscountRatePercent);
        validatePaymentAmount(amountReceived, totals.grandTotal());

        return new Invoice(
                invoiceNumber,
                createdAt,
                totals.items(),
                totals.subtotal(),
                totals.discount(),
                totals.taxableAmount(),
                totals.tax(),
                totals.grandTotal(),
                paymentMethod,
                money(amountReceived),
                money(amountReceived.subtract(totals.grandTotal())));
    }

    public static void validatePaymentAmount(BigDecimal amountReceived, BigDecimal amountDue) {
        Objects.requireNonNull(amountReceived, "Amount received is required.");
        Objects.requireNonNull(amountDue, "Amount due is required.");
        if (amountReceived.signum() < 0) throw new IllegalArgumentException("Amount received cannot be negative.");
        if (amountReceived.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Amount received supports at most two decimal places.");
        }
        if (amountReceived.compareTo(amountDue) < 0) {
            throw new IllegalArgumentException("Amount received must cover the amount due.");
        }
    }

    public BillingTotals summarize(BigDecimal billDiscountRatePercent) {
        return summarize(billDiscountRatePercent, null);
    }

    public BillingTotals summarize(BigDecimal billDiscountRatePercent, BigDecimal explicitTaxRatePercent) {
        if (items.isEmpty()) {
            throw new IllegalStateException("Add at least one product before calculating a bill.");
        }
        Objects.requireNonNull(billDiscountRatePercent, "Bill discount is required.");
        if (explicitTaxRatePercent != null && (explicitTaxRatePercent.signum() < 0
                || explicitTaxRatePercent.compareTo(ONE_HUNDRED) > 0)) {
            throw new IllegalArgumentException("Tax rate must be between 0 and 100%.");
        }
        if (explicitTaxRatePercent != null && explicitTaxRatePercent.stripTrailingZeros().scale() > 4) {
            throw new IllegalArgumentException("Tax rate supports at most four decimal places.");
        }
        if (billDiscountRatePercent.signum() < 0
                || billDiscountRatePercent.compareTo(ONE_HUNDRED) > 0) {
            throw new IllegalArgumentException("Bill discount must be between 0% and 100%.");
        }
        if (billDiscountRatePercent.stripTrailingZeros().scale() > 4) {
            throw new IllegalArgumentException("Bill discount supports at most four decimal places.");
        }
        List<CartItem> cartItems = cartItems();
        List<BigDecimal> lineSubtotals = cartItems.stream()
                .map(item -> money(item.product().sellingPrice().multiply(item.quantity())))
                .toList();
        List<BigDecimal> productDiscounts = new ArrayList<>();
        BigDecimal subtotal = ZERO_MONEY;
        BigDecimal afterProductDiscount = ZERO_MONEY;
        for (int index = 0; index < cartItems.size(); index++) {
            CartItem cartItem = cartItems.get(index);
            BigDecimal lineSubtotal = lineSubtotals.get(index);
            BigDecimal productDiscount = percent(lineSubtotal, cartItem.product().discountRatePercent());
            productDiscounts.add(productDiscount);
            subtotal = subtotal.add(lineSubtotal);
            afterProductDiscount = afterProductDiscount.add(lineSubtotal.subtract(productDiscount));
        }
        subtotal = money(subtotal);
        BigDecimal billDiscount = percent(afterProductDiscount, billDiscountRatePercent);
        List<InvoiceItem> invoiceItems = new ArrayList<>();
        BigDecimal allocatedBillDiscount = ZERO_MONEY;
        BigDecimal totalDiscount = ZERO_MONEY;
        BigDecimal taxableAmount = ZERO_MONEY;
        BigDecimal tax = ZERO_MONEY;
        Map<BigDecimal, BigDecimal> taxByRate = new TreeMap<>();

        for (int index = 0; index < cartItems.size(); index++) {
            CartItem cartItem = cartItems.get(index);
            Product product = cartItem.product();
            BigDecimal lineSubtotal = lineSubtotals.get(index);
            BigDecimal productDiscount = productDiscounts.get(index);
            BigDecimal lineAfterProductDiscount = lineSubtotal.subtract(productDiscount);
            BigDecimal lineBillDiscount;
            if (index == cartItems.size() - 1) {
                lineBillDiscount = billDiscount.subtract(allocatedBillDiscount);
            } else if (afterProductDiscount.signum() == 0) {
                lineBillDiscount = ZERO_MONEY;
            } else {
                lineBillDiscount = money(billDiscount.multiply(lineAfterProductDiscount)
                        .divide(afterProductDiscount, 8, RoundingMode.HALF_UP));
            }
            allocatedBillDiscount = allocatedBillDiscount.add(lineBillDiscount);

            BigDecimal lineTaxable = lineAfterProductDiscount.subtract(lineBillDiscount);
            BigDecimal taxRate = explicitTaxRatePercent == null ? product.taxRatePercent() : explicitTaxRatePercent;
            BigDecimal lineTax = percent(lineTaxable, taxRate);
            BigDecimal lineTotal = lineTaxable.add(lineTax);
            invoiceItems.add(new InvoiceItem(
                    product,
                    cartItem.quantity(),
                    product.sellingPrice(),
                    lineSubtotal,
                    productDiscount,
                    lineBillDiscount,
                    lineTaxable,
                    taxRate,
                    lineTax,
                    lineTotal));
            totalDiscount = totalDiscount.add(productDiscount).add(lineBillDiscount);
            taxableAmount = taxableAmount.add(lineTaxable);
            tax = tax.add(lineTax);
            taxByRate.merge(explicitTaxRatePercent == null ? product.taxRatePercent() : explicitTaxRatePercent, lineTax, BigDecimal::add);
        }

        totalDiscount = money(totalDiscount);
        taxableAmount = money(taxableAmount);
        tax = money(tax);
        BigDecimal grandTotal = taxableAmount.add(tax);
        taxByRate.replaceAll((rate, amount) -> money(amount));
        return new BillingTotals(
                invoiceItems, subtotal, totalDiscount, taxableAmount, tax, grandTotal, taxByRate);
    }

    /** Computes the flat discount and tax shape accepted by the persisted sales API. */
    public BillingTotals summarizeSale(BigDecimal discountRatePercent, BigDecimal taxRatePercent) {
        Objects.requireNonNull(discountRatePercent, "Discount is required.");
        Objects.requireNonNull(taxRatePercent, "Tax rate is required.");
        if (discountRatePercent.signum() < 0 || discountRatePercent.compareTo(ONE_HUNDRED) > 0) {
            throw new IllegalArgumentException("Bill discount must be between 0% and 100%.");
        }
        if (taxRatePercent.signum() < 0 || taxRatePercent.compareTo(ONE_HUNDRED) > 0) {
            throw new IllegalArgumentException("Tax rate must be between 0% and 100%.");
        }
        requireSaleDecimal(taxRatePercent, "Tax rate");
        if (items.isEmpty()) throw new IllegalStateException("Add at least one product before calculating a bill.");
        List<CartItem> cart = cartItems();
        List<InvoiceItem> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartItem item : cart) {
            BigDecimal line = item.product().sellingPrice().multiply(item.quantity()).setScale(4, RoundingMode.HALF_UP);
            subtotal = subtotal.add(line);
            lines.add(new InvoiceItem(item.product(), item.quantity(), item.product().sellingPrice(), line,
                    BigDecimal.ZERO, BigDecimal.ZERO, line, taxRatePercent, BigDecimal.ZERO, line));
        }
        subtotal = subtotal.setScale(4, RoundingMode.HALF_UP);
        BigDecimal discount = subtotal.multiply(discountRatePercent).divide(ONE_HUNDRED, 4, RoundingMode.HALF_UP);
        BigDecimal taxable = subtotal.subtract(discount);
        BigDecimal tax = taxable.multiply(taxRatePercent).divide(ONE_HUNDRED, 4, RoundingMode.HALF_UP);
        BigDecimal total = taxable.add(tax).setScale(4, RoundingMode.HALF_UP);
        return new BillingTotals(lines, subtotal, discount, taxable, tax, total,
                Map.of(taxRatePercent, tax));
    }

    private static BigDecimal percent(BigDecimal amount, BigDecimal rate) {
        return money(amount.multiply(rate).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP));
    }

    private static void requireSaleDecimal(BigDecimal value, String label) {
        if (value.scale() > 4 || value.precision() - value.scale() > 15) {
            throw new IllegalArgumentException(label + " exceeds the precision supported by sales.");
        }
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
