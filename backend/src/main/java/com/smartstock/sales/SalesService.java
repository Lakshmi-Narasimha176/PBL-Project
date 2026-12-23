package com.smartstock.sales;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.*;
import com.smartstock.inventory.InsufficientStockException;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.repositories.*;
import java.math.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import com.smartstock.notifications.NotificationService;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SalesService {
    private final ProductRepository products;
    private final SaleRepository sales;
    private final SaleItemRepository items;
    private final StockMovementRepository movements;
    private final NotificationService notifications;
    private final InventoryBatchRepository batches;
    private final SaleItemCostAllocationRepository costAllocations;
    private final SaleBatchAllocationRepository batchAllocations;
    public SalesService(ProductRepository products, SaleRepository sales, SaleItemRepository items,
            StockMovementRepository movements) {
        this(products, sales, items, movements, null, null, null, null);
    }
    public SalesService(ProductRepository products, SaleRepository sales, SaleItemRepository items,
            StockMovementRepository movements, NotificationService notifications) {
        this(products, sales, items, movements, notifications, null, null, null);
    }
    public SalesService(ProductRepository products, SaleRepository sales, SaleItemRepository items,
            StockMovementRepository movements, NotificationService notifications, InventoryBatchRepository batches) {
        this(products, sales, items, movements, notifications, batches, null, null);
    }
    public SalesService(ProductRepository products, SaleRepository sales, SaleItemRepository items,
            StockMovementRepository movements, NotificationService notifications, InventoryBatchRepository batches,
            SaleItemCostAllocationRepository costAllocations) {
        this(products, sales, items, movements, notifications, batches, costAllocations, null);
    }
    @Autowired
    public SalesService(ProductRepository products, SaleRepository sales, SaleItemRepository items,
            StockMovementRepository movements, NotificationService notifications, InventoryBatchRepository batches,
            SaleItemCostAllocationRepository costAllocations, SaleBatchAllocationRepository batchAllocations) {
        this.products=products; this.sales=sales; this.items=items; this.movements=movements;
        this.notifications=notifications; this.batches=batches; this.costAllocations=costAllocations; this.batchAllocations=batchAllocations;
    }

    @Transactional
    public SaleResponse create(ShopOwnerPrincipal owner, SaleRequest request) {
        Map<Long,Product> locked = new TreeMap<>();
        request.items().stream().map(SaleRequest.Item::productId).distinct().sorted().forEach(id ->
                locked.put(id, products.lockByShopIdAndProductId(owner.shopId(), id).orElseThrow(ProductNotFoundException::new)));
        Map<Long,BigDecimal> quantities = new HashMap<>();
        request.items().forEach(i -> quantities.merge(i.productId(), i.quantity(), BigDecimal::add));
        Map<Long, List<InventoryBatch>> batchesByProduct = new HashMap<>();
        quantities.forEach((id,q) -> {
            Product product=locked.get(id);
            if (!product.isActive()) throw new ProductNotFoundException();
        });
        for (Long productId : new TreeSet<>(quantities.keySet())) {
            Product product = locked.get(productId);
            BigDecimal ledgerStock = movements.sumQuantityByShopAndProduct(owner.shopId(), productId);
            if (batches == null) {
                if (ledgerStock.compareTo(quantities.get(productId)) < 0) throw new InsufficientStockException();
                continue;
            }
            List<InventoryBatch> productBatches = batches.lockAllByShopIdAndProductId(owner.shopId(), productId);
            batchesByProduct.put(productId, productBatches);
            BigDecimal trackedBatchQuantity = productBatches.stream().map(InventoryBatch::getQuantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            LocalDate today = LocalDate.now(ZoneId.of(product.getShop().getTimezone()));
            BigDecimal unbatchedQuantity = ledgerStock.subtract(trackedBatchQuantity).max(BigDecimal.ZERO);
            BigDecimal nonExpiredBatchQuantity = productBatches.stream()
                    .filter(batch -> batch.getExpiryDate() == null || !batch.getExpiryDate().isBefore(today))
                    .map(InventoryBatch::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal sellableQuantity = unbatchedQuantity.add(nonExpiredBatchQuantity).min(ledgerStock);
            if (sellableQuantity.compareTo(quantities.get(productId)) < 0) throw new InsufficientStockException();
        }
        BigDecimal subtotal=request.items().stream().map(SalesService::lineTotal).reduce(BigDecimal.ZERO,BigDecimal::add);
        if (subtotal.compareTo(SaleRequest.MAX_DECIMAL_19_4)>0) throw new InvalidSaleException("Sale amounts exceed supported decimal precision.");
        if (request.discountAmount().compareTo(subtotal)>0) throw new InvalidSaleException("Discount cannot exceed subtotal.");
        BigDecimal taxable=subtotal.subtract(request.discountAmount());
        BigDecimal tax=taxable.multiply(request.taxRate()).divide(new BigDecimal("100"),4,RoundingMode.HALF_UP);
        BigDecimal total=SaleRequest.roundToFourDecimals(taxable.add(tax));
        if (tax.compareTo(SaleRequest.MAX_DECIMAL_19_4)>0 || total.compareTo(SaleRequest.MAX_DECIMAL_19_4)>0) {
            throw new InvalidSaleException("Sale amounts exceed supported decimal precision.");
        }
        Shop shop=locked.values().iterator().next().getShop();
        Sale sale=sales.save(new Sale(shop,Instant.now(),subtotal,request.discountAmount(),request.taxRate(),tax,total,
                normalizePaymentMethod(request.paymentMethod())));
        List<SaleResponse.Item> responseItems=new ArrayList<>(); int line=1;
        for (SaleRequest.Item input:request.items()) {
            Product product=locked.get(input.productId());
            List<CostPart> costParts = allocateFefo(batchesByProduct.get(product.getId()), input.quantity(), product);
            BigDecimal lineTotal=lineTotal(input);
            boolean knownCost = (costParts.isEmpty() ? product.getPurchasePrice() != null
                    : costParts.stream().allMatch(part -> part.unitCost() != null));
            BigDecimal exactCost = knownCost ? (costParts.isEmpty()
                    ? input.quantity().multiply(product.getPurchasePrice()).setScale(4, RoundingMode.HALF_UP)
                    : costParts.stream().map(part -> part.quantity().multiply(part.unitCost())).reduce(BigDecimal.ZERO, BigDecimal::add)
                            .setScale(4, RoundingMode.HALF_UP)) : null;
            BigDecimal unitCost = knownCost ? (costParts.isEmpty() ? product.getPurchasePrice()
                    : exactCost.divide(input.quantity(), 4, RoundingMode.HALF_UP)) : null;
            SaleItem item=new SaleItem(shop,sale,product,line,input.quantity(),product.getUnit(),
                    input.unitPrice(),lineTotal,unitCost);
            item.setCostOfGoodsSold(exactCost);
            item=items.save(item);
            if (costAllocations != null) for (CostPart part : costParts) costAllocations.save(
                    new SaleItemCostAllocation(owner.shopId(), item.getId(), part.batchId(), part.quantity(), part.unitCost(), part.source()));
            if (batchAllocations != null) for (CostPart part : costParts) batchAllocations.save(
                    new SaleBatchAllocation(shop, item, part.batchId() == null ? null : batches.findByShop_IdAndId(shop.getId(), part.batchId()).orElseThrow(),
                            part.quantity(), part.unitCost(), part.batchId() == null ? "LEGACY" : "BATCH"));
            movements.save(new StockMovement(shop,product,StockMovementType.SALE,input.quantity().negate(),product.getUnit(),null,item));
            responseItems.add(new SaleResponse.Item(item.getId(),product.getId(),product.getName(),line,input.quantity(),item.getReturnedQuantity(),product.getUnit(),input.unitPrice(),lineTotal)); line++;
        }
        if (notifications != null) locked.values().forEach(product ->
                notifications.stockChanged(product, movements.sumQuantityByShopAndProduct(owner.shopId(), product.getId())));
        return response(sale,responseItems);
    }
    private static List<CostPart> allocateFefo(List<InventoryBatch> productBatches, BigDecimal soldQuantity, Product product) {
        if (productBatches == null) return List.of();
        LocalDate today = LocalDate.now(ZoneId.of(product.getShop().getTimezone()));
        BigDecimal remaining = soldQuantity;
        List<CostPart> parts = new ArrayList<>();
        for (InventoryBatch batch : productBatches) {
            if ((batch.getExpiryDate() != null && batch.getExpiryDate().isBefore(today)) || batch.getQuantity().signum() <= 0) continue;
            BigDecimal allocated = batch.getQuantity().min(remaining);
            if (allocated.signum() > 0) {
                BigDecimal cost = batch.getUnitCost() == null ? product.getPurchasePrice() : batch.getUnitCost();
                parts.add(new CostPart(batch.getId(), allocated, cost,
                        cost == null ? "COST_UNKNOWN" : batch.getUnitCost() == null ? "LEGACY_BATCH_CATALOG" : "TRACKED_BATCH"));
                batch.removeQuantity(allocated);
                remaining = remaining.subtract(allocated);
            }
            if (remaining.signum() == 0) return parts;
        }
        if (remaining.signum() > 0) parts.add(new CostPart(null, remaining, product.getPurchasePrice(),
                product.getPurchasePrice() == null ? "COST_UNKNOWN" : "LEGACY_UNBATCHED_CATALOG"));
        return parts;
    }
    private record CostPart(Long batchId, BigDecimal quantity, BigDecimal unitCost, String source) { }
    @Transactional(readOnly=true)
    public Page<SaleResponse> list(ShopOwnerPrincipal owner, Instant from, Instant to, Pageable pageable) {
        Page<Sale> page=(from==null || to==null)?sales.findAllByShop_IdOrderBySoldAtDesc(owner.shopId(),pageable):
                sales.findAllByShop_IdAndSoldAtGreaterThanEqualAndSoldAtLessThanOrderBySoldAtDesc(owner.shopId(),from,to,pageable);
        return page.map(s -> response(s, items.findAllByShop_IdAndSale_IdOrderByLineNumberAsc(owner.shopId(),s.getId()).stream().map(i ->
                new SaleResponse.Item(i.getId(),i.getProduct().getId(),i.getProduct().getName(),i.getLineNumber(),i.getQuantity(),i.getReturnedQuantity(),i.getUnit(),i.getUnitPrice(),i.getLineTotal())).toList()));
    }
    @Transactional(readOnly=true)
    public SaleResponse get(ShopOwnerPrincipal owner, Long id) {
        Sale s=sales.findByShop_IdAndId(owner.shopId(),id).orElseThrow(SaleNotFoundException::new);
        return response(s,items.findAllByShop_IdAndSale_IdOrderByLineNumberAsc(owner.shopId(),id).stream().map(i ->
                new SaleResponse.Item(i.getId(),i.getProduct().getId(),i.getProduct().getName(),i.getLineNumber(),i.getQuantity(),i.getReturnedQuantity(),i.getUnit(),i.getUnitPrice(),i.getLineTotal())).toList());
    }
    @Transactional(readOnly=true)
    public SalesSummary summary(ShopOwnerPrincipal owner, Instant from, Instant to) {
        if (from==null || to==null || !from.isBefore(to)) throw new InvalidSaleException("A valid from/to period is required.");
        Object[] row=sales.summary(owner.shopId(),from,to).get(0);
        return new SalesSummary(asBigDecimal(row[0]),asBigDecimal(row[1]),asBigDecimal(row[2]),asBigDecimal(row[3]),((Number)row[4]).longValue());
    }
    private static BigDecimal lineTotal(SaleRequest.Item input) {
        BigDecimal lineTotal = SaleRequest.roundToFourDecimals(input.quantity().multiply(input.unitPrice()));
        if (lineTotal.compareTo(SaleRequest.MAX_DECIMAL_19_4) > 0) {
            throw new InvalidSaleException("Sale amounts exceed supported decimal precision.");
        }
        return lineTotal;
    }
    private static String normalizePaymentMethod(String paymentMethod) {
        if (paymentMethod == null) {
            return null;
        }
        String trimmed = paymentMethod.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
    private static BigDecimal asBigDecimal(Object value) {
        if (value == null) return BigDecimal.ZERO;
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
    private SaleResponse response(Sale s,List<SaleResponse.Item> lines) { return new SaleResponse(s.getId(),s.getSoldAt(),s.getSubtotal(),s.getDiscountAmount(),s.getTaxRate(),s.getTaxAmount(),s.getTotalAmount(),s.getPaymentMethod(),lines); }
}
