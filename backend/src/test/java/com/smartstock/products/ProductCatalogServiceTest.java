package com.smartstock.products;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopRepository;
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
class ProductCatalogServiceTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(10L, 100L);
    private static final Shop SHOP = new Shop("Corner Shop", "Main Street");

    @Mock
    private ShopRepository shopRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private StockMovementRepository stockMovementRepository;

    @Captor
    private ArgumentCaptor<StockMovement> movementCaptor;

    private ProductCatalogService service;

    @BeforeEach
    void setUp() {
        service = new ProductCatalogService(shopRepository, productRepository, stockMovementRepository);
    }

    @Test
    void createUsesPrincipalShopAndRecordsZeroOpeningMovement() {
        when(shopRepository.findByIdAndOwner_Id(100L, 10L)).thenReturn(Optional.of(SHOP));
        when(productRepository.existsByShop_IdAndSkuIgnoreCase(100L, "RICE-1")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(stockMovementRepository.save(any(StockMovement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        CreateProductRequest request = new CreateProductRequest(
                " Rice ", " RICE-1 ", " Pantry ", " kg ",
                new BigDecimal("2.50"), null, BigDecimal.ZERO, BigDecimal.ZERO);

        ProductResponse response = service.createProduct(OWNER, request);

        assertEquals("Rice", response.name());
        assertEquals("RICE-1", response.sku());
        assertEquals("Pantry", response.category());
        assertEquals(new BigDecimal("2.50"), response.purchasePrice());
        assertEquals(BigDecimal.ZERO, response.currentStock());
        assertTrue(response.lowStock());
        verify(shopRepository).findByIdAndOwner_Id(100L, 10L);
        verify(stockMovementRepository).save(movementCaptor.capture());
        StockMovement opening = movementCaptor.getValue();
        assertEquals(StockMovementType.OPENING, opening.getMovementType());
        assertEquals(BigDecimal.ZERO, opening.getQuantityDelta());
        assertEquals("Opening stock", opening.getReason());
        assertEquals(SHOP, opening.getShop());
    }

    @Test
    void duplicateSkuIsRejectedWithinTheAuthenticatedShop() {
        when(shopRepository.findByIdAndOwner_Id(100L, 10L)).thenReturn(Optional.of(SHOP));
        when(productRepository.existsByShop_IdAndSkuIgnoreCase(100L, "RICE-1")).thenReturn(true);

        assertThrows(DuplicateProductSkuException.class, () -> service.createProduct(
                OWNER,
                new CreateProductRequest(
                        "Rice", "RICE-1", null, "kg", BigDecimal.ONE, null,
                        BigDecimal.ZERO, BigDecimal.ZERO)));
    }

    @Test
    void productFromAnotherShopIsNotFound() {
        when(productRepository.findByShop_IdAndId(100L, 999L)).thenReturn(Optional.empty());

        assertThrows(ProductNotFoundException.class, () -> service.getProduct(OWNER, 999L));
    }

    @Test
    void updateChangesOnlyDetailsAndLeavesInventoryMovementsUntouched() {
        Product product = new Product(
                SHOP, "Rice", "RICE-1", "Pantry", "kg", BigDecimal.ONE, null, BigDecimal.ZERO);
        when(productRepository.lockByShopIdAndProductId(100L, 7L)).thenReturn(Optional.of(product));
        when(productRepository.existsByShop_IdAndSkuIgnoreCaseAndIdNot(100L, "RICE-2", 7L)).thenReturn(false);
        when(productRepository.save(product)).thenReturn(product);
        when(stockMovementRepository.sumQuantityByShopAndProduct(100L, 7L)).thenReturn(new BigDecimal("5"));

        ProductResponse response = service.updateProduct(
                OWNER,
                7L,
                new UpdateProductRequest(
                        "Rice Premium", "RICE-2", "Pantry", "kg",
                        new BigDecimal("3.25"), new BigDecimal("4.50"), new BigDecimal("2")));

        assertEquals("Rice Premium", response.name());
        assertEquals("RICE-2", response.sku());
        assertEquals(new BigDecimal("5"), response.currentStock());
        verify(stockMovementRepository, org.mockito.Mockito.never()).save(any(StockMovement.class));
    }

    @Test
    void deactivationKeepsTheProductAndItsStock() {
        Product product = new Product(
                SHOP, "Rice", "RICE-1", "Pantry", "kg", BigDecimal.ONE, null, BigDecimal.ZERO);
        when(productRepository.lockByShopIdAndProductId(100L, 7L)).thenReturn(Optional.of(product));
        when(productRepository.save(product)).thenReturn(product);
        when(stockMovementRepository.sumQuantityByShopAndProduct(100L, 7L)).thenReturn(new BigDecimal("5"));

        ProductResponse response = service.deactivateProduct(OWNER, 7L);

        assertFalse(response.active());
        assertEquals(new BigDecimal("5"), response.currentStock());
        verify(stockMovementRepository, org.mockito.Mockito.never()).save(any(StockMovement.class));
    }
}
