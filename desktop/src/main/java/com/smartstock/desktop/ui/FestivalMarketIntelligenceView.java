package com.smartstock.desktop.ui;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.ShopSettingsProfile;
import com.smartstock.desktop.api.UpdateShopProfileRequest;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/** Native JavaFX workspaces backed by the same shop-scoped festival and market APIs as web. */
public final class FestivalMarketIntelligenceView extends VBox {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final BackendApi api;
    private final TabPane tabs = new TabPane();
    private final FestivalPane festivals;
    private final MarketPane markets;

    public FestivalMarketIntelligenceView(BackendApi api, boolean openMarketPrices) {
        this.api = api;
        this.festivals = new FestivalPane();
        this.markets = new MarketPane();
        setSpacing(14);
        setPadding(new Insets(28, 38, 40, 38));
        Label title = new Label("Festival and market intelligence");
        title.getStyleClass().add("page-heading");
        Label intro = new Label("Review product-linked festival demand and recorded prices for your shop locality.");
        intro.getStyleClass().add("page-description");
        Tab festivalTab = new Tab("Festivals", festivals);
        Tab marketTab = new Tab("Market prices", markets);
        festivalTab.setClosable(false);
        marketTab.setClosable(false);
        tabs.getTabs().setAll(festivalTab, marketTab);
        tabs.getSelectionModel().select(openMarketPrices ? marketTab : festivalTab);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        getChildren().addAll(title, intro, tabs);
    }

    private final class FestivalPane extends VBox {
        private final ListView<JsonNode> eventList = new ListView<>();
        private final ListView<ProductInfo> productList = new ListView<>();
        private final TextField name = new TextField();
        private final TextField state = new TextField();
        private final TextField city = new TextField();
        private final DatePicker startDate = new DatePicker();
        private final DatePicker endDate = new DatePicker();
        private final TextArea analysis = new TextArea();
        private final Label status = statusLabel();
        private Long editingId;

        FestivalPane() {
            setSpacing(12);
            eventList.setId("festival-event-list");
            eventList.setPrefHeight(190);
            eventList.setCellFactory(list -> new ListCell<>() {
                @Override protected void updateItem(JsonNode event, boolean empty) {
                    super.updateItem(event, empty);
                    setText(empty || event == null ? null : text(event, "eventName") + " · "
                            + text(event, "startDate") + " to " + text(event, "endDate")
                            + (event.hasNonNull("sourceName") ? " · " + text(event, "dateConfidence")
                                    + (event.path("dateTentative").asBoolean() ? " tentative" : "") : ""));
                }
            });
            eventList.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> {
                if (selected != null) populate(selected);
            });
            productList.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
            productList.setPrefHeight(150);
            productList.setCellFactory(list -> new ListCell<>() {
                @Override protected void updateItem(ProductInfo product, boolean empty) {
                    super.updateItem(product, empty);
                    setText(empty || product == null ? null : product.name() + " · "
                            + (product.category() == null ? "Uncategorized" : product.category()));
                }
            });
            name.setPromptText("Event name"); state.setPromptText("State"); city.setPromptText("City");
            startDate.setPromptText("Start date"); endDate.setPromptText("End date");
            analysis.setEditable(false); analysis.setWrapText(true); analysis.setPrefRowCount(6);
            analysis.setPromptText("Select an event and choose Analyze to see historical product demand signals.");
            Button refresh = new Button("Refresh"); refresh.setOnAction(event -> load());
            Button newEvent = new Button("New event"); newEvent.setOnAction(event -> clearForm());
            Button save = new Button("Save event"); save.setOnAction(event -> saveEvent());
            Button delete = new Button("Delete selected"); delete.setOnAction(event -> deleteEvent());
            Button analyze = new Button("Analyze historical demand"); analyze.setOnAction(event -> analyzeEvent());
            GridPane fields = new GridPane(); fields.setHgap(10); fields.setVgap(9);
            add(fields, 0, "Event name", name); add(fields, 1, "State", state); add(fields, 2, "City", city);
            add(fields, 3, "Start date", startDate); add(fields, 4, "End date", endDate);
            VBox products = new VBox(5, new Label("Relevant products (select one or more)"), productList);
            VBox form = new VBox(9, fields, products, new HBox(8, newEvent, save, delete, analyze));
            HBox split = new HBox(14, new VBox(6, new Label("Saved events"), eventList), form);
            HBox.setHgrow(split.getChildren().get(1), Priority.ALWAYS);
            VBox.setVgrow(eventList, Priority.ALWAYS); VBox.setVgrow(productList, Priority.ALWAYS);
            getChildren().addAll(status, refresh, split, new Label("Historical analysis"), analysis);
            load();
        }

