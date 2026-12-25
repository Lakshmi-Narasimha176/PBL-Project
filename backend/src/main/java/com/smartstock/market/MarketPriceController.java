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
    private final MarketIntelligenceService intelligenceService;
    private final GeminiWebPriceService geminiWebPriceService;

    @org.springframework.beans.factory.annotation.Autowired
    public MarketPriceController(MarketPriceService service, MarketIntelligenceService intelligenceService,
            GeminiWebPriceService geminiWebPriceService) {
        this.service = service;
        this.intelligenceService = intelligenceService;
        this.geminiWebPriceService = geminiWebPriceService;
    }

    public MarketPriceController(MarketPriceService service, MarketIntelligenceService intelligenceService) {
        this(service, intelligenceService, null);
    }

    public MarketPriceController(MarketPriceService service) {
        this(service, null, null);
    }

    @GetMapping public List<MarketPriceResponse> history(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam String commodity,@RequestParam String marketArea,@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to){return service.history(owner,commodity,marketArea,from,to);}
    @GetMapping("/locations") public List<MarketLocationResponse> locations(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam String commodity){return service.locations(owner,commodity);}
    @GetMapping("/product-prices")
    public List<MarketIntelligenceDtos.ProductMarketPriceResponse> productPrices(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(required = false) String search) {
        return intelligenceService == null ? List.of() : intelligenceService.productWisePrices(owner, search);
    }
    @GetMapping("/web-price")
    public GeminiWebPriceService.WebPriceResponse webPrice(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam Long productId) {
        if (geminiWebPriceService == null) {
            throw new IllegalStateException("Gemini web price lookup is not available.");
        }
        return geminiWebPriceService.lookupProductPrice(owner, productId);
    }
    @GetMapping("/discovered-markets")
    public List<MarketLocationResponse> discoveredMarkets(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(required = false) String commodity) {
        return intelligenceService == null ? List.of() : intelligenceService.discoverNearbyMarkets(owner, commodity);
    }
    @GetMapping("/intelligence")
    public MarketIntelligenceDtos.MarketIntelligenceOverviewResponse intelligence(
            @AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return intelligenceService.overview(owner);
    }
    @GetMapping("/providers")
    public List<MarketIntelligenceDtos.MarketProviderStatusResponse> providers(
            @AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return intelligenceService.providerStatuses(owner);
    }
    @PostMapping("/auto-match")
    public List<MarketIntelligenceDtos.ProductCommodityMatchResponse> autoMatch(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(defaultValue = "true") boolean apply) {
        return intelligenceService.autoMatchProducts(owner, apply);
    }
    @PostMapping("/sync-all")
    public MarketIntelligenceDtos.MarketSyncSummaryResponse syncAll(
            @AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return intelligenceService.syncAllSources(owner, "MANUAL");
    }
    @PostMapping("/bulletins") @ResponseStatus(HttpStatus.CREATED)
    public MarketIntelligenceDtos.MarketBulletinResponse createBulletin(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @Valid @RequestBody MarketIntelligenceDtos.MarketBulletinRequest request) {
        return intelligenceService.createBulletin(owner, request);
    }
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
