package com.smartstock.repositories;

import com.smartstock.entities.InvoiceDocument;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface InvoiceDocumentRepository extends Repository<InvoiceDocument,Long>{
    InvoiceDocument save(InvoiceDocument document);
    Optional<InvoiceDocument> findByShop_IdAndPurchase_Id(Long shopId,Long purchaseId);
    boolean existsByShop_IdAndSha256(Long shopId,String sha256);
    boolean existsByShop_IdAndPurchase_Id(Long shopId,Long purchaseId);
}
