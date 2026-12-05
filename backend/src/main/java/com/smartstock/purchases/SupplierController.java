package com.smartstock.purchases;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Supplier;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.SupplierRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/suppliers")
public class SupplierController {
    private final SupplierRepository suppliers;
    private final ShopRepository shops;

    public SupplierController(SupplierRepository suppliers, ShopRepository shops) {
        this.suppliers = suppliers;
        this.shops = shops;
    }

    @GetMapping
    public List<SupplierResponse> list(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return suppliers.findAllByShop_IdOrderByNameAsc(owner.shopId()).stream()
                .map(supplier -> new SupplierResponse(supplier.getId(), supplier.getName()))
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SupplierResponse create(
            @AuthenticationPrincipal ShopOwnerPrincipal owner, @Valid @RequestBody SupplierRequest request) {
        var shop = shops.findByIdAndOwner_Id(owner.shopId(), owner.ownerId())
                .orElseThrow(PurchaseNotFoundException::new);
        Supplier supplier = suppliers.save(new Supplier(shop, request.name().trim()));
        return new SupplierResponse(supplier.getId(), supplier.getName());
    }

    public record SupplierRequest(@NotBlank @Size(max = 150) String name) {
    }

    public record SupplierResponse(Long id, String name) {
    }
}
