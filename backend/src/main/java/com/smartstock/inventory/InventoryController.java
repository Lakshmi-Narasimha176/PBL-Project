package com.smartstock.inventory;

import com.smartstock.auth.ShopOwnerPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory/products/{productId}")
public class InventoryController {
    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/movements")
    public List<StockMovementResponse> listMovements(
            @AuthenticationPrincipal ShopOwnerPrincipal principal,
            @PathVariable Long productId) {
        return inventoryService.listMovements(principal, productId);
    }

    @PostMapping("/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    public StockMovementResponse adjustStock(
            @AuthenticationPrincipal ShopOwnerPrincipal principal,
            @PathVariable Long productId,
            @Valid @RequestBody StockAdjustmentRequest request) {
        return inventoryService.adjustStock(principal, productId, request);
    }
}
