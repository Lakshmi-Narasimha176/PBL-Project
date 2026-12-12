package com.smartstock.purchases;
import java.time.Instant;
public record InvoiceDocumentResponse(Long purchaseId,String originalFilename,String contentType,long fileSize,String sha256,Instant uploadedAt){}
