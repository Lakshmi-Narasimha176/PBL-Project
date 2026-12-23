package com.smartstock.sales;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.InventoryBatch;
import com.smartstock.entities.Product;
import com.smartstock.entities.QuarantinedInventory;
import com.smartstock.entities.RefundTransaction;
import com.smartstock.entities.Sale;
import com.smartstock.entities.SaleItem;
import com.smartstock.entities.SaleItemCostAllocation;
import com.smartstock.entities.SaleReturn;
import com.smartstock.entities.SaleReturnBatchAllocation;
import com.smartstock.entities.SaleReturnItem;
import com.smartstock.entities.Shop;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.notifications.NotificationService;
import com.smartstock.repositories.InventoryBatchRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.QuarantinedInventoryRepository;
import com.smartstock.repositories.RefundTransactionRepository;
import com.smartstock.repositories.SaleItemCostAllocationRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.SaleRepository;
import com.smartstock.repositories.SaleReturnBatchAllocationRepository;
import com.smartstock.repositories.SaleReturnItemRepository;
import com.smartstock.repositories.SaleReturnRepository;
import com.smartstock.repositories.StockMovementRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles customer sales returns, refunds, proportional discount/tax reconciliation,
 * batch-level allocation/restocking/quarantine, batch-level COGS reversal, and audit logs.
 */
@Service
public class ReturnService {
    private static final BigDecimal ZERO_4 = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    private static final ConcurrentMap<String, ReentrantLock> IDEMPOTENCY_LOCKS = new ConcurrentHashMap<>();

    private final SaleRepository sales;
    private final SaleItemRepository saleItems;
    private final SaleItemCostAllocationRepository saleCostAllocations;
    private final SaleReturnRepository saleReturns;
    private final SaleReturnItemRepository saleReturnItems;
    private final SaleReturnBatchAllocationRepository returnBatchAllocations;
    private final QuarantinedInventoryRepository quarantinedInventory;
    private final RefundTransactionRepository refundTransactions;
    private final ProductRepository products;
    private final InventoryBatchRepository batches;
    private final StockMovementRepository movements;
    private final NotificationService notifications;
    private final EntityManager entityManager;

    public ReturnService(
            SaleRepository sales,
            SaleItemRepository saleItems,
            SaleItemCostAllocationRepository saleCostAllocations,
            SaleReturnRepository saleReturns,
            SaleReturnItemRepository saleReturnItems,
            SaleReturnBatchAllocationRepository returnBatchAllocations,
            QuarantinedInventoryRepository quarantinedInventory,
            RefundTransactionRepository refundTransactions,
            ProductRepository products,
            InventoryBatchRepository batches,
            StockMovementRepository movements,
            NotificationService notifications) {
        this(sales, saleItems, saleCostAllocations, saleReturns, saleReturnItems, returnBatchAllocations,
                quarantinedInventory, refundTransactions, products, batches, movements, notifications, null);
    }

    @Autowired
    public ReturnService(
            SaleRepository sales,
            SaleItemRepository saleItems,
            SaleItemCostAllocationRepository saleCostAllocations,
            SaleReturnRepository saleReturns,
            SaleReturnItemRepository saleReturnItems,
            SaleReturnBatchAllocationRepository returnBatchAllocations,
            QuarantinedInventoryRepository quarantinedInventory,
            RefundTransactionRepository refundTransactions,
            ProductRepository products,
            InventoryBatchRepository batches,
            StockMovementRepository movements,
            @Autowired(required = false) NotificationService notifications,
            EntityManager entityManager) {
        this.sales = sales;
        this.saleItems = saleItems;
        this.saleCostAllocations = saleCostAllocations;
        this.saleReturns = saleReturns;
        this.saleReturnItems = saleReturnItems;
        this.returnBatchAllocations = returnBatchAllocations;
        this.quarantinedInventory = quarantinedInventory;
        this.refundTransactions = refundTransactions;
        this.products = products;
        this.batches = batches;
        this.movements = movements;
        this.notifications = notifications;
        this.entityManager = entityManager;
    }

