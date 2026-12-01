package com.smartstock.ai;

import com.smartstock.auth.ShopOwnerPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ai")
public class AiController {
    private final AiIntegrationService aiIntegrationService;

    public AiController(AiIntegrationService aiIntegrationService) {
        this.aiIntegrationService = aiIntegrationService;
    }

    @GetMapping("/status")
    public AiDtos.StatusResponse status() {
        return aiIntegrationService.status();
    }

    @GetMapping("/inventory-insights")
    public AiDtos.InventoryInsightsResponse inventoryInsights(
            @AuthenticationPrincipal ShopOwnerPrincipal principal) {
        return aiIntegrationService.inventoryInsights(principal);
    }

    @PostMapping("/demand-forecast")
    public AiDtos.DemandForecastResponse demandForecast(
            @AuthenticationPrincipal ShopOwnerPrincipal principal,
            @Valid @RequestBody AiDtos.DemandForecastRequest request) {
        return aiIntegrationService.demandForecast(principal, request);
    }

    @PostMapping("/procurement-recommendations")
    public AiDtos.ProcurementRecommendationsResponse procurementRecommendations(
            @AuthenticationPrincipal ShopOwnerPrincipal principal,
            @Valid @RequestBody(required = false) AiDtos.ProcurementRecommendationsRequest request) {
        return aiIntegrationService.procurementRecommendations(principal, request);
    }
}
