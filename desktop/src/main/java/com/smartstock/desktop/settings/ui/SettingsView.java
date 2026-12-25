package com.smartstock.desktop.settings.ui;

import com.smartstock.desktop.settings.model.ApplicationSettings;
import com.smartstock.desktop.settings.model.ApplicationSettings.AccentColour;
import com.smartstock.desktop.settings.model.ApplicationSettings.Currency;
import com.smartstock.desktop.settings.model.ApplicationSettings.DateFormat;
import com.smartstock.desktop.settings.model.ApplicationSettings.FontSize;
import com.smartstock.desktop.settings.model.ApplicationSettings.InventoryAlertDisplay;
import com.smartstock.desktop.settings.model.ApplicationSettings.PreferredLanguage;
import com.smartstock.desktop.settings.model.ApplicationSettings.StockDisplayUnit;
import com.smartstock.desktop.settings.model.ApplicationSettings.Theme;
import com.smartstock.desktop.settings.model.ApplicationSettings.TimeFormat;
import com.smartstock.desktop.settings.model.ShopProfile;
import com.smartstock.desktop.settings.service.SettingsService;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

public final class SettingsView extends BorderPane {
    private enum Section {
        SHOP_PROFILE("01", "Shop Profile", "Your shop identity and contact details"),
        APPEARANCE("02", "Appearance", "Make SmartStock feel like your workspace"),
        REGIONAL("03", "Regional Preferences", "Set display formats for this prototype"),
        NOTIFICATIONS("04", "Notification Preferences", "Choose which alert types are shown"),
        INVENTORY("05", "Inventory Preferences", "Tune prototype inventory display options"),
        ABOUT("06", "Application Information", "Product details and privacy approach");

        private final String number;
        private final String title;
        private final String description;

        Section(String number, String title, String description) {
            this.number = number;
            this.title = title;
            this.description = description;
        }
    }

    private static final String LOCATION_PLACEHOLDER =
            "Address detection using Maps will be available when Location Intelligence is integrated.";
    private static final List<String> STATES = List.of(
            "Andhra Pradesh", "Assam", "Bihar", "Delhi", "Goa", "Gujarat", "Haryana",
            "Karnataka", "Kerala", "Madhya Pradesh", "Maharashtra", "Punjab",
            "Rajasthan", "Tamil Nadu", "Telangana", "Uttar Pradesh", "West Bengal");
    private static final List<String> REGIONS = List.of(
            "North India", "South India", "East India", "West India", "Central India");

    private final SettingsService settingsService;
    private final ApplicationSettings settings;
    private final StackPane pageHost = new StackPane();
    private final Label breadcrumb = new Label();
    private final Map<Section, Button> navigation = new EnumMap<>(Section.class);
    private final Map<Section, Node> pages = new EnumMap<>(Section.class);
    private final Map<String, TextField> profileFields = new LinkedHashMap<>();
    private final Map<String, Label> profileErrors = new LinkedHashMap<>();
    private final Button profileEditButton = new Button("Edit Profile");
    private final Button profileRefreshButton = new Button("Reload Profile");
    private final Button profileSaveButton = new Button("Save Changes");
    private final Button profileCancelButton = new Button("Cancel Changes");
    private final Label profileFeedback = new Label();
    private final boolean embedded;
    private final Consumer<ShopProfile> onProfileUpdated;
    private boolean editingProfile;
    private boolean loadingProfile;
    private boolean savingProfile;
    private int profileRequest;

    public SettingsView() {
        this(new SettingsService(), false);
    }

    public SettingsView(boolean embedded) {
        this(new SettingsService(), embedded);
    }

    public SettingsView(SettingsService settingsService) {
        this(settingsService, false);
    }

    public SettingsView(SettingsService settingsService, boolean embedded) {
        this(settingsService, embedded, ignored -> { });
    }

    public SettingsView(SettingsService settingsService, boolean embedded, Consumer<ShopProfile> onProfileUpdated) {
        this.settingsService = Objects.requireNonNull(settingsService);
        this.embedded = embedded;
        this.onProfileUpdated = Objects.requireNonNull(onProfileUpdated);
        settings = settingsService.settings();
        getStyleClass().addAll("settings-shell", embedded ? "settings-embedded" : "settings-standalone",
                "settings-theme-dark",
                "settings-accent-emerald-green", "settings-font-medium");
        setId("settings-root");
        setLeft(createSidebar());
        setCenter(createWorkspace());
        applyAppearance();
        showSection(Section.SHOP_PROFILE);
        refreshProfile();
    }

    public SettingsService settingsService() {
        return settingsService;
    }

    public String locationPlaceholder() {
        return LOCATION_PLACEHOLDER;
    }

