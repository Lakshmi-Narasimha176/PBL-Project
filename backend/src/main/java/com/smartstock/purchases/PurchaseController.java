package com.smartstock.purchases;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.PaymentStatus;
import com.smartstock.entities.PurchaseStatus;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;

@RestController
@RequestMapping("/api/v1/purchases")
public class PurchaseController {
    private final PurchaseService service;
    private final InvoiceDocumentService invoiceDocuments;

    public PurchaseController(PurchaseService service, InvoiceDocumentService invoiceDocuments) {
        this.service = service; this.invoiceDocuments=invoiceDocuments;
    }

    @PostMapping(value="/{purchaseId}/invoice",consumes=org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public InvoiceDocumentResponse uploadInvoice(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long purchaseId,@org.springframework.web.bind.annotation.RequestParam("file") org.springframework.web.multipart.MultipartFile file){
        return invoiceDocuments.store(owner,purchaseId,file);
    }

    @GetMapping("/{purchaseId}/invoice")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> downloadInvoice(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,@PathVariable Long purchaseId){
        var invoice=invoiceDocuments.download(owner,purchaseId); var document=invoice.document();
        return org.springframework.http.ResponseEntity.ok().contentType(org.springframework.http.MediaType.parseMediaType(document.getContentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment().filename(document.getOriginalFilename()).build().toString())
                .body(invoice.resource());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseResponse create(
            @AuthenticationPrincipal ShopOwnerPrincipal owner, @Valid @RequestBody PurchaseRequest request) {
        return service.create(owner, request);
    }

    @PostMapping(value = "/invoice-process", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseResponse processInvoice(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @Valid @RequestPart("request") InvoiceProcessRequest request,
            @RequestPart("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidPurchaseException("An invoice document is required.");
        }
        PurchaseResponse processed = service.processInvoice(owner, request);
        try {
            invoiceDocuments.store(owner, processed.id(), file);
        } catch (RuntimeException storageFailure) {
            throw new InvalidPurchaseException("Invoice was processed but could not be stored safely.");
        }
        return service.get(owner, processed.id());
    }

    @GetMapping
    public Page<PurchaseSummaryResponse> list(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) PurchaseStatus status,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "date_desc") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if ((from == null) != (to == null) || (from != null && !from.isBefore(to))
                || page < 0 || size < 1 || size > 100
                || !Set.of("date_desc", "date_asc", "amount_asc", "amount_desc").contains(sort)) {
            throw new InvalidPurchaseException("Provide a valid date range and pagination values.");
        }
        Pageable pageable = PageRequest.of(page, size);
        return service.list(owner, search, status, paymentStatus, from, to, sort, pageable);
    }

    @GetMapping("/{purchaseId}")
    public PurchaseResponse get(
            @AuthenticationPrincipal ShopOwnerPrincipal owner, @PathVariable Long purchaseId) {
        return service.get(owner, purchaseId);
    }

    @PutMapping("/{purchaseId}")
    public PurchaseResponse updateDraft(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long purchaseId,
            @Valid @RequestBody PurchaseRequest request) {
        return service.updateDraft(owner, purchaseId, request);
    }

    @PostMapping("/{purchaseId}/order")
    public PurchaseResponse order(
            @AuthenticationPrincipal ShopOwnerPrincipal owner, @PathVariable Long purchaseId) {
        return service.markOrdered(owner, purchaseId);
    }

    @PostMapping("/{purchaseId}/receive")
    public PurchaseResponse receive(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long purchaseId,
            @Valid @RequestBody ReceivePurchaseRequest request) {
        return service.receive(owner, purchaseId, request);
    }

    @PostMapping("/{purchaseId}/cancel")
    public PurchaseResponse cancel(
            @AuthenticationPrincipal ShopOwnerPrincipal owner, @PathVariable Long purchaseId) {
        return service.cancel(owner, purchaseId);
    }

    @PatchMapping("/{purchaseId}/payment")
    public PurchaseResponse updatePayment(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long purchaseId,
            @Valid @RequestBody UpdatePurchasePaymentRequest request) {
        return service.updatePayment(owner, purchaseId, request);
    }
}
