package com.smartstock.products;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.notifications.NotificationService;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ProductStockTotal;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.StockMovementRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductCatalogService {
    private static final String OPENING_STOCK_REASON = "Opening stock";

    private final ShopRepository shopRepository;
    private final ProductRepository productRepository;
    private final StockMovementRepository stockMovementRepository;
    private final NotificationService notifications;

    public ProductCatalogService(
            ShopRepository shopRepository,
            ProductRepository productRepository,
            StockMovementRepository stockMovementRepository) {
        this(shopRepository, productRepository, stockMovementRepository, null);
    }

    @Autowired
    public ProductCatalogService(
            ShopRepository shopRepository,
            ProductRepository productRepository,
            StockMovementRepository stockMovementRepository,
            NotificationService notifications) {
        this.shopRepository = shopRepository;
        this.productRepository = productRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.notifications = notifications;
    }

    @Transactional
    public ProductResponse createProduct(ShopOwnerPrincipal principal, CreateProductRequest request) {
        Shop shop = getOwnerShop(principal);
        String sku = normalizeOptional(request.sku());
        ensureSkuAvailable(principal.shopId(), sku, null);

        Product product = productRepository.save(new Product(
                shop,
                request.name().trim(),
                sku,
                normalizeOptional(request.category()),
                request.unit().trim(),
                request.purchasePrice(),
                request.sellingPrice(),
                request.lowStockThreshold()));
        stockMovementRepository.save(new StockMovement(
                shop,
                product,
                StockMovementType.OPENING,
                request.openingStock(),
                product.getUnit(),
                null,
                null,
                OPENING_STOCK_REASON));
        if (notifications != null) notifications.stockChanged(product, request.openingStock());
        return toResponse(product, request.openingStock());
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> listProducts(ShopOwnerPrincipal principal, String search) {
        List<Product> products = search == null || search.isBlank()
                ? productRepository.findAllByShop_IdOrderByNameAsc(principal.shopId())
                : productRepository.findAllByShop_IdAndNameContainingIgnoreCaseOrderByNameAsc(
                        principal.shopId(), search.trim());
        Map<Long, BigDecimal> stocks = stockMovementRepository.stockTotalsByShopId(principal.shopId()).stream()
                .collect(Collectors.toMap(ProductStockTotal::getProductId, ProductStockTotal::getQuantity));
        return products.stream()
                .map(product -> toResponse(product, stocks.getOrDefault(product.getId(), BigDecimal.ZERO)))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse getProduct(ShopOwnerPrincipal principal, Long productId) {
        Product product = findProduct(principal.shopId(), productId);
        return toResponse(product, stockMovementRepository.sumQuantityByShopAndProduct(
                principal.shopId(), productId));
    }

    @Transactional
    public ProductResponse updateProduct(
            ShopOwnerPrincipal principal,
            Long productId,
            UpdateProductRequest request) {
        Product product = productRepository.lockByShopIdAndProductId(principal.shopId(), productId)
                .orElseThrow(ProductNotFoundException::new);
        String sku = normalizeOptional(request.sku());
        ensureSkuAvailable(principal.shopId(), sku, productId);
        product.updateDetails(
                request.name().trim(),
                sku,
                normalizeOptional(request.category()),
                request.unit().trim(),
                request.purchasePrice(),
                request.sellingPrice(),
                request.lowStockThreshold());
        productRepository.save(product);
        return toResponse(product, stockMovementRepository.sumQuantityByShopAndProduct(
                principal.shopId(), productId));
    }

    @Transactional
    public ProductResponse deactivateProduct(ShopOwnerPrincipal principal, Long productId) {
        Product product = productRepository.lockByShopIdAndProductId(principal.shopId(), productId)
                .orElseThrow(ProductNotFoundException::new);
        product.deactivate();
        productRepository.save(product);
        return toResponse(product, stockMovementRepository.sumQuantityByShopAndProduct(
                principal.shopId(), productId));
    }

    @Transactional
    public ProductResponse mapMarketCommodity(ShopOwnerPrincipal principal, Long productId, String commodity) {
        Product product = productRepository.lockByShopIdAndProductId(principal.shopId(), productId)
                .orElseThrow(ProductNotFoundException::new);
        if (commodity != null && commodity.trim().length() > 150)
            throw new IllegalArgumentException("Market commodity must be at most 150 characters.");
        product.mapMarketCommodity(commodity == null || commodity.isBlank() ? null : commodity.trim());
        productRepository.save(product);
        return toResponse(product, stockMovementRepository.sumQuantityByShopAndProduct(principal.shopId(), productId));
    }

    private Product findProduct(Long shopId, Long productId) {
        return productRepository.findByShop_IdAndId(shopId, productId)
                .orElseThrow(ProductNotFoundException::new);
    }

    private Shop getOwnerShop(ShopOwnerPrincipal principal) {
        return shopRepository.findByIdAndOwner_Id(principal.shopId(), principal.ownerId())
                .orElseThrow(ProductNotFoundException::new);
    }

    private void ensureSkuAvailable(Long shopId, String sku, Long excludedProductId) {
        if (sku == null) {
            return;
        }
        boolean exists = excludedProductId == null
                ? productRepository.existsByShop_IdAndSkuIgnoreCase(shopId, sku)
                : productRepository.existsByShop_IdAndSkuIgnoreCaseAndIdNot(shopId, sku, excludedProductId);
        if (exists) {
            throw new DuplicateProductSkuException();
        }
    }

    private static ProductResponse toResponse(Product product, BigDecimal currentStock) {
        BigDecimal stock = Objects.requireNonNullElse(currentStock, BigDecimal.ZERO);
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getSku(),
                product.getCategory(),
                product.getMarketCommodity(),
                product.getUnit(),
                product.getPurchasePrice(),
                product.getSellingPrice(),
                product.getLowStockThreshold(),
                product.isActive(),
                stock,
                stock.compareTo(product.getLowStockThreshold()) <= 0);
    }

    private static String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
