package com.smartstock.repositories;

import java.util.Optional;
import java.util.List;
import com.smartstock.entities.ShopOwner;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ShopOwnerRepository extends JpaRepository<ShopOwner, Long> {
    boolean existsByEmail(String email);

    Optional<ShopOwner> findByEmail(String email);

    Optional<ShopOwner> findByGoogleSubject(String googleSubject);

    Optional<ShopOwner> findByIdAndShop_Id(Long id, Long shopId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select owner from ShopOwner owner where owner.id = :ownerId and owner.shop.id = :shopId")
    Optional<ShopOwner> lockByIdAndShopId(@org.springframework.data.repository.query.Param("ownerId") Long ownerId, @org.springframework.data.repository.query.Param("shopId") Long shopId);

    @EntityGraph(attributePaths = "shop")
    @Query("select owner from ShopOwner owner")
    List<ShopOwner> findAllWithShop();

    @EntityGraph(attributePaths = "shop")
    @Query("select owner from ShopOwner owner")
    Page<ShopOwner> findAllWithShop(Pageable pageable);
}
