package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.AiDtos;
import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ProductInfo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.concurrent.CompletableFuture;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

public final class AiInsightsView extends BorderPane implements DesktopScreen {
    private final BackendApi backendApi;
    private final VBox content = new VBox(18);
    private final Label status = new Label("Checking AI service...");
    private final Label message = new Label("");
    private final ComboBox<ProductChoice> productChoice = new ComboBox<>();
    private final TextField horizon = new TextField("30");
    private final TextField leadTime = new TextField();
    private final TextField budget = new TextField();
    private final VBox inventoryCards = new VBox(10);
    private final VBox forecastCard = new VBox(8);
    private final VBox recommendationCards = new VBox(10);

    private volatile boolean closed = false;
    private CompletableFuture<?> inFlightStatus;
    private CompletableFuture<?> inFlightInventory;
    private CompletableFuture<?> inFlightProducts;
    private CompletableFuture<?> inFlightForecast;
    private CompletableFuture<?> inFlightRecommendations;

    public AiInsightsView(BackendApi backendApi) {
        this.backendApi = backendApi;
        getStyleClass().add("ai-view");
        setCenter(createWorkspace());
    }

    private ScrollPane createWorkspace() {
        content.setPadding(new Insets(38, 42, 48, 42));

        Label eyebrow = new Label("CONTEXT-AWARE PROCUREMENT");
        eyebrow.getStyleClass().add("eyebrow");
        Label heading = new Label("AI Insights");
        heading.getStyleClass().add("page-heading");
        Label description = new Label(
                "Explainable, shop-scoped inventory and demand analysis. Forecasting is limited when sales history is unavailable.");
        description.getStyleClass().add("page-description");

        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button refresh = new Button("Refresh analysis");
        refresh.getStyleClass().add("inventory-primary-button");
        refresh.setOnAction(event -> refresh());
        status.getStyleClass().add("inventory-status-neutral");
        header.getChildren().addAll(status, spacer, refresh);

        GridPane forecastControls = new GridPane();
        forecastControls.setHgap(10);
        forecastControls.setVgap(8);
        forecastControls.add(controlLabel("Product"), 0, 0);
        forecastControls.add(controlLabel("Horizon (days)"), 1, 0);
        forecastControls.add(controlLabel("Lead time (days, optional)"), 2, 0);
        forecastControls.add(controlLabel("Available budget (optional)"), 3, 0);
        forecastControls.add(productChoice, 0, 1);
        forecastControls.add(horizon, 1, 1);
        forecastControls.add(leadTime, 2, 1);
        forecastControls.add(budget, 3, 1);
        productChoice.setPrefWidth(280);
        horizon.setPrefWidth(130);
        leadTime.setPrefWidth(170);
        budget.setPrefWidth(170);
        horizon.getStyleClass().add("inventory-form-input");
        leadTime.getStyleClass().add("inventory-form-input");
        budget.getStyleClass().add("inventory-form-input");

        message.getStyleClass().add("inventory-status-neutral");
        inventoryCards.getStyleClass().add("ai-card-group");
        forecastCard.getStyleClass().add("ai-card");
        recommendationCards.getStyleClass().add("ai-card-group");

        VBox inventorySection = new VBox(8,
                sectionLabel("INVENTORY RISK"),
                inventoryCards);
        VBox forecastSection = new VBox(8,
                sectionLabel("DEMAND FORECAST"),
                forecastCard);
        VBox recommendationSection = new VBox(8,
                sectionLabel("PROCUREMENT RECOMMENDATIONS"),
                recommendationCards);

        content.getChildren().addAll(
                eyebrow,
                heading,
                description,
                header,
                forecastControls,
                message,
                inventorySection,
                forecastSection,
                recommendationSection);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("workspace-scroll");
        return scroll;
    }

