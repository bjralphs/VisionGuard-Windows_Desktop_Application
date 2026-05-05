package com.example.eye_reminder_system;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import java.awt.*;
import java.net.URI;
import java.util.logging.Level;
import java.util.logging.Logger;

public class AboutController {

    private static final Logger LOG = Logger.getLogger(AboutController.class.getName());

    @FXML
    private Hyperlink githubLink;

    @FXML
    private Text versionText;

    @FXML
    private void initialize() {
        versionText.setText("v" + AppPrefs.VERSION);
    }

    @FXML
    private void openLink() {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(githubLink.getEllipsisString()));
            }
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Error opening the GitHub link in browser", e);
        }
    }

    @FXML
    private void handleCloseButtonAction(ActionEvent event) {
        Node source = (Node) event.getSource();
        Stage stage = (Stage) source.getScene().getWindow();
        stage.close();
    }
}
