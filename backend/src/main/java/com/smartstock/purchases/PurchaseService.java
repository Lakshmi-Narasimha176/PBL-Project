package com.smartstock.purchases;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.PaymentStatus;
import com.smartstock.entities.Product;
import com.smartstock.entities.Purchase;
import com.smartstock.entities.PurchaseItem;
import com.smartstock.entities.PurchaseStatus;
import com.smartstock.entities.Shop;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.entities.Supplier;
import com.smartstock.notifications.NotificationService;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.PurchaseItemRepository;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.StockMovementRepository;
import com.smartstock.repositories.InventoryBatchRepository;
import com.smartstock.entities.InventoryBatch;
import com.smartstock.repositories.SupplierRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PurchaseService {
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999999.9999");

    private final ShopRepository shops;
    private final SupplierRepository suppliers;
    private final ProductRepository products;
    private final PurchaseRepository purchases;
    private final PurchaseItemRepository items;
    private final StockMovementRepository movements;
    private final NotificationService notifications;
    private final InventoryBatchRepository batches;
    private final com.smartstock.repositories.InvoiceDocumentRepository invoiceDocuments;

    public PurchaseService(
            ShopRepository shops,
            SupplierRepository suppliers,
            ProductRepository products,
            PurchaseRepository purchases,
            PurchaseItemRepository items,
            StockMovementRepository movements) {
        this(shops, suppliers, products, purchases, items, movements, null, null);
    }

    public PurchaseService(
            ShopRepository shops,
            SupplierRepository suppliers,
            ProductRepository products,
            PurchaseRepository purchases,
            PurchaseItemRepository items,
            StockMovementRepository movements,
            NotificationService notifications) {
        this(shops, suppliers, products, purchases, items, movements, notifications, null);
    }

    public PurchaseService(
            ShopRepository shops,
            SupplierRepository suppliers,
            ProductRepository products,
            PurchaseRepository purchases,
            PurchaseItemRepository items,
            StockMovementRepository movements,
            NotificationService notifications,
            InventoryBatchRepository batches) {
        this(shops,suppliers,products,purchases,items,movements,notifications,batches,null);
    }

    @Autowired
    public PurchaseService(ShopRepository shops,SupplierRepository suppliers,ProductRepository products,
            PurchaseRepository purchases,PurchaseItemRepository items,StockMovementRepository movements,
            NotificationService notifications,InventoryBatchRepository batches,
            com.smartstock.repositories.InvoiceDocumentRepository invoiceDocuments) {
        this.shops = shops;
        this.suppliers = suppliers;
        this.products = products;
        this.purchases = purchases;
        this.items = items;
        this.movements = movements;
        this.notifications = notifications;
        this.batches = batches;
        this.invoiceDocuments=invoiceDocuments;
    }

    @Transactional
    public PurchaseResponse create(ShopOwnerPrincipal owner, PurchaseRequest request) {
        Shop shop = getOwnerShop(owner);
        Supplier supplier = findSupplier(owner.shopId(), request.supplierId());
        String invoiceFingerprint = invoiceFingerprint(supplier, request.invoiceNumber());
        if (invoiceFingerprint != null && purchases.existsByShop_IdAndInvoiceFingerprint(owner.shopId(), invoiceFingerprint)) {
            throw new DuplicateInvoiceException();
        }
        Map<Long, Product> lockedProducts = lockProducts(owner.shopId(), request.items());
        PurchaseTotals totals = calculateTotals(request);
        Purchase purchase = new Purchase(
                shop,
                supplier,
                request.purchasedAt(),
                normalize(request.invoiceNumber()),
                request.invoiceDate(),
                request.paymentStatus(),
                normalize(request.paymentMethod()),
                normalize(request.notes()),
                totals.subtotal(),
                totals.discount(),
                totals.tax(),
                request.additionalCharges(),
                totals.total());
        purchase.setInvoiceFingerprint(invoiceFingerprint);
        purchase = purchases.save(purchase);
        saveItems(owner.shopId(), shop, purchase, request.items(), lockedProducts);
        if (notifications != null) notifications.purchaseCreated(
                shop, purchase.getId(), supplier == null ? null : supplier.getName());
        return details(owner.shopId(), purchase);
    }

    /** Processes a trusted/high-confidence OCR result as one database transaction. */
    @Transactional
    public PurchaseResponse processInvoice(ShopOwnerPrincipal owner, InvoiceProcessRequest request) {
        Shop shop = getOwnerShop(owner);
        Supplier supplier = findSupplier(owner.shopId(), request.supplierId());
        String fingerprint = invoiceFingerprint(supplier, request.invoiceNumber());
        if (fingerprint != null && purchases.existsByShop_IdAndInvoiceFingerprint(owner.shopId(), fingerprint)) {
            throw new DuplicateInvoiceException();
        }
        List<PurchaseRequest.Item> purchaseItems = new ArrayList<>();
        for (InvoiceProcessRequest.Item input : request.items()) {
            Long productId = input.productId();
            if (productId == null) {
                if (input.productName() == null || input.productName().isBlank()
                        || input.unit() == null || input.unit().isBlank()) {
                    throw new InvalidPurchaseException("Every new OCR product requires a name and unit.");
                }
                String sku = normalize(input.sku());
                if (sku != null && products.existsByShop_IdAndSkuIgnoreCase(owner.shopId(), sku)) {
                    throw new InvalidPurchaseException("The OCR product SKU already exists; match the existing product instead.");
                }
                Product product = products.save(new Product(shop, input.productName().trim(), sku,
                        normalize(input.category()), input.unit().trim(), input.unitCost(), null, BigDecimal.ZERO));
                productId = product.getId();
            }
            purchaseItems.add(new PurchaseRequest.Item(productId, input.quantity(), input.unitCost(),
                    input.discountAmount(), input.taxRate(), input.suggestedBatchNumber(), input.suggestedExpiryDate()));
        }
        PurchaseRequest purchaseRequest = new PurchaseRequest(request.supplierId(), request.purchasedAt(),
                request.invoiceNumber(), request.invoiceDate(), request.paymentStatus(), request.paymentMethod(),
                request.notes(), request.additionalCharges(), purchaseItems);
        PurchaseResponse draft = create(owner, purchaseRequest);
        PurchaseResponse ordered = markOrdered(owner, draft.id());
        List<ReceivePurchaseRequest.Item> receipt = ordered.items().stream()
                .map(item -> new ReceivePurchaseRequest.Item(item.id(), item.quantity(),
                        item.suggestedBatchNumber(), item.suggestedExpiryDate()))
                .toList();
        return receive(owner, ordered.id(), new ReceivePurchaseRequest(receipt));
    }

    @Transactional
    public PurchaseResponse updateDraft(ShopOwnerPrincipal owner, Long purchaseId, PurchaseRequest request) {
        Purchase purchase = lockPurchase(owner.shopId(), purchaseId);
        ensureDraft(purchase);
        Supplier supplier = findSupplier(owner.shopId(), request.supplierId());
        String invoiceFingerprint = invoiceFingerprint(supplier, request.invoiceNumber());
        if (invoiceFingerprint != null && !invoiceFingerprint.equals(purchase.getInvoiceFingerprint())
                && purchases.existsByShop_IdAndInvoiceFingerprint(owner.shopId(), invoiceFingerprint)) {
            throw new DuplicateInvoiceException();
        }
        Map<Long, Product> lockedProducts = lockProducts(owner.shopId(), request.items());
        PurchaseTotals totals = calculateTotals(request);

        purchase.updateDraft(
                supplier,
                request.purchasedAt(),
                normalize(request.invoiceNumber()),
                request.invoiceDate(),
                request.paymentStatus(),
                normalize(request.paymentMethod()),
                normalize(request.notes()),
                totals.subtotal(),
                totals.discount(),
                totals.tax(),
                request.additionalCharges(),
                totals.total());
        purchase.setInvoiceFingerprint(invoiceFingerprint);
        purchases.save(purchase);
        items.deleteAllByShop_IdAndPurchase_Id(owner.shopId(), purchaseId);
        saveItems(owner.shopId(), purchase.getShop(), purchase, request.items(), lockedProducts);
        return details(owner.shopId(), purchase);
    }

    @Transactional
    public PurchaseResponse markOrdered(ShopOwnerPrincipal owner, Long purchaseId) {
        Purchase purchase = lockPurchase(owner.shopId(), purchaseId);
        try {
            purchase.markOrdered();
        } catch (IllegalStateException exception) {
            throw new InvalidPurchaseException(exception.getMessage());
        }
        purchases.save(purchase);
        if (notifications != null) {
            notifications.purchaseStatusChanged(purchase.getShop(), purchaseId, "ordered", "was marked as ordered.");
        }
        return details(owner.shopId(), purchase);
    }

    @Transactional
    public PurchaseResponse receive(ShopOwnerPrincipal owner, Long purchaseId, ReceivePurchaseRequest request) {
        Purchase purchase = lockPurchase(owner.shopId(), purchaseId);
        PurchaseStatus previousStatus = purchase.getStatus();
        if (purchase.getStatus() == PurchaseStatus.CANCELLED) {
            throw new InvalidPurchaseException("This purchase cannot receive additional stock.");
        }
        if (purchase.getStatus() == PurchaseStatus.DRAFT) {
            throw new InvalidPurchaseException("Mark this purchase as ordered before receiving stock.");
        }
        List<PurchaseItem> purchaseItems = items.findAllByShop_IdAndPurchase_IdOrderByLineNumberAsc(
                owner.shopId(), purchaseId);
        Map<Long, PurchaseItem> byId = new HashMap<>();
        purchaseItems.forEach(item -> byId.put(item.getId(), item));
        Map<Long, ReceivePurchaseRequest.Item> receiptByItem = new HashMap<>();
        Map<Long, Product> lockedProducts = new TreeMap<>();

        for (ReceivePurchaseRequest.Item receipt : request.items()) {
            if (receiptByItem.putIfAbsent(receipt.purchaseItemId(), receipt) != null) {
                throw new InvalidPurchaseException("A purchase item can appear only once per receipt.");
            }
            PurchaseItem item = byId.get(receipt.purchaseItemId());
            if (item == null) {
                throw new InvalidPurchaseException("The receipt contains an item outside this purchase.");
            }
            BigDecimal current = item.getReceivedQuantity();
            if (receipt.receivedQuantity().compareTo(current) < 0
                    || receipt.receivedQuantity().compareTo(item.getQuantity()) > 0) {
                throw new InvalidPurchaseException(
                        "Received quantity must be between the already received quantity and the ordered quantity.");
            }
            lockedProducts.put(item.getProduct().getId(),
                    products.lockByShopIdAndProductId(owner.shopId(), item.getProduct().getId())
                            .orElseThrow(ProductNotFoundException::new));
        }

        boolean anyReceived = false;
        boolean allReceived = true;
        boolean stockReceived = false;
        for (PurchaseItem item : purchaseItems) {
            ReceivePurchaseRequest.Item requestItem = receiptByItem.get(item.getId());
            BigDecimal targetReceived = requestItem == null ? item.getReceivedQuantity() : requestItem.receivedQuantity();
            BigDecimal delta = targetReceived.subtract(item.getReceivedQuantity());
            if (delta.signum() > 0) {
                stockReceived = true;
                item.receive(delta);
                Product product = lockedProducts.get(item.getProduct().getId());
                movements.save(new StockMovement(
                        purchase.getShop(),
                        product,
                        StockMovementType.PURCHASE,
                        delta,
                        item.getUnit(),
                        item,
                        null,
                        "Purchase #" + purchaseId + " receipt"));
                if (requestItem != null && batches != null) {
                    InventoryBatch existing = batches.findByShop_IdAndPurchaseItemId(owner.shopId(), item.getId()).orElse(null);
                    String lot = requestItem.batchNumber() == null || requestItem.batchNumber().isBlank()
                            ? null : requestItem.batchNumber().trim();
                    if (existing != null && (lot != null && !lot.equals(existing.getBatchNumber())
                            || requestItem.expiryDate() != null && !requestItem.expiryDate().equals(existing.getExpiryDate()))) {
                        throw new InvalidPurchaseException("A partial receipt must use the original lot and expiry.");
                    }
                    if (existing != null || lot != null || requestItem.expiryDate() != null) {
                        InventoryBatch batch = existing != null ? existing : new InventoryBatch(purchase.getShop(), product,
                                item.getId(), lot, requestItem.expiryDate(), BigDecimal.ZERO, receivedUnitCost(item));
                        batch.addQuantity(delta);
                        batches.save(batch);
                    }
                }
                if (notifications != null) notifications.stockChanged(product,
                        movements.sumQuantityByShopAndProduct(owner.shopId(), product.getId()));
                product.updatePurchasePrice(item.getUnitCost());
                products.save(product);
            }
            anyReceived |= targetReceived.signum() > 0;
            allReceived &= targetReceived.compareTo(item.getQuantity()) == 0;
        }
        if (allReceived && purchase.getStatus() != PurchaseStatus.RECEIVED) {
            purchase.markReceived(PurchaseStatus.RECEIVED);
        } else if (anyReceived && purchase.getStatus() != PurchaseStatus.RECEIVED) {
            purchase.markReceived(PurchaseStatus.PARTIALLY_RECEIVED);
        }
        purchases.save(purchase);
        if (notifications != null && (previousStatus != purchase.getStatus() || stockReceived)) {
            notifications.purchaseStatusChanged(purchase.getShop(), purchaseId,
                    purchase.getStatus().name().toLowerCase(java.util.Locale.ROOT),
                    stockReceived ? "stock receipt was recorded; status is " + purchase.getStatus() + "."
                            : "status changed from " + previousStatus + " to " + purchase.getStatus() + ".");
        }
        return details(owner.shopId(), purchase);
    }

    @Transactional
    public PurchaseResponse cancel(ShopOwnerPrincipal owner, Long purchaseId) {
        Purchase purchase = lockPurchase(owner.shopId(), purchaseId);
        try {
            purchase.cancel();
        } catch (IllegalStateException exception) {
            throw new InvalidPurchaseException(exception.getMessage());
        }
        purchases.save(purchase);
        if (notifications != null) notifications.purchaseStatusChanged(
                purchase.getShop(), purchaseId, "cancelled", "was cancelled.");
        return details(owner.shopId(), purchase);
    }

    @Transactional
    public PurchaseResponse updatePayment(
            ShopOwnerPrincipal owner, Long purchaseId, UpdatePurchasePaymentRequest request) {
        Purchase purchase = lockPurchase(owner.shopId(), purchaseId);
        try {
            purchase.updatePayment(request.paymentStatus(), normalize(request.paymentMethod()));
        } catch (IllegalStateException exception) {
            throw new InvalidPurchaseException(exception.getMessage());
        }
        purchases.save(purchase);
        if (notifications != null) notifications.purchaseStatusChanged(
                purchase.getShop(), purchaseId, "payment updated", "payment status was updated to "
                        + request.paymentStatus() + ".");
        return details(owner.shopId(), purchase);
    }

    @Transactional(readOnly = true)
    public PurchaseResponse get(ShopOwnerPrincipal owner, Long purchaseId) {
        return details(owner.shopId(), findPurchase(owner.shopId(), purchaseId));
    }

    @Transactional(readOnly = true)
    public Page<PurchaseResponse> listSupplierHistory(ShopOwnerPrincipal owner, Long supplierId, Pageable pageable) {
        suppliers.findByShop_IdAndId(owner.shopId(), supplierId).orElseThrow(SupplierNotFoundException::new);
        return purchases.findAllByShop_IdAndSupplier_IdOrderByPurchasedAtDesc(owner.shopId(), supplierId, pageable)
                .map(purchase -> details(owner.shopId(), purchase));
    }

    @Transactional(readOnly = true)
    public Page<PurchaseSummaryResponse> list(
            ShopOwnerPrincipal owner,
            String search,
            PurchaseStatus status,
            PaymentStatus paymentStatus,
            Instant from,
            Instant to,
            String sort,
            Pageable pageable) {
        String query = search == null || search.isBlank() ? null : search.trim();
        Page<Purchase> page = purchases.search(
                owner.shopId(),
                query,
                status == null ? null : status.name(),
                paymentStatus == null ? null : paymentStatus.name(),
                from,
                to,
                sort,
                pageable);
        List<Long> ids = page.getContent().stream().map(Purchase::getId).toList();
        Map<Long, Object[]> counts = new HashMap<>();
        if (!ids.isEmpty()) {
            items.countAndQuantityByPurchaseIds(owner.shopId(), ids)
                    .forEach(row -> counts.put(((Number) row[0]).longValue(), row));
        }
        return page.map(purchase -> {
            Object[] row = counts.get(purchase.getId());
            Supplier supplier = purchase.getSupplier();
            return new PurchaseSummaryResponse(
                    purchase.getId(),
                    supplier == null ? null : supplier.getName(),
                    purchase.getInvoiceNumber(),
                    purchase.getPurchasedAt(),
                    row == null ? 0 : ((Number) row[1]).longValue(),
                    row == null ? BigDecimal.ZERO : (BigDecimal) row[2],
                    purchase.getTotalAmount(),
                    purchase.getPaymentStatus(),
                    purchase.getStatus());
        });
    }

    private PurchaseResponse details(Long shopId, Purchase purchase) {
        List<PurchaseItem> purchaseItems = items.findAllByShop_IdAndPurchase_IdOrderByLineNumberAsc(
                shopId, purchase.getId());
        Map<Long, List<PurchaseResponse.StockReference>> refs = new HashMap<>();
        movements.findAllByShop_IdAndPurchaseItem_Purchase_IdOrderByCreatedAtDesc(shopId, purchase.getId())
                .forEach(movement -> refs.computeIfAbsent(movement.getPurchaseItem().getId(), ignored -> new ArrayList<>())
                        .add(new PurchaseResponse.StockReference(
                                movement.getId(), movement.getQuantityDelta(), movement.getCreatedAt())));
        Supplier supplier = purchase.getSupplier();
        List<PurchaseResponse.Item> responseItems = purchaseItems.stream()
                .map(item -> new PurchaseResponse.Item(
                        item.getId(),
                        item.getProduct().getId(),
                        item.getProduct().getName(),
                        item.getProduct().getSku(),
                        item.getLineNumber(),
                        item.getQuantity(),
                        item.getReceivedQuantity(),
                        item.getRemainingQuantity(),
                        item.getUnit(),
                        item.getUnitCost(),
                        item.getDiscountAmount(),
                        item.getTaxRate(),
                        item.getTaxAmount(),
                        item.getLineTotal(),
                        refs.getOrDefault(item.getId(), List.of()), item.getSuggestedBatchNumber(), item.getSuggestedExpiryDate()))
                .toList();
        return new PurchaseResponse(
                purchase.getId(),
                supplier == null ? null : supplier.getId(),
                supplier == null ? null : supplier.getName(),
                purchase.getPurchasedAt(),
                purchase.getInvoiceNumber(),
                purchase.getInvoiceDate(),
                purchase.getPaymentStatus(),
                purchase.getPaymentMethod(),
                purchase.getNotes(),
                purchase.getStatus(),
                purchase.getSubtotal(),
                purchase.getDiscountAmount(),
                purchase.getTaxAmount(),
                purchase.getAdditionalCharges(),
                purchase.getTotalAmount(),
                responseItems,
                purchase.getCreatedAt(),
                purchase.getUpdatedAt(),
                invoiceDocuments != null && invoiceDocuments.existsByShop_IdAndPurchase_Id(shopId,purchase.getId()));
    }

    private void saveItems(
            Long shopId, Shop shop, Purchase purchase, List<PurchaseRequest.Item> inputs, Map<Long, Product> locked) {
        int lineNumber = 1;
        for (PurchaseRequest.Item input : inputs) {
            Product product = locked.get(input.productId());
            BigDecimal base = round(input.quantity().multiply(input.unitCost()));
            if (input.discountAmount().compareTo(base) > 0) {
                throw new InvalidPurchaseException("A line discount cannot exceed its pre-tax amount.");
            }
            BigDecimal tax = round(base.subtract(input.discountAmount())
                    .multiply(input.taxRate()).divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP));
            BigDecimal lineTotal = round(base.subtract(input.discountAmount()).add(tax));
            PurchaseItem saved = new PurchaseItem(
                    shop,
                    purchase,
                    product,
                    lineNumber++,
                    input.quantity(),
                    product.getUnit(),
                    input.unitCost(),
                    input.discountAmount(),
                    input.taxRate(),
                    tax,
                    lineTotal);
            saved.setLotSuggestion(input.suggestedBatchNumber(), input.suggestedExpiryDate());
            items.save(saved);
        }
    }

    private static PurchaseTotals calculateTotals(PurchaseRequest request) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        Set<Long> ids = new HashSet<>();
        for (PurchaseRequest.Item item : request.items()) {
            if (!ids.add(item.productId())) {
                throw new InvalidPurchaseException("Add each product once and update its quantity instead.");
            }
            BigDecimal base = round(item.quantity().multiply(item.unitCost()));
            if (item.discountAmount().compareTo(base) > 0) {
                throw new InvalidPurchaseException("A line discount cannot exceed its pre-tax amount.");
            }
            BigDecimal lineTax = round(base.subtract(item.discountAmount())
                    .multiply(item.taxRate()).divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP));
            subtotal = subtotal.add(base);
            discount = discount.add(item.discountAmount());
            tax = tax.add(lineTax);
        }
        BigDecimal total = round(subtotal.subtract(discount).add(tax).add(request.additionalCharges()));
        if (subtotal.compareTo(MAX_AMOUNT) > 0 || discount.compareTo(MAX_AMOUNT) > 0
                || tax.compareTo(MAX_AMOUNT) > 0 || total.compareTo(MAX_AMOUNT) > 0) {
            throw new InvalidPurchaseException("Purchase amounts exceed the supported decimal precision.");
        }
        return new PurchaseTotals(round(subtotal), round(discount), round(tax), total);
    }

    private Map<Long, Product> lockProducts(Long shopId, List<PurchaseRequest.Item> inputs) {
        Map<Long, Product> locked = new TreeMap<>();
        inputs.stream().map(PurchaseRequest.Item::productId).distinct().sorted().forEach(id -> {
            Product product = products.lockByShopIdAndProductId(shopId, id)
                    .orElseThrow(ProductNotFoundException::new);
            if (!product.isActive()) {
                throw new ProductNotFoundException();
            }
            locked.put(id, product);
        });
        return locked;
    }

    private Supplier findSupplier(Long shopId, Long supplierId) {
        if (supplierId == null) {
            return null;
        }
        Supplier supplier = suppliers.findByShop_IdAndId(shopId, supplierId)
                .orElseThrow(() -> new InvalidPurchaseException("The selected supplier was not found in this shop."));
        if (!supplier.isActive()) {
            throw new InvalidPurchaseException("The selected supplier is inactive.");
        }
        return supplier;
    }

    private Shop getOwnerShop(ShopOwnerPrincipal owner) {
        return shops.findByIdAndOwner_Id(owner.shopId(), owner.ownerId())
                .orElseThrow(PurchaseNotFoundException::new);
    }

    private Purchase findPurchase(Long shopId, Long purchaseId) {
        return purchases.findByShop_IdAndId(shopId, purchaseId).orElseThrow(PurchaseNotFoundException::new);
    }

    private Purchase lockPurchase(Long shopId, Long purchaseId) {
        return purchases.lockByShopIdAndPurchaseId(shopId, purchaseId)
                .orElseThrow(PurchaseNotFoundException::new);
    }

    private static void ensureDraft(Purchase purchase) {
        if (purchase.getStatus() != PurchaseStatus.DRAFT) {
            throw new InvalidPurchaseException("Only a draft purchase can be edited.");
        }
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String invoiceFingerprint(Supplier supplier, String invoiceNumber) {
        String normalized=normalize(invoiceNumber);
        if(normalized==null) return null;
        String identity=(supplier==null?"no-supplier":supplier.getId().toString())+"|"+normalized.toLowerCase(java.util.Locale.ROOT);
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException impossible) { throw new IllegalStateException("SHA-256 is unavailable.",impossible); }
    }

    private static BigDecimal round(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal receivedUnitCost(PurchaseItem item) {
        BigDecimal net = item.getUnitCost().multiply(item.getQuantity()).subtract(item.getDiscountAmount());
        return net.divide(item.getQuantity(), 4, RoundingMode.HALF_UP);
    }

    private record PurchaseTotals(BigDecimal subtotal, BigDecimal discount, BigDecimal tax, BigDecimal total) {
    }
}
