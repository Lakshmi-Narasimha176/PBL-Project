package com.smartstock.market;

import com.smartstock.ai.AiClient;
import com.smartstock.ai.AiIntegrationException;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.config.ExternalServiceHttp;
import com.smartstock.entities.FestivalEvent;
import com.smartstock.entities.MarketBulletin;
import com.smartstock.entities.MarketPrice;
import com.smartstock.entities.MarketPricePrediction;
import com.smartstock.entities.MarketSyncLog;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopNotification;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.MarketBulletinRepository;
import com.smartstock.repositories.MarketPricePredictionRepository;
import com.smartstock.repositories.MarketPriceRepository;
import com.smartstock.repositories.MarketSyncLogRepository;
import com.smartstock.repositories.NotificationRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Orchestrates automatic market price collection (AGMARKNET, wholesale feeds, and packaged
 * grocery sources), nearby market discovery, product-to-commodity matching, supply/arrival
 * monitoring, AI anomaly/prediction evaluation, and validation against subsequent prices.
 */
@Service
public class MarketIntelligenceService {
    private static final Pattern PACK_SIZE_TOKENS =
            Pattern.compile("\\b\\d+(?:\\.\\d+)?\\s*(?:kg|g|gm|gms|mg|l|ltr|ml|pc|pcs|pack|packs|unit)\\b",
                    Pattern.CASE_INSENSITIVE);

    private static final Map<String, String> RETAIL_COMMODITY_ALIASES = Map.ofEntries(
            Map.entry("atta", "Wheat"),
            Map.entry("wheat flour", "Wheat"),
            Map.entry("maida", "Wheat"),
            Map.entry("chawal", "Rice"),
            Map.entry("basmati", "Rice"),
            Map.entry("toor dal", "Arhar (Tur/Red Gram)(Whole)"),
            Map.entry("tur dal", "Arhar (Tur/Red Gram)(Whole)"),
            Map.entry("moong dal", "Green Gram (Moong)(Whole)"),
            Map.entry("chana dal", "Bengal Gram (Gram)(Whole)"),
            Map.entry("tamatar", "Tomato"),
            Map.entry("pyaz", "Onion"),
            Map.entry("aloo", "Potato"),
            Map.entry("chini", "Sugar"),
            Map.entry("doodh", "Milk"),
            Map.entry("sarso", "Mustard"),
            Map.entry("mustard oil", "Mustard Oil"),
            Map.entry("sunflower oil", "Sunflower Oil"),
            Map.entry("haldi", "Turmeric"),
            Map.entry("mirch", "Chilli Red"),
            Map.entry("jeera", "Cummin Seed(Jeera)"),
            Map.entry("soybean", "Soyabean"),
            Map.entry("soyabean", "Soyabean"),
            Map.entry("corn", "Maize"),
            Map.entry("sweet corn", "Maize"),
            Map.entry("maize", "Maize"),
            Map.entry("wheat", "Wheat"),
            Map.entry("paddy", "Paddy(Dhan)(Common)"),
            Map.entry("sona masoori", "Rice"),
            Map.entry("boiled rice", "Rice"),
            Map.entry("raw rice", "Rice"),
            Map.entry("jaggery", "Gur(Jaggery)"),
            Map.entry("gur", "Gur(Jaggery)"),
            Map.entry("garlic", "Garlic"),
            Map.entry("ginger", "Ginger(Dry)"),
            Map.entry("green chilli", "Green Chilli"),
            Map.entry("lemon", "Lemon"),
            Map.entry("carrot", "Carrot"),
            Map.entry("cabbage", "Cabbage"),
            Map.entry("cauliflower", "Cauliflower"),
            Map.entry("brinjal", "Brinjal"),
            Map.entry("banana", "Banana"),
            Map.entry("groundnut", "Groundnut"),
            Map.entry("peanut", "Groundnut"),
            Map.entry("black gram", "Black Gram (Urd Beans)(Whole)"),
            Map.entry("urad dal", "Black Gram (Urd Beans)(Whole)"),
            Map.entry("toor", "Arhar (Tur/Red Gram)(Whole)"),
            Map.entry("sugar", "Sugar"),
            Map.entry("milk", "Milk"),
            Map.entry("ghee", "Ghee"));

    private final MarketPriceRepository prices;
    private final MarketBulletinRepository bulletins;
    private final MarketPricePredictionRepository predictions;
    private final MarketSyncLogRepository syncLogs;
    private final ProductRepository products;
    private final ShopOwnerRepository owners;
    private final FestivalEventRepository festivals;
    private final NotificationRepository notifications;
    private final MarketPriceService marketPriceService;
    private final CedaMarketPriceService cedaMarketPriceService;
    private final AiClient aiClient;
    private final String secondaryFeedUrl;
    private final String packagedFeedUrl;
    private final RestClient secondaryClient;
    private final RestClient packagedClient;
    private final RestClient openFoodFactsClient;
    private final RestClient geocoderClient;
    private final boolean openFoodFactsConfigured;
    private final long marketSyncIntervalMs;

    public MarketIntelligenceService(MarketPriceRepository prices, MarketBulletinRepository bulletins,
            MarketPricePredictionRepository predictions, MarketSyncLogRepository syncLogs,
            ProductRepository products, ShopOwnerRepository owners, FestivalEventRepository festivals,
            NotificationRepository notifications, MarketPriceService marketPriceService, AiClient aiClient,
            String secondaryFeedUrl, String packagedFeedUrl, String openFoodFactsUrl,
            String geocodingUrl, String geocodingAgent) {
        this(prices, bulletins, predictions, syncLogs, products, owners, festivals, notifications,
                marketPriceService, aiClient, secondaryFeedUrl, packagedFeedUrl, openFoodFactsUrl,
                geocodingUrl, geocodingAgent, 21_600_000L, null);
    }

