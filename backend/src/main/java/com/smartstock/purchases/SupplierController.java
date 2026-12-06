package com.smartstock.purchases;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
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

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Supplier;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.SupplierRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1/suppliers")
public class SupplierController {
    private final SupplierRepository suppliers;
    private final ShopRepository shops;
    private final PurchaseRepository purchases;

    public SupplierController(SupplierRepository suppliers, ShopRepository shops, PurchaseRepository purchases) {
        this.suppliers = suppliers;
        this.shops = shops;
        this.purchases = purchases;
    }

    @GetMapping
    public List<SupplierResponse> list(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active) {
        String query = search == null || search.isBlank() ? null : search.trim();
        return suppliers.search(owner.shopId(), query, active).stream().map(this::response).toList();
    }

    @GetMapping("/{supplierId}")
    public SupplierResponse get(@AuthenticationPrincipal ShopOwnerPrincipal owner, @PathVariable Long supplierId) {
        return response(find(owner.shopId(), supplierId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public SupplierResponse create(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @Valid @RequestBody SupplierRequest request) {
        var shop = shops.findByIdAndOwner_Id(owner.shopId(), owner.ownerId())
                .orElseThrow(PurchaseNotFoundException::new);
        String name = request.name().trim();
        ensureUnique(owner.shopId(), name, null);
        Supplier supplier = new Supplier(shop, name);
        supplier.update(name, clean(request.contactPerson()), clean(request.phoneNumber()), clean(request.emailAddress()),
                clean(request.fullAddress()), clean(request.city()), clean(request.state()), clean(request.pinCode()),
                clean(request.productsSupplied()), clean(request.paymentTerms()), clean(request.additionalNotes()));
        supplier.setActive(request.active());
        return response(suppliers.save(supplier));
    }

    @PutMapping("/{supplierId}")
    @Transactional
    public SupplierResponse update(@AuthenticationPrincipal ShopOwnerPrincipal owner, @PathVariable Long supplierId,
            @Valid @RequestBody SupplierRequest request) {
        Supplier supplier = find(owner.shopId(), supplierId);
        String name = request.name().trim();
        ensureUnique(owner.shopId(), name, supplierId);
        supplier.update(name, clean(request.contactPerson()), clean(request.phoneNumber()), clean(request.emailAddress()),
                clean(request.fullAddress()), clean(request.city()), clean(request.state()), clean(request.pinCode()),
                clean(request.productsSupplied()), clean(request.paymentTerms()), clean(request.additionalNotes()));
        supplier.setActive(request.active());
        return response(suppliers.save(supplier));
    }

    @PatchMapping("/{supplierId}/status")
    @Transactional
    public SupplierResponse setStatus(@AuthenticationPrincipal ShopOwnerPrincipal owner, @PathVariable Long supplierId,
            @Valid @RequestBody SupplierStatusRequest request) {
        Supplier supplier = find(owner.shopId(), supplierId);
        supplier.setActive(request.active());
        return response(suppliers.save(supplier));
    }

    @GetMapping("/{supplierId}/purchases")
    public Page<PurchaseSummaryResponse> purchaseHistory(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long supplierId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) throw new InvalidPurchaseException("Invalid pagination values.");
        find(owner.shopId(), supplierId);
        return purchases.findAllByShop_IdAndSupplier_IdOrderByPurchasedAtDesc(owner.shopId(), supplierId,
                PageRequest.of(page, size)).map(p -> new PurchaseSummaryResponse(p.getId(), p.getSupplier().getName(),
                p.getInvoiceNumber(), p.getPurchasedAt(), 0, BigDecimal.ZERO, p.getTotalAmount(),
                p.getPaymentStatus(), p.getStatus()));
    }

    private Supplier find(Long shopId, Long supplierId) {
        return suppliers.findByShop_IdAndId(shopId, supplierId)
                .orElseThrow(() -> new InvalidPurchaseException("Supplier not found."));
    }

    private void ensureUnique(Long shopId, String name, Long exceptId) {
        var existing = suppliers.findByShop_IdAndNameIgnoreCase(shopId, name);
        if (existing.isPresent() && !existing.get().getId().equals(exceptId)) {
            throw new InvalidPurchaseException("A supplier with this name already exists.");
        }
    }

    private SupplierResponse response(Supplier supplier) {
        return new SupplierResponse(supplier.getId(), supplier.getName(), supplier.getContactPerson(),
                supplier.getPhoneNumber(), supplier.getEmailAddress(), supplier.getFullAddress(), supplier.getCity(),
                supplier.getState(), supplier.getPinCode(), supplier.getProductsSupplied(), supplier.getPaymentTerms(),
                supplier.getAdditionalNotes(), supplier.isActive(), supplier.getCreatedAt(), supplier.getUpdatedAt());
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record SupplierRequest(@NotBlank @Size(max = 150) String name,
            @Size(max = 150) String contactPerson,
            @Pattern(regexp = "^(\\+91[- ]?)?[6-9][0-9]{9}$|^[0-9]{7,15}$") @Size(max = 32) String phoneNumber,
            @Email @Size(max = 255) String emailAddress,
            @Size(max = 255) String fullAddress,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            @Pattern(regexp = "^[1-9][0-9]{5}$") @Size(max = 20) String pinCode,
            @Size(max = 255) String productsSupplied,
            @Size(max = 255) String paymentTerms,
            @Size(max = 1000) String additionalNotes,
            boolean active) {}

    public record SupplierStatusRequest(boolean active) {}

    public record SupplierResponse(Long id, String name, String contactPerson, String phoneNumber,
            String emailAddress, String fullAddress, String city, String state, String pinCode,
            String productsSupplied, String paymentTerms, String additionalNotes, boolean active,
            java.time.Instant createdAt, java.time.Instant updatedAt) {}
}
