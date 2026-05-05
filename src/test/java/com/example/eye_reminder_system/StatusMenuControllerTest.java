package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@Tag("ui")
@Tag("unit")
class StatusMenuControllerTest {

    // ── formatTime ────────────────────────────────────────────────────────────

    @Test
    void formatTime_zero() {
        assertEquals("0 seconds", StatusMenuController.formatTime(0));
    }

    @Test
    void formatTime_30seconds() {
        assertEquals("30 seconds", StatusMenuController.formatTime(30_000));
    }

    @Test
    void formatTime_oneMinute() {
        assertEquals("1 minute 0 seconds", StatusMenuController.formatTime(60_000));
    }

    @Test
    void formatTime_20minutes_defaultInterval() {
        assertEquals("20 minutes 0 seconds", StatusMenuController.formatTime(20L * 60 * 1000));
    }

    @Test
    void formatTime_oneHour() {
        assertEquals("1 hour 0 minutes 0 seconds", StatusMenuController.formatTime(3_600_000));
    }

    @Test
    void formatTime_complexDuration_1h2m3s() {
        // 1 h 2 min 3 s = 3723 s = 3_723_000 ms
        assertEquals("1 hour 2 minutes 3 seconds", StatusMenuController.formatTime(3_723_000));
    }

    @Test
    void formatTime_45minAnd30sec() {
        // 45 min 30 s = 2730 s = 2_730_000 ms
        assertEquals("45 minutes 30 seconds", StatusMenuController.formatTime(2_730_000));
    }

    @Test
    void formatTime_negativeNearZero_doesNotThrow() {
        // -999 ms truncates to 0 total seconds — must not throw
        assertDoesNotThrow(() -> StatusMenuController.formatTime(-999));
    }

    @Test
    void formatTime_largeValue_doesNotThrow() {
        // Extremely large value must not overflow or throw
        assertDoesNotThrow(() -> StatusMenuController.formatTime(Long.MAX_VALUE));
    }

    // ── loadSavedInterval ─────────────────────────────────────────────────────

    @Test
    void loadSavedInterval_returnsValidRange() {
        // Reads from active profile; clamped to [5, 120] by implementation.
        int interval = StatusMenuController.loadSavedInterval();
        assertTrue(interval >= 5 && interval <= 120,
                "loadSavedInterval() must return a value in [5, 120], got: " + interval);
    }

    // ── isChecked / loadState ─────────────────────────────────────────────────

    @Test
    void isChecked_defaultFalse() {
        // loadState() reads KEY_SILENT from the active profile; default is false
        StatusMenuController.loadState();
        assertFalse(StatusMenuController.isChecked(),
                "isChecked() must default to false when KEY_SILENT is absent");
    }

    @Test
    void isChecked_trueAfterPrefsWrite() {
        String profile = AppPrefs.activeProfileName();
        AppPrefs.profile(profile).putBoolean(AppPrefs.KEY_SILENT, true);
        try {
            StatusMenuController.loadState();
            assertTrue(StatusMenuController.isChecked(),
                    "isChecked() must return true after KEY_SILENT is set to true");
        } finally {
            AppPrefs.profile(profile).remove(AppPrefs.KEY_SILENT);
        }
    }

    @Test
    void isChecked_falseAfterPrefsReset() {
        String profile = AppPrefs.activeProfileName();
        AppPrefs.profile(profile).putBoolean(AppPrefs.KEY_SILENT, false);
        try {
            StatusMenuController.loadState();
            assertFalse(StatusMenuController.isChecked(),
                    "isChecked() must return false after KEY_SILENT is explicitly set to false");
        } finally {
            AppPrefs.profile(profile).remove(AppPrefs.KEY_SILENT);
        }
    }
}