    private Label controlLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("inventory-form-label");
        return label;
    }

    private Label sectionLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("metric-title");
        return label;
    }

    @Override
    public void start() {
        refresh();
    }

    @Override
    public AiInsightsView root() {
        return this;
    }

    @Override
    public void close() {
        closed = true;
        cancelFuture(inFlightStatus);
        cancelFuture(inFlightInventory);
        cancelFuture(inFlightProducts);
        cancelFuture(inFlightForecast);
        cancelFuture(inFlightRecommendations);
    }

    private void cancelFuture(CompletableFuture<?> future) {
        if (future != null && !future.isDone()) {
            future.cancel(true);
        }
    }

    public void refresh() {
        if (closed) {
            return;
        }
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(this::refresh);
            return;
        }
        status.setText("Checking AI service...");
        message.setText("Loading real shop analysis...");
        inventoryCards.getChildren().setAll(loadingCard("Loading inventory risks"));
        forecastCard.getChildren().setAll();
        recommendationCards.getChildren().setAll(loadingCard("Loading procurement recommendations"));

        cancelFuture(inFlightStatus);
        cancelFuture(inFlightInventory);
        cancelFuture(inFlightProducts);

        CompletableFuture<AiDtos.StatusResponse> statusFuture = backendApi.aiStatus();
        CompletableFuture<AiDtos.InventoryInsightsResponse> inventoryFuture =
                backendApi.aiInventoryInsights();
        CompletableFuture<java.util.List<ProductInfo>> productsFuture =
                backendApi.listProducts(null);

        inFlightStatus = statusFuture;
        inFlightInventory = inventoryFuture;
        inFlightProducts = productsFuture;

        CompletableFuture<Void> statusResult = statusFuture.thenAccept(result -> {
            if (!closed) {
                Platform.runLater(() -> {
                    if (!closed) {
                        status.setText("AI service connected");
                    }
                });
            }
        }).exceptionally(error -> {
            if (!closed) {
                Platform.runLater(() -> {
                    if (!closed) {
                        status.setText("AI service unavailable");
                    }
                });
            }
            return null;
        });
        CompletableFuture<Void> inventoryResult = inventoryFuture.thenAccept(result -> {
            if (!closed) {
                Platform.runLater(() -> {
                    if (!closed) {
                        renderInventory(result);
                    }
                });
            }
        }).exceptionally(error -> {
            if (!closed) {
                Platform.runLater(() -> {
                    if (!closed) {
                        inventoryCards.getChildren().setAll(errorCard(
                                "Inventory insights unavailable",
                                "The backend could not complete the inventory analysis."));
                    }
                });
            }
            return null;
        });
        CompletableFuture<Void> productsResult = productsFuture.thenAccept(products -> {
            if (!closed) {
                Platform.runLater(() -> {
                    if (closed) {
                        return;
                    }
                    productChoice.getItems().setAll(products.stream()
                            .map(product -> new ProductChoice(product.id(), product.name()))
                            .toList());
                    if (!productChoice.getItems().isEmpty()) {
                        productChoice.getSelectionModel().selectFirst();
                    }
                    renderForecastAndRecommendations();
                });
            }
        }).exceptionally(error -> {
            if (!closed) {
                Platform.runLater(() -> {
                    if (!closed) {
                        productChoice.getItems().clear();
                        forecastCard.getChildren().setAll(errorCard(
                                "Forecast unavailable",
                                "The product list could not be loaded. Refresh after the backend responds."));
                        recommendationCards.getChildren().setAll(errorCard(
                                "Recommendations unavailable",
                                "The product list could not be loaded. Refresh after the backend responds."));
                    }
                });
            }
            return null;
        });

        CompletableFuture.allOf(statusResult, inventoryResult, productsResult)
                .thenRun(() -> {
                    if (!closed) {
                        Platform.runLater(() -> {
                            if (!closed) {
                                message.setText("Analysis loaded. A section may be unavailable; refresh to retry.");
                                message.getStyleClass().remove("inventory-status-error");
                                message.getStyleClass().add("inventory-status-neutral");
                            }
                        });
                    }
                });
    }

    private void renderForecastAndRecommendations() {
        if (closed) {
            return;
        }
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(this::renderForecastAndRecommendations);
            return;
        }
        forecastCard.getChildren().setAll(loadingCard("Loading demand forecast"));
        recommendationCards.getChildren().setAll(loadingCard("Loading procurement recommendations"));

        ProductChoice choice = productChoice.getSelectionModel().getSelectedItem();
        if (choice == null) {
            forecastCard.getChildren().setAll(errorCard(
                    "No product selected",
                    "Create a product before requesting a forecast."));
            recommendationCards.getChildren().setAll(errorCard(
                    "No products available",
                    "Create products to receive procurement recommendations."));
            return;
        }

        cancelFuture(inFlightForecast);
        cancelFuture(inFlightRecommendations);

        int forecastHorizon = parsePositive(horizon.getText(), 30);
        CompletableFuture<AiDtos.DemandForecastResponse> forecastFuture =
                backendApi.aiDemandForecast(new AiDtos.DemandForecastRequest(choice.id(), forecastHorizon));
        inFlightForecast = forecastFuture;

        forecastFuture.thenAccept(response -> {
            if (!closed) {
                Platform.runLater(() -> {
                    if (closed) {
                        return;
                    }
                    forecastCard.getChildren().clear();
                    forecastCard.getChildren().addAll(
                            detailLabel("Product", choice.name()),
                            detailLabel("Model / rule", response.modelOrRule()),
                            detailLabel("Predicted total", decimal(response.predictedTotalQuantity())),
                            detailLabel("Confidence", response.confidence()),
                            detailLabel("Data sufficiency", response.dataSufficiency()),
                            detailLabel("Accuracy status", response.accuracyStatus()),
                            detailLabel("Uncertainty", response.uncertainty()),
                            detailLabel("Explanation", response.reason()));
                });
            }
        }).exceptionally(error -> {
            if (!closed) {
                Platform.runLater(() -> {
                    if (closed) {
                        return;
                    }
                    forecastCard.getChildren().setAll(errorCard(
                            "Forecast unavailable",
                            "The backend could not complete the forecast request."));
                });
            }
            return null;
        });

        Integer lead = parseOptionalPositive(leadTime.getText());
        Integer leadTimeHorizon = parsePositive(horizon.getText(), 30);
        BigDecimal budgetValue = parseOptionalDecimal(budget.getText());
        CompletableFuture<AiDtos.ProcurementRecommendationsResponse> recsFuture =
                backendApi.aiProcurementRecommendations(
                        new AiDtos.ProcurementRecommendationsRequest(
                                lead,
                                leadTimeHorizon,
                                budgetValue));
        inFlightRecommendations = recsFuture;

        recsFuture.thenAccept(response -> {
            if (!closed) {
                Platform.runLater(() -> {
                    if (closed) {
                        return;
                    }
                    recommendationCards.getChildren().clear();
                    if (response.recommendations().isEmpty()) {
                        recommendationCards.getChildren().add(errorCard(
                                "No recommendations",
                                "No active product recommendations are available."));
                        return;
                    }
                    for (AiDtos.ProcurementRecommendation recommendation : response.recommendations()) {
                        recommendationCards.getChildren().add(recommendationCard(recommendation));
                    }
                });
            }
        }).exceptionally(error -> {
            if (!closed) {
                Platform.runLater(() -> {
                    if (closed) {
                        return;
                    }
                    recommendationCards.getChildren().setAll(errorCard(
                            "Recommendations unavailable",
                            "The backend could not complete the procurement request."));
                });
            }
            return null;
        });
    }

    private void renderInventory(AiDtos.InventoryInsightsResponse response) {
        inventoryCards.getChildren().clear();
        inventoryCards.getChildren().add(summaryCard(
                "Inventory analysed",
                response.productCount() + " products · "
                        + response.lowStockCount() + " low stock · "
                        + response.outOfStockCount() + " out of stock"));
        for (AiDtos.InventoryRisk risk : response.risks()) {
            if (!"healthy".equals(risk.riskType())
                    || (risk.actionableAlerts() != null && !risk.actionableAlerts().isEmpty())
                    || (risk.movementStatus() != null && !"steady".equals(risk.movementStatus())
                            && !"unknown".equals(risk.movementStatus()))) {
                inventoryCards.getChildren().add(summaryCard(
                        risk.productName() + " — " + risk.riskType().replace('_', ' '),
                        "Stock " + decimal(risk.currentStock())
                                + " " + risk.unit()
                                + " · Threshold " + decimal(risk.lowStockThreshold())
                                + (risk.stockCoverageDays() == null ? "" : " · Coverage " + decimal(risk.stockCoverageDays()) + " days")
                                + (risk.predictedStockoutDate() == null ? "" : " · Possible stockout " + risk.predictedStockoutDate())
                                + (risk.movementStatus() == null ? "" : " · Movement " + risk.movementStatus().replace('_', ' '))
                                + (risk.excessQuantity() == null || risk.excessQuantity().signum() <= 0 ? "" : " · Excess " + decimal(risk.excessQuantity()))
                                + (risk.estimatedWastageCost() == null ? "" : " · Potential wastage cost " + decimal(risk.estimatedWastageCost()))
                                + ". " + risk.reason()
                                + (risk.actionableAlerts() == null || risk.actionableAlerts().isEmpty() ? "" : " Actions: " + String.join(" ", risk.actionableAlerts()))
                                + " Confidence: " + risk.confidence()
                                + "; data: " + risk.dataSufficiency()));
            }
        }
        if (inventoryCards.getChildren().size() == 1) {
            inventoryCards.getChildren().add(summaryCard(
                    "No elevated inventory risk",
                    "All reported products are above their configured low-stock thresholds."));
        }
    }

    private VBox recommendationCard(AiDtos.ProcurementRecommendation recommendation) {
        VBox card = new VBox(6);
        card.getStyleClass().add("ai-card");
        card.getChildren().addAll(
                detailLabel("Product", recommendation.productId().toString()),
                detailLabel("Recommendation", recommendation.recommendationType().replace('_', ' ')),
                detailLabel("Suggested quantity",
                        recommendation.suggestedQuantity() == null
                                ? "Not calculable"
                                : decimal(recommendation.suggestedQuantity())),
                detailLabel("Forecast demand",
                        recommendation.forecastDemand() == null
                                ? "Unavailable"
                                : decimal(recommendation.forecastDemand())),
                detailLabel("Expected procurement cost", recommendation.expectedCost() == null ? "Unavailable" : decimal(recommendation.expectedCost())),
                detailLabel("Stock coverage", recommendation.stockCoverageDays() == null ? "Unavailable" : decimal(recommendation.stockCoverageDays()) + " days"),
                detailLabel("CAPI objective", recommendation.capiObjectiveValue() == null ? "Unavailable" : decimal(recommendation.capiObjectiveValue())),
                detailLabel("Market reference", recommendation.suggestedMarket() == null ? "Shop purchase cost" : recommendation.suggestedMarket()),
                detailLabel("Market locality fallback", recommendation.marketAreaFallbackReason() == null
                        ? "No locality fallback used" : recommendation.marketAreaFallbackReason()),
                detailLabel("Confidence", recommendation.confidence()),
                detailLabel("Data sufficiency", recommendation.dataSufficiency()),
                detailLabel("Forecast model", recommendation.forecastModel() == null
                        ? recommendation.modelOrRule() : recommendation.forecastModel()),
                detailLabel("Validation WAPE", recommendation.forecastValidationWape() == null
                        ? "Unavailable" : decimal(recommendation.forecastValidationWape())),
                detailLabel("Validation bias", recommendation.forecastValidationBias() == null
                        ? "Unavailable" : decimal(recommendation.forecastValidationBias())),
                detailLabel("Rule", recommendation.modelOrRule()),
                detailLabel("Explanation", recommendation.reason()));
        return card;
    }

    private VBox summaryCard(String title, String detail) {
        VBox card = new VBox(5);
        card.getStyleClass().add("ai-card");
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("setup-title");
        Label detailLabel = new Label(detail);
        detailLabel.getStyleClass().add("setup-description");
        detailLabel.setWrapText(true);
        card.getChildren().addAll(titleLabel, detailLabel);
        return card;
    }

    private VBox loadingCard(String text) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        ProgressIndicator indicator = new ProgressIndicator();
        indicator.setPrefSize(18, 18);
        row.getChildren().addAll(indicator, new Label(text));
        VBox card = new VBox(row);
        card.getStyleClass().add("ai-card");
        return card;
    }

    private VBox errorCard(String title, String detail) {
        return summaryCard(title, detail);
    }

    private Label detailLabel(String label, String value) {
        Label result = new Label(label + ": " + value);
        result.getStyleClass().add("setup-description");
        result.setWrapText(true);
        return result;
    }

    private static String decimal(BigDecimal value) {
        return value == null
                ? "Unavailable"
                : value.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static int parsePositive(String value, int fallback) {
        try {
            int result = Integer.parseInt(value.trim());
            return result >= 1 && result <= 365 ? result : fallback;
        } catch (Exception exception) {
            return fallback;
        }
    }

    private static Integer parseOptionalPositive(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            int result = Integer.parseInt(value.trim());
            return result >= 1 && result <= 365 ? result : null;
        } catch (Exception exception) {
            return null;
        }
    }

    private static BigDecimal parseOptionalDecimal(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            BigDecimal result = new BigDecimal(value.trim());
            return result.signum() >= 0 ? result : null;
        } catch (Exception exception) {
            return null;
        }
    }

    private record ProductChoice(Long id, String name) {
        @Override
        public String toString() {
            return name;
        }
    }
}
