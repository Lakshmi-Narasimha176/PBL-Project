package com.smartstock.ai;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.festival.FestivalEventService;
import com.smartstock.entities.SaleItem;
import com.smartstock.entities.InventoryBatch;
import com.smartstock.entities.StockMovement;
import com.smartstock.products.ProductCatalogService;
import com.smartstock.products.ProductResponse;
import com.smartstock.purchases.SupplierQuoteService;
import com.smartstock.purchases.SupplierQuoteResponse;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.InventoryBatchRepository;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.MarketPriceRepository;
import com.smartstock.repositories.PurchaseItemRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.StockMovementRepository;
import com.smartstock.market.LocalMarketDefaults;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AiIntegrationService {
    private final AiClient aiClient;
    private final ProductCatalogService productCatalogService;
    private final SaleItemRepository saleItemRepository;
    private final InventoryBatchRepository inventoryBatchRepository;
    private final MarketPriceRepository marketPriceRepository;
    private final PurchaseItemRepository purchaseItemRepository;
    private final ShopOwnerRepository shopOwnerRepository;
    private final FestivalEventService productFestivalService;
    private final SupplierQuoteService supplierQuoteService;
    private final StockMovementRepository stockMovementRepository;

    @Autowired
    public AiIntegrationService(
            AiClient aiClient,
            ProductCatalogService productCatalogService,
            SaleItemRepository saleItemRepository,
            InventoryBatchRepository inventoryBatchRepository,
            FestivalEventRepository festivalEventRepository,
            MarketPriceRepository marketPriceRepository,
            PurchaseItemRepository purchaseItemRepository,
            ShopOwnerRepository shopOwnerRepository,
            FestivalEventService productFestivalService,
            SupplierQuoteService supplierQuoteService,
            StockMovementRepository stockMovementRepository) {
        this.aiClient = aiClient;
        this.productCatalogService = productCatalogService;
        this.saleItemRepository = saleItemRepository;
        this.inventoryBatchRepository = inventoryBatchRepository;
        this.marketPriceRepository = marketPriceRepository;
        this.purchaseItemRepository = purchaseItemRepository;
        this.shopOwnerRepository = shopOwnerRepository;
        this.productFestivalService = productFestivalService;
        this.supplierQuoteService = supplierQuoteService;
        this.stockMovementRepository = stockMovementRepository;
    }

    public AiIntegrationService(AiClient aiClient, ProductCatalogService productCatalogService,
            SaleItemRepository saleItemRepository, InventoryBatchRepository inventoryBatchRepository,
            FestivalEventRepository festivalEventRepository, MarketPriceRepository marketPriceRepository,
            PurchaseItemRepository purchaseItemRepository, ShopOwnerRepository shopOwnerRepository,
            FestivalEventService productFestivalService, SupplierQuoteService supplierQuoteService) {
        this(aiClient, productCatalogService, saleItemRepository, inventoryBatchRepository, festivalEventRepository,
                marketPriceRepository, purchaseItemRepository, shopOwnerRepository, productFestivalService,
                supplierQuoteService, null);
    }

    public AiIntegrationService(AiClient aiClient, ProductCatalogService productCatalogService,
            SaleItemRepository saleItemRepository, InventoryBatchRepository inventoryBatchRepository,
            FestivalEventRepository festivalEventRepository, MarketPriceRepository marketPriceRepository,
            PurchaseItemRepository purchaseItemRepository, ShopOwnerRepository shopOwnerRepository,
            FestivalEventService productFestivalService) {
        this(aiClient, productCatalogService, saleItemRepository, inventoryBatchRepository, festivalEventRepository,
                marketPriceRepository, purchaseItemRepository, shopOwnerRepository, productFestivalService, null);
    }

    public AiIntegrationService(AiClient aiClient, ProductCatalogService productCatalogService,
            SaleItemRepository saleItemRepository, InventoryBatchRepository inventoryBatchRepository,
            FestivalEventRepository festivalEventRepository, MarketPriceRepository marketPriceRepository,
            PurchaseItemRepository purchaseItemRepository, ShopOwnerRepository shopOwnerRepository) {
        this(aiClient, productCatalogService, saleItemRepository, inventoryBatchRepository, festivalEventRepository,
                marketPriceRepository, purchaseItemRepository, shopOwnerRepository, null);
    }

    public AiIntegrationService(AiClient aiClient, ProductCatalogService productCatalogService,
            SaleItemRepository saleItemRepository) {
        this(aiClient, productCatalogService, saleItemRepository, null, null, null, null, null);
    }

    public AiIntegrationService(AiClient aiClient, ProductCatalogService productCatalogService,
            SaleItemRepository saleItemRepository, FestivalEventService productFestivalService) {
        this(aiClient, productCatalogService, saleItemRepository, null, null, null, null, null,
                productFestivalService);
    }

    public AiDtos.StatusResponse status() {
        return aiClient.get("/api/v1/ai/status", AiDtos.StatusResponse.class);
    }

    public AiDtos.InventoryInsightsResponse inventoryInsights(ShopOwnerPrincipal principal) {
        List<ProductResponse> products = productCatalogService.listProducts(principal, null);
        List<Map<String, Object>> contexts = products.stream()
                .map(this::productContext)
                .map(context -> asProductContextMap(context))
                .toList();
        Map<String, Object> observations = new LinkedHashMap<>();
        List<SaleItem> inventorySales = saleItemRepository.findAllByShop_IdOrderBySale_SoldAtAsc(principal.shopId());
        var account = shopOwnerRepository == null ? null
                : shopOwnerRepository.findByIdAndShop_Id(principal.ownerId(), principal.shopId()).orElse(null);
        ZoneId timezone = shopTimezone(account == null ? null : account.getShop().getTimezone());
        for (SaleItem item : inventorySales == null ? List.<SaleItem>of() : inventorySales) {
            String key = item.getProduct().getId().toString();
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> daily = (List<Map<String, Object>>) observations.computeIfAbsent(key, ignored -> new ArrayList<Map<String, Object>>());
            String day = item.getSale().getSoldAt().atZone(timezone).format(DateTimeFormatter.ISO_LOCAL_DATE);
            mergeObservation(daily, day, item.getQuantity());
        }
        addStockoutObservations(observations, stockoutDays(principal.shopId(), timezone));
        Map<String, Object> batches = new LinkedHashMap<>();
        for (InventoryBatch batch : inventoryBatchRepository == null ? List.<InventoryBatch>of()
                : inventoryBatchRepository.findAllByShop_IdAndQuantityGreaterThan(principal.shopId(), BigDecimal.ZERO)) {
            if (batch.getExpiryDate() == null) continue;
            String key = batch.getProduct().getId().toString();
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> productBatches = (List<Map<String, Object>>) batches.computeIfAbsent(key, ignored -> new ArrayList<Map<String, Object>>());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("batch_number", batch.getBatchNumber());
            item.put("expiry_date", batch.getExpiryDate().toString());
            item.put("quantity", decimalText(batch.getQuantity()));
            productBatches.add(item);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("products", contexts);
        payload.put("observations", observations);
        payload.put("batches", batches);
        return aiClient.post(
                "/api/v1/ai/inventory-insights",
                payload,
                AiDtos.InventoryInsightsResponse.class);
    }

    public AiDtos.DemandForecastResponse demandForecast(
            ShopOwnerPrincipal principal,
            AiDtos.DemandForecastRequest request) {
        if (request == null || request.productId() == null) {
            throw new IllegalArgumentException("A product id is required.");
        }
        int horizonDays = request.horizonDays() == null ? 30 : request.horizonDays();
        if (horizonDays < 1 || horizonDays > 365) {
            throw new IllegalArgumentException("Forecast horizon must be between 1 and 365 days.");
        }

        ProductResponse product = productCatalogService.getProduct(principal, request.productId());
        Map<String, Object> productContext = asProductContextMap(productContext(product));
        var account = shopOwnerRepository == null ? null
                : shopOwnerRepository.findByIdAndShop_Id(principal.ownerId(), principal.shopId()).orElse(null);
        ZoneId timezone = shopTimezone(account == null ? null : account.getShop().getTimezone());
        List<Map<String, Object>> observations = dailyObservations(
                saleItemRepository.findAllByShop_IdAndProduct_IdOrderBySale_SoldAtAsc(
                        principal.shopId(), request.productId()), timezone);
        addStockoutObservations(observations, stockoutDays(principal.shopId(), timezone)
                .getOrDefault(request.productId(), java.util.Set.of()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("product", productContext);
        payload.put("horizon_days", horizonDays);
        payload.put("observations", observations);
        return aiClient.post("/api/v1/ai/demand-forecast", payload, AiDtos.DemandForecastResponse.class);
    }

    public AiDtos.ProcurementRecommendationsResponse procurementRecommendations(
            ShopOwnerPrincipal principal,
            AiDtos.ProcurementRecommendationsRequest request) {
        int horizonDays = request == null || request.horizonDays() == null
                ? 30
                : request.horizonDays();
        if (horizonDays < 1 || horizonDays > 365) {
            throw new IllegalArgumentException("Recommendation horizon must be between 1 and 365 days.");
        }

        List<ProductResponse> products = productCatalogService.listProducts(principal, null);
        var ownerAccount = shopOwnerRepository == null ? null
                : shopOwnerRepository.findByIdAndShop_Id(principal.ownerId(), principal.shopId()).orElse(null);
        String marketArea = request == null || request.marketArea() == null || request.marketArea().isBlank()
                ? (ownerAccount == null ? null : firstLocation(ownerAccount.getShop().getMarketArea(),
                        LocalMarketDefaults.forCity(ownerAccount.getShop().getCity()),
                        ownerAccount.getShop().getCity(), ownerAccount.getShop().getState()))
                : request.marketArea().trim();
        ZoneId timezone = shopTimezone(ownerAccount == null ? null : ownerAccount.getShop().getTimezone());
        Map<Long, java.util.Set<LocalDate>> stockoutsByProduct = stockoutDays(principal.shopId(), timezone);
        Map<Long, FestivalEventService.FestivalProcurementContext> productFestivalContext =
                productFestivalService == null ? Map.of() : productFestivalService.procurementContext(principal, horizonDays);
        List<Map<String, Object>> contexts = new ArrayList<>();
        for (ProductResponse product : products) {
            AiDtos.ProductContext context = productContext(product);
            Map<String, Object> map = asProductContextMap(context);
            if (request != null && request.leadTimeDays() != null) {
                map.put("lead_time_days", request.leadTimeDays());
            }
            FestivalEventService.FestivalProcurementContext productFestival = productFestivalContext.get(product.id());
            if (productFestival != null) {
                map.put("festival_calendar_event", productFestival.eventName());
                map.put("festival_demand_factor", decimalText(productFestival.demandFactor()));
                map.put("festival_days_until", productFestival.daysUntil());
                map.put("festival_duration_days", productFestival.durationDays());
                map.put("festival_confidence", productFestival.confidence());
            }
            if (purchaseItemRepository != null) {
                map.put("outstanding_purchase_quantity", decimalText(purchaseItemRepository.outstandingQuantity(principal.shopId(), product.id())));
            }
            if (supplierQuoteService != null) {
                List<SupplierQuoteResponse> recordedQuotes = supplierQuoteService.list(principal, product.id());
                List<SupplierQuoteResponse> currentQuotes = recordedQuotes.stream()
                        .filter(quote -> !quote.stale() && quote.supplierActive() && quote.availableQuantity().signum() > 0)
                        .toList();
                long excludedQuotes = recordedQuotes.size() - currentQuotes.size();
                if (excludedQuotes > 0) map.put("supplier_quote_excluded_count", excludedQuotes);
                if (!currentQuotes.isEmpty()) {
                    map.put("supplier_quotes", currentQuotes.stream().map(this::supplierQuoteContext).toList());
                    if (request == null || request.leadTimeDays() == null) {
                        map.put("lead_time_days", currentQuotes.stream().mapToInt(SupplierQuoteResponse::leadTimeDays).max().orElseThrow());
                    }
                }
            }
            if (marketPriceRepository != null) {
                String commodity = product.marketCommodity() == null || product.marketCommodity().isBlank()
                        ? product.name() : product.marketCommodity();
                List<com.smartstock.entities.MarketPrice> localPrices = marketArea == null || marketArea.isBlank()
                        ? List.of() : marketPriceRepository
                                .findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(
                                        principal.shopId(), commodity, marketArea);
                boolean localityFallback = localPrices.isEmpty();
                if (localityFallback) {
                    List<com.smartstock.entities.MarketPrice> available = marketPriceRepository
                            .findAllByShop_IdAndCommodityIgnoreCaseOrderByPriceDateDesc(principal.shopId(), commodity);
                    String city = ownerAccount == null ? null : ownerAccount.getShop().getCity();
                    String state = ownerAccount == null ? null : ownerAccount.getShop().getState();
                    String bestArea = available.stream()
                            .filter(price -> (city == null || city.isBlank()) && (state == null || state.isBlank())
                                    || localityRank(price.getMarketArea(), marketArea, city, state) <= 1)
                            .min(java.util.Comparator
                            .comparingInt((com.smartstock.entities.MarketPrice price) -> localityRank(
                                    price.getMarketArea(), marketArea, city, state)))
                            .map(com.smartstock.entities.MarketPrice::getMarketArea).orElse(null);
                    localPrices = bestArea == null ? List.of() : available.stream()
                            .filter(price -> price.getMarketArea().equalsIgnoreCase(bestArea)).toList();
                }
                if (!localPrices.isEmpty()) {
                    var latest = localPrices.getFirst();
                    BigDecimal comparablePrice = MarketPriceUnitConverter.convert(
                            latest.getPrice(), latest.getUnit(), latest.getPackSize(), product.unit(), product.name());
                    boolean stalePrice = latest.getPriceDate().isBefore(java.time.LocalDate.now().minusDays(7));
                    if (comparablePrice != null && !stalePrice) map.put("market_price", decimalText(comparablePrice));
                    map.put("market_price_is_stale", stalePrice || comparablePrice == null);
                    map.put("market_price_date", latest.getPriceDate().toString());
                    map.put("market_price_source", latest.getSource());
                    map.put("market_area", latest.getMarketArea());
                    map.put("market_name", latest.getMarketName());
                    map.put("market_commodity", commodity);
                    map.put("market_area_fallback", localityFallback);
                    java.time.LocalDate historyCutoff = java.time.LocalDate.now(timezone).minusDays(89);
                    java.util.Map<LocalDate, BigDecimal> dailyMarketPrices = new java.util.TreeMap<>();
                    for (var observation : localPrices) {
                        if (!observation.getMarketName().equalsIgnoreCase(latest.getMarketName())
                                || !observation.getSource().equalsIgnoreCase(latest.getSource())
                                || observation.getPriceDate().isBefore(historyCutoff)
                                || observation.getPriceDate().isAfter(java.time.LocalDate.now(timezone))) continue;
                        BigDecimal converted = MarketPriceUnitConverter.convert(
                                observation.getPrice(), observation.getUnit(), observation.getPackSize(), product.unit(), product.name());
                        if (converted != null) dailyMarketPrices.put(observation.getPriceDate(), converted);
                    }
                    map.put("market_price_history", dailyMarketPrices.entrySet().stream().map(entry -> Map.of(
                            "date", entry.getKey().toString(), "price", entry.getValue())).toList());
                    if (!localityFallback) {
                        List<Map<String, Object>> regionalHistory = new ArrayList<>();
                        java.util.Set<String> areas = new java.util.LinkedHashSet<>();
                        java.util.Set<String> datesByArea = new java.util.HashSet<>();
                        for (var observation : marketPriceRepository
                                .findTop1000ByShop_IdAndCommodityIgnoreCaseAndPriceDateGreaterThanEqualOrderByPriceDateDesc(
                                        principal.shopId(), commodity, historyCutoff)) {
                            String area = observation.getMarketArea().trim();
                            String key = area.toLowerCase(Locale.ROOT) + "|" + observation.getMarketName().toLowerCase(Locale.ROOT);
                            if (area.equalsIgnoreCase(latest.getMarketArea())
                                    || !observation.getSource().equalsIgnoreCase(latest.getSource())
                                    || observation.getPriceDate().isBefore(historyCutoff)
                                    || observation.getPriceDate().isAfter(java.time.LocalDate.now(timezone))
                                    || (!areas.contains(key) && areas.size() >= 5)
                                    || !datesByArea.add(key + ":" + observation.getPriceDate())) continue;
                            BigDecimal price = MarketPriceUnitConverter.convert(observation.getPrice(),
                                    observation.getUnit(), observation.getPackSize(), product.unit(), product.name());
                            if (price == null || price.signum() <= 0) continue;
                            areas.add(key);
                            regionalHistory.add(Map.of("area", area, "source", observation.getSource(),
                                    "market_name", observation.getMarketName(),
                                    "date", observation.getPriceDate().toString(), "price", price));
                        }
                        map.put("regional_market_history", regionalHistory);
                    }
                    if (localityFallback) map.put("market_area_fallback_reason", "No observation was available for "
                            + (marketArea == null || marketArea.isBlank() ? "a configured shop locality" : marketArea)
                            + "; using the best available shop-recorded locality match (" + localityLabel(
                                    localityRank(latest.getMarketArea(), marketArea,
                                            ownerAccount == null ? null : ownerAccount.getShop().getCity(),
                                            ownerAccount == null ? null : ownerAccount.getShop().getState()))
                            + ") from " + latest.getMarketArea() + ".");
                }
            }
            if (inventoryBatchRepository != null) {
                map.put("expiry_risk_quantity", decimalText(inventoryBatchRepository
                        .findAllByShop_IdAndQuantityGreaterThan(principal.shopId(), BigDecimal.ZERO).stream()
                        .filter(batch -> batch.getProduct().getId().equals(product.id()))
                        .filter(batch -> batch.getExpiryDate() != null && !batch.getExpiryDate().isAfter(java.time.LocalDate.now().plusDays(30)))
                        .map(InventoryBatch::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add)));
            }
            contexts.add(map);
        }

        Map<String, Object> observationsByProduct = new LinkedHashMap<>();
        for (SaleItem item : saleItemRepository.findAllByShop_IdOrderBySale_SoldAtAsc(principal.shopId())) {
            String productKey = item.getProduct().getId().toString();
            observationsByProduct.computeIfAbsent(productKey, ignored -> new ArrayList<Map<String, Object>>());
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> observations = (List<Map<String, Object>>) observationsByProduct.get(productKey);
            String day = item.getSale().getSoldAt().atZone(timezone)
                    .format(DateTimeFormatter.ISO_LOCAL_DATE);
            mergeObservation(observations, day, item.getQuantity());
        }
        addStockoutObservations(observationsByProduct, stockoutsByProduct);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("products", contexts);
        payload.put("horizon_days", horizonDays);
        String newsLocality = ownerAccount == null ? marketArea : java.util.stream.Stream.of(
                ownerAccount.getShop().getCity(), ownerAccount.getShop().getState())
                .filter(value -> value != null && !value.isBlank()).collect(java.util.stream.Collectors.joining(", "));
        payload.put("news_locality", newsLocality == null || newsLocality.isBlank() ? null : newsLocality);
        if (request != null && request.availableBudget() != null) {
            payload.put("available_budget", request.availableBudget().toPlainString());
        }
        payload.put("observations", observationsByProduct);
        return aiClient.post(
                "/api/v1/ai/procurement-recommendations",
                payload,
                AiDtos.ProcurementRecommendationsResponse.class);
    }

    private AiDtos.ProductContext productContext(ProductResponse product) {
        return new AiDtos.ProductContext(
                product.id(),
                product.name(),
                product.sku(),
                product.unit(),
                product.currentStock(),
                null,
                product.lowStockThreshold(),
                product.purchasePrice(),
                null,
                null);
    }

    private Map<String, Object> asProductContextMap(AiDtos.ProductContext context) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("product_id", context.productId());
        map.put("product_name", context.productName());
        map.put("sku", context.sku());
        map.put("unit", context.unit());
        map.put("current_stock", decimalText(context.currentStock()));
        map.put("low_stock_threshold", decimalText(context.lowStockThreshold()));
        map.put("purchase_price", context.purchasePrice() == null ? null : decimalText(context.purchasePrice()));
        map.put("lead_time_days", context.leadTimeDays());
        map.put("budget", context.budget() == null ? null : decimalText(context.budget()));
        return map;
    }

    private Map<String, Object> supplierQuoteContext(SupplierQuoteResponse quote) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("supplier_id", quote.supplierId()); context.put("supplier_name", quote.supplierName());
        context.put("unit_price", decimalText(quote.unitPrice())); context.put("available_quantity", decimalText(quote.availableQuantity()));
        context.put("lead_time_days", quote.leadTimeDays()); context.put("quote_date", quote.quoteDate().toString());
        context.put("valid_until", quote.validUntil() == null ? null : quote.validUntil().toString());
        context.put("reliability_score", decimalText(quote.completeDeliveryRate()));
        context.put("reliability_sample_size", quote.reliabilitySampleSize());
        context.put("average_actual_delivery_days", decimalText(quote.averageActualDeliveryDays()));
        context.put("delivery_duration_sample_size", quote.deliveryDurationSampleSize());
        return context;
    }

    private List<Map<String, Object>> dailyObservations(List<SaleItem> items, ZoneId timezone) {
        List<Map<String, Object>> observations = new ArrayList<>();
        for (SaleItem item : items) {
            String day = item.getSale().getSoldAt().atZone(timezone)
                    .format(DateTimeFormatter.ISO_LOCAL_DATE);
            mergeObservation(observations, day, item.getQuantity());
        }
        return observations;
    }

    private void mergeObservation(List<Map<String, Object>> observations, String day, BigDecimal quantity) {
        for (Map<String, Object> observation : observations) {
            if (day.equals(observation.get("date"))) {
                BigDecimal existing = new BigDecimal(observation.get("quantity").toString());
                observation.put("quantity", decimalText(existing.add(quantity)));
                return;
            }
        }
        Map<String, Object> observation = new LinkedHashMap<>();
        observation.put("date", day);
        observation.put("quantity", decimalText(quantity));
        observations.add(observation);
    }

    private Map<Long, java.util.Set<LocalDate>> stockoutDays(Long shopId, ZoneId timezone) {
        if (stockMovementRepository == null) return Map.of();
        List<StockMovement> movements = stockMovementRepository.findAllByShop_IdOrderByCreatedAtAscIdAsc(shopId);
        Map<Long, java.util.Set<LocalDate>> result = new LinkedHashMap<>();
        Map<Long, BigDecimal> balances = new LinkedHashMap<>();
        Map<Long, LocalDate> lastMovementDay = new LinkedHashMap<>();
        for (StockMovement movement : movements == null ? List.<StockMovement>of() : movements) {
            if (movement.getCreatedAt() == null || movement.getProduct() == null) continue;
            Long productId = movement.getProduct().getId();
            if (productId == null) continue;
            LocalDate day = movement.getCreatedAt().atZone(timezone).toLocalDate();
            BigDecimal balance = balances.getOrDefault(productId, BigDecimal.ZERO);
            LocalDate priorDay = lastMovementDay.get(productId);
            java.util.Set<LocalDate> days = result.computeIfAbsent(productId, ignored -> new java.util.LinkedHashSet<>());
            if (priorDay != null) {
                LocalDate cursor = priorDay.plusDays(1);
                while (!cursor.isAfter(day)) {
                    if (balance.signum() <= 0 && !cursor.isBefore(LocalDate.now(timezone).minusDays(3649))) days.add(cursor);
                    cursor = cursor.plusDays(1);
                }
            }
            balance = balance.add(movement.getQuantityDelta());
            balances.put(productId, balance);
            if (balance.signum() <= 0 && !day.isBefore(LocalDate.now(timezone).minusDays(3649))) days.add(day);
            lastMovementDay.put(productId, day);
        }
        LocalDate today = LocalDate.now(timezone);
        balances.forEach((productId, balance) -> {
            LocalDate lastDay = lastMovementDay.get(productId);
            if (balance.signum() <= 0 && lastDay != null) {
                LocalDate cursor = lastDay.plusDays(1).isBefore(today.minusDays(3649))
                        ? today.minusDays(3649) : lastDay.plusDays(1);
                java.util.Set<LocalDate> days = result.computeIfAbsent(productId, ignored -> new java.util.LinkedHashSet<>());
                while (!cursor.isAfter(today)) {
                    days.add(cursor);
                    cursor = cursor.plusDays(1);
                }
            }
        });
        return result;
    }

    private void addStockoutObservations(
            Map<String, Object> observationsByProduct,
            Map<Long, java.util.Set<LocalDate>> stockoutsByProduct) {
        stockoutsByProduct.forEach((productId, days) -> {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> observations = (List<Map<String, Object>>) observationsByProduct
                    .computeIfAbsent(productId.toString(), ignored -> new ArrayList<Map<String, Object>>());
            addStockoutObservations(observations, days);
        });
    }

    private void addStockoutObservations(List<Map<String, Object>> observations, java.util.Set<LocalDate> days) {
        for (LocalDate day : days) {
            String dateText = day.toString();
            Map<String, Object> existing = observations.stream()
                    .filter(item -> dateText.equals(item.get("date"))).findFirst().orElse(null);
            if (existing == null) {
                Map<String, Object> marker = new LinkedHashMap<>();
                marker.put("date", dateText);
                marker.put("quantity", "0.0000");
                marker.put("stockout_constrained", true);
                observations.add(marker);
            } else {
                existing.put("stockout_constrained", true);
            }
        }
    }

    private static ZoneId shopTimezone(String timezone) {
        try {
            return timezone == null || timezone.isBlank() ? ZoneId.of("Asia/Kolkata") : ZoneId.of(timezone);
        } catch (java.time.DateTimeException invalidTimezone) {
            return ZoneId.of("Asia/Kolkata");
        }
    }

    private static String decimalText(BigDecimal value) {
        return value == null
                ? null
                : value.setScale(4, RoundingMode.HALF_UP).toPlainString();
    }

    private static int localityRank(String area, String locality, String city, String state) {
        if (sameArea(area, locality)) return 0;
        if (sameArea(area, city)) return 1;
        if (sameArea(area, state)) return 2;
        return 3;
    }

    private static String localityLabel(int rank) {
        return switch (rank) { case 0 -> "same locality"; case 1 -> "same city"; case 2 -> "same state"; default -> "shop data, locality not matched"; };
    }

    private static String firstLocation(String... values) {
        for (String value : values) if (value != null && !value.isBlank()) return value;
        return null;
    }

    private static boolean sameArea(String left, String right) {
        return left != null && right != null && left.trim().equalsIgnoreCase(right.trim());
    }

}
