package com.smartstock.repositories;

import java.util.List;
import java.util.Optional;
import com.smartstock.entities.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.Repository;

public interface ProductRepository extends Repository<Product, Long> {
    Optional<Product> findByShop_IdAndId(Long shopId, Long id);

    List<Product> findAllByShop_IdOrderByNameAsc(Long shopId);

    List<Product> findAllByShop_IdAndIdInOrderByNameAsc(Long shopId, List<Long> ids);

    List<Product> findAllByShop_IdAndNameContainingIgnoreCaseOrderByNameAsc(Long shopId, String name);

    boolean existsByShop_IdAndSkuIgnoreCase(Long shopId, String sku);

    boolean existsByShop_IdAndSkuIgnoreCaseAndIdNot(Long shopId, String sku, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select product from Product product where product.shop.id = :shopId and product.id = :productId")
    Optional<Product> lockByShopIdAndProductId(
            @Param("shopId") Long shopId,
            @Param("productId") Long productId);

    Product save(Product product);
}
