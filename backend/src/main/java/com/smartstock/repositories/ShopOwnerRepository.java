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

    Optional<ShopOwner> findByIdAndShop_Id(Long id, Long shopId);

    @EntityGraph(attributePaths = "shop")
    @Query("select owner from ShopOwner owner")
    List<ShopOwner> findAllWithShop();

    @EntityGraph(attributePaths = "shop")
    @Query("select owner from ShopOwner owner")
    Page<ShopOwner> findAllWithShop(Pageable pageable);
}
