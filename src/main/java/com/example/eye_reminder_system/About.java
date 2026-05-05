package com.example.eye_reminder_system;

import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

public class About {

    private static final Logger LOG = Logger.getLogger(About.class.getName());

    private static final String FXML_PATH = "About.fxml";
    // BUG-04: title must be unique within the process so
    // DwmBackdrop.findHwndForStage()
    // can disambiguate it from the main status-menu window (which shares the old
    // title).
    private static final String WINDOW_TITLE = "VisionGuard — About";
    private static final String ICON_PATH = "/icon-16.png";
    private static final double WINDOW_WIDTH = 620;
    private static final double WINDOW_HEIGHT = 400;
    private static final double WINDOW_OFFSET_X = 700;
    private static final double WINDOW_OFFSET_Y = 500;

    private Stage statusStage;
    private static About instance; // Singleton instance

    public About() {
        init();
    }

    public static About getInstance() {
        if (instance == null) {
            instance = new About();
        }
        return instance;
    }

    private void init() {
        try {
            // Load the FXML
            FXMLLoader loader = new FXMLLoader(getClass().getResource(FXML_PATH));
            Scene scene = new Scene(loader.load(), WINDOW_WIDTH, WINDOW_HEIGHT);

            URL cssUrl = getClass().getResource("dark.css");
            if (cssUrl != null)
                scene.getStylesheets().add(cssUrl.toExternalForm());
            if (DarkModeDetector.isDarkMode())
                scene.getRoot().getStyleClass().add("dark-mode");
            statusStage = new Stage();
            statusStage.setTitle(WINDOW_TITLE);
            statusStage.setScene(scene);
            statusStage.setResizable(false);

            // Set custom icon
            Image customIcon = new Image(Objects.requireNonNull(getClass().getResourceAsStream(ICON_PATH)));
            statusStage.getIcons().add(customIcon);
            statusStage.setAlwaysOnTop(true); // Make sure the window is always on top
            statusStage.toFront(); // Bring the window to the front

            // Position window to bottom right
            positionWindowBottomRight();

        } catch (IOException e) {
            LOG.log(Level.WARNING, "Error initializing the About window", e);
        }
    }

    private void positionWindowBottomRight() {
        Rectangle2D screenBounds = Screen.getPrimary().getVisualBounds();
        statusStage.setX(screenBounds.getMaxX() - WINDOW_OFFSET_X);
        statusStage.setY(screenBounds.getMaxY() - WINDOW_OFFSET_Y);
    }

    public void show() {
        if (statusStage != null) {
            // Re-apply dark/light theme in case the OS theme changed since the
            // window was constructed (BUG-10).
            applyCurrentTheme(statusStage.getScene());
            if (statusStage.isShowing()) {
                // Bring the existing window to front if it's already open
                statusStage.toFront();
            } else {
                // Otherwise, show the window
                statusStage.show();
            }
        }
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