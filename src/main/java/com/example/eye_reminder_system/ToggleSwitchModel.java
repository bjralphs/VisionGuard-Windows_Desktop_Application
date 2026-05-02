package com.example.eye_reminder_system;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/**
 * Pure-model backing for {@link ToggleSwitch}.
 *
 * <p>
 * Holds only {@link BooleanProperty} and {@link StringProperty} — no
 * JavaFX scene-graph classes — so it can be instantiated in headless
 * (non-toolkit) unit-test environments.
 */
public final class ToggleSwitchModel {

    private final BooleanProperty selected = new SimpleBooleanProperty(false);
    private final StringProperty text = new SimpleStringProperty("");

    public BooleanProperty selectedProperty() {
        return selected;
    }

    public boolean isSelected() {
        return selected.get();
    }

    public void setSelected(boolean v) {
        selected.set(v);
    }

    public StringProperty textProperty() {
        return text;
    }

    public String getText() {
        return text.get();
    }

    public void setText(String t) {
        text.set(t);
    }
}
