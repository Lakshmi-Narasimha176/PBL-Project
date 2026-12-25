package com.smartstock.repositories;

import com.smartstock.entities.RefundTransaction;
import com.smartstock.entities.SaleReturn;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface RefundTransactionRepository extends Repository<RefundTransaction, Long> {
    RefundTransaction save(RefundTransaction transaction);
    Optional<RefundTransaction> findByShop_IdAndSaleReturn_Id(Long shopId, Long saleReturnId);
    Optional<RefundTransaction> findByShop_IdAndIdempotencyKey(Long shopId, String idempotencyKey);
    List<RefundTransaction> findAllByShop_IdOrderByRecordedAtDescIdDesc(Long shopId);
    List<RefundTransaction> findAllByShop_IdAndStatusOrderByRecordedAtDescIdDesc(Long shopId, SaleReturn.ReturnStatus status);
    List<RefundTransaction> findAllByShop_IdAndSale_IdOrderByRecordedAtDescIdDesc(Long shopId, Long saleId);
}
