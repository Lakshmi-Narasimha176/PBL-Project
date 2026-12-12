package com.smartstock.festivals;

import com.smartstock.auth.ShopOwnerPrincipal;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/festivals")
public class FestivalEventController {
    private final FestivalEventService service;
    public FestivalEventController(FestivalEventService service) { this.service = service; }
    @GetMapping public List<FestivalEventResponse> list(@AuthenticationPrincipal ShopOwnerPrincipal owner) { return service.list(owner); }
    @GetMapping("/overlapping") public List<FestivalEventResponse> overlapping(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam LocalDate from, @RequestParam LocalDate to) { return service.overlapping(owner, from, to); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public FestivalEventResponse create(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @Valid @RequestBody FestivalEventRequest request) { return service.create(owner, request); }
    @PutMapping("/{id}") public FestivalEventResponse update(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long id, @Valid @RequestBody FestivalEventRequest request) { return service.update(owner, id, request); }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long id) { service.delete(owner, id); }
}
