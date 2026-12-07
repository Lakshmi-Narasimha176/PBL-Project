package com.smartstock.desktop.settings;

import com.smartstock.desktop.settings.data.MockSettingsRepository;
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
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsServiceTest {
    private final SettingsService service = new SettingsService(new MockSettingsRepository());

    @Test
    void providesIllustrativeDefaultShopProfile() {
        ShopProfile profile = service.profile();

        assertEquals("Green Basket Market", profile.getShopName());
        assertEquals("Aarav Sharma", profile.getOwnerName());
        assertEquals("9876543210", profile.getPhoneNumber());
        assertEquals("hello@greenbasket.example", profile.getEmailAddress());
        assertEquals("Grocery & General Store", profile.getShopCategory());
        assertEquals("Pune", profile.getCity());
        assertEquals("Maharashtra", profile.getState());
        assertEquals("411001", profile.getPinCode());
    }

    @Test
    void reportsRequiredShopProfileFieldsIndividually() {
        ShopProfile profile = profile("", "", "9876543210", "valid@example.com",
                "Shop", "Address", "", "", "411001");

        Map<String, String> errors = service.validateProfile(profile);

        assertTrue(errors.containsKey("shopName"));
        assertTrue(errors.containsKey("ownerName"));
        assertTrue(errors.containsKey("city"));
        assertTrue(errors.containsKey("state"));
        assertFalse(errors.containsKey("phoneNumber"));
        assertFalse(errors.containsKey("emailAddress"));
        assertFalse(errors.containsKey("pinCode"));
    }

    @Test
    void rejectsInvalidIndianPhoneNumber() {
        assertTrue(service.validateProfile(profile("Shop", "Owner", "1234567890",
                "valid@example.com", "Shop", "Address", "Pune", "Maharashtra", "411001"))
                .containsKey("phoneNumber"));
    }

    @Test
    void acceptsValidIndianPhoneNumberWithCountryPrefix() {
        assertFalse(service.validateProfile(profile("Shop", "Owner", "+91 9876543210",
                "valid@example.com", "Shop", "Address", "Pune", "Maharashtra", "411001"))
                .containsKey("phoneNumber"));
    }

    @Test
    void rejectsInvalidEmailAddress() {
        assertTrue(service.validateProfile(profile("Shop", "Owner", "9876543210",
                "not-an-email", "Shop", "Address", "Pune", "Maharashtra", "411001"))
                .containsKey("emailAddress"));
    }

    @Test
    void rejectsInvalidIndianPinCode() {
        assertTrue(service.validateProfile(profile("Shop", "Owner", "9876543210",
                "valid@example.com", "Shop", "Address", "Pune", "Maharashtra", "012345"))
                .containsKey("pinCode"));
    }

    @Test
    void savesValidProfileToTheInMemoryRepository() {
        ShopProfile updated = profile("New Market", "Nisha Rao", "9876543210",
                "nisha@example.com", "Convenience Store", "5 Lake Road",
                "Nashik", "Maharashtra", "422001");

        assertTrue(service.saveProfile(updated).isEmpty());
        assertEquals("New Market", service.profile().getShopName());
        assertEquals("Nisha Rao", service.profile().getOwnerName());
        assertEquals("Nashik", service.profile().getCity());
    }

    @Test
    void doesNotSaveInvalidProfile() {
        ShopProfile original = service.profile();

        assertFalse(service.saveProfile(profile("", "Owner", "123",
                "invalid", "Shop", "Address", "Pune", "Maharashtra", "bad")).isEmpty());
        assertEquals(original.getShopName(), service.profile().getShopName());
    }

    @Test
    void cancelReturnsThePreviouslySavedInMemoryProfile() {
        String savedName = service.profile().getShopName();
        ShopProfile draft = service.profile();
        draft.shopNameProperty().set("Unsaved Name");

        ShopProfile cancelled = service.cancelProfileChanges();

        assertEquals(savedName, cancelled.getShopName());
    }

    @Test
    void rejectsAnEmptyProfileWithFieldLevelErrors() {
        Map<String, String> errors = service.validateProfile(
                profile("", "", "", "", "", "", "", "", ""));

        assertTrue(errors.containsKey("shopName"));
        assertTrue(errors.containsKey("ownerName"));
        assertTrue(errors.containsKey("phoneNumber"));
        assertTrue(errors.containsKey("emailAddress"));
        assertTrue(errors.containsKey("city"));
        assertTrue(errors.containsKey("state"));
        assertTrue(errors.containsKey("pinCode"));
    }

    @Test
    void defaultsToDarkTheme() {
        assertEquals(Theme.DARK, service.settings().getTheme());
    }

    @Test
    void updatesThemeSelection() {
        service.settings().setTheme(Theme.LIGHT);

        assertEquals(Theme.LIGHT, service.settings().getTheme());
    }

    @Test
    void defaultsToEmeraldAccentAndUpdatesAccentSelection() {
        assertEquals(AccentColour.EMERALD_GREEN, service.settings().getAccentColour());

        service.settings().setAccentColour(AccentColour.BLUE);

        assertEquals(AccentColour.BLUE, service.settings().getAccentColour());
    }

    @Test
    void defaultsToMediumFontAndUpdatesFontSize() {
        assertEquals(FontSize.MEDIUM, service.settings().getFontSize());

        service.settings().setFontSize(FontSize.LARGE);

        assertEquals(FontSize.LARGE, service.settings().getFontSize());
    }

    @Test
    void defaultsToIndianRupees() {
        assertEquals(Currency.INR, service.settings().getCurrency());
    }

    @Test
    void allowsSelectingEachSupportedCurrency() {
        for (Currency currency : Currency.values()) {
            service.settings().setCurrency(currency);
            assertEquals(currency, service.settings().getCurrency());
        }
    }

    @Test
    void defaultsToDayMonthYearDateFormatAndAllowsOtherFormats() {
        assertEquals(DateFormat.DD_MM_YYYY, service.settings().getDateFormat());

        for (DateFormat format : DateFormat.values()) {
            service.settings().setDateFormat(format);
            assertEquals(format, service.settings().getDateFormat());
        }
    }

    @Test
    void defaultsToTwentyFourHourTimeAndAllowsTwelveHourTime() {
        assertEquals(TimeFormat.TWENTY_FOUR_HOUR, service.settings().getTimeFormat());

        service.settings().setTimeFormat(TimeFormat.TWELVE_HOUR);

        assertEquals(TimeFormat.TWELVE_HOUR, service.settings().getTimeFormat());
    }

    @Test
    void defaultsToEnglishAndAllowsHindi() {
        assertEquals(PreferredLanguage.ENGLISH, service.settings().getPreferredLanguage());

        service.settings().setPreferredLanguage(PreferredLanguage.HINDI);

        assertEquals(PreferredLanguage.HINDI, service.settings().getPreferredLanguage());
    }

    @Test
    void providesIndependentIllustrativeNotificationDefaults() {
        ApplicationSettings settings = service.settings();

        assertTrue(settings.lowStockAlertsProperty().get());
        assertTrue(settings.outOfStockAlertsProperty().get());
        assertTrue(settings.expiryWarningsProperty().get());
        assertTrue(settings.purchaseRemindersProperty().get());
        assertFalse(settings.aiProcurementRecommendationsProperty().get());
    }

    @Test
    void notificationPreferencesCanBeEnabledAndDisabledIndividually() {
        ApplicationSettings settings = service.settings();

        settings.lowStockAlertsProperty().set(false);
        settings.outOfStockAlertsProperty().set(false);
        settings.expiryWarningsProperty().set(false);
        settings.purchaseRemindersProperty().set(false);
        settings.aiProcurementRecommendationsProperty().set(true);

        assertFalse(settings.lowStockAlertsProperty().get());
        assertFalse(settings.outOfStockAlertsProperty().get());
        assertFalse(settings.expiryWarningsProperty().get());
        assertFalse(settings.purchaseRemindersProperty().get());
        assertTrue(settings.aiProcurementRecommendationsProperty().get());
    }

    @Test
    void restoreNotificationsDefaultsResetsOnlyNotificationChoices() {
        ApplicationSettings settings = service.settings();
        settings.lowStockAlertsProperty().set(false);
        settings.aiProcurementRecommendationsProperty().set(true);
        settings.setCurrency(Currency.USD);

        service.restoreNotificationDefaults();

        assertTrue(settings.lowStockAlertsProperty().get());
        assertTrue(settings.outOfStockAlertsProperty().get());
        assertTrue(settings.expiryWarningsProperty().get());
        assertTrue(settings.purchaseRemindersProperty().get());
        assertFalse(settings.aiProcurementRecommendationsProperty().get());
        assertEquals(Currency.USD, settings.getCurrency());
    }

    @Test
    void defaultsToTenItemsForTheLowStockThreshold() {
        assertEquals(10, service.settings().getLowStockThreshold());
    }

    @Test
    void rejectsNonPositiveLowStockThresholdValues() {
        assertThrows(IllegalArgumentException.class, () -> service.setLowStockThreshold(0));
        assertThrows(IllegalArgumentException.class, () -> service.setLowStockThreshold(-1));
        assertEquals(10, service.settings().getLowStockThreshold());
    }

    @Test
    void acceptsPositiveLowStockThresholdValues() {
        service.setLowStockThreshold(25);

        assertEquals(25, service.settings().getLowStockThreshold());
    }

    @Test
    void defaultsToThirtyDaysForExpiryWarningsAndValidatesChanges() {
        assertEquals(30, service.settings().getExpiryWarningDays());

        service.setExpiryWarningDays(14);

        assertEquals(14, service.settings().getExpiryWarningDays());
        assertThrows(IllegalArgumentException.class, () -> service.setExpiryWarningDays(0));
    }

    @Test
    void defaultsToPiecesAndSupportsEveryStockDisplayUnit() {
        assertEquals(StockDisplayUnit.PIECES, service.settings().getStockDisplayUnit());

        for (StockDisplayUnit unit : StockDisplayUnit.values()) {
            service.settings().setStockDisplayUnit(unit);
            assertEquals(unit, service.settings().getStockDisplayUnit());
        }
    }

    @Test
    void defaultsToShowingAllAlertsAndSupportsEachAlertDisplayMode() {
        assertEquals(InventoryAlertDisplay.ALL, service.settings().getInventoryAlertDisplay());

        for (InventoryAlertDisplay display : InventoryAlertDisplay.values()) {
            service.settings().setInventoryAlertDisplay(display);
            assertEquals(display, service.settings().getInventoryAlertDisplay());
        }
    }

    private static ShopProfile profile(String name, String owner, String phone, String email,
                                       String category, String address, String city,
                                       String state, String pin) {
        return new ShopProfile(name, owner, phone, email, category, address, city, state, pin);
    }
}
