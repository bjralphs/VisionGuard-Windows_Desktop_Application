package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.net.URL;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TODO-69–77: v8.0 Glass UI verification.
 *
 * <p>
 * Coverage:
 * <ul>
 * <li>{@link DwmBackdrop#isAvailable()} — returns {@code true} on Windows,
 * never throws</li>
 * <li>{@link DwmBackdrop#isAvailable()} — consistent across repeated calls</li>
 * <li>{@link ToggleSwitchModel} headless model — initial state,
 * {@code setSelected},
 * {@code selectedProperty} listener, {@code setText}/{@code getText}</li>
 * <li>{@link ToggleSwitchModel} toggle round-trip (true → false → true)</li>
 * <li>{@link ToggleSwitchModel} property is not {@code null}</li>
 * <li>{@link ToggleSwitchModel} multiple instances are independent</li>
 * <li>{@link AppPrefs#KEY_ACTIVE_SECTION} constant value</li>
 * <li>{@link AppPrefs#KEY_ACTIVE_SECTION} pref round-trip (write / read /
 * remove)</li>
 * <li>{@link AppPrefs#KEY_ACTIVE_SECTION} default value when absent</li>
 * <li>Valid section names accepted without exception</li>
 * <li>{@code noise.png} resource exists on the classpath</li>
 * </ul>
 */
@Tag("ui")
@Tag("unit")
class DwmBackdropToggleSwitchTest {

    // ── teardown ──────────────────────────────────────────────────────────────

    @AfterEach
    void cleanup() {
        AppPrefs.root().remove(AppPrefs.KEY_ACTIVE_SECTION);
    }

    // ── DwmBackdrop ───────────────────────────────────────────────────────────

    @Test
    void dwmBackdrop_isAvailable_trueOnWindows() {
        boolean result = DwmBackdrop.isAvailable();
        boolean onWindows = System.getProperty("os.name", "").toLowerCase().contains("windows");
        assertEquals(onWindows, result,
                "isAvailable() should return true iff running on Windows");
    }

    @Test
    void dwmBackdrop_isAvailable_neverThrows() {
        assertDoesNotThrow(DwmBackdrop::isAvailable,
                "isAvailable() must never throw regardless of OS");
    }

    @Test
    void dwmBackdrop_isAvailable_consistent() {
        boolean first = DwmBackdrop.isAvailable();
        boolean second = DwmBackdrop.isAvailable();
        assertEquals(first, second, "isAvailable() must return the same value on repeated calls");
    }

    // ── ToggleSwitchModel (headless — no JavaFX toolkit required) ────────────

    @Test
    void toggleSwitch_initialState_isFalse() {
        ToggleSwitchModel ts = new ToggleSwitchModel();
        assertFalse(ts.isSelected(), "ToggleSwitchModel must start in the off (false) state");
    }

    @Test
    void toggleSwitch_setSelected_true() {
        ToggleSwitchModel ts = new ToggleSwitchModel();
        ts.setSelected(true);
        assertTrue(ts.isSelected(), "setSelected(true) must make isSelected() return true");
    }

    @Test
    void toggleSwitch_setSelected_false_afterTrue() {
        ToggleSwitchModel ts = new ToggleSwitchModel();
        ts.setSelected(true);
        ts.setSelected(false);
        assertFalse(ts.isSelected(), "setSelected(false) must reset isSelected() to false");
    }

    @Test
    void toggleSwitch_roundTrip_trueFalseTrue() {
        ToggleSwitchModel ts = new ToggleSwitchModel();
        ts.setSelected(true);
        ts.setSelected(false);
        ts.setSelected(true);
        assertTrue(ts.isSelected(), "ToggleSwitchModel should reflect last setSelected value");
    }

    @Test
    void toggleSwitch_selectedProperty_notNull() {
        ToggleSwitchModel ts = new ToggleSwitchModel();
        assertNotNull(ts.selectedProperty(), "selectedProperty() must not return null");
    }

    @Test
    void toggleSwitch_selectedProperty_listenerFires() {
        ToggleSwitchModel ts = new ToggleSwitchModel();
        boolean[] fired = { false };
        ts.selectedProperty().addListener((_, _, newVal) -> fired[0] = newVal);
        ts.setSelected(true);
        assertTrue(fired[0], "selectedProperty listener must fire with true when setSelected(true)");
    }

    @Test
    void toggleSwitch_selectedProperty_listenerFiresFalse() {
        ToggleSwitchModel ts = new ToggleSwitchModel();
        ts.setSelected(true);
        boolean[] fired = { true };
        ts.selectedProperty().addListener((_, _, newVal) -> fired[0] = newVal);
        ts.setSelected(false);
        assertFalse(fired[0], "selectedProperty listener must fire with false when setSelected(false)");
    }

    @Test
    void toggleSwitch_setText_getText_roundTrip() {
        ToggleSwitchModel ts = new ToggleSwitchModel();
        ts.setText("Enable reminders");
        assertEquals("Enable reminders", ts.getText(),
                "getText() must return the value passed to setText()");
    }

    @Test
    void toggleSwitch_initialText_isEmpty() {
        ToggleSwitchModel ts = new ToggleSwitchModel();
        assertEquals("", ts.getText(), "Initial text must be empty string");
    }

    @Test
    void toggleSwitch_multipleInstances_areIndependent() {
        ToggleSwitchModel a = new ToggleSwitchModel();
        ToggleSwitchModel b = new ToggleSwitchModel();
        a.setSelected(true);
        assertFalse(b.isSelected(), "Selecting one ToggleSwitchModel must not affect another");
    }

    // ── AppPrefs.KEY_ACTIVE_SECTION ───────────────────────────────────────────

    @Test
    void activeSection_keyConstantValue() {
        assertEquals("activeSection", AppPrefs.KEY_ACTIVE_SECTION,
                "KEY_ACTIVE_SECTION constant must equal \"activeSection\"");
    }

    @Test
    void activeSection_roundTrip_eyeBreak() {
        AppPrefs.root().put(AppPrefs.KEY_ACTIVE_SECTION, "eyeBreak");
        assertEquals("eyeBreak",
                AppPrefs.root().get(AppPrefs.KEY_ACTIVE_SECTION, "eyeBreak"),
                "Stored section name must be readable back from prefs");
    }

    @Test
    void activeSection_roundTrip_appSettings() {
        AppPrefs.root().put(AppPrefs.KEY_ACTIVE_SECTION, "appSettings");
        assertEquals("appSettings",
                AppPrefs.root().get(AppPrefs.KEY_ACTIVE_SECTION, "eyeBreak"));
    }

    @Test
    void activeSection_default_whenAbsent() {
        AppPrefs.root().remove(AppPrefs.KEY_ACTIVE_SECTION);
        String val = AppPrefs.root().get(AppPrefs.KEY_ACTIVE_SECTION, "eyeBreak");
        assertEquals("eyeBreak", val,
                "Default section must be \"eyeBreak\" when no pref is stored");
    }

    @Test
    void activeSection_allValidNames_storedWithoutException() {
        String[] sections = { "eyeBreak", "standUp", "bedtime", "screenDimmer", "focusMode", "appSettings" };
        for (String s : sections) {
            assertDoesNotThrow(() -> AppPrefs.root().put(AppPrefs.KEY_ACTIVE_SECTION, s),
                    "Storing section name '" + s + "' must not throw");
            assertEquals(s, AppPrefs.root().get(AppPrefs.KEY_ACTIVE_SECTION, "eyeBreak"));
        }
    }

    // ── noise.png resource ────────────────────────────────────────────────────

    @Test
    void noisePng_existsOnClasspath() {
        URL url = getClass().getResource(
                "/com/example/eye_reminder_system/noise.png");
        assertNotNull(url, "noise.png must be present as a classpath resource");
    }
}
