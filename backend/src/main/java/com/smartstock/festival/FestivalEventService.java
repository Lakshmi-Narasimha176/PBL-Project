package com.smartstock.festival;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.FestivalEvent;
import com.smartstock.entities.Shop;
import com.smartstock.notifications.NotificationService;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.ShopRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service("productFestivalEventService")
public class FestivalEventService {
    private static final int MAX_EVENTS = 500;
    private static final int MAX_PRODUCTS_PER_EVENT = 100;
    private static final int REQUIRED_OCCURRENCES = 2;
    private static final ZoneId SHOP_CALENDAR_ZONE = ZoneId.of("Asia/Kolkata");
    private final FestivalEventRepository events;
    private final ProductRepository products;
    private final SaleItemRepository saleItems;
    private final ShopRepository shops;
    private final NotificationService notifications;

    public FestivalEventService(FestivalEventRepository events, ProductRepository products,
            SaleItemRepository saleItems, ShopRepository shops) {
        this(events, products, saleItems, shops, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public FestivalEventService(FestivalEventRepository events, ProductRepository products,
            SaleItemRepository saleItems, ShopRepository shops, NotificationService notifications) {
        this.events = events;
        this.products = products;
        this.saleItems = saleItems;
        this.shops = shops;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<FestivalEventResponse> list(ShopOwnerPrincipal owner) {
        requireOwner(owner);
        List<FestivalEvent> result = events.findAllByShop_IdOrderByStartDateAsc(owner.shopId());
        List<com.smartstock.entities.Product> catalog = products.findAllByShop_IdOrderByNameAsc(owner.shopId());
        return result.stream().map(event -> response(event, catalog)).toList();
    }

    @Transactional
    public FestivalEventResponse create(ShopOwnerPrincipal owner, FestivalEventRequest request) {
        validate(owner, request);
        if (events.countByShop_Id(owner.shopId()) >= MAX_EVENTS) {
            throw new InvalidFestivalEventException("This shop has reached the 500 event limit.");
        }
        Shop shop = shops.findByIdAndOwner_Id(owner.shopId(), owner.ownerId())
                .orElseThrow(() -> new InvalidFestivalEventException("The authenticated shop could not be loaded."));
        FestivalEvent saved = events.save(new FestivalEvent(shop, clean(request.eventName()),
                cleanOptional(request.state()), cleanOptional(request.city()), request.startDate(), request.endDate(),
                normalizedProductIds(request.productIds())));
        publishDemandNotifications(owner, saved);
        return response(saved, products.findAllByShop_IdOrderByNameAsc(owner.shopId()));
    }

    @Transactional
    public FestivalEventResponse update(ShopOwnerPrincipal owner, Long eventId, FestivalEventRequest request) {
        validate(owner, request);
        FestivalEvent event = find(owner, eventId);
        if (notifications != null) notifications.resolveFestivalEvent(owner.shopId(), eventId);
        event.update(clean(request.eventName()), cleanOptional(request.state()), cleanOptional(request.city()),
                request.startDate(), request.endDate(), normalizedProductIds(request.productIds()));
        FestivalEvent saved = events.save(event);
        publishDemandNotifications(owner, saved);
        return response(saved, products.findAllByShop_IdOrderByNameAsc(owner.shopId()));
    }

    @Transactional
    public void delete(ShopOwnerPrincipal owner, Long eventId) {
        FestivalEvent event = find(owner, eventId);
        if (notifications != null) notifications.resolveFestivalEvent(owner.shopId(), eventId);
        events.delete(event);
    }

    @Transactional(readOnly = true)
    public FestivalAnalysisResponse analyze(ShopOwnerPrincipal owner, Long eventId) {
        FestivalEvent target = find(owner, eventId);
        List<Long> productIds = target.getProductIds().stream().sorted().toList();
        if (productIds.isEmpty()) {
            return new FestivalAnalysisResponse(target.getId(), target.getEventName(), target.getStartDate(),
                    target.getEndDate(), 0, "INSUFFICIENT_HISTORY", List.of());
        }
        long eventDays = java.time.temporal.ChronoUnit.DAYS.between(target.getStartDate(), target.getEndDate()) + 1;
        List<FestivalEvent> previous = events.previousOccurrences(owner.shopId(), target.getEventName(),
                target.getState(), target.getCity(), target.getStartDate(), target.getId()).stream()
                .limit(5).toList();
        Map<Long, String> productNames = products.findAllByShop_IdAndIdInOrderByNameAsc(owner.shopId(), productIds)
                .stream().collect(Collectors.toMap(product -> product.getId(), product -> product.getName()));
        if (productNames.size() != productIds.size()) throw new ProductNotFoundException();

        Map<Long, List<BigDecimal>> eventRatesByProduct = new java.util.LinkedHashMap<>();
        Map<Long, List<BigDecimal>> normalRatesByProduct = new java.util.LinkedHashMap<>();
        productIds.forEach(id -> {
            eventRatesByProduct.put(id, new ArrayList<>());
            normalRatesByProduct.put(id, new ArrayList<>());
        });
        for (FestivalEvent occurrence : previous) {
            long occurrenceDays = java.time.temporal.ChronoUnit.DAYS.between(
                    occurrence.getStartDate(), occurrence.getEndDate()) + 1;
            if (occurrenceDays < 1) continue;
            Map<Long, BigDecimal> eventQuantities = periodQuantities(owner.shopId(), productIds,
                    occurrence.getStartDate(), occurrence.getEndDate().plusDays(1));
            Map<Long, BigDecimal> normalQuantities = periodQuantities(owner.shopId(), productIds,
                    occurrence.getStartDate().minusDays(28), occurrence.getStartDate());
            for (Long productId : productIds) {
                BigDecimal baselineDaily = normalQuantities.getOrDefault(productId, BigDecimal.ZERO)
                        .divide(new BigDecimal("28"), 6, RoundingMode.HALF_UP);
                if (baselineDaily.signum() <= 0) continue;
                eventRatesByProduct.get(productId).add(eventQuantities.getOrDefault(productId, BigDecimal.ZERO)
                        .divide(BigDecimal.valueOf(occurrenceDays), 6, RoundingMode.HALF_UP));
                normalRatesByProduct.get(productId).add(baselineDaily);
            }
        }

        List<ProductDemandSignal> signals = new ArrayList<>();
        for (Long productId : productIds) {
            List<BigDecimal> eventDailyRates = eventRatesByProduct.get(productId);
            List<BigDecimal> normalDailyRates = normalRatesByProduct.get(productId);
            if (eventDailyRates.size() < REQUIRED_OCCURRENCES) {
                signals.add(new ProductDemandSignal(productId, productNames.get(productId), null, null, null,
                        "INSUFFICIENT_HISTORY", eventDailyRates.size(), "low", null,
                        "At least two prior matching event periods with non-zero baseline sales are required."));
                continue;
            }
            BigDecimal eventRate = average(eventDailyRates);
            BigDecimal normalRate = average(normalDailyRates);
            BigDecimal change = eventRate.subtract(normalRate).multiply(new BigDecimal("100"))
                    .divide(normalRate, 2, RoundingMode.HALF_UP);
            String direction = change.compareTo(new BigDecimal("5")) > 0 ? "INCREASE"
                    : change.compareTo(new BigDecimal("-5")) < 0 ? "DECREASE" : "STABLE";
            BigDecimal additional = direction.equals("INCREASE")
                    ? eventRate.subtract(normalRate).multiply(BigDecimal.valueOf(eventDays))
                            .setScale(4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(4);
            signals.add(new ProductDemandSignal(productId, productNames.get(productId), normalRate, eventRate,
                    change, direction, eventDailyRates.size(), eventDailyRates.size() >= 3 ? "medium" : "low", additional,
                    "Observed sales quantities are compared with the 28 days before each configured occurrence. "
                            + "The suggested additional quantity is historical incremental event demand only; "
                            + "it does not account for current stock or open purchase orders."));
        }
        int used = signals.stream().filter(signal -> signal.demandChangePercent() != null)
                .mapToInt(ProductDemandSignal::historicalOccurrencesUsed).min().orElse(0);
        String sufficiency = signals.stream().anyMatch(s -> "INSUFFICIENT_HISTORY".equals(s.direction()))
                ? "INSUFFICIENT_HISTORY" : "SUFFICIENT";
        return new FestivalAnalysisResponse(target.getId(), target.getEventName(), target.getStartDate(),
                target.getEndDate(), used, sufficiency, List.copyOf(signals));
    }

    @Transactional(readOnly = true)
    public Map<Long, FestivalProcurementContext> procurementContext(ShopOwnerPrincipal owner, int horizonDays) {
        requireOwner(owner);
        LocalDate today = LocalDate.now(SHOP_CALENDAR_ZONE);
        LocalDate horizonEnd = today.plusDays(horizonDays);
        Map<Long, FestivalProcurementContext> result = new java.util.LinkedHashMap<>();
        events.findAllByShop_IdOrderByStartDateAsc(owner.shopId()).stream()
                .filter(event -> !event.getStartDate().isBefore(today) && !event.getStartDate().isAfter(horizonEnd))
                .limit(10)
                .forEach(event -> {
                    FestivalAnalysisResponse analysis = analyze(owner, event.getId());
                    long daysUntil = java.time.temporal.ChronoUnit.DAYS.between(today, event.getStartDate());
                    long duration = java.time.temporal.ChronoUnit.DAYS.between(event.getStartDate(), event.getEndDate()) + 1;
                    for (ProductDemandSignal signal : analysis.products()) {
                        if (!"INCREASE".equals(signal.direction()) || signal.normalDailyQuantity() == null
                                || signal.normalDailyQuantity().signum() <= 0 || result.containsKey(signal.productId())) continue;
                        BigDecimal factor = signal.eventDailyQuantity().divide(signal.normalDailyQuantity(), 4,
                                RoundingMode.HALF_UP);
                        if (factor.compareTo(BigDecimal.TEN) > 0) continue;
                        result.put(signal.productId(), new FestivalProcurementContext(event.getEventName(), factor,
                                (int) daysUntil, (int) duration, signal.confidence()));
                    }
                });
        return Map.copyOf(result);
    }

    private void publishDemandNotifications(ShopOwnerPrincipal owner, FestivalEvent event) {
        if (notifications == null || event.getId() == null
                || event.getStartDate().isBefore(LocalDate.now(SHOP_CALENDAR_ZONE))) return;
        FestivalAnalysisResponse analysis = analyze(owner, event.getId());
        for (ProductDemandSignal signal : analysis.products()) {
            if ("INCREASE".equals(signal.direction()) && signal.demandChangePercent() != null
                    && signal.suggestedAdditionalQuantity() != null) {
                notifications.festivalDemand(event.getShop(), event.getId(), signal.productId(), signal.productName(),
                        event.getEventName(), event.getStartDate(), signal.demandChangePercent(),
                        signal.suggestedAdditionalQuantity());
            }
        }
    }

    private Map<Long, BigDecimal> periodQuantities(Long shopId, List<Long> productIds, LocalDate from, LocalDate to) {
        Instant start = from.atStartOfDay(SHOP_CALENDAR_ZONE).toInstant();
        Instant end = to.atStartOfDay(SHOP_CALENDAR_ZONE).toInstant();
        return saleItems.quantitiesByProductAndPeriod(shopId, start, end, productIds).stream()
                .collect(Collectors.toMap(row -> ((Number) row[0]).longValue(),
                        row -> row[1] instanceof BigDecimal amount ? amount : new BigDecimal(row[1].toString())));
    }

    private void validate(ShopOwnerPrincipal owner, FestivalEventRequest request) {
        requireOwner(owner);
        if (request == null || request.eventName() == null || request.eventName().isBlank()
                || request.eventName().trim().length() > 120 || request.startDate() == null || request.endDate() == null
                || request.endDate().isBefore(request.startDate())
                || java.time.temporal.ChronoUnit.DAYS.between(request.startDate(), request.endDate()) > 90) {
            throw new InvalidFestivalEventException("Provide an event name and valid dates no more than 91 days apart.");
        }
        if (request.productIds() == null || request.productIds().isEmpty()
                || request.productIds().size() > MAX_PRODUCTS_PER_EVENT
                || request.productIds().stream().anyMatch(id -> id == null || id <= 0)) {
            throw new InvalidFestivalEventException("Select between 1 and 100 valid products for the event.");
        }
        if (request.state() != null && request.state().trim().length() > 100
                || request.city() != null && request.city().trim().length() > 100) {
            throw new InvalidFestivalEventException("State and city must be 100 characters or fewer.");
        }
        Set<Long> productIds = normalizedProductIds(request.productIds());
        if (!productIds.isEmpty()) {
            List<com.smartstock.entities.Product> selectedProducts = products.findAllByShop_IdAndIdInOrderByNameAsc(
                    owner.shopId(), productIds.stream().toList());
            if (selectedProducts.size() != productIds.size()
                    || selectedProducts.stream().anyMatch(product -> !product.isActive())) {
                throw new ProductNotFoundException();
            }
        }
    }

    private FestivalEvent find(ShopOwnerPrincipal owner, Long id) {
        requireOwner(owner);
        return events.findByShop_IdAndId(owner.shopId(), id).orElseThrow(FestivalEventNotFoundException::new);
    }

    private FestivalEventResponse response(FestivalEvent event, List<com.smartstock.entities.Product> catalog) {
        List<Long> suggestions = event.getProductIds().isEmpty() && event.getSourceName() != null
                ? FestivalProductMatcher.suggestions(event.getEventName(), catalog) : List.of();
        List<RecommendedProduct> recommended = FestivalProductMatcher.recommendedProducts(event.getEventName(), catalog)
                .stream()
                .map(item -> new RecommendedProduct(item.name(), item.category(), item.reason(), item.inShop()))
                .toList();
        return new FestivalEventResponse(event.getId(), event.getEventName(), event.getState(), event.getCity(),
                event.getStartDate(), event.getEndDate(), event.getProductIds().stream().sorted().toList(),
                event.getSourceName(), event.getSourceName() != null && event.getProductIds().isEmpty(), suggestions,
                event.getRegionalName(), event.getSourceRevision(), event.getSourceStartDate(), event.getSourceEndDate(),
                event.getDateStatus(), event.getDateConfidence(), event.isDateTentative(), event.getDateScope(),
                event.getCalendarDateNotes(), recommended);
    }

    private static void requireOwner(ShopOwnerPrincipal owner) {
        if (owner == null || owner.shopId() == null || owner.ownerId() == null) {
            throw new InvalidFestivalEventException("An authenticated shop is required.");
        }
    }

    private static Set<Long> normalizedProductIds(List<Long> ids) {
        return new LinkedHashSet<>(ids);
    }

    private static String clean(String value) { return value.trim(); }
    private static String cleanOptional(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private static BigDecimal average(List<BigDecimal> values) {
        return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(values.size()), 6, RoundingMode.HALF_UP);
    }

    public record FestivalEventRequest(String eventName, String state, String city,
            LocalDate startDate, LocalDate endDate, List<Long> productIds) { }
    public record RecommendedProduct(String name, String category, String reason, boolean inShop) { }
    public record FestivalEventResponse(Long id, String eventName, String state, String city,
            LocalDate startDate, LocalDate endDate, List<Long> productIds, String sourceName,
            boolean requiresProductReview, List<Long> suggestedProductIds, String regionalName,
            String sourceRevision, LocalDate sourceStartDate, LocalDate sourceEndDate,
            String dateStatus, String dateConfidence, boolean dateTentative, String dateScope,
            String calendarDateNotes, List<RecommendedProduct> recommendedProducts) {
        public FestivalEventResponse(Long id, String eventName, String state, String city,
                LocalDate startDate, LocalDate endDate, List<Long> productIds, String sourceName,
                boolean requiresProductReview, List<Long> suggestedProductIds, String regionalName,
                String sourceRevision, LocalDate sourceStartDate, LocalDate sourceEndDate,
                String dateStatus, String dateConfidence, boolean dateTentative, String dateScope, String calendarDateNotes) {
            this(id, eventName, state, city, startDate, endDate, productIds, sourceName,
                    requiresProductReview, suggestedProductIds, regionalName, sourceRevision, sourceStartDate,
                    sourceEndDate, dateStatus, dateConfidence, dateTentative, dateScope, calendarDateNotes, List.of());
        }
        public FestivalEventResponse(Long id, String eventName, String state, String city,
                LocalDate startDate, LocalDate endDate, List<Long> productIds, String sourceName,
                boolean requiresProductReview, List<Long> suggestedProductIds) {
            this(id, eventName, state, city, startDate, endDate, productIds, sourceName,
                    requiresProductReview, suggestedProductIds, null, null, null, null,
                    "OWNER_ENTERED", "UNRATED", false, "SHOP_LOCAL", null, List.of());
        }
    }
    public record ProductDemandSignal(Long productId, String productName, BigDecimal normalDailyQuantity,
            BigDecimal eventDailyQuantity, BigDecimal demandChangePercent, String direction,
            int historicalOccurrencesUsed, String confidence,
            BigDecimal suggestedAdditionalQuantity, String explanation) { }
    public record FestivalAnalysisResponse(Long eventId, String eventName, LocalDate startDate, LocalDate endDate,
            int historicalOccurrencesUsed, String dataSufficiency, List<ProductDemandSignal> products) { }
    public record FestivalProcurementContext(String eventName, BigDecimal demandFactor,
            int daysUntil, int durationDays, String confidence) { }
}