    private VBox createSidebar() {
        VBox sidebar = new VBox(24);
        sidebar.getStyleClass().add("settings-sidebar");
        sidebar.setPrefWidth(244);
        sidebar.setMinWidth(220);

        HBox brand = new HBox(12);
        brand.setAlignment(Pos.CENTER_LEFT);
        Label mark = new Label("S");
        mark.getStyleClass().add("settings-brand-mark");
        VBox brandCopy = new VBox(3);
        Label name = new Label("SmartStock");
        name.getStyleClass().add("settings-brand-name");
        Label descriptor = new Label("PREFERENCES");
        descriptor.getStyleClass().add("settings-brand-caption");
        brandCopy.getChildren().addAll(name, descriptor);
        brand.getChildren().addAll(mark, brandCopy);

        Label sectionTitle = new Label(embedded ? "PREFERENCES" : "SETTINGS");
        sectionTitle.getStyleClass().add("settings-sidebar-caption");
        VBox navigationList = new VBox(6);
        for (Section section : Section.values()) {
            Button button = new Button(section.number + "     " + section.title);
            button.setId("settings-nav-" + section.name().toLowerCase().replace('_', '-'));
            button.getStyleClass().add("settings-nav-button");
            button.setMaxWidth(Double.MAX_VALUE);
            button.setAlignment(Pos.CENTER_LEFT);
            button.setOnAction(event -> showSection(section));
            navigation.put(section, button);
            navigationList.getChildren().add(button);
        }

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        VBox prototypeNote = new VBox(6);
        prototypeNote.getStyleClass().add("settings-sidebar-note-card");
        Label prototypeTitle = new Label(settingsService.isBackendBacked()
                ? "PROFILE CONNECTED" : "LOCAL PROTOTYPE");
        prototypeTitle.getStyleClass().add("settings-sidebar-note-title");
        Label prototypeCopy = new Label(settingsService.isBackendBacked()
                ? "Shop profile is saved to your account. Display preferences are local to this session."
                : "Settings stay in memory for this session only.");
        prototypeCopy.getStyleClass().add("settings-sidebar-note-copy");
        prototypeCopy.setWrapText(true);
        prototypeNote.getChildren().addAll(prototypeTitle, prototypeCopy);
        if (embedded) {
            sidebar.setPrefWidth(218);
            sidebar.setMinWidth(196);
            sidebar.getChildren().addAll(sectionTitle, navigationList, spacer, prototypeNote);
        } else {
            sidebar.getChildren().addAll(brand, sectionTitle, navigationList, spacer, prototypeNote);
        }
        return sidebar;
    }

    private BorderPane createWorkspace() {
        BorderPane workspace = new BorderPane();
        workspace.getStyleClass().add("settings-workspace");
        workspace.setTop(createTopBar());

        pageHost.setPadding(new Insets(30, 34, 36, 34));
        ScrollPane scrollPane = new ScrollPane(pageHost);
        scrollPane.getStyleClass().add("settings-scroll");
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        workspace.setCenter(scrollPane);
        return workspace;
    }

