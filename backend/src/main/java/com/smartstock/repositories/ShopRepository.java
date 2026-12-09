package com.smartstock.repositories;

import java.util.Optional;
import com.smartstock.entities.Shop;
import org.springframework.data.repository.Repository;

public interface ShopRepository extends Repository<Shop, Long> {
    Optional<Shop> findById(Long id);

    Optional<Shop> findByIdAndOwner_Id(Long id, Long ownerId);

    Shop save(Shop shop);
}
