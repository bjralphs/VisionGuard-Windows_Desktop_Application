package com.example.eye_reminder_system;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

public class StatusMenu {

    private static final Logger LOG = Logger.getLogger(StatusMenu.class.getName());

    private static final String FXML_PATH = "StatusMenu.fxml";
    private static final String WINDOW_TITLE = "VisionGuard - Protect Your Sight";
    private static final String ICON_PATH = "/icon-16.png";

    private Stage statusStage;
    private static StatusMenu instance; // Singleton instance

    public StatusMenu() {
        init();
    }

    public static StatusMenu getInstance() {
        if (instance == null) {
            instance = new StatusMenu();
        }
        return instance;
    }

    private void init() {
        try {
            // Load the FXML
            FXMLLoader loader = new FXMLLoader(getClass().getResource(FXML_PATH));
            Scene scene = new Scene(loader.load());
            StatusMenuController controller = loader.getController();

            // Glass: transparent scene fill so Mica/Acrylic DWM backdrop is visible
            scene.setFill(Color.TRANSPARENT);

            // Apply theme stylesheet
            URL cssUrl = getClass().getResource("dark.css");
            if (cssUrl != null)
                scene.getStylesheets().add(cssUrl.toExternalForm());
            if (DarkModeDetector.isDarkMode())
                scene.getRoot().getStyleClass().add("dark-mode");

            statusStage = new Stage();
            // Undecorated removes OS chrome; our custom header provides drag + close
            statusStage.initStyle(StageStyle.UNDECORATED);
            statusStage.setTitle(WINDOW_TITLE);
            statusStage.setScene(scene);
            statusStage.setResizable(false);

            // Set custom icon
            Image customIcon = new Image(Objects.requireNonNull(getClass().getResourceAsStream(ICON_PATH)));
            statusStage.getIcons().add(customIcon);

            statusStage.setAlwaysOnTop(true);
            statusStage.toFront();

            // Refresh status and apply Mica each time the window becomes visible
            statusStage.showingProperty().addListener((_, _, showing) -> {
                if (showing) {
                    controller.refreshStatus();
                    // Apply DWM Mica on the next FX pulse (HWND must be realized first)
                    Platform.runLater(() -> DwmBackdrop.apply(statusStage));
                }
            });

        } catch (IOException e) {
            LOG.log(Level.WARNING, "Error initializing the StatusMenu window", e);
        }
    }

    private void positionWindowBottomRight() {
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        // Place window at bottom-right, but never allow it to extend off-screen
        double x = Math.max(screen.getMinX(), screen.getMaxX() - statusStage.getWidth() - 20);
        double y = Math.max(screen.getMinY(), screen.getMaxY() - statusStage.getHeight() - 20);
        statusStage.setX(x);
        statusStage.setY(y);
    }

    public void show() {
        if (statusStage != null) {
            // Re-apply dark/light theme in case the OS theme changed since the
            // window was constructed (BUG-10). The DarkModeDetector cache has a
            // 5-minute TTL so repeated show() calls do not hammer the registry.
            applyCurrentTheme(statusStage.getScene());
            if (statusStage.isShowing()) {
                // Bring the existing window to front if it's already open
                statusStage.toFront();
            } else {
                // Show then position — stage dimensions are only reliable post-show
                statusStage.show();
                positionWindowBottomRight();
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
