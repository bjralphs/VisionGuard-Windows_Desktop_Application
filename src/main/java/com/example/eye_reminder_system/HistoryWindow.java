package com.example.eye_reminder_system;

import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import java.io.IOException;
import java.net.URL;
import java.util.Objects;

/**
 * Singleton JavaFX window that displays the 7-day wellness history table.
 * Follows the same pattern as {@link StatusMenu} and {@link About}.
 */
public class HistoryWindow {

    private static final String FXML_PATH = "History.fxml";
    private static final String WINDOW_TITLE = "VisionGuard \u2014 Wellness History";
    private static final String ICON_PATH = "/icon-16.png";
    private static final double WINDOW_WIDTH = 520;
    // Height deliberately omitted — FXML preferred size governs (575 px as of Phase
    // 7).
    // Hardcoding this caused the same clipping bug as the original StatusMenu P0.

    private Stage stage;
    private HistoryController controller;
    private static HistoryWindow instance;

    private HistoryWindow() {
        init();
    }

    public static HistoryWindow getInstance() {
        if (instance == null) {
            instance = new HistoryWindow();
        }
        return instance;
    }

    private void init() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(FXML_PATH));
            Scene scene = new Scene(loader.load()); // use FXML preferred size
            controller = loader.getController();

            URL cssUrl = getClass().getResource("dark.css");
            if (cssUrl != null)
                scene.getStylesheets().add(cssUrl.toExternalForm());
            if (DarkModeDetector.isDarkMode())
                scene.getRoot().getStyleClass().add("dark-mode");

            stage = new Stage();
            stage.setTitle(WINDOW_TITLE);
            stage.setScene(scene);
            stage.setResizable(false);
            stage.setAlwaysOnTop(true);

            Image icon = new Image(Objects.requireNonNull(getClass().getResourceAsStream(ICON_PATH)));
            stage.getIcons().add(icon);

            // Refresh data each time the window is shown
            stage.showingProperty().addListener((_, _, showing) -> {
                if (showing)
                    controller.refresh();
            });

        } catch (IOException e) {
            System.err.println("Error initializing the History window: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void show() {
        if (stage == null)
            return;
        // Re-apply dark/light theme in case the OS theme changed since the
        // window was constructed (BUG-10).
        applyCurrentTheme(stage.getScene());
        if (!stage.isShowing()) {
            stage.show();
        }
        stage.toFront();
    }

    /**
     * Adds or removes the {@code dark-mode} CSS class on the scene root to match
     * the current OS theme. Safe to call repeatedly; idempotent.
     */
    private static void applyCurrentTheme(Scene scene) {
        if (scene == null)
            return;
        boolean dark = DarkModeDetector.isDarkMode();
        var classes = scene.getRoot().getStyleClass();
        if (dark) {
            if (!classes.contains("dark-mode"))
                classes.add("dark-mode");
        } else {
            classes.remove("dark-mode");
        }
    }
}
