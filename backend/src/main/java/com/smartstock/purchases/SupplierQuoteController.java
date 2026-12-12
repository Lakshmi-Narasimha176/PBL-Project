package com.smartstock.purchases;

import com.smartstock.auth.ShopOwnerPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/supplier-quotes")
public class SupplierQuoteController {
    private final SupplierQuoteService service;
    public SupplierQuoteController(SupplierQuoteService service) { this.service = service; }

    @GetMapping
    public List<SupplierQuoteResponse> list(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(required = false) Long productId) {
        return service.list(owner, productId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SupplierQuoteResponse create(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @Valid @RequestBody SupplierQuoteRequest request) {
        return service.create(owner, request);
    }
}
