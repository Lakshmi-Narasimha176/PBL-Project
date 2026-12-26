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
    private final com.smartstock.purchases.SupplierQuoteService supplierQuoteService;

    @org.springframework.beans.factory.annotation.Autowired
    public MarketPriceController(MarketPriceService service, MarketIntelligenceService intelligenceService,
            GeminiWebPriceService geminiWebPriceService,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            com.smartstock.purchases.SupplierQuoteService supplierQuoteService) {
        this.service = service;
        this.intelligenceService = intelligenceService;
        this.geminiWebPriceService = geminiWebPriceService;
        this.supplierQuoteService = supplierQuoteService;
    }

    public MarketPriceController(MarketPriceService service, MarketIntelligenceService intelligenceService,
            GeminiWebPriceService geminiWebPriceService) {
        this(service, intelligenceService, geminiWebPriceService, null);
    }

    public MarketPriceController(MarketPriceService service, MarketIntelligenceService intelligenceService) {
        this(service, intelligenceService, null, null);
    }

    public MarketPriceController(MarketPriceService service) {
        this(service, null, null, null);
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
    @GetMapping("/intraday-comparison")
    public MarketIntelligenceDtos.IntradayPriceComparisonResponse intradayComparison(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam Long productId) {
        if (intelligenceService == null) {
            throw new IllegalStateException("Market intelligence service is not available.");
        }
        List<MarketIntelligenceDtos.ProductMarketPriceResponse> productList = intelligenceService.productWisePrices(owner, null);
        MarketIntelligenceDtos.ProductMarketPriceResponse productRow = productList.stream()
                .filter(p -> productId.equals(p.productId()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Product not found for this shop."));

        List<MarketIntelligenceDtos.IntradaySupplierQuotePoint> quotePoints = new java.util.ArrayList<>();
        if (supplierQuoteService != null) {
            for (var q : supplierQuoteService.list(owner, productId)) {
                String freshness = q.stale() ? "STALE" : "RECENT";
                quotePoints.add(new MarketIntelligenceDtos.IntradaySupplierQuotePoint(
                        q.supplierId(), q.supplierName(), q.unitPrice(), q.unit(), "INR",
                        q.leadTimeDays(), q.quoteDate(), q.validUntil(), q.stale(), freshness));
            }
        }

        List<MarketIntelligenceDtos.IntradayMarketObservationPoint> obsPoints = new java.util.ArrayList<>();
        java.math.BigDecimal changePercent = null;
        if (productRow.mappedCommodity() != null && productRow.marketArea() != null) {
            List<MarketPriceResponse> history = service.history(owner, productRow.mappedCommodity(),
                    productRow.marketArea(), null, null);
            for (MarketPriceResponse row : history.stream().limit(10).toList()) {
                if (changePercent == null && row.changePercent() != null) {
                    changePercent = row.changePercent();
                }
                String src = row.source() == null ? "" : row.source().toLowerCase(java.util.Locale.ROOT);
                boolean isGemini = src.contains("gemini web search");
                String freshness = row.stale() ? "STALE"
                        : src.contains("ceda") ? "HISTORICAL"
                        : src.contains("agmarknet") ? "DAILY_MARKET"
                        : isGemini ? "RECENT"
                        : "RECENT";
                String verification = src.contains("agmarknet") || src.contains("ceda")
                        ? "VERIFIED_OFFICIAL"
                        : isGemini ? "VERIFIED_WEB_SOURCE" : "OWNER_OBSERVED";
                obsPoints.add(new MarketIntelligenceDtos.IntradayMarketObservationPoint(
                        row.marketName(), row.marketArea(), row.state(), row.price(),
                        row.normalizedPrice(), row.unit(), row.normalizedUnit(),
                        row.currency() == null ? "INR" : row.currency(),
                        row.priceDate(), row.sourceTimestamp(), row.source(),
                        verification, freshness));
            }
        } else if (productRow.observationDate() != null) {
            String freshness = productRow.stale() ? "STALE" : "DAILY_MARKET";
            obsPoints.add(new MarketIntelligenceDtos.IntradayMarketObservationPoint(
                    productRow.marketName(), productRow.marketArea(), productRow.state(),
                    productRow.modalPrice(), productRow.normalizedModalPrice(),
                    productRow.sourceUnit(), productRow.normalizedUnit(),
                    productRow.currency() == null ? "INR" : productRow.currency(),
                    productRow.observationDate(), productRow.sourceTimestamp(),
                    productRow.source(), "VERIFIED_OFFICIAL", freshness));
        }

        List<java.math.BigDecimal> comparable = new java.util.ArrayList<>();
        for (var q : quotePoints) {
            if (!q.stale() && q.unitPrice() != null && q.unitPrice().signum() > 0) comparable.add(q.unitPrice());
        }
        for (var o : obsPoints) {
            if (!"STALE".equals(o.freshnessStatus()) && o.normalizedPrice() != null
                    && o.normalizedUnit() != null && o.normalizedUnit().equalsIgnoreCase(productRow.unit())) {
                comparable.add(o.normalizedPrice());
            }
        }
        java.math.BigDecimal lowest = comparable.stream().min(java.math.BigDecimal::compareTo).orElse(null);
        java.math.BigDecimal highest = comparable.stream().max(java.math.BigDecimal::compareTo).orElse(null);
        java.math.BigDecimal savings = (lowest != null && highest != null) ? highest.subtract(lowest) : null;

        String overallFreshness = quotePoints.stream().anyMatch(q -> !q.stale()) ? "RECENT"
                : obsPoints.stream().anyMatch(o -> "DAILY_MARKET".equals(o.freshnessStatus())) ? "DAILY_MARKET"
                : obsPoints.stream().anyMatch(o -> "HISTORICAL".equals(o.freshnessStatus())) ? "HISTORICAL"
                : (!obsPoints.isEmpty() || !quotePoints.isEmpty()) ? "STALE"
                : "UNAVAILABLE";

        return new MarketIntelligenceDtos.IntradayPriceComparisonResponse(
                productRow.productId(), productRow.productName(), productRow.unit(),
                productRow.mappedCommodity(), overallFreshness,
                lowest, highest, savings, changePercent, quotePoints, obsPoints);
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
