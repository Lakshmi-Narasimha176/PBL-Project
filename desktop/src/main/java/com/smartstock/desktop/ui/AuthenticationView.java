package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.ApiException;
import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.LoginRequest;
import com.smartstock.desktop.api.OwnerRegistrationRequest;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.ui.component.BackendConnectionIndicator;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public final class AuthenticationView extends BorderPane implements DesktopScreen {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern PASSWORD_STRENGTH =
            Pattern.compile("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{12,72}$");

    private final BackendApi backendApi;
    private final Consumer<ShopProfile> onAuthenticated;
    private final BackendConnectionIndicator connectionIndicator;
    private final VBox formFields = new VBox(15);
    private final Label formTitle = new Label();
    private final Label formDescription = new Label();
    private final Label message = new Label();
    private final Button loginTab = new Button("Sign in");
    private final Button registrationTab = new Button("Create shop");
    private final Button submitButton = new Button();
    private final TextField loginEmail = new TextField();
    private final PasswordField loginPassword = new PasswordField();
    private final TextField shopName = new TextField();
    private final TextField shopLocation = new TextField();
    private final TextField ownerName = new TextField();
    private final TextField registrationEmail = new TextField();
    private final PasswordField registrationPassword = new PasswordField();
    private final PasswordField passwordConfirmation = new PasswordField();
    private boolean registrationMode;
    private boolean submitting;
    private boolean closed;

    public AuthenticationView(BackendApi backendApi, Consumer<ShopProfile> onAuthenticated) {
        this.backendApi = backendApi;
        this.onAuthenticated = onAuthenticated;
        connectionIndicator = new BackendConnectionIndicator(backendApi);
        getStyleClass().add("auth-shell");
        setLeft(createBrandPanel());
        setCenter(createAuthenticationWorkspace());

        loginEmail.setPromptText("you@shop.com");
        loginPassword.setPromptText("Your password");
        shopName.setPromptText("Shop name");
        shopLocation.setPromptText("City, area or address");
        ownerName.setPromptText("Full name");
        registrationEmail.setPromptText("you@shop.com");
        registrationPassword.setPromptText("At least 12 characters");
        passwordConfirmation.setPromptText("Re-enter your password");
        submitButton.getStyleClass().add("auth-submit-button");
        submitButton.setMaxWidth(Double.MAX_VALUE);
        submitButton.setOnAction(event -> submit());
        loginTab.setOnAction(event -> showLogin());
        registrationTab.setOnAction(event -> showRegistration());
        showLogin();
    }

    @Override
    public void start() {
        connectionIndicator.start();
    }

    @Override
    public void close() {
        closed = true;
        connectionIndicator.close();
        loginPassword.clear();
        registrationPassword.clear();
        passwordConfirmation.clear();
    }

    private VBox createBrandPanel() {
        VBox panel = new VBox(25);
        panel.getStyleClass().add("auth-brand-panel");
        panel.setPrefWidth(350);
        panel.setMinWidth(300);

        Label mark = new Label("S");
        mark.getStyleClass().add("brand-mark");
        Label brand = new Label("SmartStock");
        brand.getStyleClass().add("auth-brand-name");
        Label descriptor = new Label("RETAIL INTELLIGENCE");
        descriptor.getStyleClass().add("brand-descriptor");

        VBox brandGroup = new VBox(8, brand, descriptor);
        VBox messageGroup = new VBox(14);
        Label headline = new Label("A clearer view\nof your shop.");
        headline.getStyleClass().add("auth-brand-headline");
        Label supportingText = new Label(
                "One secure workspace for your store, built around the way you work.");
        supportingText.getStyleClass().add("auth-brand-description");
        supportingText.setWrapText(true);
        messageGroup.getChildren().addAll(headline, supportingText);

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        Label footer = new Label("YOUR SHOP. YOUR DATA.");
        footer.getStyleClass().add("auth-brand-footer");
        panel.getChildren().addAll(mark, brandGroup, messageGroup, spacer, footer);
        return panel;
    }

    private BorderPane createAuthenticationWorkspace() {
        BorderPane workspace = new BorderPane();
        workspace.getStyleClass().add("auth-workspace");
        HBox topBar = new HBox();
        topBar.getStyleClass().add("auth-top-bar");
        topBar.setAlignment(Pos.CENTER_RIGHT);
        topBar.getChildren().add(connectionIndicator);
        workspace.setTop(topBar);

        VBox card = new VBox(22);
        card.getStyleClass().add("auth-card");
        card.setMaxWidth(520);
        formTitle.getStyleClass().add("auth-form-title");
        formDescription.getStyleClass().add("auth-form-description");
        HBox tabs = new HBox(8, loginTab, registrationTab);
        tabs.getStyleClass().add("auth-tabs");
        message.getStyleClass().add("auth-message");
        message.setWrapText(true);
        card.getChildren().addAll(formTitle, formDescription, tabs, formFields, message, submitButton);

        StackPane cardContainer = new StackPane(card);
        cardContainer.setPadding(new Insets(30, 48, 36, 48));
        ScrollPane scrollPane = new ScrollPane(cardContainer);
        scrollPane.getStyleClass().add("auth-scroll");
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        workspace.setCenter(scrollPane);
        return workspace;
    }

    private void showLogin() {
        registrationMode = false;
        clearSecrets();
        setSelectedTab(loginTab, registrationTab);
        formTitle.setText("Welcome back");
        formDescription.setText("Sign in to continue to your SmartStock workspace.");
        formFields.getChildren().setAll(
                field("Owner email", loginEmail),
                field("Password", loginPassword));
        submitButton.setText("Sign in");
        message.setText("");
    }

    private void showRegistration() {
        registrationMode = true;
        clearSecrets();
        setSelectedTab(registrationTab, loginTab);
        formTitle.setText("Set up your shop");
        formDescription.setText("Create your owner account and secure shop workspace.");
        formFields.getChildren().setAll(
                field("Shop name", shopName),
                field("Shop location", shopLocation),
                field("Owner name", ownerName),
                field("Owner email", registrationEmail),
                field("Password", registrationPassword),
                field("Confirm password", passwordConfirmation));
        submitButton.setText("Create secure account");
        message.setText("");
    }

    private VBox field(String labelText, Node input) {
        VBox field = new VBox(7);
        Label label = new Label(labelText);
        label.getStyleClass().add("auth-field-label");
        input.getStyleClass().add("auth-input");
        field.getChildren().addAll(label, input);
        return field;
    }

    private void submit() {
        if (submitting) {
            return;
        }
        String validationMessage = registrationMode ? validateRegistration() : validateLogin();
        if (validationMessage != null) {
            showMessage(validationMessage, true);
            return;
        }

        submitting = true;
        submitButton.setDisable(true);
        loginTab.setDisable(true);
        registrationTab.setDisable(true);
        showMessage(registrationMode ? "Creating your account..." : "Signing in...", false);

        if (registrationMode) {
            OwnerRegistrationRequest request = new OwnerRegistrationRequest(
                    shopName.getText().trim(),
                    shopLocation.getText().trim(),
                    ownerName.getText().trim(),
                    registrationEmail.getText().trim(),
                    registrationPassword.getText(),
                    passwordConfirmation.getText());
            backendApi.register(request).whenComplete(this::completeAuthentication);
        } else {
            LoginRequest request = new LoginRequest(loginEmail.getText().trim(), loginPassword.getText());
            backendApi.login(request).whenComplete(this::completeAuthentication);
        }
    }

    private void completeAuthentication(ShopProfile profile, Throwable error) {
        Platform.runLater(() -> {
            if (closed) {
                return;
            }
            submitting = false;
            submitButton.setDisable(false);
            loginTab.setDisable(false);
            registrationTab.setDisable(false);
            clearSecrets();
            if (error != null) {
                showMessage(authenticationError(error), true);
            } else {
                onAuthenticated.accept(profile);
            }
        });
    }

    @Override
    public AuthenticationView root() {
        return this;
    }

    private String validateLogin() {
        if (!isValidEmail(loginEmail.getText())) {
            return "Enter a valid owner email address.";
        }
        if (loginPassword.getText().isBlank()) {
            return "Enter your password.";
        }
        return null;
    }

    private String validateRegistration() {
        if (isBlank(shopName.getText())
                || isBlank(shopLocation.getText())
                || isBlank(ownerName.getText())) {
            return "Enter your shop name, location, and owner name.";
        }
        if (!isValidEmail(registrationEmail.getText())) {
            return "Enter a valid owner email address.";
        }
        String password = registrationPassword.getText();
        if (!PASSWORD_STRENGTH.matcher(password).matches()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            return "Use 12-72 characters with lowercase, uppercase, a number, and a symbol.";
        }
        if (!password.equals(passwordConfirmation.getText())) {
            return "Password and confirmation do not match.";
        }
        return null;
    }

    private void showMessage(String text, boolean isError) {
        message.setText(text);
        message.getStyleClass().removeAll("auth-message-error", "auth-message-neutral");
        message.getStyleClass().add(isError ? "auth-message-error" : "auth-message-neutral");
    }

    private static String authenticationError(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof ApiException apiException) {
            return apiException.getMessage();
        }
        return "Unable to reach SmartStock. Check your connection and try again.";
    }

    private void clearSecrets() {
        loginPassword.clear();
        registrationPassword.clear();
        passwordConfirmation.clear();
    }

    private static boolean isValidEmail(String email) {
        return email != null && EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private void setSelectedTab(Button selected, Button unselected) {
        selected.getStyleClass().remove("auth-tab-selected");
        if (!selected.getStyleClass().contains("auth-tab")) {
            selected.getStyleClass().add("auth-tab");
        }
        selected.getStyleClass().add("auth-tab-selected");
        unselected.getStyleClass().remove("auth-tab-selected");
        if (!unselected.getStyleClass().contains("auth-tab")) {
            unselected.getStyleClass().add("auth-tab");
        }
    }
}