        private void load() {
            status.setText("Loading festival events and products…");
            api.festivalEvents("GET", "", null).thenCombine(api.listProducts(""), (rows, products) -> {
                List<JsonNode> events = new ArrayList<>(); rows.forEach(events::add);
                return Map.entry(events, products);
            }).whenComplete((result, error) -> Platform.runLater(() -> {
                if (error != null) { status.setText("Could not load festival data: " + message(error)); return; }
                eventList.getItems().setAll(result.getKey());
                productList.getItems().setAll(result.getValue().stream().filter(ProductInfo::active).toList());
                status.setText(result.getKey().isEmpty() ? "No festival events saved yet." : result.getKey().size() + " event(s) loaded.");
            }));
        }

        private void populate(JsonNode event) {
            editingId = event.path("id").asLong();
            name.setText(text(event, "eventName")); state.setText(text(event, "state")); city.setText(text(event, "city"));
            startDate.setValue(parseDate(text(event, "startDate"))); endDate.setValue(parseDate(text(event, "endDate")));
            if (event.hasNonNull("sourceName")) {
                status.setText("Imported calendar candidate · confidence " + text(event, "dateConfidence")
                        + (event.path("dateTentative").asBoolean() ? " · tentative" : "")
                        + (event.hasNonNull("calendarDateNotes") ? " · " + text(event, "calendarDateNotes") : ""));
            }
            List<Long> productIds = new ArrayList<>(); event.path("productIds").forEach(id -> productIds.add(id.asLong()));
            productList.getSelectionModel().clearSelection();
            for (int i = 0; i < productList.getItems().size(); i++)
                if (productIds.contains(productList.getItems().get(i).id())) productList.getSelectionModel().select(i);
            analysis.clear();
        }

        private void clearForm() {
            editingId = null; eventList.getSelectionModel().clearSelection(); name.clear(); state.clear(); city.clear();
            startDate.setValue(null); endDate.setValue(null); productList.getSelectionModel().clearSelection(); analysis.clear();
        }

        private void saveEvent() {
            if (name.getText().isBlank() || startDate.getValue() == null || endDate.getValue() == null
                    || endDate.getValue().isBefore(startDate.getValue()) || productList.getSelectionModel().getSelectedItems().isEmpty()) {
                status.setText("Enter an event name and valid inclusive dates, and link at least one product."); return;
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("eventName", name.getText().trim()); body.put("state", optional(state.getText()));
            body.put("city", optional(city.getText())); body.put("startDate", startDate.getValue().toString());
            body.put("endDate", endDate.getValue().toString());
            body.put("productIds", productList.getSelectionModel().getSelectedItems().stream().map(ProductInfo::id).toList());
            String method = editingId == null ? "POST" : "PUT";
            String suffix = editingId == null ? "" : "/" + editingId;
            status.setText("Saving event…");
            api.festivalEvents(method, suffix, body).whenComplete((saved, error) -> Platform.runLater(() -> {
                if (error != null) { status.setText("Event could not be saved: " + message(error)); return; }
                status.setText("Festival event saved."); load();
            }));
        }

        private void deleteEvent() {
            JsonNode selected = eventList.getSelectionModel().getSelectedItem();
            if (selected == null) { status.setText("Select an event to delete."); return; }
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "Delete " + text(selected, "eventName") + "?");
            confirm.setHeaderText("Remove this product-linked festival event?");
            confirm.showAndWait().filter(button -> button == javafx.scene.control.ButtonType.OK).ifPresent(button ->
                    api.festivalEvents("DELETE", "/" + selected.path("id").asLong(), null)
                            .whenComplete((deleted, error) -> Platform.runLater(() -> {
                                if (error != null) status.setText("Event could not be deleted: " + message(error));
                                else { status.setText("Festival event deleted."); clearForm(); load(); }
                            })));
        }

