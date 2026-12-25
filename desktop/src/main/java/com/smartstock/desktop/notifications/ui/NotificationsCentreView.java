package com.smartstock.desktop.notifications.ui;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.notifications.model.Notification;
import com.smartstock.desktop.notifications.model.NotificationCategory;
import com.smartstock.desktop.notifications.model.NotificationReadFilter;
import com.smartstock.desktop.notifications.model.NotificationSeverity;
import com.smartstock.desktop.notifications.model.NotificationStatistics;
import com.smartstock.desktop.notifications.service.NotificationService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.application.Platform;
import javafx.animation.PauseTransition;
import javafx.util.Duration;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

public final class NotificationsCentreView extends BorderPane {
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm");
    private static final DateTimeFormatter FULL_DATE_TIME =
            DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy 'at' HH:mm");
    private final NotificationService notificationService;
    private final BooleanSupplier clearConfirmation;
    private final TextField searchField = new TextField();
    private final ComboBox<String> categoryFilter = new ComboBox<>();
    private final ComboBox<String> severityFilter = new ComboBox<>();
    private final ComboBox<String> readFilter = new ComboBox<>();
    private final VBox notificationCards = new VBox(10);
    private final VBox detailPanel = new VBox(13);
    private final Label totalValue = metricValue("notifications-total");
    private final Label unreadValue = metricValue("notifications-unread");
    private final Label criticalValue = metricValue("notifications-critical");
    private final Label resolvedValue = metricValue("notifications-resolved");
    private final Label resultCount = new Label();
    private final Button markAllReadButton = new Button("Mark all as read");
    private final Button clearAllButton = new Button("Clear all");
    private final Button refreshButton = new Button("Refresh");
    private final Button previousPageButton = new Button("Previous");
    private final Button nextPageButton = new Button("Next");
    private final Label pageLabel = new Label();
    private final Label dataStatus = new Label();
    private final AtomicLong refreshGeneration = new AtomicLong();
    private final PauseTransition searchDebounce = new PauseTransition(Duration.millis(300));
    private List<Notification> displayedNotifications = List.of();
    private int currentPage;
    private int totalPages = 1;
    private long totalElements;
    private Notification selectedNotification;

    public NotificationsCentreView(BackendApi api, boolean embedded) {
        this(new NotificationService(api), embedded);
    }

    public NotificationsCentreView(NotificationService notificationService) {
        this(notificationService, false);
    }

    public NotificationsCentreView(NotificationService notificationService, boolean embedded) {
        this(notificationService, embedded, null);
    }

    NotificationsCentreView(NotificationService notificationService, BooleanSupplier clearConfirmation) {
        this(notificationService, false, clearConfirmation);
    }

    NotificationsCentreView(NotificationService notificationService, boolean embedded,
                            BooleanSupplier clearConfirmation) {
        this.notificationService = Objects.requireNonNull(notificationService);
        this.clearConfirmation = clearConfirmation == null ? this::confirmClearAll : clearConfirmation;
        searchDebounce.setOnFinished(event -> resetAndRefresh());
        getStyleClass().addAll("notifications-shell",
                embedded ? "notifications-embedded" : "notifications-standalone");
        setId("notifications-root");
        if (!embedded) {
            setLeft(createSidebar());
        }
        setCenter(createWorkspace());
        configureFilters();
        refresh();
    }

    public NotificationService notificationService() {
        return notificationService;
    }

    private VBox createSidebar() {
        VBox sidebar = new VBox(28);
        sidebar.getStyleClass().add("notifications-sidebar");
        sidebar.setPrefWidth(244);
        sidebar.setMinWidth(220);

        HBox brand = new HBox(12);
        brand.setAlignment(Pos.CENTER_LEFT);
        Label mark = new Label("S");
        mark.getStyleClass().add("notifications-brand-mark");
        VBox brandCopy = new VBox(3);
        Label name = new Label("SmartStock");
        name.getStyleClass().add("notifications-brand-name");
        Label descriptor = new Label("RETAIL WORKSPACE");
        descriptor.getStyleClass().add("notifications-brand-caption");
        brandCopy.getChildren().addAll(name, descriptor);
        brand.getChildren().addAll(mark, brandCopy);

        Label section = new Label("WORKSPACE");
        section.getStyleClass().add("notifications-sidebar-caption");
        Button activePage = new Button("◉     Notifications");
        activePage.getStyleClass().addAll("notifications-nav-button", "notifications-nav-selected");
        activePage.setMaxWidth(Double.MAX_VALUE);
        activePage.setAlignment(Pos.CENTER_LEFT);

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        Label prototypeNote = new Label(notificationService.isRemote()
                ? "SAVED BUSINESS\nEVENTS" : "TEST FIXTURE\nIllustrative data only");
        prototypeNote.getStyleClass().add("notifications-sidebar-note");
        sidebar.getChildren().addAll(brand, section, activePage, spacer, prototypeNote);
        return sidebar;
    }

