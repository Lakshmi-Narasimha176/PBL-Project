package com.smartstock.inventory;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.notifications.NotificationService;
import com.smartstock.entities.Product;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.StockMovementRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {
    private final ProductRepository productRepository;
    private final StockMovementRepository stockMovementRepository;
    private final NotificationService notifications;

    public InventoryService(ProductRepository productRepository, StockMovementRepository stockMovementRepository) {
        this(productRepository, stockMovementRepository, null);
    }

    @Autowired
    public InventoryService(ProductRepository productRepository, StockMovementRepository stockMovementRepository,
            NotificationService notifications) {
        this.productRepository = productRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.notifications = notifications;
    }

    @Transactional
    public StockMovementResponse adjustStock(
            ShopOwnerPrincipal principal,
            Long productId,
            StockAdjustmentRequest request) {
        Product product = productRepository.lockByShopIdAndProductId(principal.shopId(), productId)
                .orElseThrow(ProductNotFoundException::new);
        BigDecimal delta = request.quantityDelta();
        if (delta.signum() == 0) {
            throw new InvalidStockAdjustmentException("Adjustment quantity must not be zero.");
        }
        BigDecimal currentStock = stockMovementRepository.sumQuantityByShopAndProduct(
                principal.shopId(), productId);
        if (currentStock.add(delta).signum() < 0) {
            throw new InsufficientStockException();
        }

        StockMovement movement = stockMovementRepository.save(new StockMovement(
                product.getShop(),
                product,
                StockMovementType.ADJUSTMENT,
                delta,
                product.getUnit(),
                null,
                null,
                request.reason().trim()));
        if (notifications != null) {
            BigDecimal updatedStock = currentStock.add(delta);
            notifications.stockChanged(product, updatedStock);
            notifications.recordStockAdjustment(product, delta, updatedStock);
        }
        return toResponse(movement);
    }

    @Transactional(readOnly = true)
    public List<StockMovementResponse> listMovements(ShopOwnerPrincipal principal, Long productId) {
        if (productRepository.findByShop_IdAndId(principal.shopId(), productId).isEmpty()) {
            throw new ProductNotFoundException();
        }
        return stockMovementRepository
                .findAllByShop_IdAndProduct_IdOrderByCreatedAtDescIdDesc(principal.shopId(), productId)
                .stream()
                .map(InventoryService::toResponse)
                .toList();
    }

    private static StockMovementResponse toResponse(StockMovement movement) {
        return new StockMovementResponse(
                movement.getId(),
                movement.getProduct().getId(),
                movement.getMovementType(),
                movement.getQuantityDelta(),
                movement.getUnit(),
                movement.getReason(),
                movement.getCreatedAt());
    }
}
