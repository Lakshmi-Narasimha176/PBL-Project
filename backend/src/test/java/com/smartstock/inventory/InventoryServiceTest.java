package com.smartstock.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.StockMovementRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(10L, 100L);
    private static final Shop SHOP = new Shop("Corner Shop", "Main Street");
    private static final Product PRODUCT =
            new Product(SHOP, "Rice", "RICE-1", null, "kg", BigDecimal.ONE, null, BigDecimal.ZERO);

    @Mock
    private ProductRepository productRepository;

    @Mock
    private StockMovementRepository stockMovementRepository;

    @Captor
    private ArgumentCaptor<StockMovement> movementCaptor;

    private InventoryService service;

    @BeforeEach
    void setUp() {
        service = new InventoryService(productRepository, stockMovementRepository);
    }

    @Test
    void adjustmentAppendsReasonedMovementAndUsesAuthenticatedShop() {
        when(productRepository.lockByShopIdAndProductId(100L, 7L)).thenReturn(Optional.of(PRODUCT));
        when(stockMovementRepository.sumQuantityByShopAndProduct(100L, 7L)).thenReturn(new BigDecimal("4"));
        when(stockMovementRepository.save(any(StockMovement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        StockMovementResponse response = service.adjustStock(
                OWNER, 7L, new StockAdjustmentRequest(new BigDecimal("-1.5"), "Stock count correction"));

        assertEquals(StockMovementType.ADJUSTMENT, response.movementType());
        assertEquals(new BigDecimal("-1.5"), response.quantityDelta());
        assertEquals("Stock count correction", response.reason());
        verify(productRepository).lockByShopIdAndProductId(100L, 7L);
        verify(stockMovementRepository).save(movementCaptor.capture());
        assertEquals(SHOP, movementCaptor.getValue().getShop());
    }

    @Test
    void adjustmentThatWouldMakeStockNegativeIsRejectedWithoutWritingMovement() {
        when(productRepository.lockByShopIdAndProductId(100L, 7L)).thenReturn(Optional.of(PRODUCT));
        when(stockMovementRepository.sumQuantityByShopAndProduct(100L, 7L)).thenReturn(BigDecimal.ONE);

        assertThrows(
                InsufficientStockException.class,
                () -> service.adjustStock(
                        OWNER, 7L, new StockAdjustmentRequest(new BigDecimal("-1.1"), "Correction")));

        verify(stockMovementRepository, never()).save(any(StockMovement.class));
    }

    @Test
    void crossShopProductCannotBeAdjusted() {
        when(productRepository.lockByShopIdAndProductId(100L, 99L)).thenReturn(Optional.empty());

        assertThrows(
                ProductNotFoundException.class,
                () -> service.adjustStock(OWNER, 99L, new StockAdjustmentRequest(BigDecimal.ONE, "Count")));
        verify(stockMovementRepository, never()).save(any(StockMovement.class));
    }
}
