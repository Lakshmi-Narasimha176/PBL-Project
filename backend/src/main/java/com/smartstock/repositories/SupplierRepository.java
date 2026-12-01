package com.smartstock.repositories;

import java.util.List;
import java.util.Optional;
import com.smartstock.entities.Supplier;
import org.springframework.data.repository.Repository;

public interface SupplierRepository extends Repository<Supplier, Long> {
    Optional<Supplier> findByShop_IdAndId(Long shopId, Long id);

    List<Supplier> findAllByShop_IdOrderByNameAsc(Long shopId);

    Supplier save(Supplier supplier);
}
