package com.smartstock.sales;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.SaleReturn;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ReturnsController {
    private final ReturnService service;

    public ReturnsController(ReturnService service) {
        this.service = service;
    }

    @PostMapping("/sales/{saleId}/returns")
    @ResponseStatus(HttpStatus.CREATED)
    public ReturnDtos.SaleReturnResponse createReturn(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long saleId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ReturnDtos.CreateReturnRequest request) {
        return service.createReturn(owner, saleId, request, idempotencyKey);
    }

    @GetMapping("/sales/{saleId}/returns")
    public List<ReturnDtos.SaleReturnResponse> listBySale(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long saleId) {
        return service.listBySale(owner, saleId);
    }

    @GetMapping("/returns")
    public List<ReturnDtos.SaleReturnResponse> listAll(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(required = false) SaleReturn.ReturnStatus status) {
        return service.listAll(owner, status);
    }

    @GetMapping("/returns/{returnId}")
    public ReturnDtos.SaleReturnResponse get(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long returnId) {
        return service.get(owner, returnId);
    }

    @PostMapping("/returns/{returnId}/approve")
    public ReturnDtos.SaleReturnResponse approve(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long returnId) {
        return service.approve(owner, returnId);
    }

    @PostMapping("/returns/{returnId}/reject")
    public ReturnDtos.SaleReturnResponse reject(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long returnId,
            @Valid @RequestBody ReturnDtos.RejectReturnRequest request) {
        return service.reject(owner, returnId, request);
    }

    @PostMapping("/returns/{returnId}/settle")
    public ReturnDtos.SaleReturnResponse settle(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long returnId,
            @Valid @RequestBody(required = false) ReturnDtos.SettleReturnRequest request) {
        return service.settle(owner, returnId, request);
    }

    @GetMapping("/refunds")
    public List<ReturnDtos.RefundTransactionResponse> listRefunds(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(required = false) SaleReturn.ReturnStatus status,
            @RequestParam(required = false) Long saleId) {
        return service.listRefunds(owner, status, saleId);
    }

    @GetMapping("/quarantined-stock")
    public List<ReturnDtos.QuarantinedItemResponse> listQuarantined(
            @AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return service.listQuarantined(owner);
    }
}
