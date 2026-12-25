package com.smartstock.purchases;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.InvoiceDocument;
import com.smartstock.entities.Purchase;
import com.smartstock.entities.Shop;
import com.smartstock.repositories.InvoiceDocumentRepository;
import com.smartstock.repositories.PurchaseRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class InvoiceDocumentServiceTest {
    @TempDir Path storage;
    private static final ShopOwnerPrincipal OWNER=new ShopOwnerPrincipal(3L,8L);

    @Test void encryptsInvoiceAtRestAndAllowsOnlyAuthenticatedShopLookup() throws Exception {
        PurchaseRepository purchases=mock(PurchaseRepository.class);InvoiceDocumentRepository docs=mock(InvoiceDocumentRepository.class);
        Purchase purchase=mock(Purchase.class);when(purchase.getShop()).thenReturn(new Shop("Shop","Address"));
        when(purchases.findByShop_IdAndId(8L,5L)).thenReturn(Optional.of(purchase));
        when(docs.findByShop_IdAndPurchase_Id(8L,5L)).thenReturn(Optional.empty());when(docs.existsByShop_IdAndSha256(eq(8L),anyString())).thenReturn(false);
        when(docs.save(any())).thenAnswer(call->call.getArgument(0));
        String key=Base64.getEncoder().encodeToString(new byte[32]);
        InvoiceDocumentService service=new InvoiceDocumentService(purchases,docs,storage.toString(),key);
        byte[] invoice="%PDF-1.7 private invoice".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        service.store(OWNER,5L,new MockMultipartFile("file","invoice.pdf","application/pdf",invoice));
        var capture=org.mockito.ArgumentCaptor.forClass(InvoiceDocument.class);verify(docs).save(capture.capture());
        InvoiceDocument document=capture.getValue();Path stored=storage.resolve(document.getStorageKey());
        assertFalse(java.util.Arrays.equals(invoice,Files.readAllBytes(stored)));
        when(docs.findByShop_IdAndPurchase_Id(8L,5L)).thenReturn(Optional.of(document));
        byte[] downloaded=service.download(OWNER,5L).resource().getContentAsByteArray();
        assertArrayEquals(invoice,downloaded);
        verify(docs, times(2)).findByShop_IdAndPurchase_Id(8L,5L);
    }

    @Test void refusesInvoiceStorageWithoutConfiguredEncryptionKey(){
        PurchaseRepository purchases=mock(PurchaseRepository.class);InvoiceDocumentRepository docs=mock(InvoiceDocumentRepository.class);
        Purchase purchase=mock(Purchase.class);when(purchase.getShop()).thenReturn(new Shop("Shop","Address"));
        when(purchases.findByShop_IdAndId(8L,5L)).thenReturn(Optional.of(purchase));when(docs.findByShop_IdAndPurchase_Id(8L,5L)).thenReturn(Optional.empty());
        when(docs.existsByShop_IdAndSha256(eq(8L),anyString())).thenReturn(false);
        InvoiceDocumentService service=new InvoiceDocumentService(purchases,docs,storage.toString(),"");
        assertThrows(IllegalStateException.class,()->service.store(OWNER,5L,
                new MockMultipartFile("file","invoice.pdf","application/pdf","%PDF-1.7 data".getBytes())));
    }

    @Test void rejectsOversizedAndUnsupportedUploadsBeforeLookingUpPurchase() {
        PurchaseRepository purchases=mock(PurchaseRepository.class);
        InvoiceDocumentRepository docs=mock(InvoiceDocumentRepository.class);
        String key=Base64.getEncoder().encodeToString(new byte[32]);
        InvoiceDocumentService service=new InvoiceDocumentService(purchases,docs,storage.toString(),key);
        assertThrows(IllegalArgumentException.class, () -> service.store(OWNER,5L,
                new MockMultipartFile("file","large.pdf","application/pdf",new byte[20*1024*1024+1])));
        Purchase purchase=mock(Purchase.class);
        when(purchases.findByShop_IdAndId(8L,5L)).thenReturn(Optional.of(purchase));
        when(docs.findByShop_IdAndPurchase_Id(8L,5L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.store(OWNER,5L,
                new MockMultipartFile("file","fake.pdf","application/pdf","plain text".getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        verify(purchases).findByShop_IdAndId(8L,5L);
        verify(docs).findByShop_IdAndPurchase_Id(8L,5L);
        verifyNoMoreInteractions(docs);
    }

    @Test void rejectsCrossShopUploadAndDownloadLookups() {
        PurchaseRepository purchases=mock(PurchaseRepository.class);
        InvoiceDocumentRepository docs=mock(InvoiceDocumentRepository.class);
        when(purchases.findByShop_IdAndId(8L,5L)).thenReturn(Optional.empty());
        when(docs.findByShop_IdAndPurchase_Id(8L,5L)).thenReturn(Optional.empty());
        String key=Base64.getEncoder().encodeToString(new byte[32]);
        InvoiceDocumentService service=new InvoiceDocumentService(purchases,docs,storage.toString(),key);
        assertThrows(PurchaseNotFoundException.class, () -> service.store(OWNER,5L,
                new MockMultipartFile("file","invoice.pdf","application/pdf","%PDF-1.7".getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        assertThrows(PurchaseNotFoundException.class, () -> service.download(OWNER,5L));
        verify(purchases).findByShop_IdAndId(8L,5L);
        verify(docs).findByShop_IdAndPurchase_Id(8L,5L);
    }
}
