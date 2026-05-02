package com.example.eye_reminder_system;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/**
 * Animated pill-style toggle switch for use in FXML.
 *
 * <p>
 * Exposes {@link #selectedProperty()}, {@link #isSelected()}, and
 * {@link #setSelected(boolean)} — drop-in for the JavaFX {@code CheckBox}
 * property API used throughout {@code StatusMenuController}.
 *
 * <p>
 * CSS style classes applied:
 * <ul>
 * <li>{@code .toggle-switch} — the outer HBox</li>
 * <li>{@code .toggle-track} — the pill background; gains {@code :selected}
 * pseudo-class</li>
 * <li>{@code .toggle-thumb} — the sliding circle</li>
 * <li>{@code .toggle-label} — the text label</li>
 * </ul>
 */
public class ToggleSwitch extends HBox {

    private static final PseudoClass SELECTED_PC = PseudoClass.getPseudoClass("selected");

    /* Track / thumb dimensions (px) */
    private static final double TRACK_W = 44;
    private static final double TRACK_H = 24;
    private static final double THUMB_D = 18; // diameter
    private static final double MARGIN = 3; // gap between thumb edge and track edge

    private static final double OFF_TX = (MARGIN + THUMB_D / 2.0) - TRACK_W / 2.0; // −10
    private static final double ON_TX = (TRACK_W - MARGIN - THUMB_D / 2.0) - TRACK_W / 2.0; // +10

    private final ToggleSwitchModel model = new ToggleSwitchModel();

    private final StackPane track = new StackPane();
    private final Region thumb = new Region();
    private final Label lbl = new Label();

    public ToggleSwitch() {
        getStyleClass().add("toggle-switch");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(8);
        setCursor(Cursor.HAND);

        /* ── Track (pill) ── */
        track.setPrefSize(TRACK_W, TRACK_H);
        track.setMinSize(TRACK_W, TRACK_H);
        track.setMaxSize(TRACK_W, TRACK_H);
        track.setAlignment(Pos.CENTER);
        track.getStyleClass().add("toggle-track");

        /* ── Thumb (circle) ── */
        thumb.setPrefSize(THUMB_D, THUMB_D);
        thumb.setMinSize(THUMB_D, THUMB_D);
        thumb.setMaxSize(THUMB_D, THUMB_D);
        thumb.getStyleClass().add("toggle-thumb");
        thumb.setTranslateX(OFF_TX);

        track.getChildren().add(thumb);

        /* ── Label ── */
        lbl.getStyleClass().add("toggle-label");
        lbl.textProperty().bind(model.textProperty());

        getChildren().addAll(track, lbl);

        /* Toggle on click anywhere on the control */
        setOnMouseClicked(_ -> setSelected(!isSelected()));

        /* Animate thumb and update track :selected pseudo-class */
        model.selectedProperty().addListener((_, _, on) -> {
            Timeline tl = new Timeline(new KeyFrame(
                    Duration.millis(150),
                    new KeyValue(thumb.translateXProperty(), on ? ON_TX : OFF_TX)));
            tl.play();
            track.pseudoClassStateChanged(SELECTED_PC, on);
            // Knob: full accent (#4CC2FF) when ON, white when OFF
            thumb.setStyle(on
                    ? "-fx-background-color: #4CC2FF;"
                    : "-fx-background-color: white;");
        });
    }

    /* ── Property accessors — delegate to model (CheckBox-compatible API) ── */

    public BooleanProperty selectedProperty() {
        return model.selectedProperty();
    }

    public boolean isSelected() {
        return model.isSelected();
    }

    public void setSelected(boolean v) {
        model.setSelected(v);
    }

    public StringProperty textProperty() {
        return model.textProperty();
    }

    public String getText() {
        return model.getText();
    }

    public void setText(String t) {
        model.setText(t);
    }
}
