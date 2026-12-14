package com.smartstock.purchases;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.PurchaseStatus;
import com.smartstock.entities.SupplierProductQuote;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.SupplierProductQuoteRepository;
import com.smartstock.repositories.SupplierRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SupplierQuoteService {
    private static final int RELIABILITY_MINIMUM_ORDERS = 5;
    private final SupplierProductQuoteRepository quotes;
    private final SupplierRepository suppliers;
    private final ProductRepository products;
    private final ShopRepository shops;
    private final PurchaseRepository purchases;

    public SupplierQuoteService(SupplierProductQuoteRepository quotes, SupplierRepository suppliers,
            ProductRepository products, ShopRepository shops, PurchaseRepository purchases) {
        this.quotes = quotes; this.suppliers = suppliers; this.products = products; this.shops = shops; this.purchases = purchases;
    }

    @Transactional(readOnly = true)
    public List<SupplierQuoteResponse> list(ShopOwnerPrincipal owner, Long productId) {
        List<SupplierProductQuote> rows = productId == null
                ? quotes.findAllByShop_IdOrderByQuoteDateDesc(owner.shopId())
                : quotes.findAllByShop_IdAndProduct_IdOrderByQuoteDateDesc(owner.shopId(), productId);
        return rows.stream().map(row -> response(owner.shopId(), row)).toList();
    }

    @Transactional
    public SupplierQuoteResponse create(ShopOwnerPrincipal owner, SupplierQuoteRequest request) {
        var shop = shops.findByIdAndOwner_Id(owner.shopId(), owner.ownerId())
                .orElseThrow(PurchaseNotFoundException::new);
        var supplier = suppliers.findByShop_IdAndId(owner.shopId(), request.supplierId())
                .orElseThrow(SupplierNotFoundException::new);
        if (!supplier.isActive()) throw new IllegalArgumentException("A quote cannot be added for an inactive supplier.");
        var product = products.findByShop_IdAndId(owner.shopId(), request.productId())
                .orElseThrow(ProductNotFoundException::new);
        if (request.quoteDate().isAfter(LocalDate.now())) throw new IllegalArgumentException("Quote date cannot be in the future.");
        if (request.validUntil() != null && request.validUntil().isBefore(request.quoteDate()))
            throw new IllegalArgumentException("Quote expiry cannot be before its quote date.");
        SupplierProductQuote saved = quotes.save(new SupplierProductQuote(shop, supplier, product,
                request.unitPrice(), request.availableQuantity(), request.leadTimeDays(), request.quoteDate(), request.validUntil()));
        return response(owner.shopId(), saved);
    }

    private SupplierQuoteResponse response(Long shopId, SupplierProductQuote quote) {
        List<PurchaseStatus> outcomes = List.of(PurchaseStatus.RECEIVED, PurchaseStatus.PARTIALLY_RECEIVED, PurchaseStatus.CANCELLED);
        long complete = purchases.countByShop_IdAndSupplier_IdAndStatusIn(shopId, quote.getSupplier().getId(), List.of(PurchaseStatus.RECEIVED));
        long partialOrCancelled = purchases.countByShop_IdAndSupplier_IdAndStatusIn(shopId, quote.getSupplier().getId(),
                List.of(PurchaseStatus.PARTIALLY_RECEIVED, PurchaseStatus.CANCELLED));
        long sample = complete + partialOrCancelled;
        boolean stale = quote.getValidUntil() != null ? quote.getValidUntil().isBefore(LocalDate.now())
                : quote.getQuoteDate().isBefore(LocalDate.now().minusDays(7));
        BigDecimal reliability = sample < RELIABILITY_MINIMUM_ORDERS ? null
                : BigDecimal.valueOf(complete).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(sample), 2, RoundingMode.HALF_UP);
        List<com.smartstock.entities.Purchase> completedPurchases = purchases
                .findAllByShop_IdAndSupplier_IdAndStatusOrderByReceivedAtDesc(
                        shopId, quote.getSupplier().getId(), PurchaseStatus.RECEIVED);
        List<Long> deliverySeconds = completedPurchases.stream()
                .filter(purchase -> purchase.getOrderedAt() != null && purchase.getReceivedAt() != null)
                .map(purchase -> java.time.Duration.between(purchase.getOrderedAt(), purchase.getReceivedAt()).getSeconds())
                .filter(seconds -> seconds >= 0).toList();
        BigDecimal averageDeliveryDays = deliverySeconds.isEmpty() ? null
                : BigDecimal.valueOf(deliverySeconds.stream().mapToLong(Long::longValue).average().orElse(0) / 86400.0)
                        .setScale(2, RoundingMode.HALF_UP);
        return new SupplierQuoteResponse(quote.getId(), quote.getSupplier().getId(), quote.getSupplier().getName(),
                quote.getProduct().getId(), quote.getSupplier().isActive(), quote.getProduct().getName(), quote.getProduct().getUnit(), quote.getUnitPrice(),
                quote.getAvailableQuantity(), quote.getLeadTimeDays(), quote.getQuoteDate(), quote.getValidUntil(), stale,
                reliability, sample >= RELIABILITY_MINIMUM_ORDERS ? Math.toIntExact(sample) : null,
                reliability == null ? null : "Complete purchase receipt rate; separate from the observed completed-delivery duration.",
                averageDeliveryDays, deliverySeconds.isEmpty() ? null : deliverySeconds.size());
    }
}
