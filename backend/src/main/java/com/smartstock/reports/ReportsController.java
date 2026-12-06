package com.smartstock.reports;

import com.smartstock.auth.ShopOwnerPrincipal;
import java.time.Instant;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportsController {
    private final ReportsService service;
    public ReportsController(ReportsService service) { this.service = service; }

    @GetMapping
    public ReportsResponse get(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam Instant from, @RequestParam Instant to) {
        return service.get(owner, from, to);
    }
}
