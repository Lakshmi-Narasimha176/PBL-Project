package com.smartstock.desktop.ui;

import javafx.scene.Parent;

public interface DesktopScreen extends AutoCloseable {
    Parent root();

    void start();

    @Override
    void close();
}
