package com.example.eye_reminder_system;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ToggleSwitchModel}.
 *
 * <p>
 * {@code ToggleSwitchModel} uses only
 * {@link javafx.beans.property.BooleanProperty}
 * and {@link javafx.beans.property.StringProperty} — no scene-graph classes —
 * so it
 * is safe to instantiate in a headless JUnit environment without a JavaFX
 * toolkit.
 */
@Tag("ui")
@Tag("unit")
class ToggleSwitchModelTest {

    private ToggleSwitchModel model;

    @BeforeEach
    void setUp() {
        model = new ToggleSwitchModel();
    }

    // ── Initial state ─────────────────────────────────────────────────────────

    @Test
    void initialSelected_isFalse() {
        assertFalse(model.isSelected(),
                "Default selected state must be false");
    }

    @Test
    void initialText_isEmpty() {
        assertEquals("", model.getText(),
                "Default text must be an empty string");
    }

    @Test
    void selectedProperty_initialValue_matchesIsSelected() {
        assertEquals(model.isSelected(), model.selectedProperty().get(),
                "selectedProperty() must expose the same value as isSelected()");
    }

    @Test
    void textProperty_initialValue_matchesGetText() {
        assertEquals(model.getText(), model.textProperty().get(),
                "textProperty() must expose the same value as getText()");
    }

    // ── setSelected ───────────────────────────────────────────────────────────

    @Test
    void setSelected_true_isReflectedByIsSelected() {
        model.setSelected(true);
        assertTrue(model.isSelected());
    }

    @Test
    void setSelected_false_afterTrue_returnsToFalse() {
        model.setSelected(true);
        model.setSelected(false);
        assertFalse(model.isSelected());
    }

    @Test
    void setSelected_updatesProperty() {
        model.setSelected(true);
        assertTrue(model.selectedProperty().get(),
                "selectedProperty() must reflect the value set by setSelected()");
    }

    @Test
    void setSelected_idempotent_trueTwice() {
        model.setSelected(true);
        model.setSelected(true);
        assertTrue(model.isSelected(),
                "Setting selected=true twice must not toggle back to false");
    }

    // ── setText ───────────────────────────────────────────────────────────────

    @Test
    void setText_nonEmpty_isReflectedByGetText() {
        model.setText("Enable Dark Mode");
        assertEquals("Enable Dark Mode", model.getText());
    }

    @Test
    void setText_updatesProperty() {
        model.setText("Hello");
        assertEquals("Hello", model.textProperty().get(),
                "textProperty() must reflect the value set by setText()");
    }

    @Test
    void setText_canBeSetToEmptyString() {
        model.setText("something");
        model.setText("");
        assertEquals("", model.getText(),
                "setText('') must clear the text back to empty");
    }

    @Test
    void setText_nullSafe() {
        // JavaFX StringProperty accepts null and returns it via get()
        model.setText(null);
        assertNull(model.getText(),
                "setText(null) should be forwarded to the underlying StringProperty");
    }

    // ── Property listener wiring ──────────────────────────────────────────────

    @Test
    void selectedProperty_listenerFiredOnChange() {
        boolean[] fired = { false };
        model.selectedProperty().addListener((obs, oldV, newV) -> fired[0] = true);
        model.setSelected(true);
        assertTrue(fired[0],
                "Listener registered on selectedProperty() must be invoked when value changes");
    }

    @Test
    void textProperty_listenerFiredOnChange() {
        String[] captured = { "" };
        model.textProperty().addListener((obs, oldV, newV) -> captured[0] = newV);
        model.setText("Reminder On");
        assertEquals("Reminder On", captured[0],
                "Listener registered on textProperty() must receive the new value");
    }

    // ── Independence of instances ─────────────────────────────────────────────

    @Test
    void twoInstances_areIndependent() {
        ToggleSwitchModel other = new ToggleSwitchModel();
        model.setSelected(true);
        assertFalse(other.isSelected(),
                "Two ToggleSwitchModel instances must not share state");
    }
}
