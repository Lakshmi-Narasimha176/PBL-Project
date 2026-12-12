package com.smartstock.entities;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity @Table(name="invoice_documents")
public class InvoiceDocument {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="shop_id",nullable=false) private Shop shop;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="purchase_id",nullable=false) private Purchase purchase;
    @Column(name="storage_key",nullable=false,length=36) private String storageKey;
    @Column(name="original_filename",nullable=false,length=255) private String originalFilename;
    @Column(name="content_type",nullable=false,length=64) private String contentType;
    @Column(name="file_size",nullable=false) private long fileSize;
    @Column(name="sha256",nullable=false,length=64) private String sha256;
    @CreationTimestamp @Column(name="uploaded_at",nullable=false,updatable=false,columnDefinition="TIMESTAMP(6)") private Instant uploadedAt;
    protected InvoiceDocument(){}
    public InvoiceDocument(Shop shop,Purchase purchase,String storageKey,String originalFilename,String contentType,long fileSize,String sha256){this.shop=shop;this.purchase=purchase;this.storageKey=storageKey;this.originalFilename=originalFilename;this.contentType=contentType;this.fileSize=fileSize;this.sha256=sha256;}
    public String getStorageKey(){return storageKey;} public String getOriginalFilename(){return originalFilename;} public String getContentType(){return contentType;} public long getFileSize(){return fileSize;} public String getSha256(){return sha256;} public Instant getUploadedAt(){return uploadedAt;}
}