    private BorderPane createWorkspace() {
        BorderPane workspace = new BorderPane();
        workspace.getStyleClass().add("notifications-workspace");
        workspace.setTop(createTopBar());

        VBox content = new VBox(18);
        content.getStyleClass().add("notifications-content");
        content.setPadding(new Insets(24, 30, 34, 30));
        content.getChildren().addAll(
                createPageHeading(),
                createDataNotice(),
                createSummaryCards(),
                createFilters(),
                createNotificationWorkspace());

        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.getStyleClass().add("notifications-scroll");
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        workspace.setCenter(scrollPane);
        return workspace;
    }

    private HBox createTopBar() {
        HBox topBar = new HBox(12);
        topBar.getStyleClass().add("notifications-top-bar");
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(0, 30, 0, 32));

        Label breadcrumb = new Label("SMARTSTOCK  /  NOTIFICATIONS");
        breadcrumb.getStyleClass().add("notifications-top-caption");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        dataStatus.getStyleClass().add("notifications-top-caption");
        dataStatus.setId("notifications-data-status");
        refreshButton.getStyleClass().add("notifications-secondary-button");
        refreshButton.setId("notifications-refresh");
        refreshButton.setOnAction(event -> { searchDebounce.stop(); currentPage = 0; refresh(); });
        markAllReadButton.getStyleClass().add("notifications-primary-button");
        markAllReadButton.setId("notifications-mark-all-read");
        markAllReadButton.setOnAction(event -> {
            if (notificationService.isRemote()) {
                dataStatus.setText("Updating read status…");
                notificationService.markAllAsReadRemote().whenComplete((count, failure) ->
                        Platform.runLater(() -> { if (failure != null) showError(failure); else refresh(); }));
            } else {
                notificationService.markAllAsRead();
                refresh();
            }
        });
        topBar.getChildren().addAll(breadcrumb, spacer, dataStatus, refreshButton, markAllReadButton);
        return topBar;
    }

    private VBox createPageHeading() {
        VBox heading = new VBox(7);
        Label eyebrow = new Label("ALERTS & UPDATES");
        eyebrow.getStyleClass().add("notifications-eyebrow");
        Label title = new Label("Notifications Centre");
        title.getStyleClass().add("notifications-page-heading");
        Label description = new Label("Review saved stock, supplier and purchase updates in one place.");
        description.getStyleClass().add("notifications-page-description");
        heading.getChildren().addAll(eyebrow, title, description);
        return heading;
    }

    private HBox createDataNotice() {
        HBox note = new HBox(10);
        note.getStyleClass().add("notifications-demo-note");
        note.setAlignment(Pos.CENTER_LEFT);
        Label icon = new Label("i");
        icon.getStyleClass().add("notifications-demo-note-icon");
        Label message = new Label(notificationService.isRemote()
                ? "Notifications are saved from business events and refreshed from the authenticated shop account."
                : "Demonstration data only — not generated from actual business events.");
        message.getStyleClass().add("notifications-demo-note-text");
        message.setWrapText(true);
        note.getChildren().addAll(icon, message);
        return note;
    }

    private HBox createSummaryCards() {
        HBox cards = new HBox(12);
        cards.getStyleClass().add("notifications-summary-grid");
        cards.getChildren().addAll(
                summaryCard("TOTAL NOTIFICATIONS", totalValue, "Saved notification history", "notifications-metric-neutral"),
                summaryCard("UNREAD", unreadValue, "Awaiting review", "notifications-metric-green"),
                summaryCard("CRITICAL ALERTS", criticalValue, "Require attention", "notifications-metric-red"),
                summaryCard("READ / RESOLVED", resolvedValue, "Reviewed notifications", "notifications-metric-blue"));
        return cards;
    }

    private VBox summaryCard(String title, Label value, String caption, String toneClass) {
        VBox card = new VBox(9);
        card.getStyleClass().addAll("notifications-metric-card", toneClass);
        Label label = new Label(title);
        label.getStyleClass().add("notifications-metric-title");
        value.getStyleClass().add("notifications-metric-value");
        Label supportingText = new Label(caption);
        supportingText.getStyleClass().add("notifications-metric-caption");
        card.getChildren().addAll(label, value, supportingText);
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private HBox createFilters() {
        HBox filters = new HBox(10);
        filters.getStyleClass().add("notifications-filters");
        filters.setAlignment(Pos.CENTER_LEFT);

        searchField.setId("notifications-search");
        searchField.setPromptText("Search title or description");
        searchField.getStyleClass().add("notifications-search");
        searchField.setPrefWidth(260);
        categoryFilter.setId("notifications-category-filter");
        categoryFilter.getStyleClass().add("notifications-filter");
        categoryFilter.setPrefWidth(190);
        severityFilter.setId("notifications-severity-filter");
        severityFilter.getStyleClass().add("notifications-filter");
        severityFilter.setPrefWidth(150);
        readFilter.setId("notifications-read-filter");
        readFilter.getStyleClass().add("notifications-filter");
        readFilter.setPrefWidth(150);
        filters.getChildren().addAll(searchField, categoryFilter, severityFilter, readFilter);
        return filters;
    }

    private VBox createNotificationWorkspace() {
        VBox workspace = new VBox(12);
        HBox sectionHeader = new HBox(10);
        sectionHeader.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("All notifications");
        title.getStyleClass().add("notifications-section-heading");
        resultCount.setId("notifications-result-count");
        resultCount.getStyleClass().add("notifications-result-count");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        clearAllButton.setId("notifications-clear-all");
        clearAllButton.getStyleClass().add("notifications-secondary-button");
        clearAllButton.setOnAction(event -> {
            if (clearConfirmation.getAsBoolean()) {
                if (notificationService.isRemote()) {
                    dataStatus.setText("Dismissing notifications…");
                    notificationService.resolveAllRemote().whenComplete((count, failure) ->
                            Platform.runLater(() -> {
                                if (failure != null) showError(failure);
                                else { selectedNotification = null; currentPage = 0; refresh(); }
                            }));
                } else {
                    notificationService.clearAll();
                    selectedNotification = null;
                    refresh();
                }
            }
        });
        sectionHeader.getChildren().addAll(title, resultCount, spacer, clearAllButton);

        HBox panels = new HBox(14);
        panels.getStyleClass().add("notifications-panels");
        VBox listPanel = new VBox(10);
        listPanel.getStyleClass().add("notifications-list-panel");
        notificationCards.setId("notifications-list");
        notificationCards.getStyleClass().add("notifications-card-list");
        HBox pagination = new HBox(8);
        pagination.setAlignment(Pos.CENTER_RIGHT);
        previousPageButton.setId("notifications-previous-page");
        nextPageButton.setId("notifications-next-page");
        pageLabel.setId("notifications-page-label");
        previousPageButton.setOnAction(event -> { if (currentPage > 0) { currentPage--; refresh(); } });
        nextPageButton.setOnAction(event -> { if (currentPage + 1 < totalPages) { currentPage++; refresh(); } });
        pagination.getChildren().addAll(previousPageButton, pageLabel, nextPageButton);
        listPanel.getChildren().addAll(notificationCards, pagination);
        HBox.setHgrow(listPanel, Priority.ALWAYS);

        detailPanel.setId("notifications-details");
        detailPanel.getStyleClass().add("notifications-detail-panel");
        detailPanel.setPrefWidth(340);
        detailPanel.setMinWidth(300);
        panels.getChildren().addAll(listPanel, detailPanel);
        workspace.getChildren().addAll(sectionHeader, panels);
        return workspace;
    }

    private void configureFilters() {
        categoryFilter.getItems().setAll("All categories");
        for (NotificationCategory category : NotificationCategory.values()) {
            categoryFilter.getItems().add(category.label());
        }
        categoryFilter.getSelectionModel().selectFirst();

        severityFilter.getItems().setAll("All severities");
        for (NotificationSeverity severity : NotificationSeverity.values()) {
            severityFilter.getItems().add(severity.label());
        }
        severityFilter.getSelectionModel().selectFirst();

        readFilter.getItems().setAll(
                NotificationReadFilter.ALL.label(),
                NotificationReadFilter.UNREAD.label(),
                NotificationReadFilter.READ.label());
        readFilter.getSelectionModel().selectFirst();

        searchField.textProperty().addListener((observable, oldValue, newValue) -> {
            if (notificationService.isRemote()) searchDebounce.playFromStart();
            else resetAndRefresh();
        });
        categoryFilter.valueProperty().addListener((observable, oldValue, newValue) -> resetAndRefresh());
        severityFilter.valueProperty().addListener((observable, oldValue, newValue) -> resetAndRefresh());
        readFilter.valueProperty().addListener((observable, oldValue, newValue) -> resetAndRefresh());
    }

    private void refresh() {
        NotificationCategory category = selectedCategory();
        NotificationSeverity severity = selectedSeverity();
        NotificationReadFilter status = selectedReadFilter();
        if (notificationService.isRemote()) {
            long generation = refreshGeneration.incrementAndGet();
            dataStatus.setText("Loading notifications…");
            refreshButton.setDisable(true);
            notificationService.refresh(currentPage, 20, searchField.getText(), category, severity, status)
                    .whenComplete((state, failure) -> Platform.runLater(() -> {
                        if (generation != refreshGeneration.get()) return;
                        refreshButton.setDisable(false);
                        if (failure != null) {
                            showError(failure);
                            renderUnavailable();
                        } else {
                            totalPages = Math.max(1, state.totalPages());
                            currentPage = state.page();
                            totalElements = state.totalElements();
                            dataStatus.setText("Saved notifications · refreshed");
                            renderState(state.notifications(), state.statistics());
                        }
                    }));
            return;
        }
        List<Notification> filtered = notificationService.filter(searchField.getText(), category, severity, status);
        NotificationStatistics statistics = notificationService.statistics();
        totalPages = 1;
        currentPage = 0;
        totalElements = filtered.size();
        renderState(filtered, statistics);
    }

    private void resetAndRefresh() { currentPage = 0; refresh(); }

    private void renderState(List<Notification> filtered, NotificationStatistics statistics) {
        totalValue.setText(Integer.toString(statistics.totalNotifications()));
        unreadValue.setText(Integer.toString(statistics.unreadNotifications()));
        criticalValue.setText(Integer.toString(statistics.criticalAlerts()));
        resolvedValue.setText(Integer.toString(statistics.readResolvedNotifications()));
        resultCount.setText(notificationService.isRemote()
                ? "Showing " + filtered.size() + " of " + totalElements
                : filtered.size() + (filtered.size() == 1 ? " item" : " items"));
        clearAllButton.setDisable(statistics.totalNotifications() == 0);
        markAllReadButton.setDisable(statistics.unreadNotifications() == 0);
        pageLabel.setText("Page " + (currentPage + 1) + " of " + totalPages);
        previousPageButton.setDisable(!notificationService.isRemote() || currentPage == 0);
        nextPageButton.setDisable(!notificationService.isRemote() || currentPage + 1 >= totalPages);
        displayedNotifications = List.copyOf(filtered);
        renderCards(filtered);
        renderDetails();
    }

    private void renderUnavailable() {
        dataStatus.setText("Could not load notifications");
        totalValue.setText("—");
        unreadValue.setText("—");
        criticalValue.setText("—");
        resolvedValue.setText("—");
        displayedNotifications = List.of();
        selectedNotification = null;
        notificationCards.getChildren().setAll(new Label("Notifications could not be loaded. Refresh to try again."));
        resultCount.setText("Unavailable");
        detailPanel.getChildren().clear();
        Label detailError = new Label("Notification details are unavailable until the list refresh succeeds.");
        detailError.setId("notifications-details-unavailable");
        detailError.setWrapText(true);
        detailPanel.getChildren().add(detailError);
    }

    private void showError(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) cause = cause.getCause();
        dataStatus.setText(cause.getMessage() == null ? "Notification request failed" : cause.getMessage());
    }

    private void renderCards(List<Notification> notifications) {
        notificationCards.getChildren().clear();
        if (notifications.isEmpty()) {
            Label emptyState = new Label("No notifications match these filters.\nTry changing your search or filters.");
            emptyState.setId("notifications-empty-state");
            emptyState.getStyleClass().add("notifications-empty-state");
            emptyState.setWrapText(true);
            notificationCards.getChildren().add(emptyState);
            selectedNotification = null;
            return;
        }
        selectedNotification = notifications.stream()
                .filter(item -> selectedNotification != null && item.id().equals(selectedNotification.id()))
                .findFirst().orElseGet(notifications::getFirst);
        for (Notification notification : notifications) {
            notificationCards.getChildren().add(notificationCard(notification));
        }
    }

    private Node notificationCard(Notification notification) {
        HBox card = new HBox(12);
        card.setId("notifications-card-" + notification.id());
        card.getStyleClass().add("notifications-item-card");
        if (notification.id().equals(selectedNotification.id())) {
            card.getStyleClass().add("notifications-item-selected");
        }
        card.setOnMouseClicked(event -> {
            selectedNotification = notification;
            renderCards(displayedNotifications);
            renderDetails();
        });

        Label categoryIcon = new Label(notification.category().icon());
        categoryIcon.getStyleClass().add("notifications-category-icon");
        VBox body = new VBox(5);
        HBox.setHgrow(body, Priority.ALWAYS);
        Label title = new Label(notification.title());
        title.getStyleClass().add("notifications-item-title");
        title.setWrapText(true);
        Label description = new Label(notification.description());
        description.getStyleClass().add("notifications-item-description");
        description.setWrapText(true);
        HBox metadata = new HBox(10);
        metadata.setAlignment(Pos.CENTER_LEFT);
        Label category = new Label(notification.category().label());
        category.getStyleClass().add("notifications-item-meta");
        Label timestamp = new Label(DATE_TIME.format(notification.timestamp()));
        timestamp.getStyleClass().add("notifications-item-meta");
        metadata.getChildren().addAll(category, new Label("·"), timestamp);
        body.getChildren().addAll(title, description, metadata);

        VBox actions = new VBox(7);
        actions.setAlignment(Pos.TOP_RIGHT);
        Label severity = severityBadge(notification.severity());
        Label readStatus = new Label(notification.isRead() ? "Read" : "Unread");
        readStatus.getStyleClass().addAll("notifications-read-status",
                notification.isRead() ? "notifications-status-read" : "notifications-status-unread");
        Button markRead = new Button(notification.isRead() ? "Read" : "Mark read");
        markRead.setId("notification-mark-read-" + notification.id());
        markRead.getStyleClass().add("notifications-card-action");
        markRead.setDisable(notification.isRead());
        markRead.setOnAction(event -> {
            if (notificationService.isRemote()) {
                markRead.setDisable(true);
                notificationService.markAsReadRemote(notification.id()).whenComplete((updated, failure) ->
                        Platform.runLater(() -> { if (failure != null) showError(failure); refresh(); }));
            } else {
                notificationService.markAsRead(notification.id());
                refresh();
            }
        });
        actions.getChildren().addAll(severity, readStatus, markRead);
        card.getChildren().addAll(categoryIcon, body, actions);
        return card;
    }

    private void renderDetails() {
        detailPanel.getChildren().clear();
        Label heading = new Label("Notification details");
        heading.getStyleClass().add("notifications-detail-heading");
        detailPanel.getChildren().add(heading);
        if (selectedNotification == null) {
            Label empty = new Label("Select a notification to see its complete details and suggested action.");
            empty.setId("notifications-details-empty");
            empty.getStyleClass().add("notifications-detail-empty");
            empty.setWrapText(true);
            detailPanel.getChildren().add(empty);
            return;
        }

        Notification notification = selectedNotification;
        Label title = new Label(notification.title());
        title.setId("notifications-detail-title");
        title.getStyleClass().add("notifications-detail-title");
        title.setWrapText(true);
        Label severity = severityBadge(notification.severity());
        Label description = new Label(notification.description());
        description.setId("notifications-detail-description");
        description.getStyleClass().add("notifications-detail-description");
        description.setWrapText(true);

        VBox categoryAndSeverity = new VBox(8,
                detailField("CATEGORY", notification.category().icon() + "  " + notification.category().label()),
                detailField("SEVERITY", notification.severity().icon() + "  " + notification.severity().label()));
        VBox timestamp = new VBox(8,
                detailField("DATE & TIME", FULL_DATE_TIME.format(notification.timestamp())),
                detailField("RELATED PRODUCT / SUPPLIER", notification.relatedEntity()),
                detailField("STOCK QUANTITY", notification.stockQuantity() == null
                        ? "Not included" : notification.stockQuantity().stripTrailingZeros().toPlainString()),
                detailField("EXPIRY DATE", notification.expiryDate() == null
                        ? "Not applicable" : notification.expiryDate().toString()));
        Label actionTitle = new Label("SUGGESTED ACTION");
        actionTitle.getStyleClass().add("notifications-detail-label");
        Label actionText = new Label(notification.suggestedAction());
        actionText.setId("notifications-detail-action");
        actionText.getStyleClass().add("notifications-suggested-action");
        actionText.setWrapText(true);
        Label status = new Label(notification.isResolved() ? "Resolved" : notification.isRead() ? "Read" : "Unread");
        status.setId("notifications-detail-status");
        status.getStyleClass().addAll("notifications-read-status",
                notification.isRead() ? "notifications-status-read" : "notifications-status-unread");
        detailPanel.getChildren().addAll(title, severity, description, new Separator(),
                categoryAndSeverity, timestamp, new Separator(), actionTitle, actionText, status);
    }

    private VBox detailField(String label, String value) {
        VBox field = new VBox(4);
        Label fieldLabel = new Label(label);
        fieldLabel.getStyleClass().add("notifications-detail-label");
        Label fieldValue = new Label(value);
        fieldValue.getStyleClass().add("notifications-detail-value");
        fieldValue.setWrapText(true);
        field.getChildren().addAll(fieldLabel, fieldValue);
        return field;
    }

    private Label severityBadge(NotificationSeverity severity) {
        Label badge = new Label(severity.icon() + "  " + severity.label());
        badge.getStyleClass().addAll("notifications-severity-badge", severity.styleClass());
        return badge;
    }

    private NotificationCategory selectedCategory() {
        String selected = categoryFilter.getValue();
        if (selected == null || selected.equals("All categories")) {
            return null;
        }
        return List.of(NotificationCategory.values()).stream()
                .filter(category -> category.label().equals(selected))
                .findFirst().orElseThrow(() -> new IllegalStateException("Unknown category filter: " + selected));
    }

    private NotificationSeverity selectedSeverity() {
        String selected = severityFilter.getValue();
        if (selected == null || selected.equals("All severities")) {
            return null;
        }
        return List.of(NotificationSeverity.values()).stream()
                .filter(severity -> severity.label().equals(selected))
                .findFirst().orElseThrow(() -> new IllegalStateException("Unknown severity filter: " + selected));
    }

    private NotificationReadFilter selectedReadFilter() {
        String selected = readFilter.getValue();
        if (selected == null) {
            return NotificationReadFilter.ALL;
        }
        return List.of(NotificationReadFilter.values()).stream()
                .filter(filter -> filter.label().equals(selected))
                .findFirst().orElseThrow(() -> new IllegalStateException("Unknown status filter: " + selected));
    }

    private boolean confirmClearAll() {
        String message = notificationService.isRemote()
                ? "Dismiss all notifications? They will remain in notification history."
                : "Clear all demonstration notifications? This only changes this in-memory test fixture.";
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                message,
                ButtonType.CANCEL, ButtonType.OK);
        confirmation.setTitle("Clear notifications");
        confirmation.setHeaderText("Clear all notifications?");
        confirmation.getDialogPane().getStylesheets().add(
                NotificationsCentreView.class.getResource(
                        "/com/smartstock/desktop/notifications/notifications.css").toExternalForm());
        confirmation.getDialogPane().getStylesheets().add(
                NotificationsCentreView.class.getResource(
                        "/com/smartstock/desktop/module-consistency.css").toExternalForm());
        Window owner = getScene() == null ? null : getScene().getWindow();
        if (owner != null) {
            confirmation.initOwner(owner);
        }
        return confirmation.showAndWait().filter(ButtonType.OK::equals).isPresent();
    }

    private static Label metricValue(String id) {
        Label value = new Label("0");
        value.setId(id);
        return value;
    }
}
