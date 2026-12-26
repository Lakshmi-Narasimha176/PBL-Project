package com.smartstock.festival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.FestivalEvent;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.notifications.NotificationService;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class FestivalCalendarSyncServiceTest {
    @Test
    void importsIndianRegionalCandidatesWithExplicitConfidenceAndMultiDayRanges() throws Exception {
        HttpServer nager = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        nager.createContext("/api/v4/Holidays/IN", exchange -> {
            byte[] bytes = "[]".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (var output = exchange.getResponseBody()) { output.write(bytes); }
        });
        HttpServer india = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicReference<String> requestedState = new AtomicReference<>();
        india.createContext("/v1/festivals/", exchange -> {
            requestedState.set(exchange.getRequestURI().getRawQuery());
            int year = Integer.parseInt(exchange.getRequestURI().getPath().substring(
                    exchange.getRequestURI().getPath().lastIndexOf('/') + 1));
            String body = "{\"data\":["
                    + "{\"date\":\"" + year + "-01-26\",\"name\":\"Republic Day\","
                    + "\"kind\":\"national\",\"rule\":\"Fixed date\"},"
                    + "{\"date\":\"" + year + "-01-14\",\"endDate\":\"" + year + "-01-16\","
                    + "\"name\":\"Pongal\",\"tamil\":\"பொங்கல்\",\"kind\":\"tamil\","
                    + "\"regions\":[\"TN\"],\"rule\":\"Thai 1 to Thai 3\"},"
                    + "{\"date\":\"" + year + "-11-04\",\"name\":\"Chhath Puja\","
                    + "\"kind\":\"hindu\",\"regions\":[\"north\"]},"
                    + "{\"date\":\"" + year + "-03-10\",\"name\":\"Eid al-Fitr\","
                    + "\"kind\":\"islamic\",\"expected\":true,\"rule\":\"Moon sighting may move this date\"}],"
                    + "\"meta\":{\"note\":\"Computed dates can differ by local almanac.\"}}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (var output = exchange.getResponseBody()) { output.write(bytes); }
        });
        nager.start();
        india.start();
        try {
            Shop shop = new Shop("Shop", "Address");
            ReflectionTestUtils.setField(shop, "id", 12L);
            shop.setState("Tamil Nadu");
            shop.updateMarketProfile(null, "Asia/Kolkata");
            FestivalEventRepository events = mock(FestivalEventRepository.class);
            ShopOwnerRepository owners = mock(ShopOwnerRepository.class);
            ProductRepository products = mock(ProductRepository.class);
            NotificationService notifications = mock(NotificationService.class);
            Map<String, FestivalEvent> stored = new LinkedHashMap<>();
            when(events.findByShop_IdAndSourceKey(eq(12L), anyString()))
                    .thenAnswer(call -> Optional.ofNullable(stored.get(call.getArgument(1))));
            when(events.save(any(FestivalEvent.class))).thenAnswer(call -> {
                FestivalEvent event = call.getArgument(0);
                if (event.getId() == null) ReflectionTestUtils.setField(event, "id", (long) stored.size() + 1);
                stored.put(event.getSourceKey(), event);
                return event;
            });

            FestivalCalendarSyncService service = new FestivalCalendarSyncService(events, owners, products, notifications,
                    "http://127.0.0.1:" + nager.getAddress().getPort(), true,
                    "http://127.0.0.1:" + india.getAddress().getPort(), true);
            ShopOwnerPrincipal principal = new ShopOwnerPrincipal(3L, 12L);

            assertEquals(12, service.syncShop(principal, shop));
            assertEquals(12, service.syncShop(principal, shop));
            assertEquals(12, stored.size());
            assertEquals("state=TN", requestedState.get());

            FestivalEvent pongal = stored.values().stream().filter(event -> event.getName().equals("Pongal")
                    && event.getStartDate().getYear() == LocalDate.now().getYear() + 1).findFirst().orElseThrow();
            assertEquals(LocalDate.of(LocalDate.now().getYear() + 1, 1, 14), pongal.getStartDate());
            assertEquals(LocalDate.of(LocalDate.now().getYear() + 1, 1, 16), pongal.getEndDate());
            assertEquals(pongal.getStartDate(), pongal.getSourceStartDate());
            assertEquals(pongal.getEndDate(), pongal.getSourceEndDate());
            assertEquals("LOW", pongal.getDateConfidence());
            assertTrue(pongal.isDateTentative());
            assertEquals("STATE_UT", pongal.getDateScope());

            FestivalEvent republicDay = stored.values().stream().filter(event -> event.getName().equals("Republic Day")
                    && event.getStartDate().getYear() == LocalDate.now().getYear() + 1).findFirst().orElseThrow();
            assertEquals("HIGH", republicDay.getDateConfidence());
            assertEquals("NATIONAL", republicDay.getDateScope());

            FestivalEvent eid = stored.values().stream().filter(event -> event.getName().equals("Eid al-Fitr")
                    && event.getStartDate().getYear() == LocalDate.now().getYear() + 1).findFirst().orElseThrow();
            assertTrue(eid.isDateTentative());
            assertEquals("LOW", eid.getDateConfidence());
            assertTrue(eid.getCalendarDateNotes().contains("local almanac"));
            assertTrue(stored.values().stream().noneMatch(event -> event.getName().equals("Chhath Puja")));
            verify(events, times(24)).save(any(FestivalEvent.class));
        } finally {
            nager.stop(0);
            india.stop(0);
        }
    }

    @Test
    void importsOnlyNationalAndMatchingStatePublicHolidaysAndUpsertsThem() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v4/Holidays/IN", exchange -> {
            int year = Integer.parseInt(exchange.getRequestURI().getPath().substring(
                    exchange.getRequestURI().getPath().lastIndexOf('/') + 1));
            String body = "[{\"date\":\"" + year + "-01-26\",\"name\":\"Republic Day\","
                    + "\"nationalHoliday\":true,\"subdivisionCodes\":null,\"holidayTypes\":[\"Public\"]},"
                    + "{\"startDate\":\"" + year + "-11-01\",\"endDate\":\"" + year + "-11-02\",\"name\":\"Karnataka Rajyotsava\","
                    + "\"localName\":\"Kannada Rajyotsava\",\"nationalHoliday\":false,\"subdivisionCodes\":[\"IN-KA\"],\"holidayTypes\":[\"Public\"]},"
                    + "{\"date\":\"" + year + "-11-01\",\"name\":\"Tamil Day\","
                    + "\"nationalHoliday\":false,\"subdivisionCodes\":[\"IN-TN\"],\"holidayTypes\":[\"Public\"]},"
                    + "{\"date\":\"" + year + "-12-01\",\"name\":\"Observance\","
                    + "\"nationalHoliday\":true,\"holidayTypes\":[\"Observance\"]}]";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (var output = exchange.getResponseBody()) { output.write(bytes); }
        });
        server.start();
        try {
            Shop shop = new Shop("Shop", "Address");
            ReflectionTestUtils.setField(shop, "id", 7L);
            shop.setState("Karnataka");
            shop.updateMarketProfile(null, "Asia/Kolkata");
            ShopOwner owner = new ShopOwner(shop, "Owner", "owner@example.test", "hash");
            FestivalEventRepository events = mock(FestivalEventRepository.class);
            ShopOwnerRepository owners = mock(ShopOwnerRepository.class);
            ProductRepository products = mock(ProductRepository.class);
            NotificationService notifications = mock(NotificationService.class);
            Map<String, FestivalEvent> stored = new LinkedHashMap<>();
            when(products.findAllByShop_IdOrderByNameAsc(7L)).thenReturn(List.of());
            when(events.findByShop_IdAndSourceKey(eq(7L), anyString()))
                    .thenAnswer(call -> Optional.ofNullable(stored.get(call.getArgument(1))));
            when(events.save(any(FestivalEvent.class))).thenAnswer(call -> {
                FestivalEvent event = call.getArgument(0);
                if (event.getId() == null) ReflectionTestUtils.setField(event, "id", (long) stored.size() + 1);
                stored.put(event.getSourceKey(), event);
                return event;
            });
            FestivalCalendarSyncService service = new FestivalCalendarSyncService(events, owners, products,
                    notifications, "http://127.0.0.1:" + server.getAddress().getPort(), true);

            ShopOwnerPrincipal principal = new ShopOwnerPrincipal(9L, 7L);
            int first = service.syncShop(principal, shop);
            int second = service.syncShop(principal, shop);

            assertEquals(8, first);
            assertEquals(8, second);
            assertEquals(8, stored.size());
            assertEquals(4, stored.values().stream().filter(event -> event.getState() == null).count());
            assertEquals(4, stored.values().stream().filter(event -> "Karnataka".equals(event.getState())).count());
            FestivalEvent multiDay = stored.values().stream().filter(event -> event.getName().equals("Karnataka Rajyotsava"))
                    .findFirst().orElseThrow();
            assertEquals(multiDay.getStartDate().plusDays(1), multiDay.getEndDate());
            assertEquals(multiDay.getStartDate(), multiDay.getSourceStartDate());
            assertEquals("Kannada Rajyotsava", multiDay.getRegionalName());
            assertEquals("PROVIDER_CANDIDATE", multiDay.getDateStatus());
            assertTrue(multiDay.getProductIds().isEmpty());

            LocalDate ownerDate = multiDay.getStartDate().plusDays(2);
            multiDay.update(multiDay.getName(), multiDay.getState(), multiDay.getCity(), ownerDate, ownerDate, java.util.Set.of());
            multiDay.applyImported(multiDay.getName(), multiDay.getRegionalName(), multiDay.getState(),
                    multiDay.getSourceStartDate(), multiDay.getSourceEndDate(), "Nager.Date", multiDay.getSourceKey(),
                    "nager-date-v4:test", false, "STATE_UT", "refresh");
            assertEquals(ownerDate, multiDay.getStartDate());
            assertEquals("CONFLICTING_SOURCE", multiDay.getDateStatus());
            assertTrue(multiDay.getCalendarDateNotes().contains("owner-resolved"));
            // Every refresh upserts the same eight source keys across the configured year window.
            verify(events, times(16)).save(any(FestivalEvent.class));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void fallsBackToValidatedLocalKarnatakaCalendarWhenExternalProvidersFail() {
        Shop shop = new Shop("Bengaluru Shop", "MG Road");
        ReflectionTestUtils.setField(shop, "id", 21L);
        shop.setState("Karnataka");
        shop.updateMarketProfile("KR Market", "Asia/Kolkata");
        FestivalEventRepository events = mock(FestivalEventRepository.class);
        ShopOwnerRepository owners = mock(ShopOwnerRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        NotificationService notifications = mock(NotificationService.class);
        Map<String, FestivalEvent> stored = new LinkedHashMap<>();
        when(events.findByShop_IdAndSourceKey(eq(21L), anyString()))
                .thenAnswer(call -> Optional.ofNullable(stored.get(call.getArgument(1))));
        when(events.save(any(FestivalEvent.class))).thenAnswer(call -> {
            FestivalEvent event = call.getArgument(0);
            if (event.getId() == null) ReflectionTestUtils.setField(event, "id", (long) stored.size() + 1);
            stored.put(event.getSourceKey(), event);
            return event;
        });

        FestivalCalendarSyncService service = new FestivalCalendarSyncService(events, owners, products, notifications,
                "http://127.0.0.1:1", true, "http://127.0.0.1:1", true);
        ShopOwnerPrincipal principal = new ShopOwnerPrincipal(5L, 21L);

        int first = service.syncShop(principal, shop);
        int second = service.syncShop(principal, shop);

        assertTrue(first > 0, "Fallback calendar must populate upcoming festivals");
        assertEquals(first, second);
        assertEquals(first, stored.size(), "Repeated refresh must be idempotent");
        assertTrue(stored.values().stream().anyMatch(e -> e.getName().contains("Ugadi")));
        assertTrue(stored.values().stream().anyMatch(e -> e.getName().contains("New Year")));
    }
}
