package com.smartstock.desktop.settings.data;

import com.smartstock.desktop.settings.model.ApplicationSettings;
import com.smartstock.desktop.settings.model.ShopProfile;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

import java.util.Objects;

public final class MockSettingsRepository {
    private final ObjectProperty<ShopProfile> profile;
    private final ApplicationSettings settings;

    public MockSettingsRepository() {
        this(defaultShopProfile(), new ApplicationSettings());
    }

    public MockSettingsRepository(ShopProfile profile, ApplicationSettings settings) {
        this.profile = new SimpleObjectProperty<>(this, "profile",
                Objects.requireNonNull(profile).copy());
        this.settings = Objects.requireNonNull(settings);
    }

    public ShopProfile profile() {
        return profile.get().copy();
    }

    public ObjectProperty<ShopProfile> profileProperty() {
        return profile;
    }

    public ApplicationSettings settings() {
        return settings;
    }

    public void saveProfile(ShopProfile updatedProfile) {
        profile.set(Objects.requireNonNull(updatedProfile).copy());
    }

    public static ShopProfile defaultShopProfile() {
        return new ShopProfile(
                "Green Basket Market",
                "Aarav Sharma",
                "9876543210",
                "hello@greenbasket.example",
                "Grocery & General Store",
                "24 Market Road",
                "Pune",
                "Maharashtra",
                "411001");
    }
}
