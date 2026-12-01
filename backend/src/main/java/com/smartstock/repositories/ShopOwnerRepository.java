package com.smartstock.repositories;

import java.util.Optional;
import com.smartstock.entities.ShopOwner;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShopOwnerRepository extends JpaRepository<ShopOwner, Long> {
    boolean existsByEmail(String email);

    Optional<ShopOwner> findByEmail(String email);

    Optional<ShopOwner> findByIdAndShop_Id(Long id, Long shopId);
}
