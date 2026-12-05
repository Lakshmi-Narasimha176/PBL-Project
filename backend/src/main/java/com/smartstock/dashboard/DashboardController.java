package com.smartstock.dashboard;

import com.smartstock.auth.ShopOwnerPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {
    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping
    public DashboardResponse overview(
            @AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(defaultValue = "30") int days) {
        if (days < 7 || days > 90) {
            throw new InvalidDashboardRequestException("Chart date range must be between 7 and 90 days.");
        }
        return service.overview(owner, days);
    }
}