    @Autowired
    public MarketIntelligenceService(
            MarketPriceRepository prices,
            MarketBulletinRepository bulletins,
            MarketPricePredictionRepository predictions,
            MarketSyncLogRepository syncLogs,
            ProductRepository products,
            ShopOwnerRepository owners,
            FestivalEventRepository festivals,
            NotificationRepository notifications,
            MarketPriceService marketPriceService,
            @Autowired(required = false) AiClient aiClient,
            @Value("${smartstock.market.secondary-feed-url:}") String secondaryFeedUrl,
            @Value("${smartstock.market.packaged-feed-url:}") String packagedFeedUrl,
            @Value("${smartstock.market.open-food-facts-url:https://world.openfoodfacts.org}") String openFoodFactsUrl,
            @Value("${smartstock.geocoding.base-url:https://nominatim.openstreetmap.org}") String geocodingUrl,
            @Value("${smartstock.geocoding.user-agent:SmartStock/1.0 locality lookup}") String geocodingAgent,
            @Value("${smartstock.market.sync-interval-ms:21600000}") long marketSyncIntervalMs,
            @Autowired(required = false) CedaMarketPriceService cedaMarketPriceService) {
        this.prices = prices;
        this.bulletins = bulletins;
        this.predictions = predictions;
        this.syncLogs = syncLogs;
        this.products = products;
        this.owners = owners;
        this.festivals = festivals;
        this.notifications = notifications;
        this.marketPriceService = marketPriceService;
        this.cedaMarketPriceService = cedaMarketPriceService;
        this.aiClient = aiClient;
        this.secondaryFeedUrl = secondaryFeedUrl == null ? "" : secondaryFeedUrl.trim();
        this.packagedFeedUrl = packagedFeedUrl == null ? "" : packagedFeedUrl.trim();
        this.openFoodFactsConfigured = openFoodFactsUrl != null && !openFoodFactsUrl.isBlank();
        this.marketSyncIntervalMs = Math.max(60_000, marketSyncIntervalMs);
        this.secondaryClient = buildClient(this.secondaryFeedUrl);
        this.packagedClient = buildClient(this.packagedFeedUrl);
        this.openFoodFactsClient = buildClient(openFoodFactsUrl);
        this.geocoderClient = RestClient.builder()
                .baseUrl(geocodingUrl == null || geocodingUrl.isBlank()
                        ? "https://nominatim.openstreetmap.org"
                        : geocodingUrl.trim())
                .defaultHeader("User-Agent", geocodingAgent == null ? "SmartStock/1.0" : geocodingAgent)
                .requestFactory(ExternalServiceHttp.boundedRequestFactory())
                .build();
    }

    @Transactional(readOnly = true)
    public List<MarketIntelligenceDtos.MarketProviderStatusResponse> providerStatuses(ShopOwnerPrincipal owner) {
        List<MarketSyncLog> logs = syncLogs.findTop20ByShop_IdOrderBySyncedAtDesc(owner.shopId());
        List<MarketPrice> observations = prices.findAllByShop_IdOrderByPriceDateDesc(owner.shopId());
        return List.of(
                providerStatus("data.gov.in AGMARKNET", marketPriceService.isDataGovConfigured(), logs, observations),
                providerStatus(CedaMarketPriceService.SOURCE_NAME,
                        cedaMarketPriceService != null && cedaMarketPriceService.configured(), logs, observations),
                providerStatus("Secondary Wholesale Feed", !secondaryFeedUrl.isBlank(), logs, observations),
                providerStatus("Packaged Grocery Feed", !packagedFeedUrl.isBlank(), logs, observations),
                new MarketIntelligenceDtos.MarketProviderStatusResponse("Open Food Facts Metadata",
                        "METADATA_ONLY_NOT_A_PRICE_FEED", openFoodFactsConfigured, null, null, null, null,
                        "Product catalogue enrichment only; no price observations are imported from this source."));
    }

    private MarketIntelligenceDtos.MarketProviderStatusResponse providerStatus(String provider, boolean configured,
            List<MarketSyncLog> logs, List<MarketPrice> observations) {
        MarketSyncLog latest = logs.stream().filter(log -> log.getSourceName().equalsIgnoreCase(provider))
                .findFirst().orElse(null);
        MarketSyncLog success = logs.stream().filter(log -> log.getSourceName().equalsIgnoreCase(provider))
                .filter(log -> "SUCCESS".equalsIgnoreCase(log.getStatus()) || "PARTIAL".equalsIgnoreCase(log.getStatus()))
                .findFirst().orElse(null);
        String status;
        if (!configured) status = provider.contains("AGMARKNET") ? "MISSING_CREDENTIALS" : "NOT_CONFIGURED";
        else if (latest == null) status = "CONFIGURED_NOT_TESTED";
        else if (latest.getDetailMessage() != null && latest.getDetailMessage().contains("HTTP 401")) status = "INVALID_CREDENTIALS";
        else if (latest.getDetailMessage() != null && (latest.getDetailMessage().contains("resource's API is activated")
                || provider.contains("AGMARKNET") && latest.getDetailMessage().contains("invalid response"))) status = "AWAITING_RESOURCE_ACTIVATION";
        else if (latest.getDetailMessage() != null && latest.getDetailMessage().contains("endpoint was not found")) status = "MISCONFIGURED";
        else if ("FAILED".equalsIgnoreCase(latest.getStatus())) status = "TEMPORARILY_UNAVAILABLE";
        else if (success != null && success.getRecordsImported() > 0) status = "SUCCESSFULLY_IMPORTING";
        else status = "READY_NO_MATCHING_OBSERVATIONS";
        LocalDate latestDate = observations.stream().filter(row -> row.getSource().equalsIgnoreCase(provider))
                .map(MarketPrice::getPriceDate).max(LocalDate::compareTo).orElse(null);
        Instant next = latest == null ? Instant.now().plusMillis(marketSyncIntervalMs)
                : latest.getSyncedAt().plusMillis(marketSyncIntervalMs);
        return new MarketIntelligenceDtos.MarketProviderStatusResponse(provider, status, configured,
                latest == null ? null : latest.getSyncedAt(), success == null ? null : success.getSyncedAt(),
                next, latestDate, latest == null ? null : latest.getDetailMessage());
    }

