package com.smartstock.sales;
import com.smartstock.auth.ShopOwnerPrincipal;
import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/sales")
public class SalesController {
    private final SalesService service;
    public SalesController(SalesService service){this.service=service;}
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public SaleResponse create(@AuthenticationPrincipal ShopOwnerPrincipal owner,@Valid @RequestBody SaleRequest request){return service.create(owner,request);}
    @GetMapping public Page<SaleResponse> list(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(required=false) Instant from,@RequestParam(required=false) Instant to,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
        if ((from==null)!=(to==null) || (from!=null && !from.isBefore(to)) || page<0 || size<1 || size>100) throw new InvalidSaleException("Provide a valid date range and pagination values.");
        return service.list(owner,from,to,PageRequest.of(page,size,Sort.by(Sort.Direction.DESC,"soldAt")));
    }
    @GetMapping("/{saleId}") public SaleResponse get(@AuthenticationPrincipal ShopOwnerPrincipal owner,@PathVariable Long saleId){return service.get(owner,saleId);}
    @GetMapping("/summary") public SalesSummary summary(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam Instant from,@RequestParam Instant to){return service.summary(owner,from,to);}
}
