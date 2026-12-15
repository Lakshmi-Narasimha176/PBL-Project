package com.smartstock.repositories;

import java.util.Optional;
import com.smartstock.entities.ShopOwner;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShopOwnerRepository extends JpaRepository<ShopOwner, Long> {
    boolean existsByEmail(String email);

    Optional<ShopOwner> findByEmail(String email);

    Optional<ShopOwner> findByIdAndShop_Id(Long id, Long shopId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select owner from ShopOwner owner where owner.id = :ownerId and owner.shop.id = :shopId")
    Optional<ShopOwner> lockByIdAndShopId(@org.springframework.data.repository.query.Param("ownerId") Long ownerId,
            @org.springframework.data.repository.query.Param("shopId") Long shopId);
}
