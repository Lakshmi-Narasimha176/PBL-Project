package com.smartstock.repositories;

import java.util.List;
import java.util.Optional;
import com.smartstock.entities.Supplier;
import org.springframework.data.repository.Repository;

public interface SupplierRepository extends Repository<Supplier, Long> {
    Optional<Supplier> findByShop_IdAndId(Long shopId, Long id);

    List<Supplier> findAllByShop_IdOrderByNameAsc(Long shopId);

    boolean existsByShop_IdAndNameIgnoreCase(Long shopId, String name);

    boolean existsByShop_IdAndNameIgnoreCaseAndIdNot(Long shopId, String name, Long exceptId);

    Supplier save(Supplier supplier);
}
