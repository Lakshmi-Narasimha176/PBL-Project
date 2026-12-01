package com.smartstock.repositories;

import java.util.List;
import java.util.Optional;
import com.smartstock.entities.Sale;
import org.springframework.data.repository.Repository;

public interface SaleRepository extends Repository<Sale, Long> {
    Optional<Sale> findByShop_IdAndId(Long shopId, Long id);

    List<Sale> findAllByShop_IdOrderBySoldAtDesc(Long shopId);

    Sale save(Sale sale);
}
