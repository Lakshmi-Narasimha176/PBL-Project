package com.smartstock.sales.returns;

import com.smartstock.auth.ShopOwnerPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.context.annotation.Profile;

import static com.smartstock.sales.returns.ReturnDtos.*;

@RestController
@Profile("legacy-returns")
@RequestMapping("/api/v1")
public class ReturnController {
    private final ReturnService returns;
    public ReturnController(ReturnService returns) { this.returns=returns; }

    @GetMapping("/sales/{saleId}/returns")
    public List<Response> list(@AuthenticationPrincipal ShopOwnerPrincipal owner,@PathVariable long saleId){return returns.list(owner,saleId);}

    @PostMapping("/sales/{saleId}/returns") @ResponseStatus(HttpStatus.CREATED)
    public Response request(@AuthenticationPrincipal ShopOwnerPrincipal owner,@PathVariable long saleId,
            @RequestHeader("Idempotency-Key") String key,@Valid @RequestBody Request request){return returns.request(owner,saleId,key,request);}

    @PostMapping("/sales/returns/{returnId}/approve")
    public Response approve(@AuthenticationPrincipal ShopOwnerPrincipal owner,@PathVariable long returnId,
            @RequestHeader("Idempotency-Key") String key,@Valid @RequestBody Approval approval){return returns.approve(owner,returnId,approval,key);}

    @PostMapping("/sales/returns/{returnId}/reject")
    public Response reject(@AuthenticationPrincipal ShopOwnerPrincipal owner,@PathVariable long returnId,
            @Valid @RequestBody Decision decision){return returns.reject(owner,returnId,decision);}

    @PostMapping("/sales/refunds/{refundId}/settle")
    public Refund settle(@AuthenticationPrincipal ShopOwnerPrincipal owner,@PathVariable long refundId,
            @RequestHeader("Idempotency-Key") String key,@Valid @RequestBody Settlement settlement){return returns.settle(owner,refundId,settlement,key);}

    @PostMapping("/sales/refunds/{refundId}/fail")
    public Refund fail(@AuthenticationPrincipal ShopOwnerPrincipal owner,@PathVariable long refundId,
            @Valid @RequestBody Decision reason){return returns.fail(owner,refundId,reason);}
}
