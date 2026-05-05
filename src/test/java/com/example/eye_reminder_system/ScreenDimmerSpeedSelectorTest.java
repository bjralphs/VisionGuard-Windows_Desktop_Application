package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TODO-59: Transition speed selector.
 *
 * <p>
 * Covers the configurable fade step-count feature introduced in v7.0:
 * <ul>
 * <li>{@link ScreenDimmer#getTransitionSteps()} /
 * {@link ScreenDimmer#setTransitionSteps(int)}
 * — get/set, default value, negative-input clamping.</li>
 * <li>{@link AppPrefs#KEY_DIMMER_TRANSITION_STEPS} constant value and prefs
 * round-trip.</li>
 * <li>{@code StatusMenuController.labelToSteps()} and {@code stepsToLabel()} —
 * mapping
 * accuracy for all four speed options, tested via reflection.</li>
 * </ul>
 */
@Tag("dimmer")
@Tag("unit")
class ScreenDimmerSpeedSelectorTest {

    // ── ScreenDimmer step-count accessor tests ────────────────────────────────

    @Test
    void dimmerDefaultStepsIs30() {
        ScreenDimmer d = new ScreenDimmer();
        assertEquals(30, d.getTransitionSteps(),
                "Default transition steps must be 30 (Natural)");
    }

    @Test
    void setStepsStoresValue() {
        ScreenDimmer d = new ScreenDimmer();
        d.setTransitionSteps(5);
        assertEquals(5, d.getTransitionSteps());
    }

    @Test
    void setStepsSixtyIsSlowMode() {
        ScreenDimmer d = new ScreenDimmer();
        d.setTransitionSteps(60);
        assertEquals(60, d.getTransitionSteps());
    }

    @Test
    void setStepsZeroMeansInstant() {
        ScreenDimmer d = new ScreenDimmer();
        d.setTransitionSteps(0);
        assertEquals(0, d.getTransitionSteps());
    }

    @Test
    void setStepsNegativeClampsToZero() {
        ScreenDimmer d = new ScreenDimmer();
        d.setTransitionSteps(-10);
        assertEquals(0, d.getTransitionSteps(),
                "Negative step count must clamp to 0 (instant)");
    }

    @Test
    void setStepsLargeValueIsPreserved() {
        ScreenDimmer d = new ScreenDimmer();
        d.setTransitionSteps(120);
        assertEquals(120, d.getTransitionSteps());
    }

    // ── AppPrefs key constant ─────────────────────────────────────────────────

    @Test
    void appPrefsTransitionStepsKeyValue() {
        assertEquals("dimmerTransitionSteps", AppPrefs.KEY_DIMMER_TRANSITION_STEPS,
                "Pref key must match expected registry/backing-store name");
    }

    // ── Pref round-trip ───────────────────────────────────────────────────────

    private static final String TEST_PROFILE = "__dimmerSpeedTestProfile__";

    @AfterEach
    void cleanupTestProfile() {
        try {
            AppPrefs.deleteProfile(TEST_PROFILE);
        } catch (Exception ignored) {
        }
    }

    @Test
    void prefRoundTripDefaultIs30() {
        Preferences prof = AppPrefs.profile(TEST_PROFILE);
        int loaded = prof.getInt(AppPrefs.KEY_DIMMER_TRANSITION_STEPS, 30);
        assertEquals(30, loaded, "When no value is persisted the default should be 30");
    }

    @Test
    void prefRoundTripWriteAndRead() {
        Preferences prof = AppPrefs.profile(TEST_PROFILE);
        prof.putInt(AppPrefs.KEY_DIMMER_TRANSITION_STEPS, 5);
        int loaded = prof.getInt(AppPrefs.KEY_DIMMER_TRANSITION_STEPS, 30);
        assertEquals(5, loaded, "Persisted step count must survive a pref read");
    }

    // ── labelToSteps / stepsToLabel — private static helpers via reflection ───

    private static int labelToSteps(String label) throws Exception {
        Method m = StatusMenuController.class.getDeclaredMethod("labelToSteps", String.class);
        m.setAccessible(true);
        return (int) m.invoke(null, label);
    }

    private static String stepsToLabel(int steps) throws Exception {
        Method m = StatusMenuController.class.getDeclaredMethod("stepsToLabel", int.class);
        m.setAccessible(true);
        return (String) m.invoke(null, steps);
    }

    @Test
    void labelToStepsAllFourOptions() throws Exception {
        assertEquals(0, labelToSteps("Instant"), "Instant  → 0 steps");
        assertEquals(5, labelToSteps("Fast (5 s)"), "Fast     → 5 steps");
        assertEquals(30, labelToSteps("Natural (30 s)"), "Natural  → 30 steps");
        assertEquals(60, labelToSteps("Slow (60 s)"), "Slow     → 60 steps");
    }

    @Test
    void labelToStepsNullOrUnknownDefaultsTo30() throws Exception {
        assertEquals(30, labelToSteps(null), "null label → 30 (Natural default)");
        assertEquals(30, labelToSteps("unknown"), "unrecognised label → 30 (Natural default)");
    }

    @Test
    void stepsToLabelAllFourOptions() throws Exception {
        assertEquals("Instant", stepsToLabel(0), "0  → Instant");
        assertEquals("Fast (5 s)", stepsToLabel(5), "5  → Fast");
        assertEquals("Natural (30 s)", stepsToLabel(30), "30 → Natural");
        assertEquals("Slow (60 s)", stepsToLabel(60), "60 → Slow");
    }

    @Test
    void stepsToLabelRoundTrip() throws Exception {
        for (int steps : new int[] { 0, 5, 30, 60 }) {
            String label = stepsToLabel(steps);
            int back = labelToSteps(label);
            assertEquals(steps, back,
                    "Round-trip failed for steps=" + steps + " (label='" + label + "')");
        }
    }
}
