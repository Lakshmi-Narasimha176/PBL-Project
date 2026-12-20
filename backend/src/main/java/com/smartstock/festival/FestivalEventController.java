package com.smartstock.festival;

import com.smartstock.auth.ShopOwnerPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.lang.Nullable;

@RestController("productFestivalEventController")
@RequestMapping("/api/v1/festival-events")
public class FestivalEventController {
    private final FestivalEventService service;
    private final FestivalCalendarSyncService calendar;
    public FestivalEventController(FestivalEventService service, @Nullable FestivalCalendarSyncService calendar) {
        this.service = service;
        this.calendar = calendar;
    }

    @GetMapping
    public List<FestivalEventService.FestivalEventResponse> list(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return service.list(owner);
    }

    @PostMapping("/sync")
    public java.util.Map<String, Integer> syncCalendar(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        com.smartstock.entities.Shop shop = calendar.findShop(owner);
        return java.util.Map.of("importedCount", calendar.syncShop(owner, shop));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FestivalEventService.FestivalEventResponse create(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @Valid @RequestBody EventRequest request) {
        return service.create(owner, request.toServiceRequest());
    }

    @PutMapping("/{eventId}")
    public FestivalEventService.FestivalEventResponse update(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long eventId, @Valid @RequestBody EventRequest request) {
        return service.update(owner, eventId, request.toServiceRequest());
    }

    @DeleteMapping("/{eventId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal ShopOwnerPrincipal owner, @PathVariable Long eventId) {
        service.delete(owner, eventId);
    }

    @GetMapping("/{eventId}/analysis")
    public FestivalEventService.FestivalAnalysisResponse analyze(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long eventId) {
        return service.analyze(owner, eventId);
    }

    public record EventRequest(@NotBlank @Size(max = 120) String eventName,
            @Size(max = 100) String state, @Size(max = 100) String city,
            @NotNull LocalDate startDate, @NotNull LocalDate endDate,
            @NotNull @Size(min = 1, max = 100) List<Long> productIds) {
        FestivalEventService.FestivalEventRequest toServiceRequest() {
            return new FestivalEventService.FestivalEventRequest(eventName, state, city, startDate, endDate, productIds);
        }
    }
}
