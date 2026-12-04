package com.smartstock.desktop.settings.model;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.StringProperty;

import java.util.Objects;

public final class ApplicationSettings {
    public enum Theme {
        DARK("Dark Theme"),
        LIGHT("Light Theme");

        private final String label;

        Theme(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum AccentColour {
        EMERALD_GREEN("Emerald Green"),
        BLUE("Blue"),
        PURPLE("Purple"),
        TEAL("Teal");

        private final String label;

        AccentColour(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum FontSize {
        SMALL("Small"),
        MEDIUM("Medium"),
        LARGE("Large");

        private final String label;

        FontSize(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum Currency {
        INR("INR (Indian Rupee)"),
        USD("USD (US Dollar)"),
        EUR("EUR (Euro)"),
        GBP("GBP (British Pound)");

        private final String label;

        Currency(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum DateFormat {
        DD_MM_YYYY("DD/MM/YYYY"),
        MM_DD_YYYY("MM/DD/YYYY"),
        YYYY_MM_DD("YYYY-MM-DD");

        private final String label;

        DateFormat(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum TimeFormat {
        TWELVE_HOUR("12-hour"),
        TWENTY_FOUR_HOUR("24-hour");

        private final String label;

        TimeFormat(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum PreferredLanguage {
        ENGLISH("English"),
        HINDI("Hindi");

        private final String label;

        PreferredLanguage(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum StockDisplayUnit {
        PIECES("Pieces"),
        KILOGRAMS("Kilograms"),
        LITRES("Litres"),
        BOXES("Boxes"),
        PACKETS("Packets");

        private final String label;

        StockDisplayUnit(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum InventoryAlertDisplay {
        ALL("Show all alerts"),
        CRITICAL_ONLY("Show critical alerts only"),
        HIDDEN("Hide alerts");

        private final String label;

        InventoryAlertDisplay(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final ObjectProperty<Theme> theme =
            new SimpleObjectProperty<>(this, "theme", Theme.DARK);
    private final ObjectProperty<AccentColour> accentColour =
            new SimpleObjectProperty<>(this, "accentColour", AccentColour.EMERALD_GREEN);
    private final ObjectProperty<FontSize> fontSize =
            new SimpleObjectProperty<>(this, "fontSize", FontSize.MEDIUM);
    private final ObjectProperty<Currency> currency =
            new SimpleObjectProperty<>(this, "currency", Currency.INR);
    private final ObjectProperty<DateFormat> dateFormat =
            new SimpleObjectProperty<>(this, "dateFormat", DateFormat.DD_MM_YYYY);
    private final ObjectProperty<TimeFormat> timeFormat =
            new SimpleObjectProperty<>(this, "timeFormat", TimeFormat.TWENTY_FOUR_HOUR);
    private final ObjectProperty<PreferredLanguage> preferredLanguage =
            new SimpleObjectProperty<>(this, "preferredLanguage", PreferredLanguage.ENGLISH);
    private final StringProperty regionalState =
            new SimpleStringProperty(this, "regionalState", "Maharashtra");
    private final StringProperty regionalPreference =
            new SimpleStringProperty(this, "regionalPreference", "West India");
    private final BooleanProperty lowStockAlerts =
            new SimpleBooleanProperty(this, "lowStockAlerts", true);
    private final BooleanProperty outOfStockAlerts =
            new SimpleBooleanProperty(this, "outOfStockAlerts", true);
    private final BooleanProperty expiryWarnings =
            new SimpleBooleanProperty(this, "expiryWarnings", true);
    private final BooleanProperty purchaseReminders =
            new SimpleBooleanProperty(this, "purchaseReminders", true);
    private final BooleanProperty aiProcurementRecommendations =
            new SimpleBooleanProperty(this, "aiProcurementRecommendations", false);
    private final IntegerProperty lowStockThreshold =
            new SimpleIntegerProperty(this, "lowStockThreshold", 10);
    private final IntegerProperty expiryWarningDays =
            new SimpleIntegerProperty(this, "expiryWarningDays", 30);
    private final ObjectProperty<StockDisplayUnit> stockDisplayUnit =
            new SimpleObjectProperty<>(this, "stockDisplayUnit", StockDisplayUnit.PIECES);
    private final ObjectProperty<InventoryAlertDisplay> inventoryAlertDisplay =
            new SimpleObjectProperty<>(this, "inventoryAlertDisplay", InventoryAlertDisplay.ALL);

    public ObjectProperty<Theme> themeProperty() {
        return theme;
    }

    public Theme getTheme() {
        return theme.get();
    }

    public void setTheme(Theme value) {
        theme.set(Objects.requireNonNull(value));
    }

    public ObjectProperty<AccentColour> accentColourProperty() {
        return accentColour;
    }

    public AccentColour getAccentColour() {
        return accentColour.get();
    }

    public void setAccentColour(AccentColour value) {
        accentColour.set(Objects.requireNonNull(value));
    }

    public ObjectProperty<FontSize> fontSizeProperty() {
        return fontSize;
    }

    public FontSize getFontSize() {
        return fontSize.get();
    }

    public void setFontSize(FontSize value) {
        fontSize.set(Objects.requireNonNull(value));
    }

    public ObjectProperty<Currency> currencyProperty() {
        return currency;
    }

    public Currency getCurrency() {
        return currency.get();
    }

    public void setCurrency(Currency value) {
        currency.set(Objects.requireNonNull(value));
    }

    public ObjectProperty<DateFormat> dateFormatProperty() {
        return dateFormat;
    }

    public DateFormat getDateFormat() {
        return dateFormat.get();
    }

    public void setDateFormat(DateFormat value) {
        dateFormat.set(Objects.requireNonNull(value));
    }

    public ObjectProperty<TimeFormat> timeFormatProperty() {
        return timeFormat;
    }

    public TimeFormat getTimeFormat() {
        return timeFormat.get();
    }

    public void setTimeFormat(TimeFormat value) {
        timeFormat.set(Objects.requireNonNull(value));
    }

    public ObjectProperty<PreferredLanguage> preferredLanguageProperty() {
        return preferredLanguage;
    }

    public PreferredLanguage getPreferredLanguage() {
        return preferredLanguage.get();
    }

    public void setPreferredLanguage(PreferredLanguage value) {
        preferredLanguage.set(Objects.requireNonNull(value));
    }

    public StringProperty regionalStateProperty() {
        return regionalState;
    }

    public String getRegionalState() {
        return regionalState.get();
    }

    public void setRegionalState(String value) {
        regionalState.set(Objects.requireNonNull(value));
    }

    public StringProperty regionalPreferenceProperty() {
        return regionalPreference;
    }

    public String getRegionalPreference() {
        return regionalPreference.get();
    }

    public void setRegionalPreference(String value) {
        regionalPreference.set(Objects.requireNonNull(value));
    }

    public BooleanProperty lowStockAlertsProperty() {
        return lowStockAlerts;
    }

    public BooleanProperty outOfStockAlertsProperty() {
        return outOfStockAlerts;
    }

    public BooleanProperty expiryWarningsProperty() {
        return expiryWarnings;
    }

    public BooleanProperty purchaseRemindersProperty() {
        return purchaseReminders;
    }

    public BooleanProperty aiProcurementRecommendationsProperty() {
        return aiProcurementRecommendations;
    }

    public IntegerProperty lowStockThresholdProperty() {
        return lowStockThreshold;
    }

    public int getLowStockThreshold() {
        return lowStockThreshold.get();
    }

    public void setLowStockThreshold(int value) {
        lowStockThreshold.set(value);
    }

    public IntegerProperty expiryWarningDaysProperty() {
        return expiryWarningDays;
    }

    public int getExpiryWarningDays() {
        return expiryWarningDays.get();
    }

    public void setExpiryWarningDays(int value) {
        expiryWarningDays.set(value);
    }

    public ObjectProperty<StockDisplayUnit> stockDisplayUnitProperty() {
        return stockDisplayUnit;
    }

    public StockDisplayUnit getStockDisplayUnit() {
        return stockDisplayUnit.get();
    }

    public void setStockDisplayUnit(StockDisplayUnit value) {
        stockDisplayUnit.set(Objects.requireNonNull(value));
    }

    public ObjectProperty<InventoryAlertDisplay> inventoryAlertDisplayProperty() {
        return inventoryAlertDisplay;
    }

    public InventoryAlertDisplay getInventoryAlertDisplay() {
        return inventoryAlertDisplay.get();
    }

    public void setInventoryAlertDisplay(InventoryAlertDisplay value) {
        inventoryAlertDisplay.set(Objects.requireNonNull(value));
    }

    public void restoreNotificationDefaults() {
        lowStockAlerts.set(true);
        outOfStockAlerts.set(true);
        expiryWarnings.set(true);
        purchaseReminders.set(true);
        aiProcurementRecommendations.set(false);
    }
}