    private static RestClient buildClient(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return null;
        }
        return RestClient.builder()
                .baseUrl(baseUrl.trim())
                .requestFactory(ExternalServiceHttp.boundedRequestFactory())
                .build();
    }

    /** Matches shop catalog products to recorded and staple market commodities automatically. */
    @Transactional
    public List<MarketIntelligenceDtos.ProductCommodityMatchResponse> autoMatchProducts(
            ShopOwnerPrincipal owner, boolean applyHighConfidence) {
        List<Product> shopProducts = products.findAllByShop_IdOrderByNameAsc(owner.shopId());
        List<MarketPrice> recorded = prices.findAllByShop_IdOrderByPriceDateDesc(owner.shopId());
        Set<String> knownCommodities = new LinkedHashSet<>();
        for (MarketPrice row : recorded) {
            if (row.getCommodity() != null && !row.getCommodity().isBlank()) {
                knownCommodities.add(row.getCommodity().trim());
            }
        }
        knownCommodities.addAll(RETAIL_COMMODITY_ALIASES.values());

        List<MarketIntelligenceDtos.ProductCommodityMatchResponse> results = new ArrayList<>();
        for (Product product : shopProducts) {
            if (!product.isActive()) {
                continue;
            }
            MatchCandidate best = findBestCommodityMatch(product, knownCommodities);
            boolean applied = false;
            if (applyHighConfidence
                    && best != null
                    && best.score() >= 0.80
                    && (product.getMarketCommodity() == null || product.getMarketCommodity().isBlank())) {
                product.mapMarketCommodity(best.commodity());
                products.save(product);
                applied = true;
            }
            results.add(new MarketIntelligenceDtos.ProductCommodityMatchResponse(
                    product.getId(),
                    product.getName(),
                    product.getCategory(),
                    product.getMarketCommodity(),
                    best == null ? null : best.commodity(),
                    best == null ? 0.0 : best.score(),
                    best == null ? "No confident commodity match found in recorded or standard retail feeds." : best.reason(),
                    applied));
        }
        return results;
    }

    /** Discovers nearby markets from shop observations, shop locality metadata, and geocoding lookup. */
    @Transactional(readOnly = true)
    public List<MarketLocationResponse> discoverNearbyMarkets(ShopOwnerPrincipal owner, String commodity) {
        ShopOwner account = owners.lockByIdAndShopId(owner.ownerId(), owner.shopId())
                .or(() -> owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId())).orElseThrow();
        Shop shop = account.getShop();
        List<MarketPrice> rows = (commodity != null && !commodity.isBlank())
                ? prices.findAllByShop_IdAndCommodityIgnoreCaseOrderByPriceDateDesc(owner.shopId(), commodity.trim())
                : prices.findAllByShop_IdOrderByPriceDateDesc(owner.shopId());

        Map<String, MarketLocationResponse> byMarket = new LinkedHashMap<>();
        for (MarketPrice row : rows) {
            String key = row.getMarketArea().trim().toLowerCase(Locale.ROOT) + "|"
                    + row.getMarketName().trim().toLowerCase(Locale.ROOT);
            byMarket.putIfAbsent(key, new MarketLocationResponse(
                    row.getMarketArea(),
                    row.getMarketName(),
                    row.getPriceDate(),
                    row.getSource(),
                    row.getPriceDate().isBefore(LocalDate.now().minusDays(7))
                            || row.getSourceTimestamp().isBefore(Instant.now().minusSeconds(7 * 86400)),
                    localityMatch(shop, row.getMarketArea())));
        }

        // Probe Nominatim for nearby mandi/wholesale markets around the shop city/state if geocoder configured.
        String areaHint = firstNonBlank(shop.getCity(), shop.getMarketArea(), shop.getState());
        if (areaHint != null && geocoderClient != null) {
            try {
                List<Map<String, Object>> places = geocoderClient.get()
                        .uri(uri -> uri.path("/search")
                                .queryParam("format", "jsonv2")
                                .queryParam("limit", "5")
                                .queryParam("q", "wholesale market " + areaHint
                                        + (shop.getState() != null && !shop.getState().isBlank() ? ", " + shop.getState() : ""))
                                .build())
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() { });
                if (places != null) {
                    for (Map<String, Object> place : places) {
                        Object rawName = place.get("name");
                        if (rawName == null || rawName.toString().isBlank()) {
                            continue;
                        }
                        String name = rawName.toString().trim();
                        String key = areaHint.toLowerCase(Locale.ROOT) + "|" + name.toLowerCase(Locale.ROOT);
                        byMarket.putIfAbsent(key, new MarketLocationResponse(
                                areaHint, name, LocalDate.now(), "OpenStreetMap Nominatim (Nearby)",
                                false, localityMatch(shop, areaHint)));
                    }
                }
            } catch (RestClientException ignored) {
                // External discovery failure gracefully falls back to DB-recorded markets.
            }
        }

        return byMarket.values().stream()
                .sorted(Comparator.comparingInt((MarketLocationResponse loc) -> localityRank(loc.localityMatch()))
                        .thenComparing(MarketLocationResponse::latestPriceDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /** Synchronizes configured AGMARKNET providers, secondary wholesale feeds, and packaged grocery sources. */
    @Transactional
    public MarketIntelligenceDtos.MarketSyncSummaryResponse syncAllSources(
            ShopOwnerPrincipal owner, String syncMode) {
        ShopOwner account = owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId()).orElseThrow();
        Shop shop = account.getShop();
        String mode = (syncMode == null || syncMode.isBlank()) ? "MANUAL" : syncMode.trim().toUpperCase(Locale.ROOT);
        List<String> notes = new ArrayList<>();

        List<MarketIntelligenceDtos.ProductCommodityMatchResponse> matches = autoMatchProducts(owner, true);
        int matchedCount = (int) matches.stream().filter(MarketIntelligenceDtos.ProductCommodityMatchResponse::autoApplied).count();

        List<String> targetCommodities = products.findAllByShop_IdOrderByNameAsc(owner.shopId()).stream()
                .filter(Product::isActive)
                .map(p -> p.getMarketCommodity() != null && !p.getMarketCommodity().isBlank() ? p.getMarketCommodity() : p.getName())
                .filter(s -> s != null && !s.isBlank())
                .distinct()
                .limit(12)
                .toList();

        int agmarknetImported = 0;
        int cedaImported = 0;
        if (cedaMarketPriceService != null) {
            try {
                CedaMarketPriceService.SyncResult result = cedaMarketPriceService.sync(shop, targetCommodities);
                cedaImported = result.imported();
                String status = !result.configured() ? "SKIPPED" : result.complete() ? "SUCCESS" : "FAILED";
                recordSyncLog(shop, CedaMarketPriceService.SOURCE_NAME, mode, status,
                        result.imported(), 0, matchedCount, result.detail());
                if (!result.complete()) notes.add("CEDA AGMARKNET: " + result.detail());
            } catch (RuntimeException ex) {
                String detail = ex.getMessage() == null ? "Provider request failed." : ex.getMessage();
                recordSyncLog(shop, CedaMarketPriceService.SOURCE_NAME, mode, "FAILED", 0, 0, matchedCount, detail);
                notes.add("CEDA AGMARKNET: " + detail);
            }
        }
        if (shop.getState() != null && !shop.getState().isBlank()
                && (shop.getCity() != null && !shop.getCity().isBlank())) {
            List<String> agmarknetNotes = new ArrayList<>();
            for (String commodity : targetCommodities) {
                try {
                    agmarknetImported += marketPriceService.syncAgmarknet(owner, shop.getState(), shop.getCity(), commodity);
                } catch (RuntimeException ex) {
                    agmarknetNotes.add("AGMARKNET (" + commodity + "): " + ex.getMessage());
                    if (ex.getMessage() != null && ex.getMessage().contains("DATA_GOV_IN_API_KEY")) {
                        break;
                    }
                }
            }
            notes.addAll(agmarknetNotes);
            String agmarknetStatus = agmarknetNotes.isEmpty() ? "SUCCESS"
                    : (agmarknetImported > 0 ? "PARTIAL"
                    : agmarknetNotes.getFirst().contains("DATA_GOV_IN_API_KEY") ? "SKIPPED" : "FAILED");
            String agmarknetDetail = agmarknetNotes.isEmpty()
                    ? (agmarknetImported > 0
                            ? "Imported " + agmarknetImported + " AGMARKNET observations for " + shop.getCity()
                            : "AGMARKNET returned no matching observations for " + shop.getCity() + " (empty dataset or already up to date).")
                    : agmarknetNotes.getFirst();
            recordSyncLog(shop, "data.gov.in AGMARKNET", mode, agmarknetStatus,
                    agmarknetImported, 0, matchedCount, agmarknetDetail);
        } else {
            String missingLocation = "AGMARKNET skipped: configure Shop City and State in Settings.";
            notes.add(missingLocation);
            if (marketPriceService.isDataGovConfigured()) {
                recordSyncLog(shop, "data.gov.in AGMARKNET", mode, "SKIPPED", 0, 0, matchedCount, missingLocation);
            }
        }

        int secondaryImported = syncExternalJsonFeed(shop, secondaryClient, secondaryFeedUrl, "Secondary Wholesale Feed", "COMMODITY", mode, notes);
        int packagedImported = syncExternalJsonFeed(shop, packagedClient, packagedFeedUrl, "Packaged Grocery Feed", "PACKAGED", mode, notes);
        int packagedEnriched = enrichPackagedFromOpenFoodFacts(shop, notes);

        generateArrivalBulletins(shop);
        int validated = validatePendingPredictions(shop);
        int discovered = discoverNearbyMarkets(owner, null).size();

        if (!notes.isEmpty() || secondaryImported > 0 || packagedImported > 0 || packagedEnriched > 0) {
            recordSyncLog(shop, "Multi-Source Market Pipeline", mode, "SUCCESS",
                    secondaryImported + packagedImported, discovered, matchedCount,
                    "Packaged feeds imported=" + packagedImported + ", OpenFoodFacts enriched=" + packagedEnriched + ", validated=" + validated);
        }

        return new MarketIntelligenceDtos.MarketSyncSummaryResponse(
                agmarknetImported, cedaImported, secondaryImported, packagedImported, packagedEnriched,
                discovered, matchedCount, validated, notes);
    }

    private int syncExternalJsonFeed(
            Shop shop,
            RestClient client,
            String url,
            String defaultSource,
            String productType,
            String mode,
            List<String> notes) {
        if (client == null || url.isBlank()) {
            notes.add(defaultSource + " not configured.");
            return 0;
        }
        int imported = 0;
        int skipped = 0;
        int rejected = 0;
        int fetched = 0;
        try {
            Map<String, Object> body = client.get()
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
            if (body == null || !(body.get("records") instanceof List<?> rows)) {
                notes.add(defaultSource + " returned an unsupported payload; expected an object with a records array.");
                recordSyncLog(shop, defaultSource, mode, "FAILED", 0, 0, 0, "Unsupported feed schema; expected records array.");
                return 0;
            }
            fetched = rows.size();
            {
                for (Object item : rows) {
                    if (!(item instanceof Map<?, ?> row)) {
                        rejected++;
                        continue;
                    }
                    try {
                        String commodity = str(row.get("commodity"));
                        String marketArea = str(row.get("market_area"));
                        String marketName = str(row.get("market_name"));
                        String unit = str(row.get("unit"));
                        String source = firstNonBlank(str(row.get("source")), defaultSource);
                        BigDecimal price = dec(row.get("price"));
                        String rawDate = str(row.get("price_date"));
                        LocalDate date = rawDate == null ? null : MarketPriceService.parseFlexibleDate(rawDate);
                        if (commodity == null || marketArea == null || marketName == null || unit == null || price == null || date == null) {
                            rejected++;
                            continue;
                        }
                        String definition = firstNonBlank(str(row.get("price_definition")), "WHOLESALE_MARKET_PRICE");
                        String currency = firstNonBlank(str(row.get("currency")), "INR");
                        if (prices.existsEquivalentObservation(shop.getId(), commodity, marketArea, marketName,
                                date, source, unit, currency, definition)) {
                            skipped++;
                            continue;
                        }
                        MarketPrice entry = new MarketObservation(source, str(row.get("source_record_id")),
                                definition, currency,
                                commodity, firstNonBlank(str(row.get("state")), shop.getState()), marketArea, marketName,
                                price, unit, date, Instant.now(), dec(row.get("min_price")), dec(row.get("max_price")),
                                dec(row.get("arrival_quantity")), str(row.get("arrival_unit")), productType,
                                str(row.get("brand")), str(row.get("pack_size"))).toEntity(shop);
                        prices.save(entry);
                        imported++;
                    } catch (RuntimeException invalidRow) { rejected++; }
                }
            }
            String detail = "Fetched " + fetched + "; imported " + imported + "; duplicate/skipped " + skipped + "; rejected " + rejected + ".";
            String status = rejected > 0 ? imported > 0 ? "PARTIAL" : "FAILED" : "SUCCESS";
            if (rejected > 0) notes.add(defaultSource + " rejected " + rejected + " malformed or unsupported record(s).");
            recordSyncLog(shop, defaultSource, mode, status, imported, 0, 0, detail);
        } catch (RestClientException ex) {
            String msg = defaultSource + " temporarily unavailable.";
            notes.add(msg);
            recordSyncLog(shop, defaultSource, mode, "FAILED", 0, 0, 0, msg);
        }
        return imported;
    }

    private int enrichPackagedFromOpenFoodFacts(Shop shop, List<String> notes) {
        if (openFoodFactsClient == null) {
            return 0;
        }
        int enriched = 0;
        List<Product> packagedCandidates = products.findAllByShop_IdOrderByNameAsc(shop.getId()).stream()
                .filter(Product::isActive)
                .filter(p -> p.getMarketCommodity() == null || p.getMarketCommodity().isBlank())
                .limit(5)
                .toList();
        for (Product p : packagedCandidates) {
            try {
                Map<String, Object> body = openFoodFactsClient.get()
                        .uri(uri -> uri.path("/cgi/search.pl")
                                .queryParam("search_terms", p.getName())
                                .queryParam("search_simple", "1")
                                .queryParam("action", "process")
                                .queryParam("json", "1")
                                .queryParam("page_size", "1")
                                .build())
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() { });
                if (body != null && body.get("products") instanceof List<?> hits && !hits.isEmpty()
                        && hits.getFirst() instanceof Map<?, ?> match) {
                    String brand = str(match.get("brands"));
                    String pack = str(match.get("quantity"));
                    String commodityName = cleanProductTitle(p.getName());
                    if (commodityName != null) {
                        p.mapMarketCommodity(commodityName);
                        products.save(p);
                        String area = firstNonBlank(shop.getMarketArea(), shop.getCity(), "Local Retail");
                        String dedup = "OFF|" + p.getId() + "|" + (pack == null ? p.getUnit() : pack);
                        if (!bulletins.existsByShop_IdAndDedupKey(shop.getId(), dedup)) {
                            bulletins.save(new MarketBulletin(
                                    shop, commodityName, area, "Open Food Facts Catalog",
                                    "PACKAGED_CATALOG_MATCH", "INFORMATION", null, null,
                                    "Matched packaged SKU '" + p.getName() + "'"
                                            + (brand != null ? " (Brand: " + brand + ")" : "")
                                            + (pack != null ? ", Pack: " + pack : "") + ".",
                                    "Open Food Facts API v2", Instant.now(), dedup));
                        }
                        enriched++;
                    }
                }
            } catch (RestClientException ex) {
                notes.add("Open Food Facts lookup skipped (unavailable).");
                break;
            }
        }
        return enriched;
    }

    private void generateArrivalBulletins(Shop shop) {
        List<MarketPrice> allRows = prices.findAllByShop_IdOrderByPriceDateDesc(shop.getId());
        Map<String, List<MarketPrice>> bySeries = new LinkedHashMap<>();
        for (MarketPrice row : allRows) {
            if (row.getArrivalQuantity() != null) {
                String key = row.getCommodity().toLowerCase(Locale.ROOT) + "|" + row.getMarketArea().toLowerCase(Locale.ROOT);
                bySeries.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
            }
        }
        for (List<MarketPrice> series : bySeries.values()) {
            if (series.size() < 4) {
                continue;
            }
            MarketPrice latest = series.getFirst();
            BigDecimal priorMean = series.stream().skip(1).limit(7)
                    .map(MarketPrice::getArrivalQuantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(Math.min(7, series.size() - 1)), 4, RoundingMode.HALF_UP);
            if (priorMean.signum() <= 0) {
                continue;
            }
            BigDecimal changePct = latest.getArrivalQuantity().subtract(priorMean)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(priorMean, 2, RoundingMode.HALF_UP);
            if (changePct.compareTo(new BigDecimal("-30.00")) <= 0) {
                String dedup = "ARR_DROP|" + latest.getCommodity() + "|" + latest.getPriceDate();
                if (!bulletins.existsByShop_IdAndDedupKey(shop.getId(), dedup)) {
                    bulletins.save(new MarketBulletin(
                            shop, latest.getCommodity(), latest.getMarketArea(), latest.getMarketName(),
                            "SUPPLY_SHORTAGE", "WARNING", latest.getArrivalQuantity(), changePct,
                            latest.getCommodity() + " arrivals dropped " + changePct + "% at " + latest.getMarketName() + " on " + latest.getPriceDate() + ".",
                            latest.getSource(), Instant.now(), dedup));
                    createAlertNotification(shop, "Market supply drop: " + latest.getCommodity(),
                            "Arrivals at " + latest.getMarketName() + " fell " + changePct + "% vs trailing mean.",
                            "WARNING", "MARKET_ARRIVAL|" + dedup);
                }
            } else if (changePct.compareTo(new BigDecimal("40.00")) >= 0) {
                String dedup = "ARR_SURGE|" + latest.getCommodity() + "|" + latest.getPriceDate();
                if (!bulletins.existsByShop_IdAndDedupKey(shop.getId(), dedup)) {
                    bulletins.save(new MarketBulletin(
                            shop, latest.getCommodity(), latest.getMarketArea(), latest.getMarketName(),
                            "ARRIVAL_SURGE", "INFORMATION", latest.getArrivalQuantity(), changePct,
                            latest.getCommodity() + " arrivals surged +" + changePct + "% at " + latest.getMarketName() + ".",
                            latest.getSource(), Instant.now(), dedup));
                }
            }
        }
    }

    /** Validates PENDING predictions against actual subsequent observed prices in the shop's history. */
    @Transactional
    public int validatePendingPredictions(Shop shop) {
        List<MarketPricePrediction> pending = predictions.findAllByShop_IdAndValidationStatus(shop.getId(), "PENDING");
        if (pending.isEmpty()) {
            return 0;
        }
        int validated = 0;
        for (MarketPricePrediction pred : pending) {
            LocalDate baselineDate = pred.getCreatedAt() != null
                    ? pred.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate()
                    : pred.getTargetHorizonDate().minusDays(14);
            List<MarketPrice> subsequent = prices
                    .findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(
                            shop.getId(), pred.getCommodity(), pred.getMarketArea())
                    .stream()
                    .filter(p -> p.getPriceDate().isAfter(baselineDate) && !p.getPriceDate().isAfter(pred.getTargetHorizonDate()))
                    .sorted(Comparator.comparing(MarketPrice::getPriceDate))
                    .toList();
            if (!subsequent.isEmpty()) {
                MarketPrice observed = subsequent.getLast();
                // Validate once we reach expected date or target horizon
                if (!observed.getPriceDate().isBefore(
                        pred.getExpectedIncreaseDate() != null ? pred.getExpectedIncreaseDate() : pred.getTargetHorizonDate())) {
                    pred.validateOutcome(observed.getPrice(), Instant.now());
                    predictions.save(pred);
                    validated++;
                }
            }
        }
        return validated;
    }

    @Transactional
    public MarketIntelligenceDtos.MarketBulletinResponse createBulletin(
            ShopOwnerPrincipal owner, MarketIntelligenceDtos.MarketBulletinRequest request) {
        ShopOwner account = owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId()).orElseThrow();
        String dedup = "MANUAL|" + request.commodity().trim() + "|" + request.marketArea().trim() + "|" + Instant.now().toEpochMilli();
        MarketBulletin saved = bulletins.save(new MarketBulletin(
                account.getShop(),
                request.commodity().trim(),
                request.marketArea().trim(),
                request.marketName() == null ? null : request.marketName().trim(),
                request.bulletinType().trim().toUpperCase(Locale.ROOT),
                request.severity() == null || request.severity().isBlank() ? "INFORMATION" : request.severity().trim().toUpperCase(Locale.ROOT),
                request.arrivalQuantity(),
                request.arrivalChangePercent(),
                request.summary().trim(),
                request.source() == null || request.source().isBlank() ? "Owner / Mandi Bulletin" : request.source().trim(),
                Instant.now(),
                dedup));
        return toBulletinResponse(saved);
    }

    /** Full Market Intelligence overview: anomalies, predictions, evidence/confidence/freshness, and outcome validation. */
    @Transactional
    public MarketIntelligenceDtos.MarketIntelligenceOverviewResponse overview(ShopOwnerPrincipal owner) {
        ShopOwner account = owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId()).orElseThrow();
        Shop shop = account.getShop();
        validatePendingPredictions(shop);

        List<MarketPrice> allPrices = prices.findAllByShop_IdOrderByPriceDateDesc(owner.shopId());
        List<MarketBulletin> shopBulletins = bulletins.findTop50ByShop_IdOrderByPublishedAtDesc(owner.shopId());

        boolean aiAvailable = true;
        String aiNotice = "AI market trend, anomaly detection, and timing intelligence active.";
        int seriesAnalyzed = 0;
        List<MarketIntelligenceDtos.UnusualMovementDto> anomalies = List.of();
        List<MarketIntelligenceDtos.PricePredictionDto> aiPredictions = List.of();

        if (aiClient != null && !allPrices.isEmpty()) {
            try {
                Map<String, Object> payload = buildAiPayload(shop, allPrices, shopBulletins);
                MarketIntelligenceDtos.AiMarketIntelligenceResponse aiRes = aiClient.post(
                        "/api/v1/ai/market-intelligence",
                        payload,
                        MarketIntelligenceDtos.AiMarketIntelligenceResponse.class);
                seriesAnalyzed = aiRes.seriesAnalyzed();
                anomalies = aiRes.anomalies() == null ? List.of() : aiRes.anomalies();
                aiPredictions = aiRes.predictions() == null ? List.of() : aiRes.predictions();
                persistNewPredictionsAndAlerts(shop, anomalies, aiPredictions);
            } catch (AiIntegrationException ex) {
                aiAvailable = false;
                aiNotice = "AI prediction engine temporarily unavailable (" + ex.getMessage() + "). "
                        + "Showing stored predictions, validation scorecard, and market bulletins.";
            }
        } else if (allPrices.isEmpty()) {
            aiNotice = "No market price observations recorded yet. Sync AGMARKNET or import prices to generate forecasts.";
        }

        List<MarketPricePrediction> savedEntities = predictions.findTop50ByShop_IdOrderByCreatedAtDesc(owner.shopId());
        List<MarketIntelligenceDtos.MarketPredictionRecordResponse> savedRecords = savedEntities.stream()
                .map(MarketIntelligenceService::toPredictionRecord)
                .toList();

        return new MarketIntelligenceDtos.MarketIntelligenceOverviewResponse(
                aiAvailable,
                aiNotice,
                seriesAnalyzed,
                anomalies,
                aiPredictions,
                savedRecords,
                buildScorecard(savedEntities),
                shopBulletins.stream().map(MarketIntelligenceService::toBulletinResponse).toList(),
                discoverNearbyMarkets(owner, null),
                autoMatchProducts(owner, false),
                syncLogs.findTop20ByShop_IdOrderBySyncedAtDesc(owner.shopId()).stream()
                        .map(MarketIntelligenceService::toSyncLogResponse)
                        .toList());
    }

    private Map<String, Object> buildAiPayload(
            Shop shop, List<MarketPrice> allPrices, List<MarketBulletin> shopBulletins) {
        List<Map<String, Object>> obs = new ArrayList<>();
        for (MarketPrice row : allPrices) {
            if (!"INR".equalsIgnoreCase(row.getCurrency())) continue;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("commodity", row.getCommodity());
            item.put("market_area", row.getMarketArea());
            item.put("market_name", row.getMarketName());
            BigDecimal aiPrice = row.getNormalizedPrice() == null ? row.getPrice() : row.getNormalizedPrice();
            item.put("price", aiPrice.toPlainString());
            BigDecimal factor = row.getNormalizationFactor();
            if (row.getMinPrice() != null) item.put("min_price", factor == null ? row.getMinPrice().toPlainString()
                    : row.getMinPrice().multiply(factor).setScale(4, RoundingMode.HALF_UP).toPlainString());
            if (row.getMaxPrice() != null) item.put("max_price", factor == null ? row.getMaxPrice().toPlainString()
                    : row.getMaxPrice().multiply(factor).setScale(4, RoundingMode.HALF_UP).toPlainString());
            if (row.getArrivalQuantity() != null) item.put("arrival_quantity", row.getArrivalQuantity().toPlainString());
            item.put("unit", row.getNormalizedUnit() == null ? row.getUnit() : row.getNormalizedUnit());
            item.put("price_date", row.getPriceDate().toString());
            item.put("source", row.getSource());
            item.put("price_definition", firstNonBlank(row.getPriceDefinition(), row.getSource()));
            item.put("currency", row.getCurrency());
            item.put("source_timestamp", row.getSourceTimestamp().toString());
            item.put("product_type", row.getProductType() == null ? "COMMODITY" : row.getProductType());
            obs.add(item);
        }
        List<Map<String, Object>> bList = new ArrayList<>();
        for (MarketBulletin b : shopBulletins) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("commodity", b.getCommodity());
            item.put("market_area", b.getMarketArea());
            item.put("bulletin_type", b.getBulletinType());
            item.put("severity", b.getSeverity());
            if (b.getArrivalChangePercent() != null) item.put("arrival_change_percent", b.getArrivalChangePercent());
            item.put("summary", b.getSummary());
            bList.add(item);
        }
        List<Map<String, Object>> fList = new ArrayList<>();
        if (festivals != null) {
            LocalDate today = LocalDate.now();
            for (FestivalEvent f : festivals.findAllByShop_IdOrderByStartDateAsc(shop.getId())) {
                if (!f.getEndDate().isBefore(today) && f.getStartDate().isBefore(today.plusDays(30))) {
                    Map<String, Object> fm = new LinkedHashMap<>();
                    fm.put("name", f.getName());
                    fm.put("start_date", f.getStartDate().toString());
                    fm.put("end_date", f.getEndDate().toString());
                    fm.put("demand_uplift", 1.2);
                    fm.put("product_ids", List.of());
                    fList.add(fm);
                }
            }
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("observations", obs);
        payload.put("bulletins", bList);
        payload.put("festivals", fList);
        payload.put("horizon_days", 14);
        return payload;
    }

    private void persistNewPredictionsAndAlerts(
            Shop shop,
            List<MarketIntelligenceDtos.UnusualMovementDto> anomalies,
            List<MarketIntelligenceDtos.PricePredictionDto> aiPredictions) {
        for (MarketIntelligenceDtos.UnusualMovementDto anomaly : anomalies) {
            if ("CRITICAL".equalsIgnoreCase(anomaly.severity())) {
                String dedup = "ANOMALY|" + anomaly.commodity() + "|" + anomaly.priceDate();
                createAlertNotification(shop,
                        "Unusual price " + anomaly.direction().toLowerCase(Locale.ROOT) + ": " + anomaly.commodity(),
                        anomaly.reason(), "CRITICAL", dedup);
            }
        }
        List<MarketPricePrediction> existingPending = predictions.findAllByShop_IdAndValidationStatus(shop.getId(), "PENDING");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (MarketIntelligenceDtos.PricePredictionDto pred : aiPredictions) {
            if (!"INCREASE".equalsIgnoreCase(pred.predictedDirection())
                    && !"DECREASE".equalsIgnoreCase(pred.predictedDirection())) {
                continue;
            }
            boolean alreadyTracked = existingPending.stream().anyMatch(p ->
                    p.getCommodity().equalsIgnoreCase(pred.commodity())
                            && p.getMarketArea().equalsIgnoreCase(pred.marketArea())
                            && p.getCreatedAt() != null
                            && p.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate().equals(today));
            if (!alreadyTracked) {
                String sources = pred.sources() == null || pred.sources().isEmpty()
                        ? "Shop Market Records" : String.join(", ", pred.sources());
                String evidence = pred.evidence() == null || pred.evidence().isEmpty()
                        ? pred.increaseWindowSummary() : String.join(" | ", pred.evidence());
                predictions.save(new MarketPricePrediction(
                        shop,
                        pred.commodity(),
                        pred.marketArea(),
                        pred.marketName(),
                        pred.unit(),
                        pred.predictedDirection(),
                        pred.predictedChangePercent(),
                        pred.currentPrice(),
                        pred.predictedPrice(),
                        pred.estimatedDaysToIncrease(),
                        pred.expectedIncreaseDate(),
                        today.plusDays(14),
                        pred.confidence(),
                        pred.freshnessHours(),
                        truncate(sources, 255),
                        truncate(evidence, 1000)));
            }
            if ("INCREASE".equalsIgnoreCase(pred.predictedDirection()) && !"low".equalsIgnoreCase(pred.confidence())) {
                String dedup = "PRED_INC|" + pred.commodity() + "|" + today;
                createAlertNotification(shop,
                        "Upcoming price increase predicted: " + pred.commodity(),
                        pred.increaseWindowSummary() + " Confidence: " + pred.confidence() + ".",
                        "WARNING", dedup);
            }
        }
    }

    private void createAlertNotification(Shop shop, String title, String message, String severity, String key) {
        if (notifications == null || notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(shop.getId(), key).isPresent()) {
            return;
        }
        notifications.save(new ShopNotification(
                shop, "MARKET_PRICE_ALERT", truncate(title, 180), truncate(message, 1200),
                severity, "MARKET_PRICE", null, truncate(key, 150)));
    }

    private void recordSyncLog(Shop shop, String source, String mode, String status,
            int records, int markets, int matched, String msg) {
        syncLogs.save(new MarketSyncLog(
                shop, truncate(source, 100), mode, status, records, markets, matched,
                truncate(msg, 500), Instant.now()));
    }

    private static MarketIntelligenceDtos.PredictionValidationScorecard buildScorecard(List<MarketPricePrediction> list) {
        int pending = (int) list.stream().filter(p -> "PENDING".equals(p.getValidationStatus())).count();
        List<MarketPricePrediction> validated = list.stream()
                .filter(p -> "VALIDATED_HIT".equals(p.getValidationStatus()) || "VALIDATED_MISS".equals(p.getValidationStatus()))
                .toList();
        int hits = (int) validated.stream().filter(p -> Boolean.TRUE.equals(p.getDirectionAccurate())).count();
        int misses = validated.size() - hits;
        BigDecimal dirAcc = validated.isEmpty() ? null : BigDecimal.valueOf(hits * 100.0 / validated.size()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal mae = validated.isEmpty() ? null : validated.stream()
                .map(MarketPricePrediction::getPredictionErrorPercent)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(validated.size()), 2, RoundingMode.HALF_UP);
        return new MarketIntelligenceDtos.PredictionValidationScorecard(
                list.size(), pending, validated.size(), hits, misses, dirAcc, mae);
    }

    private MatchCandidate findBestCommodityMatch(Product product, Set<String> knownCommodities) {
        String cleanName = cleanProductTitle(product.getName());
        if (cleanName == null) {
            return null;
        }
        String lowerName = cleanName.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> alias : RETAIL_COMMODITY_ALIASES.entrySet()) {
            if (lowerName.contains(alias.getKey())) {
                return new MatchCandidate(alias.getValue(), 0.90,
                        "Matched retail term '" + alias.getKey() + "' to commodity '" + alias.getValue() + "'.");
            }
        }
        Set<String> productTokens = tokenize(lowerName);
        MatchCandidate best = null;
        for (String candidate : knownCommodities) {
            String lowerCandidate = candidate.toLowerCase(Locale.ROOT);
            if (lowerName.equals(lowerCandidate)) {
                return new MatchCandidate(candidate, 1.0, "Exact product name match.");
            }
            if (lowerName.contains(lowerCandidate) || lowerCandidate.contains(lowerName)) {
                double score = 0.85;
                if (best == null || score > best.score()) {
                    best = new MatchCandidate(candidate, score, "Direct substring match with market commodity '" + candidate + "'.");
                }
                continue;
            }
            Set<String> candidateTokens = tokenize(lowerCandidate);
            long shared = productTokens.stream().filter(candidateTokens::contains).count();
            if (shared > 0) {
                double score = Math.min(0.84, (double) shared / Math.max(productTokens.size(), candidateTokens.size()) + 0.25);
                if (best == null || score > best.score()) {
                    best = new MatchCandidate(candidate, Math.round(score * 100.0) / 100.0,
                            "Token overlap (" + shared + " keyword(s)) with '" + candidate + "'.");
                }
            }
        }
        return best;
    }

    private static String cleanProductTitle(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String stripped = PACK_SIZE_TOKENS.matcher(raw).replaceAll(" ").replaceAll("\\s+", " ").trim();
        return stripped.isBlank() ? raw.trim() : stripped;
    }

    private static Set<String> tokenize(String value) {
        Set<String> tokens = new LinkedHashSet<>();
        for (String part : value.replaceAll("[^a-z0-9 ]", " ").split("\\s+")) {
            if (part.length() >= 3) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private record MatchCandidate(String commodity, double score, String reason) { }

    private static MarketIntelligenceDtos.MarketBulletinResponse toBulletinResponse(MarketBulletin b) {
        return new MarketIntelligenceDtos.MarketBulletinResponse(
                b.getId(), b.getCommodity(), b.getMarketArea(), b.getMarketName(),
                b.getBulletinType(), b.getSeverity(), b.getArrivalQuantity(),
                b.getArrivalChangePercent(), b.getSummary(), b.getSource(), b.getPublishedAt());
    }

    private static MarketIntelligenceDtos.MarketPredictionRecordResponse toPredictionRecord(MarketPricePrediction p) {
        return new MarketIntelligenceDtos.MarketPredictionRecordResponse(
                p.getId(), p.getCommodity(), p.getMarketArea(), p.getMarketName(), p.getUnit(),
                p.getPredictedDirection(), p.getPredictedChangePercent(), p.getBaselinePrice(),
                p.getPredictedPrice(), p.getEstimatedDaysToIncrease(), p.getExpectedIncreaseDate(),
                p.getTargetHorizonDate(), p.getConfidence(), p.getFreshnessHours(), p.getSourcesSummary(),
                p.getEvidenceSummary(), p.getValidationStatus(), p.getActualPrice(), p.getActualChangePercent(),
                p.getPredictionErrorPercent(), p.getDirectionAccurate(), p.getValidatedAt(), p.getCreatedAt());
    }

    private static MarketIntelligenceDtos.MarketSyncLogResponse toSyncLogResponse(MarketSyncLog log) {
        return new MarketIntelligenceDtos.MarketSyncLogResponse(
                log.getId(), log.getSourceName(), log.getSyncMode(), log.getStatus(),
                log.getRecordsImported(), log.getMarketsDiscovered(), log.getProductsMatched(),
                log.getDetailMessage(), log.getSyncedAt());
    }

    /** Returns product-wise latest available wholesale mandi observations, prioritizing shop district/state. */
    @Transactional(readOnly = true)
    public List<MarketIntelligenceDtos.ProductMarketPriceResponse> productWisePrices(
            ShopOwnerPrincipal owner, String search) {
        ShopOwner account = owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId()).orElseThrow();
        Shop shop = account.getShop();
        List<Product> shopProducts = products.findAllByShop_IdOrderByNameAsc(owner.shopId());
        List<MarketPrice> allObservations = prices.findAllByShop_IdOrderByPriceDateDesc(owner.shopId());
        String needle = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        LocalDate staleCutoff = LocalDate.now().minusDays(7);
        Instant timestampCutoff = Instant.now().minusSeconds(7 * 86400);

        List<MarketIntelligenceDtos.ProductMarketPriceResponse> results = new ArrayList<>();
        for (Product product : shopProducts) {
            if (!product.isActive()) continue;
            if (!needle.isEmpty()) {
                boolean matchName = product.getName() != null && product.getName().toLowerCase(Locale.ROOT).contains(needle);
                boolean matchComm = product.getMarketCommodity() != null && product.getMarketCommodity().toLowerCase(Locale.ROOT).contains(needle);
                if (!matchName && !matchComm) continue;
            }
            String mapped = resolveProductCommodity(product);
            if (mapped == null || mapped.isBlank()) {
                results.add(new MarketIntelligenceDtos.ProductMarketPriceResponse(
                        product.getId(), product.getName(), product.getCategory(), product.getUnit(),
                        null, "UNMAPPED", "UNKNOWN", null, null, null, "WHOLESALE_MANDI",
                        null, null, null, null, null, null, null, null, null, null, null, null, false));
                continue;
            }
            String mappedKey = normalizeKey(mapped);
            MarketPrice best = allObservations.stream()
                    .filter(row -> row.getCommodity() != null && commoditiesMatch(row.getCommodity(), mappedKey))
                    .min(Comparator
                            .comparingInt((MarketPrice row) -> localityRank(localityMatch(shop, row.getMarketArea(), row.getStateName())))
                            .thenComparing(MarketPrice::getPriceDate, Comparator.reverseOrder())
                            .thenComparing(MarketPrice::getSourceTimestamp, Comparator.reverseOrder()))
                    .orElse(null);
            if (best == null) {
                results.add(new MarketIntelligenceDtos.ProductMarketPriceResponse(
                        product.getId(), product.getName(), product.getCategory(), product.getUnit(),
                        mapped, "NO_OBSERVATION", "UNKNOWN", null, null, null, "WHOLESALE_MANDI",
                        null, null, null, null, null, null, null, null, null, null, null, null, false));
                continue;
            }
            String match = localityMatch(shop, best.getMarketArea(), best.getStateName());
            String status = switch (match) {
                case "SAME_LOCALITY", "SAME_CITY" -> "LOCAL_PRICE";
                case "SAME_STATE" -> "STATE_ALTERNATIVE";
                default -> "OTHER_AREA_ALTERNATIVE";
            };
            MarketPriceNormalizer.Result normModal = MarketPriceNormalizer.normalize(best.getPrice(), best.getUnit());
            MarketPriceNormalizer.Result normMin = MarketPriceNormalizer.normalize(best.getMinPrice(), best.getUnit());
            MarketPriceNormalizer.Result normMax = MarketPriceNormalizer.normalize(best.getMaxPrice(), best.getUnit());
            boolean stale = best.getPriceDate().isBefore(staleCutoff) || best.getSourceTimestamp().isBefore(timestampCutoff);
            String priceType = best.getSource() != null && best.getSource().toLowerCase(Locale.ROOT).contains("owner")
                    ? "OWNER_OBSERVED" : "WHOLESALE_MANDI";
            results.add(new MarketIntelligenceDtos.ProductMarketPriceResponse(
                    product.getId(), product.getName(), product.getCategory(), product.getUnit(),
                    mapped, status, match, best.getMarketName(), best.getMarketArea(), best.getStateName(),
                    priceType, best.getPrice(), best.getMinPrice(), best.getMaxPrice(), best.getUnit(),
                    best.getCurrency() == null ? "INR" : best.getCurrency(),
                    normModal == null ? null : normModal.price(),
                    normMin == null ? null : normMin.price(),
                    normMax == null ? null : normMax.price(),
                    normModal == null ? null : normModal.unit(),
                    best.getPriceDate(), best.getSource(), best.getSourceTimestamp(), stale));
        }
        return results;
    }

    private String resolveProductCommodity(Product product) {
        if (product.getMarketCommodity() != null && !product.getMarketCommodity().isBlank()) {
            return product.getMarketCommodity().trim();
        }
        String name = product.getName() == null ? "" : product.getName().toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> entry : RETAIL_COMMODITY_ALIASES.entrySet()) {
            if (name.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        for (String canonical : new LinkedHashSet<>(RETAIL_COMMODITY_ALIASES.values())) {
            String base = canonical.replaceAll("\\(.*?\\)", "").trim().toLowerCase(Locale.ROOT);
            if (!base.isEmpty() && name.contains(base)) {
                return canonical;
            }
        }
        return null;
    }

    private static String normalizeKey(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static boolean commoditiesMatch(String observationCommodity, String mappedKey) {
        String obsKey = normalizeKey(observationCommodity);
        return obsKey.equals(mappedKey) || (mappedKey.equals("soyabean") && obsKey.equals("soybean"));
    }

    private static String localityMatch(Shop shop, String area) {
        return localityMatch(shop, area, null);
    }

    private static String localityMatch(Shop shop, String area, String stateName) {
        if (shop == null) return "UNKNOWN";
        if (same(area, shop.getMarketArea())) return "SAME_LOCALITY";
        if (sameDistrictAlias(area, shop.getCity())) return "SAME_CITY";
        if (same(area, shop.getState()) || same(stateName, shop.getState())) return "SAME_STATE";
        return "OTHER_AREA";
    }

    private static boolean sameDistrictAlias(String left, String right) {
        if (same(left, right)) return true;
        String l = canonicalDistrict(left);
        String r = canonicalDistrict(right);
        return !l.isEmpty() && l.equals(r);
    }

    private static String canonicalDistrict(String value) {
        String n = normalizeKey(value).replace("urban", "").replace("rural", "");
        return switch (n) {
            case "bengaluru", "bangalore" -> "bengaluru";
            case "mysuru", "mysore" -> "mysuru";
            case "mangaluru", "mangalore" -> "mangaluru";
            case "belagavi", "belgaum" -> "belagavi";
            case "kalaburagi", "gulbarga" -> "kalaburagi";
            case "ballari", "bellary" -> "ballari";
            case "shivamogga", "shimoga" -> "shivamogga";
            case "hubballi", "hubli", "hubballidharwad", "hublidharwad" -> "hubballidharwad";
            case "mumbai", "bombay" -> "mumbai";
            case "kolkata", "calcutta" -> "kolkata";
            case "chennai", "madras" -> "chennai";
            default -> n;
        };
    }

    private static int localityRank(String locality) {
        return switch (locality) { case "SAME_LOCALITY" -> 0; case "SAME_CITY" -> 1; case "SAME_STATE" -> 2; default -> 3; };
    }

    private static boolean same(String a, String b) {
        return a != null && b != null && a.trim().equalsIgnoreCase(b.trim());
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    private static String str(Object value) {
        return value == null || value.toString().isBlank() ? null : value.toString().trim();
    }

    private static BigDecimal dec(Object value) {
        if (value == null || value.toString().isBlank()) return null;
        try {
            BigDecimal bd = new BigDecimal(value.toString().trim());
            return bd.signum() >= 0 ? bd : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