    @Transactional
    public ReturnDtos.SaleReturnResponse createReturn(
            ShopOwnerPrincipal owner,
            Long saleId,
            ReturnDtos.CreateReturnRequest request,
            String headerIdempotencyKey) {
        if (request == null) return createReturnInternal(owner, saleId, null, headerIdempotencyKey);
        String key = resolveIdempotencyKey(headerIdempotencyKey, request.idempotencyKey());
        if (key == null) return createReturnInternal(owner, saleId, request, headerIdempotencyKey);
        String lockKey = owner.shopId() + ":" + key;
        ReentrantLock lock = IDEMPOTENCY_LOCKS.computeIfAbsent(lockKey, ignored -> new ReentrantLock());
        lock.lock();
        try {
            ReturnDtos.SaleReturnResponse response = createReturnInternal(owner, saleId, request, headerIdempotencyKey);
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCompletion(int status) {
                        IDEMPOTENCY_LOCKS.remove(lockKey, lock);
                        lock.unlock();
                    }
                });
            } else {
                IDEMPOTENCY_LOCKS.remove(lockKey, lock);
                lock.unlock();
            }
            return response;
        } catch (RuntimeException | Error failure) {
            IDEMPOTENCY_LOCKS.remove(lockKey, lock);
            lock.unlock();
            throw failure;
        }
    }

    private ReturnDtos.SaleReturnResponse createReturnInternal(
            ShopOwnerPrincipal owner,
            Long saleId,
            ReturnDtos.CreateReturnRequest request,
            String headerIdempotencyKey) {
        if (request == null) {
            throw new InvalidReturnException("A return request payload is required.");
        }
        String effectiveIdempotencyKey = resolveIdempotencyKey(headerIdempotencyKey, request.idempotencyKey());
        String requestFingerprint = computeRequestFingerprint(saleId, request);

        if (effectiveIdempotencyKey != null) {
            Optional<SaleReturn> earlyMatch = saleReturns.findByShop_IdAndIdempotencyKey(owner.shopId(), effectiveIdempotencyKey);
            if (earlyMatch.isPresent()) {
                return verifyAndReplayIdempotent(earlyMatch.get(), owner.shopId(), saleId, requestFingerprint);
            }
        }

        // Acquire exclusive write lock on the Sale row first to serialize concurrent return attempts
        Sale sale = sales.lockByShopIdAndSaleId(owner.shopId(), saleId).orElseThrow(SaleNotFoundException::new);

        if (effectiveIdempotencyKey != null) {
            Optional<SaleReturn> lockedMatch = saleReturns.findByShop_IdAndIdempotencyKey(owner.shopId(), effectiveIdempotencyKey);
            if (lockedMatch.isPresent()) {
                return verifyAndReplayIdempotent(lockedMatch.get(), owner.shopId(), saleId, requestFingerprint);
            }
        }

        List<SaleItem> originalLines = saleItems.findAllByShop_IdAndSale_IdOrderByLineNumberAsc(owner.shopId(), saleId);
        if (originalLines.isEmpty()) {
            throw new InvalidReturnException("Sale has no returnable line items.");
        }

        Map<Long, SaleItem> linesById = new LinkedHashMap<>();
        Map<Long, BigDecimal> committedByLine = new LinkedHashMap<>();
        Map<Long, BigDecimal> priorGrossByLine = new LinkedHashMap<>();
        for (SaleItem line : originalLines) {
            linesById.put(line.getId(), line);
            List<SaleReturnItem> activeReturns = saleReturnItems.findAllByShop_IdAndSaleItem_IdAndSaleReturn_StatusNot(
                    owner.shopId(), line.getId(), SaleReturn.ReturnStatus.REJECTED);
            BigDecimal committed = activeReturns.stream()
                    .map(SaleReturnItem::getQuantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal priorGross = activeReturns.stream()
                    .map(SaleReturnItem::getGrossAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            committedByLine.put(line.getId(), committed);
            priorGrossByLine.put(line.getId(), priorGross);
        }

        List<NormalizedLine> normalizedLines = normalizeRequestedLines(request, originalLines, linesById, committedByLine);

        boolean completingFullSale = true;
        for (SaleItem line : originalLines) {
            BigDecimal requestedQty = normalizedLines.stream()
                    .filter(nl -> nl.saleItem().getId().equals(line.getId()))
                    .map(NormalizedLine::quantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal totalCommittedAfter = committedByLine.get(line.getId()).add(requestedQty);
            if (totalCommittedAfter.compareTo(line.getQuantity()) < 0) {
                completingFullSale = false;
                break;
            }
        }

        SaleReturn.ReturnType returnType = (Boolean.TRUE.equals(request.fullReturn())
                || (completingFullSale && committedByLine.values().stream().allMatch(q -> q.signum() == 0)))
                ? SaleReturn.ReturnType.FULL
                : SaleReturn.ReturnType.PARTIAL;

        List<SaleReturn> priorActiveReturns = saleReturns.findAllByShop_IdAndSale_IdAndStatusNot(
                owner.shopId(), saleId, SaleReturn.ReturnStatus.REJECTED);
        BigDecimal priorDiscount = priorActiveReturns.stream()
                .map(SaleReturn::getDiscountAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal priorTax = priorActiveReturns.stream()
                .map(SaleReturn::getTaxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        CalculatedAmounts amounts = calculateProportionalRefund(
                sale, normalizedLines, committedByLine, priorGrossByLine, priorDiscount, priorTax, completingFullSale);

        Instant now = Instant.now();
        boolean settleNow = request.settleImmediately() == null || request.settleImmediately();
        String paymentMethod = normalizePaymentMethod(request.paymentMethod(), sale.getPaymentMethod());
        String externalRef = trimToNull(request.externalReference());
        String notes = trimToNull(request.notes());

        SaleReturn saleReturn = saleReturns.save(new SaleReturn(
                sale.getShop(),
                sale,
                owner.ownerId(),
                returnType,
                SaleReturn.ReturnStatus.PENDING,
                request.reason().trim(),
                notes,
                amounts.subtotal(),
                amounts.discount(),
                amounts.tax(),
                amounts.totalRefund(),
                null,
                true,
                effectiveIdempotencyKey,
                requestFingerprint));
        // Make the idempotency row visible before releasing the pessimistic sale lock.
        // Concurrent retries must observe it instead of racing into a unique-key failure.
        if (entityManager != null) entityManager.flush();

        RefundTransaction refundTx = refundTransactions.save(new RefundTransaction(
                sale.getShop(),
                sale,
                saleReturn,
                owner.ownerId(),
                amounts.totalRefund(),
                paymentMethod,
                SaleReturn.ReturnStatus.PENDING,
                request.reason().trim(),
                externalRef,
                effectiveIdempotencyKey,
                now));

        List<SaleReturnItem> savedItems = new ArrayList<>();
        Map<Long, List<SaleReturnBatchAllocation>> savedAllocationsByItem = new LinkedHashMap<>();

        for (LineCalculation lc : amounts.lines()) {
            List<PlannedBatchAllocation> planned = planBatchAllocations(
                    owner.shopId(), lc.saleItem(), lc.quantity());

            BigDecimal lineCogs = computeLineCogs(planned);
            boolean lineCostComplete = planned.stream().allMatch(p -> p.unitCost() != null);

            SaleReturnItem savedItem = saleReturnItems.save(new SaleReturnItem(
                    sale.getShop(),
                    saleReturn,
                    lc.saleItem(),
                    lc.saleItem().getProduct(),
                    lc.quantity(),
                    lc.saleItem().getUnit(),
                    lc.saleItem().getUnitPrice(),
                    lc.grossAmount(),
                    lc.discountAmount(),
                    lc.taxAmount(),
                    lc.refundAmount(),
                    lc.condition(),
                    SaleReturnItem.ReturnDisposition.PENDING,
                    ZERO_4,
                    ZERO_4,
                    lineCogs,
                    lineCostComplete));

            List<SaleReturnBatchAllocation> itemAllocs = new ArrayList<>();
            for (PlannedBatchAllocation plan : planned) {
                BigDecimal partCogs = plan.unitCost() == null
                        ? null
                        : plan.quantity().multiply(plan.unitCost()).setScale(4, RoundingMode.HALF_UP);
                itemAllocs.add(returnBatchAllocations.save(new SaleReturnBatchAllocation(
                        owner.shopId(),
                        savedItem.getId(),
                        plan.saleItemCostAllocationId(),
                        plan.inventoryBatchId(),
                        plan.quantity(),
                        "PENDING",
                        plan.unitCost(),
                        partCogs,
                        plan.costSource(),
                        null)));
            }
            savedItems.add(savedItem);
            savedAllocationsByItem.put(savedItem.getId(), itemAllocs);
        }

        rollUpReturnCostReversal(saleReturn, savedItems);

        if (settleNow) {
            executeSettlement(owner, saleReturn, refundTx, savedItems, savedAllocationsByItem,
                    paymentMethod, externalRef, Instant.now());
        } else {
            saleReturns.save(saleReturn);
        }

        return buildResponse(saleReturn, savedItems, savedAllocationsByItem, refundTx);
    }

    @Transactional
    public ReturnDtos.SaleReturnResponse approve(ShopOwnerPrincipal owner, Long returnId) {
        SaleReturn saleReturn = saleReturns.lockByShopIdAndReturnId(owner.shopId(), returnId)
                .orElseThrow(ReturnNotFoundException::new);
        if (saleReturn.getStatus() != SaleReturn.ReturnStatus.PENDING) {
            throw new InvalidReturnException("Only PENDING returns can be approved.");
        }
        Instant now = Instant.now();
        saleReturn.approve(owner.ownerId(), now);
        saleReturns.save(saleReturn);

        RefundTransaction tx = refundTransactions.findByShop_IdAndSaleReturn_Id(owner.shopId(), returnId)
                .orElseThrow(ReturnNotFoundException::new);
        tx.approve(owner.ownerId(), now);
        refundTransactions.save(tx);

        return get(owner, returnId);
    }

    @Transactional
    public ReturnDtos.SaleReturnResponse reject(
            ShopOwnerPrincipal owner, Long returnId, ReturnDtos.RejectReturnRequest request) {
        if (request == null || request.reason() == null || request.reason().isBlank()) {
            throw new InvalidReturnException("A rejection reason is required.");
        }
        SaleReturn saleReturn = saleReturns.lockByShopIdAndReturnId(owner.shopId(), returnId)
                .orElseThrow(ReturnNotFoundException::new);
        if (saleReturn.getStatus() != SaleReturn.ReturnStatus.PENDING
                && saleReturn.getStatus() != SaleReturn.ReturnStatus.APPROVED) {
            throw new InvalidReturnException("Only PENDING or APPROVED returns can be rejected.");
        }
        Instant now = Instant.now();
        saleReturn.reject(owner.ownerId(), request.reason().trim(), now);
        saleReturns.save(saleReturn);

        RefundTransaction tx = refundTransactions.findByShop_IdAndSaleReturn_Id(owner.shopId(), returnId)
                .orElseThrow(ReturnNotFoundException::new);
        tx.reject(owner.ownerId(), now);
        refundTransactions.save(tx);

        return get(owner, returnId);
    }

    @Transactional
    public ReturnDtos.SaleReturnResponse settle(
            ShopOwnerPrincipal owner, Long returnId, ReturnDtos.SettleReturnRequest request) {
        SaleReturn saleReturn = saleReturns.lockByShopIdAndReturnId(owner.shopId(), returnId)
                .orElseThrow(ReturnNotFoundException::new);
        if (saleReturn.getStatus() != SaleReturn.ReturnStatus.PENDING
                && saleReturn.getStatus() != SaleReturn.ReturnStatus.APPROVED) {
            throw new InvalidReturnException("Only PENDING or APPROVED returns can be settled.");
        }
        sales.lockByShopIdAndSaleId(owner.shopId(), saleReturn.getSale().getId())
                .orElseThrow(SaleNotFoundException::new);

        List<SaleReturnItem> items = saleReturnItems.findAllByShop_IdAndSaleReturn_IdOrderByIdAsc(owner.shopId(), returnId);
        Map<Long, List<SaleReturnBatchAllocation>> allocsByItem = new LinkedHashMap<>();
        for (SaleReturnItem item : items) {
            allocsByItem.put(item.getId(),
                    returnBatchAllocations.findAllByShopIdAndSaleReturnItemIdOrderByIdAsc(owner.shopId(), item.getId()));
        }
        RefundTransaction tx = refundTransactions.findByShop_IdAndSaleReturn_Id(owner.shopId(), returnId)
                .orElseThrow(ReturnNotFoundException::new);

        String method = request != null ? trimToNull(request.paymentMethod()) : null;
        String extRef = request != null ? trimToNull(request.externalReference()) : null;
        executeSettlement(owner, saleReturn, tx, items, allocsByItem, method, extRef, Instant.now());
        return buildResponse(saleReturn, items, allocsByItem, tx);
    }

    @Transactional(readOnly = true)
    public ReturnDtos.SaleReturnResponse get(ShopOwnerPrincipal owner, Long returnId) {
        SaleReturn saleReturn = saleReturns.findByShop_IdAndId(owner.shopId(), returnId)
                .orElseThrow(ReturnNotFoundException::new);
        return hydrateResponse(owner.shopId(), saleReturn);
    }

    @Transactional(readOnly = true)
    public List<ReturnDtos.SaleReturnResponse> listBySale(ShopOwnerPrincipal owner, Long saleId) {
        sales.findByShop_IdAndId(owner.shopId(), saleId).orElseThrow(SaleNotFoundException::new);
        return saleReturns.findAllByShop_IdAndSale_IdOrderByCreatedAtDescIdDesc(owner.shopId(), saleId).stream()
                .map(r -> hydrateResponse(owner.shopId(), r))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReturnDtos.SaleReturnResponse> listAll(ShopOwnerPrincipal owner, SaleReturn.ReturnStatus status) {
        List<SaleReturn> list = status == null
                ? saleReturns.findAllByShop_IdOrderByCreatedAtDescIdDesc(owner.shopId())
                : saleReturns.findAllByShop_IdAndStatusOrderByCreatedAtDescIdDesc(owner.shopId(), status);
        return list.stream().map(r -> hydrateResponse(owner.shopId(), r)).toList();
    }

    @Transactional(readOnly = true)
    public List<ReturnDtos.RefundTransactionResponse> listRefunds(
            ShopOwnerPrincipal owner, SaleReturn.ReturnStatus status, Long saleId) {
        List<RefundTransaction> txs;
        if (saleId != null) {
            txs = refundTransactions.findAllByShop_IdAndSale_IdOrderByRecordedAtDescIdDesc(owner.shopId(), saleId);
        } else if (status != null) {
            txs = refundTransactions.findAllByShop_IdAndStatusOrderByRecordedAtDescIdDesc(owner.shopId(), status);
        } else {
            txs = refundTransactions.findAllByShop_IdOrderByRecordedAtDescIdDesc(owner.shopId());
        }
        return txs.stream().map(ReturnService::toRefundResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ReturnDtos.QuarantinedItemResponse> listQuarantined(ShopOwnerPrincipal owner) {
        return quarantinedInventory.findAllByShop_IdOrderByQuarantinedAtDescIdDesc(owner.shopId()).stream()
                .map(q -> new ReturnDtos.QuarantinedItemResponse(
                        q.getId(),
                        q.getProduct().getId(),
                        q.getProduct().getName(),
                        q.getSaleReturn().getId(),
                        q.getSaleReturnItem().getId(),
                        q.getInventoryBatchId(),
                        q.getQuantity(),
                        q.getUnit(),
                        q.getCondition(),
                        q.getUnitCost(),
                        q.getReason(),
                        q.getQuarantinedAt()))
                .toList();
    }

    private void executeSettlement(
            ShopOwnerPrincipal owner,
            SaleReturn saleReturn,
            RefundTransaction tx,
            List<SaleReturnItem> items,
            Map<Long, List<SaleReturnBatchAllocation>> allocsByItem,
            String overridePaymentMethod,
            String overrideExternalRef,
            Instant now) {
        Shop shop = saleReturn.getShop();
        LocalDate shopToday = LocalDate.now(ZoneId.of(shop.getTimezone()));

        // Lock products in deterministic order to avoid deadlocks with concurrent sales/purchases
        TreeSet<Long> productIds = new TreeSet<>();
        for (SaleReturnItem item : items) {
            productIds.add(item.getProduct().getId());
        }
        Map<Long, Product> lockedProducts = new LinkedHashMap<>();
        for (Long productId : productIds) {
            products.lockByShopIdAndProductId(owner.shopId(), productId)
                    .ifPresent(p -> lockedProducts.put(productId, p));
        }

        // Lock batches in deterministic order
        TreeSet<Long> batchIds = new TreeSet<>();
        for (List<SaleReturnBatchAllocation> allocList : allocsByItem.values()) {
            for (SaleReturnBatchAllocation alloc : allocList) {
                if (alloc.getInventoryBatchId() != null) {
                    batchIds.add(alloc.getInventoryBatchId());
                }
            }
        }
        Map<Long, InventoryBatch> lockedBatches = new LinkedHashMap<>();
        if (batches != null) {
            for (Long batchId : batchIds) {
                batches.lockByShopIdAndBatchId(owner.shopId(), batchId)
                        .ifPresent(b -> lockedBatches.put(batchId, b));
            }
        }

        for (SaleReturnItem item : items) {
            Product product = lockedProducts.getOrDefault(item.getProduct().getId(), item.getProduct());
            SaleItem originalLine = item.getSaleItem();
            originalLine.addReturnedQuantity(item.getQuantity());
            saleItems.save(originalLine);

            List<SaleReturnBatchAllocation> itemAllocs = allocsByItem.getOrDefault(item.getId(), List.of());
            BigDecimal restockedQty = ZERO_4;
            BigDecimal quarantinedQty = ZERO_4;

            for (SaleReturnBatchAllocation alloc : itemAllocs) {
                InventoryBatch originalBatch = alloc.getInventoryBatchId() == null
                        ? null
                        : lockedBatches.get(alloc.getInventoryBatchId());
                boolean expiredBatch = originalBatch != null
                        && originalBatch.getExpiryDate() != null
                        && originalBatch.getExpiryDate().isBefore(shopToday);

                boolean eligibleForRestock = item.getCondition() == SaleReturnItem.ReturnCondition.SALEABLE
                        && !expiredBatch;

                if (eligibleForRestock) {
                    String note = originalBatch != null
                            ? "Eligible return restocked to original batch #" + originalBatch.getId()
                            : "Eligible return restocked to general inventory.";
                    if (originalBatch != null) {
                        originalBatch.addQuantity(alloc.getAllocatedQuantity());
                        batches.save(originalBatch);
                    }
                    alloc.updateDisposition("RESTOCKED", note);
                    restockedQty = restockedQty.add(alloc.getAllocatedQuantity());
                } else {
                    SaleReturnItem.ReturnCondition qCondition = expiredBatch
                            ? SaleReturnItem.ReturnCondition.EXPIRED
                            : item.getCondition();
                    String qReason = expiredBatch
                            ? "Auto-quarantined: original batch expired on " + originalBatch.getExpiryDate()
                            : "Quarantined due to return condition: " + item.getCondition().name();
                    alloc.updateDisposition("QUARANTINED", qReason);
                    quarantinedQty = quarantinedQty.add(alloc.getAllocatedQuantity());
                    quarantinedInventory.save(new QuarantinedInventory(
                            shop,
                            product,
                            saleReturn,
                            item,
                            alloc.getInventoryBatchId(),
                            alloc.getAllocatedQuantity(),
                            item.getUnit(),
                            qCondition,
                            alloc.getUnitCost(),
                            qReason,
                            now));
                }
                returnBatchAllocations.save(alloc);
            }

            if (restockedQty.signum() > 0) {
                movements.save(new StockMovement(
                        shop,
                        product,
                        StockMovementType.RETURN,
                        restockedQty,
                        product.getUnit(),
                        null,
                        originalLine,
                        "Customer return #" + saleReturn.getId() + ": " + saleReturn.getReason()));
            }

            SaleReturnItem.ReturnDisposition disposition;
            if (restockedQty.signum() > 0 && quarantinedQty.signum() > 0) {
                disposition = SaleReturnItem.ReturnDisposition.MIXED;
            } else if (quarantinedQty.signum() > 0) {
                disposition = SaleReturnItem.ReturnDisposition.QUARANTINED;
            } else {
                disposition = SaleReturnItem.ReturnDisposition.RESTOCKED;
            }
            item.applySettlementDisposition(disposition, restockedQty, quarantinedQty,
                    item.getCogsReversed(), item.isCostComplete());
            saleReturnItems.save(item);
        }

        saleReturn.markSettled(owner.ownerId(), now);
        saleReturns.save(saleReturn);

        tx.settle(owner.ownerId(), overridePaymentMethod, overrideExternalRef, now);
        refundTransactions.save(tx);

        if (notifications != null) {
            for (Product product : lockedProducts.values()) {
                BigDecimal available = movements.sumQuantityByShopAndProduct(owner.shopId(), product.getId());
                notifications.stockChanged(product, available);
            }
        }
    }

    private List<PlannedBatchAllocation> planBatchAllocations(Long shopId, SaleItem saleItem, BigDecimal returnQty) {
        List<SaleItemCostAllocation> origAllocs = saleCostAllocations == null
                ? List.of()
                : saleCostAllocations.findAllByShopIdAndSaleItemIdOrderByIdAsc(shopId, saleItem.getId());

        if (origAllocs.isEmpty()) {
            BigDecimal unitCost = saleItem.getUnitCostAtSale();
            String source = unitCost == null ? "COST_UNKNOWN" : "LEGACY_SALE_ITEM";
            return List.of(new PlannedBatchAllocation(null, null, returnQty, unitCost, source));
        }

        List<SaleReturnBatchAllocation> priorReturnedAllocs = returnBatchAllocations
                .selectActiveByShopAndSaleItem(shopId, saleItem.getId());
        Map<Long, BigDecimal> usedByOrigAllocId = new LinkedHashMap<>();
        for (SaleReturnBatchAllocation prior : priorReturnedAllocs) {
            if (prior.getSaleItemCostAllocationId() != null) {
                usedByOrigAllocId.merge(
                        prior.getSaleItemCostAllocationId(), prior.getAllocatedQuantity(), BigDecimal::add);
            }
        }

        // Reverse order of FEFO consumption so newer-expiry / higher-shelf-life lots are restored first cleanly
        List<SaleItemCostAllocation> ordered = new ArrayList<>(origAllocs);
        java.util.Collections.reverse(ordered);

        BigDecimal remaining = returnQty;
        List<PlannedBatchAllocation> planned = new ArrayList<>();
        for (SaleItemCostAllocation orig : ordered) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal alreadyReturned = usedByOrigAllocId.getOrDefault(orig.getId(), BigDecimal.ZERO);
            BigDecimal availableInLot = orig.getAllocatedQuantity().subtract(alreadyReturned).max(BigDecimal.ZERO);
            BigDecimal take = availableInLot.min(remaining);
            if (take.signum() > 0) {
                planned.add(new PlannedBatchAllocation(
                        orig.getId(),
                        orig.getInventoryBatchId(),
                        take,
                        orig.getUnitCost(),
                        orig.getCostSource()));
                remaining = remaining.subtract(take);
            }
        }

        if (remaining.signum() > 0) {
            BigDecimal unitCost = saleItem.getUnitCostAtSale();
            planned.add(new PlannedBatchAllocation(
                    null, null, remaining, unitCost, unitCost == null ? "COST_UNKNOWN" : "LEGACY_SALE_ITEM"));
        }
        return planned;
    }

    private List<NormalizedLine> normalizeRequestedLines(
            ReturnDtos.CreateReturnRequest request,
            List<SaleItem> originalLines,
            Map<Long, SaleItem> linesById,
            Map<Long, BigDecimal> committedByLine) {
        SaleReturnItem.ReturnCondition defaultCondition = request.defaultCondition() == null
                ? SaleReturnItem.ReturnCondition.SALEABLE
                : request.defaultCondition();

        List<NormalizedLine> result = new ArrayList<>();
        if (Boolean.TRUE.equals(request.fullReturn())) {
            for (SaleItem line : originalLines) {
                BigDecimal remaining = line.getQuantity().subtract(committedByLine.get(line.getId()));
                if (remaining.signum() > 0) {
                    result.add(new NormalizedLine(line, remaining, defaultCondition));
                }
            }
            if (result.isEmpty()) {
                throw new InvalidReturnException("No returnable quantity remains on this sale.");
            }
            return result;
        }

        if (request.items() == null || request.items().isEmpty()) {
            throw new InvalidReturnException("Specify return line items or set fullReturn=true.");
        }

        Map<Long, NormalizedLine> seen = new LinkedHashMap<>();
        for (ReturnDtos.CreateReturnRequest.ItemRequest reqItem : request.items()) {
            SaleItem line = linesById.get(reqItem.saleItemId());
            if (line == null) {
                throw new InvalidReturnException("Sale item #" + reqItem.saleItemId() + " does not belong to this sale.");
            }
            if (seen.containsKey(line.getId())) {
                throw new InvalidReturnException("Duplicate saleItemId #" + line.getId() + " in return request.");
            }
            BigDecimal qty = reqItem.quantity().setScale(4, RoundingMode.HALF_UP);
            BigDecimal remaining = line.getQuantity().subtract(committedByLine.get(line.getId()));
            if (qty.signum() <= 0 || qty.compareTo(remaining) > 0) {
                throw new InvalidReturnException("Cannot return " + qty.stripTrailingZeros().toPlainString()
                        + " of " + line.getProduct().getName()
                        + "; only " + remaining.stripTrailingZeros().toPlainString() + " remaining returnable.");
            }
            SaleReturnItem.ReturnCondition condition = reqItem.condition() == null ? defaultCondition : reqItem.condition();
            NormalizedLine normalized = new NormalizedLine(line, qty, condition);
            seen.put(line.getId(), normalized);
            result.add(normalized);
        }
        return result;
    }

    private CalculatedAmounts calculateProportionalRefund(
            Sale sale,
            List<NormalizedLine> lines,
            Map<Long, BigDecimal> committedByLine,
            Map<Long, BigDecimal> priorGrossByLine,
            BigDecimal priorDiscount,
            BigDecimal priorTax,
            boolean completingFullSale) {
        List<BigDecimal> grossAmounts = new ArrayList<>(lines.size());
        BigDecimal totalGross = BigDecimal.ZERO;

        for (NormalizedLine nl : lines) {
            SaleItem item = nl.saleItem();
            BigDecimal remainingAfter = item.getQuantity()
                    .subtract(committedByLine.get(item.getId()))
                    .subtract(nl.quantity());
            BigDecimal gross;
            if (remainingAfter.signum() == 0) {
                gross = item.getLineTotal().subtract(priorGrossByLine.get(item.getId())).max(BigDecimal.ZERO);
            } else {
                gross = nl.quantity().multiply(item.getUnitPrice()).setScale(4, RoundingMode.HALF_UP);
            }
            grossAmounts.add(gross);
            totalGross = totalGross.add(gross);
        }
        totalGross = totalGross.setScale(4, RoundingMode.HALF_UP);

        BigDecimal totalDiscount;
        if (sale.getSubtotal().signum() <= 0 || sale.getDiscountAmount().signum() <= 0) {
            totalDiscount = ZERO_4;
        } else if (completingFullSale) {
            totalDiscount = sale.getDiscountAmount().subtract(priorDiscount).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
        } else {
            BigDecimal proportional = sale.getDiscountAmount().multiply(totalGross)
                    .divide(sale.getSubtotal(), 4, RoundingMode.HALF_UP);
            BigDecimal maxRemDiscount = sale.getDiscountAmount().subtract(priorDiscount).max(BigDecimal.ZERO);
            totalDiscount = proportional.min(maxRemDiscount).setScale(4, RoundingMode.HALF_UP);
        }

        // Distribute totalDiscount across return lines with exact remainder on last line
        List<BigDecimal> lineDiscounts = allocateProportionally(totalDiscount, grossAmounts, totalGross);

        BigDecimal originalTaxable = sale.getSubtotal().subtract(sale.getDiscountAmount());
        BigDecimal returnTaxable = totalGross.subtract(totalDiscount).max(BigDecimal.ZERO);
        BigDecimal totalTax;
        if (originalTaxable.signum() <= 0 || sale.getTaxAmount().signum() <= 0) {
            totalTax = ZERO_4;
        } else if (completingFullSale) {
            totalTax = sale.getTaxAmount().subtract(priorTax).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
        } else {
            BigDecimal proportionalTax = sale.getTaxAmount().multiply(returnTaxable)
                    .divide(originalTaxable, 4, RoundingMode.HALF_UP);
            BigDecimal maxRemTax = sale.getTaxAmount().subtract(priorTax).max(BigDecimal.ZERO);
            totalTax = proportionalTax.min(maxRemTax).setScale(4, RoundingMode.HALF_UP);
        }

        List<BigDecimal> lineTaxables = new ArrayList<>(lines.size());
        for (int i = 0; i < lines.size(); i++) {
            lineTaxables.add(grossAmounts.get(i).subtract(lineDiscounts.get(i)).max(BigDecimal.ZERO));
        }
        List<BigDecimal> lineTaxes = allocateProportionally(totalTax, lineTaxables, returnTaxable);

        List<LineCalculation> lineCalcs = new ArrayList<>(lines.size());
        for (int i = 0; i < lines.size(); i++) {
            BigDecimal g = grossAmounts.get(i);
            BigDecimal d = lineDiscounts.get(i);
            BigDecimal t = lineTaxes.get(i);
            BigDecimal net = g.subtract(d).add(t).setScale(4, RoundingMode.HALF_UP);
            lineCalcs.add(new LineCalculation(lines.get(i).saleItem(), lines.get(i).quantity(),
                    lines.get(i).condition(), g, d, t, net));
        }

        BigDecimal totalRefund = returnTaxable.add(totalTax).setScale(4, RoundingMode.HALF_UP);
        return new CalculatedAmounts(totalGross, totalDiscount, totalTax, totalRefund, lineCalcs);
    }

    private static List<BigDecimal> allocateProportionally(
            BigDecimal totalToAllocate, List<BigDecimal> weights, BigDecimal weightSum) {
        List<BigDecimal> result = new ArrayList<>(weights.size());
        if (weights.isEmpty()) {
            return result;
        }
        if (totalToAllocate.signum() == 0 || weightSum.signum() <= 0) {
            for (int i = 0; i < weights.size(); i++) {
                result.add(ZERO_4);
            }
            return result;
        }
        BigDecimal allocatedSoFar = ZERO_4;
        for (int i = 0; i < weights.size(); i++) {
            BigDecimal share;
            if (i == weights.size() - 1) {
                share = totalToAllocate.subtract(allocatedSoFar).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            } else {
                share = totalToAllocate.multiply(weights.get(i)).divide(weightSum, 4, RoundingMode.HALF_UP);
                allocatedSoFar = allocatedSoFar.add(share);
            }
            result.add(share);
        }
        return result;
    }

    private static BigDecimal computeLineCogs(List<PlannedBatchAllocation> planned) {
        if (planned.isEmpty() || planned.stream().anyMatch(p -> p.unitCost() == null)) {
            return null;
        }
        BigDecimal sum = ZERO_4;
        for (PlannedBatchAllocation plan : planned) {
            sum = sum.add(plan.quantity().multiply(plan.unitCost()).setScale(4, RoundingMode.HALF_UP));
        }
        return sum.setScale(4, RoundingMode.HALF_UP);
    }

    private void rollUpReturnCostReversal(SaleReturn saleReturn, List<SaleReturnItem> items) {
        boolean allKnown = !items.isEmpty() && items.stream().allMatch(i -> i.isCostComplete() && i.getCogsReversed() != null);
        BigDecimal totalCogs = allKnown
                ? items.stream().map(SaleReturnItem::getCogsReversed).reduce(ZERO_4, BigDecimal::add).setScale(4, RoundingMode.HALF_UP)
                : null;
        saleReturn.updateCostReversal(totalCogs, allKnown);
    }

    private ReturnDtos.SaleReturnResponse verifyAndReplayIdempotent(
            SaleReturn existing, Long shopId, Long requestedSaleId, String requestHash) {
        if (!existing.getSale().getId().equals(requestedSaleId)
                || !Objects.equals(existing.getRequestHash(), requestHash)) {
            throw new IdempotencyConflictException(
                    "Idempotency key was already used for a different return or refund payload.");
        }
        return hydrateResponse(shopId, existing);
    }

    private ReturnDtos.SaleReturnResponse hydrateResponse(Long shopId, SaleReturn saleReturn) {
        List<SaleReturnItem> items = saleReturnItems.findAllByShop_IdAndSaleReturn_IdOrderByIdAsc(shopId, saleReturn.getId());
        Map<Long, List<SaleReturnBatchAllocation>> allocs = new LinkedHashMap<>();
        for (SaleReturnItem item : items) {
            allocs.put(item.getId(),
                    returnBatchAllocations.findAllByShopIdAndSaleReturnItemIdOrderByIdAsc(shopId, item.getId()));
        }
        RefundTransaction tx = refundTransactions.findByShop_IdAndSaleReturn_Id(shopId, saleReturn.getId()).orElse(null);
        return buildResponse(saleReturn, items, allocs, tx);
    }

    private ReturnDtos.SaleReturnResponse buildResponse(
            SaleReturn saleReturn,
            List<SaleReturnItem> items,
            Map<Long, List<SaleReturnBatchAllocation>> allocsByItem,
            RefundTransaction tx) {
        List<ReturnDtos.ReturnItemResponse> itemResponses = items.stream().map(item -> {
            List<ReturnDtos.BatchAllocationResponse> batchResponses = allocsByItem
                    .getOrDefault(item.getId(), List.of()).stream()
                    .map(a -> new ReturnDtos.BatchAllocationResponse(
                            a.getId(),
                            a.getSaleItemCostAllocationId(),
                            a.getInventoryBatchId(),
                            a.getAllocatedQuantity(),
                            a.getDisposition(),
                            a.getUnitCost(),
                            a.getCogsReversed(),
                            a.getCostSource(),
                            a.getDispositionReason()))
                    .toList();
            return new ReturnDtos.ReturnItemResponse(
                    item.getId(),
                    item.getSaleItem().getId(),
                    item.getProduct().getId(),
                    item.getProduct().getName(),
                    item.getQuantity(),
                    item.getUnit(),
                    item.getUnitPrice(),
                    item.getGrossAmount(),
                    item.getDiscountAmount(),
                    item.getTaxAmount(),
                    item.getRefundAmount(),
                    item.getCondition(),
                    item.getDisposition(),
                    item.getRestockedQuantity(),
                    item.getQuarantinedQuantity(),
                    item.getCogsReversed(),
                    item.isCostComplete(),
                    batchResponses);
        }).toList();

        return new ReturnDtos.SaleReturnResponse(
                saleReturn.getId(),
                saleReturn.getSale().getId(),
                saleReturn.getOwnerId(),
                saleReturn.getReturnType(),
                saleReturn.getStatus(),
                saleReturn.getReason(),
                saleReturn.getNotes(),
                saleReturn.getSubtotalAmount(),
                saleReturn.getDiscountAmount(),
                saleReturn.getTaxAmount(),
                saleReturn.getTotalRefundAmount(),
                saleReturn.getCogsReversed(),
                saleReturn.isCostComplete(),
                saleReturn.getIdempotencyKey(),
                saleReturn.getApprovedByOwnerId(),
                saleReturn.getApprovedAt(),
                saleReturn.getRejectedByOwnerId(),
                saleReturn.getRejectedAt(),
                saleReturn.getRejectionReason(),
                saleReturn.getSettledByOwnerId(),
                saleReturn.getSettledAt(),
                saleReturn.getCreatedAt(),
                itemResponses,
                tx == null ? null : toRefundResponse(tx));
    }

    private static ReturnDtos.RefundTransactionResponse toRefundResponse(RefundTransaction tx) {
        return new ReturnDtos.RefundTransactionResponse(
                tx.getId(),
                tx.getSale().getId(),
                tx.getSaleReturn().getId(),
                tx.getOwnerId(),
                tx.getRefundAmount(),
                tx.getPaymentMethod(),
                tx.getStatus(),
                tx.getReason(),
                tx.getExternalReference(),
                tx.getIdempotencyKey(),
                tx.getRecordedAt(),
                tx.getApprovedByOwnerId(),
                tx.getApprovedAt(),
                tx.getRejectedByOwnerId(),
                tx.getRejectedAt(),
                tx.getSettledByOwnerId(),
                tx.getSettledAt());
    }

    private static String resolveIdempotencyKey(String headerKey, String bodyKey) {
        String h = trimToNull(headerKey);
        String b = trimToNull(bodyKey);
        if (h != null && b != null && !h.equals(b)) {
            throw new InvalidReturnException("Conflicting Idempotency-Key header and body idempotencyKey.");
        }
        String chosen = h != null ? h : b;
        if (chosen != null && chosen.length() > 128) {
            throw new InvalidReturnException("Idempotency key must not exceed 128 characters.");
        }
        return chosen;
    }

    private static String computeRequestFingerprint(Long saleId, ReturnDtos.CreateReturnRequest req) {
        StringBuilder sb = new StringBuilder();
        sb.append(saleId).append('|')
                .append(Boolean.TRUE.equals(req.fullReturn())).append('|')
                .append(req.defaultCondition()).append('|')
                .append(req.reason() == null ? "" : req.reason().trim()).append('|')
                .append(req.paymentMethod() == null ? "" : req.paymentMethod().trim()).append('|')
                .append(Boolean.TRUE.equals(req.settleImmediately() == null || req.settleImmediately())).append('|');
        if (req.items() != null) {
            req.items().stream()
                    .sorted(Comparator.comparing(ReturnDtos.CreateReturnRequest.ItemRequest::saleItemId))
                    .forEach(item -> sb.append(item.saleItemId()).append(':')
                            .append(item.quantity().setScale(4, RoundingMode.HALF_UP).toPlainString()).append(':')
                            .append(item.condition()).append(';'));
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String normalizePaymentMethod(String requested, String originalSaleMethod) {
        String trimmed = trimToNull(requested);
        if (trimmed != null) {
            return trimmed;
        }
        String saleMethod = trimToNull(originalSaleMethod);
        return saleMethod != null ? saleMethod : "CASH";
    }

    private static String trimToNull(String val) {
        if (val == null) return null;
        String t = val.trim();
        return t.isEmpty() ? null : t;
    }

    private record NormalizedLine(SaleItem saleItem, BigDecimal quantity, SaleReturnItem.ReturnCondition condition) { }
    private record PlannedBatchAllocation(Long saleItemCostAllocationId, Long inventoryBatchId,
            BigDecimal quantity, BigDecimal unitCost, String costSource) { }
    private record LineCalculation(SaleItem saleItem, BigDecimal quantity, SaleReturnItem.ReturnCondition condition,
            BigDecimal grossAmount, BigDecimal discountAmount, BigDecimal taxAmount, BigDecimal refundAmount) { }
    private record CalculatedAmounts(BigDecimal subtotal, BigDecimal discount, BigDecimal tax, BigDecimal totalRefund,
            List<LineCalculation> lines) { }
}
