package com.smartstock.purchases;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.InvoiceDocument;
import com.smartstock.entities.Purchase;
import com.smartstock.repositories.InvoiceDocumentRepository;
import com.smartstock.repositories.PurchaseRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class InvoiceDocumentService {
    private static final long MAX_BYTES=20L*1024*1024;
    private final PurchaseRepository purchases; private final InvoiceDocumentRepository documents; private final Path root; private final String configuredKey;
    public InvoiceDocumentService(PurchaseRepository purchases,InvoiceDocumentRepository documents,
            @Value("${smartstock.invoice.storage-directory:./private-invoices}") String storageDirectory,
            @Value("${smartstock.invoice.encryption-key:}") String configuredKey){
        this.purchases=purchases;this.documents=documents;this.root=Path.of(storageDirectory).toAbsolutePath().normalize();
        this.configuredKey=configuredKey;
    }
    @Transactional
    public InvoiceDocumentResponse store(ShopOwnerPrincipal owner,Long purchaseId,MultipartFile file){
        if(file==null||file.isEmpty()||file.getSize()>MAX_BYTES)throw new IllegalArgumentException("Invoice file must be between 1 byte and 20 MB.");
        Purchase purchase=purchases.findByShop_IdAndId(owner.shopId(),purchaseId).orElseThrow(PurchaseNotFoundException::new);
        if(documents.findByShop_IdAndPurchase_Id(owner.shopId(),purchaseId).isPresent())throw new DuplicateInvoiceException();
        try{
            byte[] data=file.getBytes(); String type=detectType(data);
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
            if(documents.existsByShop_IdAndSha256(owner.shopId(),hash))throw new DuplicateInvoiceException();
            String key=UUID.randomUUID().toString(); Path target=root.resolve(key).normalize();
            if(!target.startsWith(root))throw new IllegalStateException("Invalid storage key.");
            Files.createDirectories(root); Files.write(target,encrypt(data));
            String original=Path.of(file.getOriginalFilename()==null?"invoice":file.getOriginalFilename()).getFileName().toString()
                    .replaceAll("[^A-Za-z0-9._ -]","_");
            InvoiceDocument document=documents.save(new InvoiceDocument(purchase.getShop(),purchase,key,original,type,data.length,hash));
            return new InvoiceDocumentResponse(purchaseId,original,type,data.length,hash,document.getUploadedAt());
        }catch(DuplicateInvoiceException|IllegalArgumentException|IllegalStateException error){throw error;}catch(Exception error){throw new IllegalStateException("Invoice could not be stored securely.");}
    }
    @Transactional(readOnly=true)
    public DownloadedInvoice download(ShopOwnerPrincipal owner,Long purchaseId){
        InvoiceDocument doc=documents.findByShop_IdAndPurchase_Id(owner.shopId(),purchaseId).orElseThrow(PurchaseNotFoundException::new);
        Path path=root.resolve(doc.getStorageKey()).normalize(); if(!path.startsWith(root))throw new IllegalStateException("Invalid invoice storage key.");
        if(!Files.exists(path))throw new IllegalStateException("Stored invoice file is unavailable.");
        try {
            byte[] clear=decrypt(Files.readAllBytes(path));
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(clear));
            if(!hash.equals(doc.getSha256()))throw new IllegalStateException("Stored invoice integrity check failed.");
            Resource resource=new org.springframework.core.io.ByteArrayResource(clear);
            return new DownloadedInvoice(doc,resource);
        }catch(IllegalStateException error){throw error;}catch(Exception error){throw new IllegalStateException("Stored invoice could not be decrypted.");}
    }
    private byte[] encrypt(byte[] clear) throws Exception {
        javax.crypto.Cipher cipher=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        byte[] nonce=new byte[12];new java.security.SecureRandom().nextBytes(nonce);
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE,encryptionKey(),new javax.crypto.spec.GCMParameterSpec(128,nonce));
        byte[] encrypted=cipher.doFinal(clear);byte[] output=java.util.Arrays.copyOf(nonce,nonce.length+encrypted.length);
        System.arraycopy(encrypted,0,output,nonce.length,encrypted.length);return output;
    }
    private byte[] decrypt(byte[] stored) throws Exception {
        if(stored.length<29)throw new IllegalStateException("Stored invoice data is invalid.");
        byte[] nonce=java.util.Arrays.copyOfRange(stored,0,12);byte[] encrypted=java.util.Arrays.copyOfRange(stored,12,stored.length);
        javax.crypto.Cipher cipher=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE,encryptionKey(),new javax.crypto.spec.GCMParameterSpec(128,nonce));return cipher.doFinal(encrypted);
    }
    private javax.crypto.SecretKey encryptionKey(){
        if(configuredKey==null||configuredKey.isBlank())throw new IllegalStateException("Configure INVOICE_ENCRYPTION_KEY with a base64-encoded 256-bit key before storing invoices.");
        try { byte[] key=java.util.Base64.getDecoder().decode(configuredKey);if(key.length!=32)throw new IllegalArgumentException();return new javax.crypto.spec.SecretKeySpec(key,"AES"); }
        catch(IllegalArgumentException invalid){throw new IllegalStateException("INVOICE_ENCRYPTION_KEY must be valid base64 for exactly 32 bytes.");}
    }
    private static String detectType(byte[] bytes){
        if(bytes.length>=5&&bytes[0]=='%'&&bytes[1]=='P'&&bytes[2]=='D'&&bytes[3]=='F'&&bytes[4]=='-')return "application/pdf";
        if(bytes.length>=3&&(bytes[0]&255)==255&&(bytes[1]&255)==216&&(bytes[2]&255)==255)return "image/jpeg";
        byte[] png={(byte)137,80,78,71,13,10,26,10}; if(bytes.length>=8&&java.util.Arrays.equals(java.util.Arrays.copyOf(bytes,8),png))return "image/png";
        throw new IllegalArgumentException("Only valid PDF, JPEG, and PNG invoice files are accepted.");
    }
    public record DownloadedInvoice(InvoiceDocument document,Resource resource){}
}
