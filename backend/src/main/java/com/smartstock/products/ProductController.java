package com.smartstock.products;

import com.smartstock.auth.ShopOwnerPrincipal;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/api/v1/products")
public class ProductController {
    private final ProductCatalogService productCatalogService;

    public ProductController(ProductCatalogService productCatalogService) {
        this.productCatalogService = productCatalogService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse createProduct(
            @AuthenticationPrincipal ShopOwnerPrincipal principal,
            @Valid @RequestBody CreateProductRequest request) {
        return productCatalogService.createProduct(principal, request);
    }

    @GetMapping
    public List<ProductResponse> listProducts(
            @AuthenticationPrincipal ShopOwnerPrincipal principal,
            @RequestParam(required = false) String search) {
        return productCatalogService.listProducts(principal, search);
    }

    @GetMapping("/{productId}")
    public ProductResponse getProduct(
            @AuthenticationPrincipal ShopOwnerPrincipal principal,
            @PathVariable Long productId) {
        return productCatalogService.getProduct(principal, productId);
    }

    @PutMapping("/{productId}")
    public ProductResponse updateProduct(
            @AuthenticationPrincipal ShopOwnerPrincipal principal,
            @PathVariable Long productId,
            @Valid @RequestBody UpdateProductRequest request) {
        return productCatalogService.updateProduct(principal, productId, request);
    }

    @PutMapping("/{productId}/market-commodity")
    public ProductResponse mapMarketCommodity(@AuthenticationPrincipal ShopOwnerPrincipal principal,
            @PathVariable Long productId, @Valid @RequestBody MarketCommodityMappingRequest request) {
        return productCatalogService.mapMarketCommodity(principal, productId, request.commodity());
    }

    @PatchMapping("/{productId}/deactivate")
    public ProductResponse deactivateProduct(
            @AuthenticationPrincipal ShopOwnerPrincipal principal,
            @PathVariable Long productId) {
        return productCatalogService.deactivateProduct(principal, productId);
    }
}
