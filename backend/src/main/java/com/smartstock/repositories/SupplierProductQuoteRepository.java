package com.smartstock.repositories;

import com.smartstock.entities.SupplierProductQuote;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface SupplierProductQuoteRepository extends Repository<SupplierProductQuote, Long> {
    SupplierProductQuote save(SupplierProductQuote quote);
    List<SupplierProductQuote> findAllByShop_IdAndProduct_IdOrderByQuoteDateDesc(Long shopId, Long productId);
    List<SupplierProductQuote> findAllByShop_IdOrderByQuoteDateDesc(Long shopId);
}
