package com.smartstock.desktop.ui.component;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

public final class NavigationButton extends Button {
    private final String title;

    public NavigationButton(String title, String number, boolean selected) {
        this.title = title;
        getStyleClass().add("navigation-button");
        setMaxWidth(Double.MAX_VALUE);
        setGraphic(createGraphic(title, number));
        setSelected(selected);
    }

    public String getTitle() {
        return title;
    }

    public void setSelected(boolean selected) {
        getStyleClass().remove("navigation-button-selected");
        if (selected) {
            getStyleClass().add("navigation-button-selected");
        }
    }

    private HBox createGraphic(String label, String number) {
        HBox graphic = new HBox(12);
        graphic.setAlignment(Pos.CENTER_LEFT);
        Label index = new Label(number);
        index.getStyleClass().add("navigation-index");
        Label text = new Label(label);
        text.getStyleClass().add("navigation-label");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        graphic.getChildren().addAll(index, text, spacer);
        return graphic;
    }
}