    private HBox createTopBar() {
        HBox topBar = new HBox(12);
        topBar.getStyleClass().add("settings-top-bar");
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(0, 34, 0, 36));
        breadcrumb.getStyleClass().add("settings-top-caption");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label badge = new Label(settingsService.isBackendBacked()
                ? "SHOP PROFILE CONNECTED" : "IN-MEMORY PROTOTYPE");
        badge.getStyleClass().add("settings-prototype-badge");
        topBar.getChildren().addAll(breadcrumb, spacer, badge);
        return topBar;
    }

    private void showSection(Section section) {
        Button selected = navigation.get(section);
        for (Button button : navigation.values()) {
            button.getStyleClass().remove("settings-nav-selected");
        }
        selected.getStyleClass().add("settings-nav-selected");
        breadcrumb.setText("SMARTSTOCK  /  " + section.title.toUpperCase());
        Node page = pages.computeIfAbsent(section, this::createPage);
        pageHost.getChildren().setAll(page);
    }

    private Node createPage(Section section) {
        return switch (section) {
            case SHOP_PROFILE -> createShopProfilePage();
            case APPEARANCE -> createAppearancePage();
            case REGIONAL -> createRegionalPage();
            case NOTIFICATIONS -> createNotificationsPage();
            case INVENTORY -> createInventoryPage();
            case ABOUT -> createAboutPage();
        };
    }

    private VBox pageHeading(Section section, String eyebrow) {
        VBox heading = new VBox(7);
        Label overline = new Label(eyebrow);
        overline.getStyleClass().add("settings-eyebrow");
        Label title = new Label(section.title);
        title.setId("settings-page-heading-" + section.name().toLowerCase().replace('_', '-'));
        title.getStyleClass().add("settings-page-heading");
        Label description = new Label(section.description);
        description.getStyleClass().add("settings-page-description");
        description.setWrapText(true);
        heading.getChildren().addAll(overline, title, description);
        return heading;
    }

    private VBox createShopProfilePage() {
        VBox page = new VBox(18);
        VBox profileCard = createProfileCard();
        VBox locationCard = createLocationCard();
        setEditingProfile(false);
        loadProfileFields(settingsService.profile());
        page.getChildren().addAll(pageHeading(Section.SHOP_PROFILE, "YOUR BUSINESS"),
                profileCard, locationCard);
        return page;
    }

    private VBox createProfileCard() {
        VBox card = settingsCard();
        HBox cardHeader = new HBox(14);
        cardHeader.setAlignment(Pos.CENTER_LEFT);
        VBox copy = new VBox(5);
        Label title = cardTitle("Shop Information");
        Label description = cardDescription("Keep your business contact details up to date.");
        copy.getChildren().addAll(title, description);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        profileEditButton.setId("settings-profile-edit");
        profileEditButton.getStyleClass().add("settings-secondary-button");
        profileEditButton.setOnAction(event -> setEditingProfile(true));
        profileRefreshButton.setId("settings-profile-refresh");
        profileRefreshButton.getStyleClass().add("settings-secondary-button");
        profileRefreshButton.setOnAction(event -> refreshProfile());
        cardHeader.getChildren().addAll(copy, spacer, profileRefreshButton, profileEditButton);

        GridPane fields = profileFieldGrid();
        addProfileField(fields, 0, 0, "shopName", "Shop Name", "Green Basket Market");
        addProfileField(fields, 1, 0, "ownerName", "Owner Name", "Owner's full name");
        addProfileField(fields, 0, 1, "phoneNumber", "Phone Number", "+91 98765 43210");
        addProfileField(fields, 1, 1, "emailAddress", "Email Address", "name@example.com");
        addProfileField(fields, 0, 2, "shopCategory", "Shop Category", "Grocery & General Store");

        HBox actions = new HBox(9);
        actions.setAlignment(Pos.CENTER_LEFT);
        profileSaveButton.setId("settings-profile-save");
        profileSaveButton.getStyleClass().add("settings-primary-button");
        profileSaveButton.setOnAction(event -> saveProfile());
        profileCancelButton.setId("settings-profile-cancel");
        profileCancelButton.getStyleClass().add("settings-secondary-button");
        profileCancelButton.setOnAction(event -> cancelProfile());
        actions.getChildren().addAll(profileSaveButton, profileCancelButton, profileFeedback);

        Label retainedDraftNote = new Label(
                "Unsaved profile edits remain here when you switch settings sections.");
        retainedDraftNote.getStyleClass().add("settings-subtle-note");
        card.getChildren().addAll(cardHeader, fields, actions, retainedDraftNote);
        return card;
    }

    private VBox createLocationCard() {
        VBox card = settingsCard();
        card.getChildren().addAll(
                cardTitle("Shop Address"),
                cardDescription("Add a clear address for your shop profile."),
                fieldGrid(
                        profileField("fullAddress", "Full Address", "Street and building"),
                        profileField("city", "City", "City"),
                        profileField("state", "State", "State"),
                        profileField("pinCode", "PIN Code", "6-digit PIN")));

        VBox locationPlaceholder = new VBox(6);
        locationPlaceholder.getStyleClass().add("settings-location-placeholder");
        Label locationHeading = new Label("LOCATION INTELLIGENCE");
        locationHeading.getStyleClass().add("settings-placeholder-heading");
        Label message = new Label(LOCATION_PLACEHOLDER);
        message.setId("settings-location-placeholder");
        message.getStyleClass().add("settings-placeholder-copy");
        message.setWrapText(true);
        locationPlaceholder.getChildren().addAll(locationHeading, message);
        card.getChildren().add(locationPlaceholder);
        return card;
    }

    private GridPane profileFieldGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(13);
        ColumnConstraints first = new ColumnConstraints();
        first.setPercentWidth(50);
        first.setHgrow(Priority.ALWAYS);
        ColumnConstraints second = new ColumnConstraints();
        second.setPercentWidth(50);
        second.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(first, second);
        return grid;
    }

    private void addProfileField(GridPane grid, int column, int row,
                                 String key, String title, String prompt) {
        VBox field = profileField(key, title, prompt);
        grid.add(field, column, row);
        GridPane.setHgrow(field, Priority.ALWAYS);
    }

    private VBox profileField(String key, String title, String prompt) {
        VBox field = new VBox(6);
        Label label = new Label(title);
        label.getStyleClass().add("settings-field-label");
        TextField input = new TextField();
        input.setId("settings-profile-" + key);
        input.setPromptText(prompt);
        input.getStyleClass().add("settings-field");
        input.setMaxWidth(Double.MAX_VALUE);
        Label error = new Label();
        error.setId("settings-profile-error-" + key);
        error.getStyleClass().add("settings-field-error");
        error.setManaged(false);
        error.setVisible(false);
        profileFields.put(key, input);
        profileErrors.put(key, error);
        field.getChildren().addAll(label, input, error);
        return field;
    }

    private void loadProfileFields(ShopProfile profile) {
        profileFields.get("shopName").setText(profile.getShopName());
        profileFields.get("ownerName").setText(profile.getOwnerName());
        profileFields.get("phoneNumber").setText(profile.getPhoneNumber());
        profileFields.get("emailAddress").setText(profile.getEmailAddress());
        profileFields.get("shopCategory").setText(profile.getShopCategory());
        profileFields.get("fullAddress").setText(profile.getFullAddress());
        profileFields.get("city").setText(profile.getCity());
        profileFields.get("state").setText(profile.getState());
        profileFields.get("pinCode").setText(profile.getPinCode());
        clearProfileErrors();
    }

    private ShopProfile readProfileFields() {
        return new ShopProfile(
                profileFields.get("shopName").getText(),
                profileFields.get("ownerName").getText(),
                profileFields.get("phoneNumber").getText(),
                profileFields.get("emailAddress").getText(),
                profileFields.get("shopCategory").getText(),
                profileFields.get("fullAddress").getText(),
                profileFields.get("city").getText(),
                profileFields.get("state").getText(),
                profileFields.get("pinCode").getText());
    }

    private void setEditingProfile(boolean editing) {
        editingProfile = editing;
        for (TextField field : profileFields.values()) {
            field.setDisable(!editing);
        }
        profileEditButton.setVisible(!editing);
        profileEditButton.setManaged(!editing);
        profileSaveButton.setVisible(editing);
        profileSaveButton.setManaged(editing);
        profileCancelButton.setVisible(editing);
        profileCancelButton.setManaged(editing);
        profileRefreshButton.setDisable(editing || loadingProfile || savingProfile);
        profileEditButton.setDisable(editing || loadingProfile || savingProfile);
        profileSaveButton.setDisable(loadingProfile || savingProfile);
        profileCancelButton.setDisable(loadingProfile || savingProfile);
        if (editing) {
            setProfileFeedback("", false);
        }
    }

    private void refreshProfile() {
        if (editingProfile || savingProfile || loadingProfile) {
            return;
        }
        loadingProfile = true;
        profileRequest++;
        int requestId = profileRequest;
        profileRefreshButton.setDisable(true);
        profileEditButton.setDisable(true);
        if (settingsService.isBackendBacked()) {
            setProfileFeedback("Loading saved shop profile…", false);
        }
        settingsService.loadProfileAsync().whenComplete((profile, failure) -> runOnFxThread(() -> {
            if (requestId != profileRequest) {
                return;
            }
            loadingProfile = false;
            profileRefreshButton.setDisable(false);
            profileEditButton.setDisable(failure != null);
            if (failure != null) {
                setProfileFeedback("Shop profile could not be loaded: " + describe(failure), true);
                return;
            }
            loadProfileFields(profile);
            onProfileUpdated.accept(profile.copy());
            setProfileFeedback("", false);
        }));
    }

    private void saveProfile() {
        if (!editingProfile) {
            return;
        }
        ShopProfile draft = readProfileFields();
        Map<String, String> errors = settingsService.validateProfile(draft);
        clearProfileErrors();
        if (!errors.isEmpty()) {
            errors.forEach(this::showProfileError);
            setProfileFeedback("Please correct the highlighted fields.", true);
            return;
        }
        savingProfile = true;
        setEditingProfile(true);
        setProfileFeedback("Saving shop profile…", false);
        settingsService.saveProfileAsync(draft).whenComplete((saved, failure) -> runOnFxThread(() -> {
            savingProfile = false;
            if (failure != null) {
                setEditingProfile(true);
                setProfileFeedback("Shop profile could not be saved: " + describe(failure), true);
                return;
            }
            loadProfileFields(saved);
            setEditingProfile(false);
            onProfileUpdated.accept(saved.copy());
            setProfileFeedback(settingsService.isBackendBacked()
                    ? "Changes saved to your shop account."
                    : "Profile changes saved for this session.", false);
        }));
    }

    private void cancelProfile() {
        loadProfileFields(settingsService.cancelProfileChanges());
        setEditingProfile(false);
        setProfileFeedback("Unsaved profile changes were discarded.", false);
    }

    private void showProfileError(String field, String message) {
        Label error = profileErrors.get(field);
        if (error != null) {
            error.setText(message);
            error.setVisible(true);
            error.setManaged(true);
            profileFields.get(field).getStyleClass().add("settings-field-invalid");
        }
    }

    private void clearProfileErrors() {
        profileErrors.forEach((field, error) -> {
            error.setText("");
            error.setVisible(false);
            error.setManaged(false);
            profileFields.get(field).getStyleClass().remove("settings-field-invalid");
        });
    }

    private void setProfileFeedback(String message, boolean error) {
        profileFeedback.setText(message);
        profileFeedback.getStyleClass().removeAll("settings-feedback-success", "settings-feedback-error");
        if (!message.isBlank()) {
            profileFeedback.getStyleClass().add(
                    error ? "settings-feedback-error" : "settings-feedback-success");
        }
    }

    private static void runOnFxThread(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }

    private static String describe(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank() ? "Please try again." : message;
    }

    private VBox createAppearancePage() {
        VBox page = new VBox(18);
        page.getChildren().addAll(
                pageHeading(Section.APPEARANCE, "MAKE IT YOURS"),
                choiceCard("Theme", "Preview a light or dark treatment for this settings screen.",
                        themeChoices()),
                choiceCard("Accent Colour", "Choose the accent used by buttons and selected controls.",
                        accentChoices()),
                choiceCard("Font Size", "Preview a comfortable text scale for this prototype.",
                        fontSizeChoices()),
                prototypeNote("These appearance options update this prototype screen only. "
                        + "They are not applied to other SmartStock modules."));
        return page;
    }

    private HBox themeChoices() {
        HBox choices = new HBox(10);
        ToggleGroup group = new ToggleGroup();
        for (Theme theme : Theme.values()) {
            RadioButton button = new RadioButton(theme.toString());
            button.setId("settings-theme-" + theme.name().toLowerCase());
            button.getStyleClass().add("settings-radio-choice");
            button.setToggleGroup(group);
            button.setSelected(settings.getTheme() == theme);
            button.setOnAction(event -> {
                settings.setTheme(theme);
                applyAppearance();
            });
            choices.getChildren().add(button);
        }
        group.selectedToggleProperty().addListener((observable, oldValue, selected) -> {
            if (selected == null) {
                group.selectToggle(oldValue);
            }
        });
        return choices;
    }

    private HBox accentChoices() {
        HBox choices = new HBox(10);
        ToggleGroup group = new ToggleGroup();
        for (AccentColour colour : AccentColour.values()) {
            RadioButton button = new RadioButton(colour.toString());
            button.setId("settings-accent-" + colour.name().toLowerCase().replace('_', '-'));
            button.getStyleClass().add("settings-radio-choice");
            button.setToggleGroup(group);
            button.setSelected(settings.getAccentColour() == colour);
            button.setOnAction(event -> {
                settings.setAccentColour(colour);
                applyAppearance();
            });
            choices.getChildren().add(button);
        }
        group.selectedToggleProperty().addListener((observable, oldValue, selected) -> {
            if (selected == null) {
                group.selectToggle(oldValue);
            }
        });
        return choices;
    }

    private HBox fontSizeChoices() {
        HBox choices = new HBox(10);
        ToggleGroup group = new ToggleGroup();
        for (FontSize size : FontSize.values()) {
            RadioButton button = new RadioButton(size.toString());
            button.setId("settings-font-" + size.name().toLowerCase());
            button.getStyleClass().add("settings-radio-choice");
            button.setToggleGroup(group);
            button.setSelected(settings.getFontSize() == size);
            button.setOnAction(event -> {
                settings.setFontSize(size);
                applyAppearance();
            });
            choices.getChildren().add(button);
        }
        group.selectedToggleProperty().addListener((observable, oldValue, selected) -> {
            if (selected == null) {
                group.selectToggle(oldValue);
            }
        });
        return choices;
    }

    private VBox createRegionalPage() {
        VBox page = new VBox(18);
        VBox formatsCard = settingsCard();
        formatsCard.getChildren().addAll(
                cardTitle("Formats & Language"),
                cardDescription("Choose how values are displayed in this prototype."),
                selectionGrid(
                        selectionField("Currency", "settings-currency", Currency.values(),
                                settings.currencyProperty()),
                        selectionField("Date Format", "settings-date-format", DateFormat.values(),
                                settings.dateFormatProperty()),
                        selectionField("Time Format", "settings-time-format", TimeFormat.values(),
                                settings.timeFormatProperty()),
                        selectionField("Preferred Language", "settings-language",
                                PreferredLanguage.values(), settings.preferredLanguageProperty())));
        VBox regionCard = settingsCard();
        ComboBox<String> state = comboBox("settings-regional-state", STATES);
        state.getSelectionModel().select(settings.getRegionalState());
        state.setOnAction(event -> {
            if (state.getValue() != null) {
                settings.setRegionalState(state.getValue());
            }
        });
        ComboBox<String> region = comboBox("settings-regional-preference", REGIONS);
        region.getSelectionModel().select(settings.getRegionalPreference());
        region.setOnAction(event -> {
            if (region.getValue() != null) {
                settings.setRegionalPreference(region.getValue());
            }
        });
        regionCard.getChildren().addAll(
                cardTitle("Regional Information"),
                cardDescription("Set a state and broad region for this settings profile."),
                fieldGrid(
                        selectionField("State", "settings-regional-state", state),
                        selectionField("Regional Preference", "settings-regional-preference", region)));
        page.getChildren().addAll(
                pageHeading(Section.REGIONAL, "LOCAL FORMATS"),
                formatsCard,
                regionCard,
                prototypeNote("Changing currency only changes the selected display preference; "
                        + "it does not convert financial data or change tax calculations."));
        return page;
    }

    private <T> VBox selectionField(String label, String id, T[] values,
                                    javafx.beans.property.ObjectProperty<T> property) {
        ComboBox<T> combo = new ComboBox<>();
        combo.getItems().addAll(values);
        combo.setId(id);
        combo.setMaxWidth(Double.MAX_VALUE);
        combo.getSelectionModel().select(property.get());
        combo.setOnAction(event -> {
            if (combo.getValue() != null) {
                property.set(combo.getValue());
            }
        });
        return selectionField(label, id, combo);
    }

    private VBox selectionField(String label, String id, ComboBox<?> combo) {
        VBox field = new VBox(7);
        Label fieldLabel = new Label(label);
        fieldLabel.getStyleClass().add("settings-field-label");
        combo.setId(id);
        combo.getStyleClass().add("settings-combo");
        combo.setMaxWidth(Double.MAX_VALUE);
        field.getChildren().addAll(fieldLabel, combo);
        return field;
    }

    private ComboBox<String> comboBox(String id, List<String> items) {
        ComboBox<String> combo = new ComboBox<>();
        combo.setId(id);
        combo.getItems().addAll(items);
        combo.getStyleClass().add("settings-combo");
        combo.setMaxWidth(Double.MAX_VALUE);
        return combo;
    }

    private VBox createNotificationsPage() {
        VBox page = new VBox(18);
        VBox card = settingsCard();
        card.getChildren().addAll(
                cardTitle("Notification Preferences"),
                cardDescription("These choices affect only the preference preview, not real notification delivery."));
        card.getChildren().addAll(
                notificationRow("Low-Stock Alerts", "Items at or below your chosen threshold.",
                        "settings-notification-low-stock", settings.lowStockAlertsProperty()),
                notificationRow("Out-of-Stock Alerts", "Items with no available stock.",
                        "settings-notification-out-of-stock", settings.outOfStockAlertsProperty()),
                notificationRow("Expiry Warnings", "Products approaching their expiry date.",
                        "settings-notification-expiry", settings.expiryWarningsProperty()),
                notificationRow("Purchase Reminders", "A reminder to review upcoming purchases.",
                        "settings-notification-purchases", settings.purchaseRemindersProperty()),
                notificationRow("AI Procurement Recommendations",
                        "Illustrative recommendations for future review.",
                        "settings-notification-ai", settings.aiProcurementRecommendationsProperty()));
        Button restore = new Button("Restore Defaults");
        restore.setId("settings-notification-restore");
        restore.getStyleClass().add("settings-secondary-button");
        restore.setOnAction(event -> settingsService.restoreNotificationDefaults());
        HBox restoreRow = new HBox(restore);
        restoreRow.setAlignment(Pos.CENTER_RIGHT);
        card.getChildren().add(restoreRow);
        page.getChildren().addAll(
                pageHeading(Section.NOTIFICATIONS, "ALERT CONTROLS"),
                card,
                prototypeNote("Preferences are stored in memory only and are independent of backend "
                        + "notification delivery or operating-system notifications."));
        return page;
    }

    private HBox notificationRow(String title, String description, String id,
                                 javafx.beans.property.BooleanProperty preference) {
        HBox row = new HBox(12);
        row.getStyleClass().add("settings-notification-row");
        row.setAlignment(Pos.CENTER_LEFT);
        VBox copy = new VBox(4);
        Label name = new Label(title);
        name.getStyleClass().add("settings-row-title");
        Label detail = new Label(description);
        detail.getStyleClass().add("settings-row-description");
        detail.setWrapText(true);
        copy.getChildren().addAll(name, detail);
        HBox.setHgrow(copy, Priority.ALWAYS);

        CheckBox checkbox = new CheckBox();
        checkbox.setId(id);
        checkbox.getStyleClass().add("settings-checkbox");
        checkbox.selectedProperty().bindBidirectional(preference);
        Label state = new Label();
        state.setId(id + "-state");
        state.getStyleClass().add("settings-state-pill");
        state.textProperty().bind(javafx.beans.binding.Bindings
                .when(preference).then("ENABLED").otherwise("DISABLED"));
        state.getStyleClass().add(preference.get()
                ? "settings-state-enabled" : "settings-state-disabled");
        preference.addListener((observable, oldValue, enabled) -> {
            state.getStyleClass().removeAll("settings-state-enabled", "settings-state-disabled");
            state.getStyleClass().add(enabled
                    ? "settings-state-enabled" : "settings-state-disabled");
        });
        row.getChildren().addAll(copy, state, checkbox);
        return row;
    }

    private VBox createInventoryPage() {
        VBox page = new VBox(18);
        VBox thresholds = settingsCard();
        TextField lowStock = numericField("settings-low-stock-threshold",
                settings.getLowStockThreshold());
        Label lowStockFeedback = new Label("Changes are kept in memory for this session.");
        lowStockFeedback.setId("settings-low-stock-threshold-hint");
        lowStockFeedback.getStyleClass().add("settings-input-hint");
        configurePositiveInteger(lowStock, lowStockFeedback, true);
        TextField expiryDays = numericField("settings-expiry-warning-days",
                settings.getExpiryWarningDays());
        Label expiryFeedback = new Label("Changes are kept in memory for this session.");
        expiryFeedback.setId("settings-expiry-warning-days-hint");
        expiryFeedback.getStyleClass().add("settings-input-hint");
        configurePositiveInteger(expiryDays, expiryFeedback, false);

        ComboBox<StockDisplayUnit> unit = new ComboBox<>();
        unit.getItems().addAll(StockDisplayUnit.values());
        unit.setId("settings-stock-display-unit");
        unit.getStyleClass().add("settings-combo");
        unit.setMaxWidth(Double.MAX_VALUE);
        unit.getSelectionModel().select(settings.getStockDisplayUnit());
        unit.setOnAction(event -> {
            if (unit.getValue() != null) {
                settings.setStockDisplayUnit(unit.getValue());
            }
        });
        ComboBox<InventoryAlertDisplay> alertDisplay = new ComboBox<>();
        alertDisplay.getItems().addAll(InventoryAlertDisplay.values());
        alertDisplay.setId("settings-inventory-alert-display");
        alertDisplay.getStyleClass().add("settings-combo");
        alertDisplay.setMaxWidth(Double.MAX_VALUE);
        alertDisplay.getSelectionModel().select(settings.getInventoryAlertDisplay());
        alertDisplay.setOnAction(event -> {
            if (alertDisplay.getValue() != null) {
                settings.setInventoryAlertDisplay(alertDisplay.getValue());
            }
        });

        thresholds.getChildren().addAll(
                cardTitle("Inventory Preferences"),
                cardDescription("Set illustrative thresholds and display choices."),
                fieldGrid(
                        fieldWithHint("Default Low-Stock Threshold", lowStock, lowStockFeedback),
                        fieldWithHint("Expiry Warning Period (days)", expiryDays, expiryFeedback),
                        selectionField("Preferred Stock Display Unit", "settings-stock-display-unit", unit),
                        selectionField("Inventory Alert Display", "settings-inventory-alert-display", alertDisplay)));
        page.getChildren().addAll(
                pageHeading(Section.INVENTORY, "INVENTORY DISPLAY"),
                thresholds,
                prototypeNote("All options on this page are prototype settings. They do not change "
                        + "actual backend inventory behaviour or inventory alerts."));
        return page;
    }

    private VBox fieldWithHint(String title, TextField field, Label hint) {
        VBox box = new VBox(7);
        Label label = new Label(title);
        label.getStyleClass().add("settings-field-label");
        box.getChildren().addAll(label, field, hint);
        return box;
    }

    private TextField numericField(String id, int value) {
        TextField field = new TextField(Integer.toString(value));
        field.setId(id);
        field.getStyleClass().add("settings-field");
        field.setMaxWidth(Double.MAX_VALUE);
        return field;
    }

    private void configurePositiveInteger(TextField field, Label feedback, boolean lowStock) {
        field.textProperty().addListener((observable, oldValue, newValue) -> {
            try {
                int value = Integer.parseInt(newValue.trim());
                if (value <= 0) {
                    throw new NumberFormatException("not positive");
                }
                if (lowStock) {
                    settingsService.setLowStockThreshold(value);
                } else {
                    settingsService.setExpiryWarningDays(value);
                }
                feedback.setText("Valid · saved in memory for this session.");
                feedback.getStyleClass().remove("settings-input-error");
                feedback.getStyleClass().add("settings-input-valid");
                field.getStyleClass().remove("settings-field-invalid");
            } catch (NumberFormatException exception) {
                feedback.setText("Enter a positive whole number.");
                feedback.getStyleClass().remove("settings-input-valid");
                if (!feedback.getStyleClass().contains("settings-input-error")) {
                    feedback.getStyleClass().add("settings-input-error");
                }
                if (!field.getStyleClass().contains("settings-field-invalid")) {
                    field.getStyleClass().add("settings-field-invalid");
                }
            }
        });
    }

    private VBox createAboutPage() {
        VBox page = new VBox(18);
        VBox card = settingsCard();
        HBox productHeader = new HBox(15);
        productHeader.setAlignment(Pos.CENTER_LEFT);
        Label mark = new Label("S");
        mark.getStyleClass().add("settings-about-mark");
        VBox productCopy = new VBox(5);
        Label appName = new Label("SmartStock");
        appName.getStyleClass().add("settings-about-title");
        Label tagline = new Label("Retail intelligence, thoughtfully organised.");
        tagline.getStyleClass().add("settings-about-tagline");
        productCopy.getChildren().addAll(appName, tagline);
        productHeader.getChildren().addAll(mark, productCopy);

        GridPane details = new GridPane();
        details.setId("settings-about-details");
        details.getStyleClass().add("settings-about-details");
        details.setHgap(20);
        details.setVgap(15);
        addAboutDetail(details, 0, "Application Name", "SmartStock");
        addAboutDetail(details, 1, "Version", "Placeholder");
        addAboutDetail(details, 2, "Technology", "JavaFX");
        addAboutDetail(details, 3, "Application Type", "Desktop Inventory Management Prototype");

        VBox aboutCopy = new VBox(7);
        Label aboutTitle = cardTitle("About SmartStock");
        Label aboutDescription = new Label(
                "SmartStock is a desktop inventory management prototype designed to bring "
                        + "shop operations and stock insights into one considered workspace.");
        aboutDescription.getStyleClass().add("settings-about-description");
        aboutDescription.setWrapText(true);
        aboutCopy.getChildren().addAll(aboutTitle, aboutDescription);

        VBox privacy = new VBox(7);
        privacy.getStyleClass().add("settings-privacy-note");
        Label privacyTitle = new Label("Privacy-first by design");
        privacyTitle.getStyleClass().add("settings-row-title");
        Label privacyDescription = new Label(
                "This settings prototype keeps its illustrative preferences in memory for this session. "
                        + "It does not persist settings or send them to an external service.");
        privacyDescription.getStyleClass().add("settings-row-description");
        privacyDescription.setWrapText(true);
        privacy.getChildren().addAll(privacyTitle, privacyDescription);

        card.getChildren().addAll(productHeader, details, aboutCopy, privacy);
        page.getChildren().addAll(
                pageHeading(Section.ABOUT, "A LITTLE ABOUT US"),
                card);
        return page;
    }

    private void addAboutDetail(GridPane grid, int row, String labelText, String valueText) {
        Label label = new Label(labelText.toUpperCase());
        label.getStyleClass().add("settings-about-label");
        Label value = new Label(valueText);
        value.getStyleClass().add("settings-about-value");
        grid.add(label, 0, row);
        grid.add(value, 1, row);
    }

    private VBox choiceCard(String title, String description, Node choices) {
        VBox card = settingsCard();
        card.getChildren().addAll(cardTitle(title), cardDescription(description), choices);
        return card;
    }

    private VBox settingsCard() {
        VBox card = new VBox(15);
        card.getStyleClass().add("settings-card");
        card.setMaxWidth(Double.MAX_VALUE);
        return card;
    }

    private Label cardTitle(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("settings-card-title");
        return label;
    }

    private Label cardDescription(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("settings-card-description");
        label.setWrapText(true);
        return label;
    }

    private GridPane selectionGrid(Node first, Node second, Node third, Node fourth) {
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(15);
        ColumnConstraints left = new ColumnConstraints();
        left.setPercentWidth(50);
        left.setHgrow(Priority.ALWAYS);
        ColumnConstraints right = new ColumnConstraints();
        right.setPercentWidth(50);
        right.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(left, right);
        grid.add(first, 0, 0);
        grid.add(second, 1, 0);
        grid.add(third, 0, 1);
        grid.add(fourth, 1, 1);
        GridPane.setHgrow(first, Priority.ALWAYS);
        GridPane.setHgrow(second, Priority.ALWAYS);
        GridPane.setHgrow(third, Priority.ALWAYS);
        GridPane.setHgrow(fourth, Priority.ALWAYS);
        return grid;
    }

    private HBox fieldGrid(Node first, Node second) {
        HBox row = new HBox(16, first, second);
        HBox.setHgrow(first, Priority.ALWAYS);
        HBox.setHgrow(second, Priority.ALWAYS);
        return row;
    }

    private HBox fieldGrid(Node first, Node second, Node third, Node fourth) {
        HBox firstRow = fieldGrid(first, second);
        HBox secondRow = fieldGrid(third, fourth);
        VBox grid = new VBox(13, firstRow, secondRow);
        HBox wrapper = new HBox(grid);
        HBox.setHgrow(grid, Priority.ALWAYS);
        return wrapper;
    }

    private VBox prototypeNote(String message) {
        VBox note = new VBox(4);
        note.getStyleClass().add("settings-prototype-note");
        Label title = new Label("PROTOTYPE SCOPE");
        title.getStyleClass().add("settings-placeholder-heading");
        Label copy = new Label(message);
        copy.getStyleClass().add("settings-placeholder-copy");
        copy.setWrapText(true);
        note.getChildren().addAll(title, copy);
        return note;
    }

    private void applyAppearance() {
        getStyleClass().removeAll(
                "settings-theme-dark", "settings-theme-light",
                "settings-accent-emerald-green", "settings-accent-blue",
                "settings-accent-purple", "settings-accent-teal",
                "settings-font-small", "settings-font-medium", "settings-font-large");
        getStyleClass().add(settings.getTheme() == Theme.DARK
                ? "settings-theme-dark" : "settings-theme-light");
        getStyleClass().add("settings-accent-"
                + settings.getAccentColour().name().toLowerCase().replace('_', '-'));
        getStyleClass().add("settings-font-" + settings.getFontSize().name().toLowerCase());
    }
}
