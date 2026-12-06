package com.smartstock.purchases;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Supplier;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.SupplierRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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

@RestController
@RequestMapping("/api/v1/suppliers")
public class SupplierController {
    private final SupplierRepository suppliers;
    private final ShopRepository shops;
    private final PurchaseService purchases;
    private final SupplierStatusService supplierStatus;

    public SupplierController(SupplierRepository suppliers, ShopRepository shops, PurchaseService purchases,
            SupplierStatusService supplierStatus) {
        this.suppliers = suppliers;
        this.shops = shops;
        this.purchases = purchases;
        this.supplierStatus = supplierStatus;
    }

    @GetMapping
    public List<SupplierResponse> list(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return suppliers.findAllByShop_IdOrderByNameAsc(owner.shopId()).stream().map(this::response).toList();
    }

    @GetMapping("/{supplierId}")
    public SupplierResponse get(@AuthenticationPrincipal ShopOwnerPrincipal owner, @PathVariable Long supplierId) {
        return response(find(owner.shopId(), supplierId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SupplierResponse create(
            @AuthenticationPrincipal ShopOwnerPrincipal owner, @Valid @RequestBody SupplierRequest request) {
        var shop = shops.findByIdAndOwner_Id(owner.shopId(), owner.ownerId())
                .orElseThrow(PurchaseNotFoundException::new);
        ensureUnique(owner.shopId(), request.name(), null);
        Supplier supplier = suppliers.save(new Supplier(shop, clean(request.name()), clean(request.contactPerson()),
                clean(request.phoneNumber()), clean(request.emailAddress()), clean(request.fullAddress()),
                clean(request.city()), clean(request.state()), clean(request.pinCode()),
                clean(request.productsSupplied()), clean(request.paymentTerms()), clean(request.additionalNotes())));
        return response(supplier);
    }

    @PutMapping("/{supplierId}")
    public SupplierResponse update(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long supplierId, @Valid @RequestBody SupplierRequest request) {
        Supplier supplier = find(owner.shopId(), supplierId);
        ensureUnique(owner.shopId(), request.name(), supplierId);
        supplier.update(clean(request.name()), clean(request.contactPerson()), clean(request.phoneNumber()),
                clean(request.emailAddress()), clean(request.fullAddress()), clean(request.city()), clean(request.state()),
                clean(request.pinCode()), clean(request.productsSupplied()), clean(request.paymentTerms()),
                clean(request.additionalNotes()));
        return response(suppliers.save(supplier));
    }

    @PatchMapping("/{supplierId}/status")
    public SupplierResponse setStatus(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long supplierId, @Valid @RequestBody SupplierStatusRequest request) {
        return response(supplierStatus.setActive(owner, supplierId, request.active()));
    }

    @GetMapping("/{supplierId}/purchases")
    public Page<PurchaseResponse> purchaseHistory(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long supplierId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidPurchaseException("Provide valid supplier purchase pagination values.");
        }
        return purchases.listSupplierHistory(owner, supplierId, PageRequest.of(page, size));
    }

    private Supplier find(Long shopId, Long supplierId) {
        return suppliers.findByShop_IdAndId(shopId, supplierId).orElseThrow(SupplierNotFoundException::new);
    }

    private void ensureUnique(Long shopId, String name, Long exceptId) {
        String normalized = clean(name);
        boolean duplicate = exceptId == null
                ? suppliers.existsByShop_IdAndNameIgnoreCase(shopId, normalized)
                : suppliers.existsByShop_IdAndNameIgnoreCaseAndIdNot(shopId, normalized, exceptId);
        if (duplicate) throw new DuplicateSupplierException();
    }

    private SupplierResponse response(Supplier s) {
        return new SupplierResponse(s.getId(), s.getName(), s.getContactPerson(), s.getPhoneNumber(),
                s.getEmailAddress(), s.getFullAddress(), s.getCity(), s.getState(), s.getPinCode(),
                s.getProductsSupplied(), s.getPaymentTerms(), s.getAdditionalNotes(), s.isActive(), s.getCreatedAt());
    }

    private static String clean(String value) { return value == null ? "" : value.trim(); }

    public record SupplierRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 150) String contactPerson,
            @NotBlank @Pattern(regexp = "^(?:\\+91[- ]?)?[6-9]\\d{9}$") String phoneNumber,
            @NotBlank @Email @Size(max = 254) String emailAddress,
            @Size(max = 255) String fullAddress,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Pattern(regexp = "^[1-9]\\d{5}$") String pinCode,
            @Size(max = 500) String productsSupplied,
            @Size(max = 64) String paymentTerms,
            @Size(max = 1000) String additionalNotes) { }

    public record SupplierStatusRequest(boolean active) { }
    public record SupplierResponse(Long id, String name, String contactPerson, String phoneNumber,
            String emailAddress, String fullAddress, String city, String state, String pinCode,
            String productsSupplied, String paymentTerms, String additionalNotes, boolean active, Instant createdAt) { }
}
