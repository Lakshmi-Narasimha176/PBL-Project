package com.smartstock.desktop.settings.service;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ShopSettingsProfile;
import com.smartstock.desktop.api.UpdateShopProfileRequest;
import com.smartstock.desktop.settings.data.MockSettingsRepository;
import com.smartstock.desktop.settings.model.ApplicationSettings;
import com.smartstock.desktop.settings.model.ShopProfile;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

public final class SettingsService {
    private static final String PHONE_PATTERN = "^(?:\\+91[- ]?)?[6-9]\\d{9}$";
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$", Pattern.CASE_INSENSITIVE);
    private static final String PIN_CODE_PATTERN = "^[1-9]\\d{5}$";

    private final MockSettingsRepository repository;
    private final BackendApi backendApi;
    private final ApplicationSettings backendSettings = new ApplicationSettings();
    private volatile ShopSettingsProfile persistedProfile;

    public SettingsService() {
        this(new MockSettingsRepository());
    }

    public SettingsService(MockSettingsRepository repository) {
        this.repository = Objects.requireNonNull(repository);
        this.backendApi = null;
    }

    public SettingsService(BackendApi backendApi) {
        this.repository = null;
        this.backendApi = Objects.requireNonNull(backendApi);
    }

    public ShopProfile profile() {
        if (backendApi == null) {
            return repository.profile();
        }
        ShopSettingsProfile current = persistedProfile;
        return current == null ? emptyProfile() : fromBackend(current);
    }

    public ApplicationSettings settings() {
        return backendApi == null ? repository.settings() : backendSettings;
    }

    public Map<String, String> validateProfile(ShopProfile profile) {
        Objects.requireNonNull(profile);
        Map<String, String> errors = new LinkedHashMap<>();
        requireText(errors, "shopName", profile.getShopName(), "Shop name is required.");
        requireText(errors, "ownerName", profile.getOwnerName(), "Owner name is required.");
        if (!profile.getPhoneNumber().trim().matches(PHONE_PATTERN)) {
            errors.put("phoneNumber", "Enter a valid 10-digit Indian mobile number.");
        }
        if (!EMAIL_PATTERN.matcher(profile.getEmailAddress().trim()).matches()) {
            errors.put("emailAddress", "Enter a valid email address.");
        }
        requireText(errors, "city", profile.getCity(), "City is required.");
        requireText(errors, "state", profile.getState(), "State is required.");
        if (!profile.getPinCode().trim().matches(PIN_CODE_PATTERN)) {
            errors.put("pinCode", "Enter a valid 6-digit Indian PIN code.");
        }
        return Map.copyOf(errors);
    }

    public Map<String, String> saveProfile(ShopProfile draft) {
        if (backendApi != null) {
            throw new IllegalStateException("Backend-backed profiles must be saved asynchronously.");
        }
        Map<String, String> errors = validateProfile(draft);
        if (errors.isEmpty()) {
            repository.saveProfile(draft);
        }
        return errors;
    }

    public CompletableFuture<ShopProfile> loadProfileAsync() {
        if (backendApi == null) {
            return CompletableFuture.completedFuture(profile());
        }
        return backendApi.shopProfile()
                .thenApply(profile -> {
                    persistedProfile = profile;
                    return fromBackend(profile);
                });
    }

    public CompletableFuture<ShopProfile> saveProfileAsync(ShopProfile draft) {
        Map<String, String> errors = validateProfile(draft);
        if (!errors.isEmpty()) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Shop profile validation failed."));
        }
        if (backendApi == null) {
            repository.saveProfile(draft);
            return CompletableFuture.completedFuture(repository.profile());
        }
        UpdateShopProfileRequest request = new UpdateShopProfileRequest(
                draft.getShopName().trim(),
                draft.getOwnerName().trim(),
                draft.getPhoneNumber().trim(),
                draft.getEmailAddress().trim(),
                draft.getShopCategory().trim(),
                draft.getFullAddress().trim(),
                draft.getCity().trim(),
                draft.getState().trim(),
                draft.getPinCode().trim(),
                persistedProfile == null ? "" : persistedProfile.marketArea(),
                persistedProfile == null || persistedProfile.timezone() == null
                        ? "Asia/Kolkata" : persistedProfile.timezone());
        return backendApi.updateShopProfile(request)
                .thenApply(profile -> {
                    persistedProfile = profile;
                    return fromBackend(profile);
                });
    }

    public boolean isBackendBacked() {
        return backendApi != null;
    }

    public ShopProfile cancelProfileChanges() {
        return profile();
    }

    public void setLowStockThreshold(int threshold) {
        if (threshold <= 0) {
            throw new IllegalArgumentException("Low-stock threshold must be a positive number.");
        }
        settings().setLowStockThreshold(threshold);
    }

    public void setExpiryWarningDays(int days) {
        if (days <= 0) {
            throw new IllegalArgumentException("Expiry warning period must be a positive number of days.");
        }
        settings().setExpiryWarningDays(days);
    }

    public void restoreNotificationDefaults() {
        settings().restoreNotificationDefaults();
    }

    private static void requireText(Map<String, String> errors, String field,
                                    String value, String message) {
        if (value.isBlank()) {
            errors.put(field, message);
        }
    }

    private static ShopProfile fromBackend(ShopSettingsProfile profile) {
        return new ShopProfile(
                profile.shopName(),
                profile.ownerName(),
                Objects.requireNonNullElse(profile.phoneNumber(), ""),
                profile.emailAddress(),
                Objects.requireNonNullElse(profile.shopCategory(), ""),
                profile.fullAddress(),
                Objects.requireNonNullElse(profile.city(), ""),
                Objects.requireNonNullElse(profile.state(), ""),
                Objects.requireNonNullElse(profile.pinCode(), ""));
    }

    private static ShopProfile emptyProfile() {
        return new ShopProfile("", "", "", "", "", "", "", "", "");
    }
}
