package com.smartstock.sales;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Product;
import com.smartstock.entities.Sale;
import com.smartstock.entities.SaleItem;
import com.smartstock.entities.Shop;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.inventory.InsufficientStockException;
import com.smartstock.notifications.NotificationService;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.SaleRepository;
import com.smartstock.repositories.StockMovementRepository;

@Service
public class SalesService {
    private final ProductRepository products;
    private final SaleRepository sales;
    private final SaleItemRepository items;
    private final StockMovementRepository movements;
    private final NotificationService notifications;
    @Autowired
    public SalesService(ProductRepository products, SaleRepository sales, SaleItemRepository items,
            StockMovementRepository movements, NotificationService notifications) {
        this.products=products; this.sales=sales; this.items=items; this.movements=movements;
        this.notifications=notifications;
    }

    public SalesService(ProductRepository products, SaleRepository sales, SaleItemRepository items,
            StockMovementRepository movements) {
        this(products, sales, items, movements, null);
    }

    @Transactional
    public SaleResponse create(ShopOwnerPrincipal owner, SaleRequest request) {
        Map<Long,Product> locked = new TreeMap<>();
        request.items().stream().map(SaleRequest.Item::productId).distinct().sorted().forEach(id ->
                locked.put(id, products.lockByShopIdAndProductId(owner.shopId(), id).orElseThrow(ProductNotFoundException::new)));
        Map<Long,BigDecimal> quantities = new HashMap<>();
        request.items().forEach(i -> quantities.merge(i.productId(), i.quantity(), BigDecimal::add));
        quantities.forEach((id,q) -> {
            Product product=locked.get(id);
            if (!product.isActive()) throw new ProductNotFoundException();
            if (movements.sumQuantityByShopAndProduct(owner.shopId(),id).compareTo(q)<0) throw new InsufficientStockException();
        });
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
            BigDecimal lineTotal=lineTotal(input);
            SaleItem item=items.save(new SaleItem(shop,sale,product,line,input.quantity(),product.getUnit(),input.unitPrice(),lineTotal));
            movements.save(new StockMovement(shop,product,StockMovementType.SALE,input.quantity().negate(),product.getUnit(),null,item));
            BigDecimal available = movements.sumQuantityByShopAndProduct(owner.shopId(), product.getId());
            if (notifications != null) notifications.stockChanged(product, available);
            responseItems.add(new SaleResponse.Item(product.getId(),product.getName(),line,input.quantity(),product.getUnit(),input.unitPrice(),lineTotal)); line++;
        }
        return response(sale,responseItems);
    }
    @Transactional(readOnly=true)
    public Page<SaleResponse> list(ShopOwnerPrincipal owner, Instant from, Instant to, Pageable pageable) {
        Page<Sale> page=(from==null || to==null)?sales.findAllByShop_IdOrderBySoldAtDesc(owner.shopId(),pageable):
                sales.findAllByShop_IdAndSoldAtGreaterThanEqualAndSoldAtLessThanOrderBySoldAtDesc(owner.shopId(),from,to,pageable);
        return page.map(s -> response(s, items.findAllByShop_IdAndSale_IdOrderByLineNumberAsc(owner.shopId(),s.getId()).stream().map(i ->
                new SaleResponse.Item(i.getProduct().getId(),i.getProduct().getName(),i.getLineNumber(),i.getQuantity(),i.getUnit(),i.getUnitPrice(),i.getLineTotal())).toList()));
    }
    @Transactional(readOnly=true)
    public SaleResponse get(ShopOwnerPrincipal owner, Long id) {
        Sale s=sales.findByShop_IdAndId(owner.shopId(),id).orElseThrow(SaleNotFoundException::new);
        return response(s,items.findAllByShop_IdAndSale_IdOrderByLineNumberAsc(owner.shopId(),id).stream().map(i ->
                new SaleResponse.Item(i.getProduct().getId(),i.getProduct().getName(),i.getLineNumber(),i.getQuantity(),i.getUnit(),i.getUnitPrice(),i.getLineTotal())).toList());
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
