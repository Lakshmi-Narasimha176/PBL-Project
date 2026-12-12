package com.smartstock.market;

import com.smartstock.auth.ShopOwnerPrincipal;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/market-prices")
public class MarketPriceController {
    private final MarketPriceService service;
    public MarketPriceController(MarketPriceService service){this.service=service;}
    @GetMapping public List<MarketPriceResponse> history(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam String commodity,@RequestParam String marketArea,@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to){return service.history(owner,commodity,marketArea,from,to);}
    @GetMapping("/locations") public List<MarketLocationResponse> locations(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam String commodity){return service.locations(owner,commodity);}
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public MarketPriceResponse create(@AuthenticationPrincipal ShopOwnerPrincipal owner,@Valid @RequestBody MarketPriceRequest request){return service.create(owner,request);}
    @PostMapping("/import") public Map<String,Integer> importCsv(@AuthenticationPrincipal ShopOwnerPrincipal owner,@RequestParam("file") MultipartFile file){
        try{return Map.of("importedCount",service.importCsv(owner,new String(file.getBytes(),java.nio.charset.StandardCharsets.UTF_8)));}
        catch(java.io.IOException error){throw new IllegalArgumentException("CSV upload could not be read.");}
    }
    @PostMapping("/sync-agmarknet") public Map<String,Integer> syncAgmarknet(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam String state,@RequestParam String district,@RequestParam String commodity){
        return Map.of("importedCount",service.syncAgmarknet(owner,state,district,commodity));
    }
}