        private void analyzeEvent() {
            JsonNode selected = eventList.getSelectionModel().getSelectedItem();
            if (selected == null) { status.setText("Select an event to analyze."); return; }
            status.setText("Analyzing historical sales…");
            api.festivalEvents("GET", "/" + selected.path("id").asLong() + "/analysis", null)
                    .whenComplete((result, error) -> Platform.runLater(() -> {
                        if (error != null) { status.setText("Historical analysis unavailable: " + message(error)); return; }
                        StringBuilder text = new StringBuilder("Historical data: ").append(result.path("dataSufficiency").asText("unknown"))
                                .append(" · comparable occurrences: ").append(result.path("historicalOccurrencesUsed").asInt()).append('\n');
                        result.path("products").forEach(signal -> text.append("\n• ").append(signal.path("productName").asText("Product"))
                                .append(" — ").append(signal.path("direction").asText("unknown").replace('_', ' ').toLowerCase())
                                .append(" · confidence ").append(signal.path("confidence").asText("low"))
                                .append("\n  ").append(signal.path("explanation").asText("No explanation returned."))
                                .append("\n  Suggested additional quantity: ").append(signal.path("suggestedAdditionalQuantity").isNumber()
                                        ? signal.path("suggestedAdditionalQuantity").asText() : "not estimated"));
                        analysis.setText(text.toString()); status.setText("Historical comparison loaded; estimates remain limited by recorded data.");
                    }));
        }
    }

    private final class MarketPane extends VBox {
        private final TextField commodity = new TextField();
        private final TextField area = new TextField();
        private final TextField market = new TextField();
        private final TextField price = new TextField();
        private final TextField unit = new TextField("kg");
        private final DatePicker priceDate = new DatePicker(LocalDate.now());
        private final TextField mappingValue = new TextField();
        private final ComboBox<ProductInfo> mappingProduct = new ComboBox<>();
        private final ListView<JsonNode> locations = new ListView<>();
        private final TableView<JsonNode> history = new TableView<>();
        private final Label status = statusLabel();
        private ShopSettingsProfile profile;

        MarketPane() {
            setSpacing(11);
            commodity.setPromptText("Commodity name"); area.setPromptText("Market locality"); market.setPromptText("Market name");
            locations.setPrefHeight(100);
            locations.setCellFactory(list -> new ListCell<>() {
                @Override protected void updateItem(JsonNode row, boolean empty) {
                    super.updateItem(row, empty);
                    setText(empty || row == null ? null : text(row, "marketName") + " · " + text(row, "marketArea")
                            + " · " + text(row, "localityMatch") + " · latest " + text(row, "latestPriceDate")
                            + " · " + text(row, "source") + (row.path("stale").asBoolean() ? " · stale" : ""));
                }
            });
            locations.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> {
                String selectedArea = text(selected, "marketArea");
                if (!selectedArea.isBlank() && !selectedArea.equalsIgnoreCase(area.getText().trim())) {
                    area.setText(selectedArea);
                    loadPrices();
                }
            });
            history.setId("market-price-history"); history.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
            history.getColumns().setAll(col("Date", "priceDate"), col("Market / area", "marketName"), col("Price", "price"),
                    col("Unit", "unit"), col("Change %", "changePercent"), col("Source", "source"),
                    col("Recorded", "sourceTimestamp"), col("Freshness", "stale"));
            mappingProduct.setConverter(new StringConverter<>() {
                @Override public String toString(ProductInfo product) { return product == null ? "" : product.name(); }
                @Override public ProductInfo fromString(String text) { return null; }
            });
            mappingProduct.valueProperty().addListener((observable, old, selected) -> {
                mappingValue.setText(selected == null || selected.marketCommodity() == null ? "" : selected.marketCommodity());
            });
            Button compare = new Button("Load history and markets"); compare.setOnAction(event -> loadPrices());
            Button savePrice = new Button("Save market price"); savePrice.setOnAction(event -> savePrice());
            Button saveMapping = new Button("Save commodity mapping"); saveMapping.setOnAction(event -> saveMapping());
            Button saveArea = new Button("Save shop locality"); saveArea.setOnAction(event -> saveArea());
            Button refresh = new Button("Refresh"); refresh.setOnAction(event -> loadProfile());
            GridPane search = new GridPane(); search.setHgap(9); search.setVgap(8);
            add(search, 0, "Commodity", commodity); add(search, 1, "Market area", area);
            HBox mapRow = new HBox(8, mappingProduct, mappingValue, saveMapping); HBox.setHgrow(mappingProduct, Priority.ALWAYS); HBox.setHgrow(mappingValue, Priority.ALWAYS);
            Label creditText = new Label("CEDA Agri Market Data (CEDA-AMD), 2000–2023. Centre for Economic Data & Analysis, Ashoka University. Non-commercial API terms apply. Commercial use needs written permission. CEDA does not endorse SmartStock.");
            creditText.setWrapText(true);
            ImageView cedaLogo = new ImageView(new Image(getClass().getResourceAsStream("/ceda-logo.png")));
            cedaLogo.setFitWidth(112); cedaLogo.setPreserveRatio(true); cedaLogo.setSmooth(true);
            HBox cedaCredit = new HBox(12, creditText, cedaLogo); cedaCredit.setAlignment(Pos.CENTER_RIGHT);
            HBox.setHgrow(creditText, Priority.ALWAYS);
            GridPane entry = new GridPane(); entry.setHgap(9); entry.setVgap(8);
            add(entry, 0, "Market name", market); add(entry, 1, "Price", price); add(entry, 2, "Unit", unit); add(entry, 3, "Observation date", priceDate);
            VBox.setVgrow(history, Priority.ALWAYS);
            getChildren().addAll(status, new HBox(8, refresh, saveArea, compare), search,
                    new Label("Available recorded market locations"), locations,
                    new Label("Map an inventory product to its source commodity"), mapRow,
                    new Label("Enter a sourced observation"), entry, savePrice, new Label("Dated market price history"), history);
            getChildren().add(cedaCredit);
            loadProfile();
        }

        private void loadProfile() {
            status.setText("Loading shop locality and products…");
            api.shopProfile().thenCombine(api.listProducts(""), (loadedProfile, products) -> Map.entry(loadedProfile, products))
                    .whenComplete((result, error) -> Platform.runLater(() -> {
                        if (error != null) { status.setText("Locality or product catalogue unavailable: " + message(error)); return; }
                        profile = result.getKey();
                        if (area.getText().isBlank()) area.setText(optional(profile.marketArea()) == null
                                ? (profile.city() == null ? "" : profile.city()) : profile.marketArea());
                        mappingProduct.setItems(FXCollections.observableArrayList(result.getValue()));
                        if (mappingProduct.getValue() == null && !mappingProduct.getItems().isEmpty()) mappingProduct.getSelectionModel().selectFirst();
                        status.setText("Shop locality: " + (area.getText().isBlank() ? "not configured" : area.getText()));
                    }));
        }

        private void saveArea() {
            if (profile == null || area.getText().isBlank()) { status.setText("Enter a market area and load the shop profile before saving."); return; }
            UpdateShopProfileRequest request = new UpdateShopProfileRequest(profile.shopName(), profile.ownerName(),
                    profile.phoneNumber(), profile.emailAddress(), profile.shopCategory(), profile.fullAddress(),
                    profile.city(), profile.state(), profile.pinCode(), area.getText().trim(), profile.timezone());
            status.setText("Saving shop locality…");
            api.updateShopProfile(request).whenComplete((updated, error) -> Platform.runLater(() -> {
                if (error != null) status.setText("Shop locality could not be saved: " + message(error));
                else { profile = updated; area.setText(updated.marketArea() == null ? "" : updated.marketArea()); status.setText("Shop locality saved."); }
            }));
        }

        private void saveMapping() {
            ProductInfo product = mappingProduct.getValue();
            if (product == null) { status.setText("Choose an inventory product to map."); return; }
            api.mapProductMarketCommodity(product.id(), mappingValue.getText()).whenComplete((updated, error) -> Platform.runLater(() -> {
                if (error != null) status.setText("Commodity mapping could not be saved: " + message(error));
                else {
                    int index = mappingProduct.getItems().indexOf(product);
                    mappingProduct.getItems().set(index, updated); mappingProduct.getSelectionModel().select(index);
                    status.setText(updated.marketCommodity() == null ? "Commodity mapping removed." : "Commodity mapping saved.");
                }
            }));
        }

        private void savePrice() {
            if (commodity.getText().isBlank() || area.getText().isBlank() || market.getText().isBlank()
                    || priceDate.getValue() == null || unit.getText().isBlank()) {
                status.setText("Enter commodity, area, market, price date, and unit before saving."); return;
            }
            BigDecimal amount;
            try { amount = new BigDecimal(price.getText().trim()); if (amount.signum() < 0) throw new NumberFormatException(); }
            catch (NumberFormatException invalid) { status.setText("Enter a valid nonnegative market price."); return; }
            Map<String, Object> body = new LinkedHashMap<>(); body.put("commodity", commodity.getText().trim());
            body.put("marketArea", area.getText().trim()); body.put("marketName", market.getText().trim());
            body.put("price", amount); body.put("unit", unit.getText().trim()); body.put("priceDate", priceDate.getValue().toString());
            body.put("source", "Owner entered");
            status.setText("Saving market observation…");
            api.marketPrices("POST", "", body).whenComplete((saved, error) -> Platform.runLater(() -> {
                if (error != null) status.setText("Market price could not be saved: " + message(error));
                else { status.setText("Market price saved."); price.clear(); loadPrices(); }
            }));
        }

        private void loadPrices() {
            if (commodity.getText().isBlank() || area.getText().isBlank()) { status.setText("Enter a commodity and market area to compare."); return; }
            String commodityQuery = URLEncoder.encode(commodity.getText().trim(), StandardCharsets.UTF_8);
            String areaQuery = URLEncoder.encode(area.getText().trim(), StandardCharsets.UTF_8);
            status.setText("Loading dated market history and available markets…");
            api.marketPrices("GET", "?commodity=" + commodityQuery + "&marketArea=" + areaQuery, null)
                    .thenCombine(api.marketPrices("GET", "/locations?commodity=" + commodityQuery, null),
                            (prices, places) -> Map.entry(prices, places))
                    .whenComplete((result, error) -> Platform.runLater(() -> {
                        if (error != null) { status.setText("Market information unavailable: " + message(error)); return; }
                        List<JsonNode> rows = new ArrayList<>(); result.getKey().forEach(rows::add);
                        List<JsonNode> places = new ArrayList<>(); result.getValue().forEach(places::add);
                        history.getItems().setAll(rows); locations.getItems().setAll(places);
                        status.setText(rows.isEmpty() ? "No price observations for this area. Compare a listed market or add a sourced observation."
                                : rows.size() + " dated observation(s) loaded. Check unit, source, and freshness before comparing.");
                    }));
        }

        private TableColumn<JsonNode, String> col(String heading, String field) {
            TableColumn<JsonNode, String> column = new TableColumn<>(heading);
            column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(switch (field) {
                case "stale" -> cell.getValue().path(field).asBoolean() ? "Stale" : "Current";
                case "marketName" -> text(cell.getValue(), "marketName") + " · " + text(cell.getValue(), "marketArea");
                default -> text(cell.getValue(), field);
            }));
            return column;
        }
    }

    private static void add(GridPane grid, int row, String title, Node input) {
        grid.add(new Label(title), 0, row); grid.add(input, 1, row);
        GridPane.setHgrow(input, Priority.ALWAYS);
    }

    private static Label statusLabel() { Label label = new Label(); label.setWrapText(true); return label; }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? "" : value.asText();
    }

    private static LocalDate parseDate(String value) {
        try { return value == null || value.isBlank() ? null : LocalDate.parse(value); }
        catch (RuntimeException invalid) { return null; }
    }

    private static String optional(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private static String message(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) cause = cause.getCause();
        return cause.getMessage() == null || cause.getMessage().isBlank()
                ? "Check the backend connection and try again." : cause.getMessage();
    }
}
