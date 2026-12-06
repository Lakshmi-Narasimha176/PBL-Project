package com.smartstock.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.smartstock.entities.Supplier;

public interface SupplierRepository extends Repository<Supplier, Long> {
    Optional<Supplier> findByShop_IdAndId(Long shopId, Long id);

    List<Supplier> findAllByShop_IdOrderByNameAsc(Long shopId);

    @Query("select s from Supplier s where s.shop.id = :shopId "
            + "and (:search is null or lower(s.name) like lower(concat('%', :search, '%')) "
            + "or lower(coalesce(s.phoneNumber, '')) like lower(concat('%', :search, '%')) "
            + "or lower(coalesce(s.emailAddress, '')) like lower(concat('%', :search, '%'))) "
            + "and (:active is null or s.active = :active) order by s.name asc")
    List<Supplier> search(@Param("shopId") Long shopId, @Param("search") String search,
            @Param("active") Boolean active);

    Optional<Supplier> findByShop_IdAndNameIgnoreCase(Long shopId, String name);

    Supplier save(Supplier supplier);
}
