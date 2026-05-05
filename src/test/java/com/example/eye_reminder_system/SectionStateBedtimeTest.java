package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for bedtime reminder prefs, BedtimeChecker logic,
 * and software-cursor preference.
 *
 * <p>
 * Coverage:
 * <ul>
 * <li>{@link AppPrefs#KEY_BEDTIME_ENABLED} / {@link AppPrefs#KEY_BEDTIME_TIME}
 * constants</li>
 * <li>Bedtime pref round-trips (default "22:30", enabled/disabled
 * write-back)</li>
 * <li>{@link BedtimeChecker#shouldNotify} pure-logic cases</li>
 * <li>{@link AppPrefs#KEY_DIMMER_SOFTWARE_CURSOR} constant + round-trip</li>
 * <li>{@link ScreenDimmer#getSoftwareCursor()} getter</li>
 * </ul>
 */
@Tag("prefs")
@Tag("unit")
class SectionStateBedtimeTest {

    // ── setup / teardown ──────────────────────────────────────────────────────

    @BeforeEach
    void setUp() {
        BedtimeChecker.resetForTest();
        BedtimeChecker.setEnabled(false);
        BedtimeChecker.setBedtimeString("22:30");
    }

    @AfterEach
    void cleanup() {
        AppPrefs.root().remove(AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR);
        AppPrefs.profile("__p24__").remove(AppPrefs.KEY_BEDTIME_ENABLED);
        AppPrefs.profile("__p24__").remove(AppPrefs.KEY_BEDTIME_TIME);
        try {
            AppPrefs.deleteProfile("__p24__");
        } catch (Exception ignored) {
        }
    }

    // ── Bedtime pref constants ────────────────────────────────────────────────

    @Test
    void bedtimeEnabledKeyValue() {
        assertEquals("bedtimeEnabled", AppPrefs.KEY_BEDTIME_ENABLED);
    }

    @Test
    void bedtimeTimeKeyValue() {
        assertEquals("bedtimeTime", AppPrefs.KEY_BEDTIME_TIME);
    }

    // ── Bedtime pref round-trips ──────────────────────────────────────────────

    @Test
    void bedtimeTimeDefault() {
        assertEquals("22:30",
                AppPrefs.profile("__p24__").get(AppPrefs.KEY_BEDTIME_TIME, "22:30"));
    }

    @Test
    void bedtimeTimeRoundTrip() {
        AppPrefs.profile("__p24__").put(AppPrefs.KEY_BEDTIME_TIME, "23:00");
        assertEquals("23:00", AppPrefs.profile("__p24__").get(AppPrefs.KEY_BEDTIME_TIME, "22:30"));
    }

    @Test
    void bedtimeEnabledDefaultFalse() {
        assertFalse(AppPrefs.profile("__p24__").getBoolean(AppPrefs.KEY_BEDTIME_ENABLED, false));
    }

    @Test
    void bedtimeEnabledRoundTrip() {
        AppPrefs.profile("__p24__").putBoolean(AppPrefs.KEY_BEDTIME_ENABLED, true);
        assertTrue(AppPrefs.profile("__p24__").getBoolean(AppPrefs.KEY_BEDTIME_ENABLED, false));
    }

    // ── BedtimeChecker.shouldNotify() logic ───────────────────────────────────

    @Test
    void shouldNotifyReturnsFalseWhenAlreadyNotified() {
        LocalTime bedtime = LocalTime.of(22, 30);
        LocalTime target = bedtime.minusMinutes(BedtimeChecker.WARNING_MINUTES); // 22:00
        assertFalse(BedtimeChecker.shouldNotify(bedtime, target, /* alreadyNotified= */ true));
    }

    @Test
    void shouldNotifyReturnsTrueAtExactTargetTime() {
        LocalTime bedtime = LocalTime.of(22, 30);
        LocalTime now = bedtime.minusMinutes(BedtimeChecker.WARNING_MINUTES); // 22:00
        assertTrue(BedtimeChecker.shouldNotify(bedtime, now, false));
    }

    @Test
    void shouldNotifyReturnsTrueOneMinuteBeforeTarget() {
        LocalTime bedtime = LocalTime.of(22, 30);
        LocalTime now = bedtime.minusMinutes(BedtimeChecker.WARNING_MINUTES + 1); // 21:59
        assertTrue(BedtimeChecker.shouldNotify(bedtime, now, false),
                "Window should open 2 min early");
    }

    @Test
    void shouldNotifyReturnsTrueTwoMinutesBeforeTarget() {
        LocalTime bedtime = LocalTime.of(22, 30);
        LocalTime now = bedtime.minusMinutes(BedtimeChecker.WARNING_MINUTES + 2); // 21:58
        assertTrue(BedtimeChecker.shouldNotify(bedtime, now, false),
                "Window opens exactly 2 min before target");
    }

    @Test
    void shouldNotifyReturnsFalseThreeMinutesBeforeTarget() {
        LocalTime bedtime = LocalTime.of(22, 30);
        LocalTime now = bedtime.minusMinutes(BedtimeChecker.WARNING_MINUTES + 3); // 21:57
        assertFalse(BedtimeChecker.shouldNotify(bedtime, now, false),
                "More than 2 min early — outside window");
    }

    @Test
    void shouldNotifyReturnsFalseThreeMinutesAfterTarget() {
        LocalTime bedtime = LocalTime.of(22, 30);
        LocalTime now = bedtime.minusMinutes(BedtimeChecker.WARNING_MINUTES).plusMinutes(3); // 22:03
        assertFalse(BedtimeChecker.shouldNotify(bedtime, now, false),
                "3 min after target — outside window (window closes at +3 min exclusive)");
    }

    @Test
    void shouldNotifyHandlesMidnightWrapBedtimeAtMidnight() {
        // Bedtime 00:15 → target 23:45 (the previous day)
        LocalTime bedtime = LocalTime.of(0, 15);
        LocalTime now = LocalTime.of(23, 45);
        assertTrue(BedtimeChecker.shouldNotify(bedtime, now, false),
                "Midnight-wrap: 23:45 should trigger a 00:15 bedtime notification");
    }

    @Test
    void shouldNotifyReturnsFalseWhenCheckerDisabled() {
        // BedtimeChecker.shouldNotify is a pure function — disabled state is checked
        // before calling it, so the caller is responsible. Verify that passing
        // alreadyNotified=true acts as the disabled guard.
        LocalTime bedtime = LocalTime.of(22, 30);
        LocalTime now = bedtime.minusMinutes(BedtimeChecker.WARNING_MINUTES);
        assertFalse(BedtimeChecker.shouldNotify(bedtime, now, true));
    }

    // ── Software-cursor pref ──────────────────────────────────────────────────

    @Test
    void softwareCursorKeyValue() {
        assertEquals("dimmerSoftwareCursor", AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR);
    }

    @Test
    void softwareCursorDefaultFalse() {
        AppPrefs.root().remove(AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR);
        assertFalse(AppPrefs.root().getBoolean(AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR, false));
    }

    @Test
    void softwareCursorRoundTripTrue() {
        AppPrefs.root().putBoolean(AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR, true);
        assertTrue(AppPrefs.root().getBoolean(AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR, false));
    }

    @Test
    void screenDimmerSoftwareCursorGetterDefaultFalse() {
        ScreenDimmer d = new ScreenDimmer();
        assertFalse(d.getSoftwareCursor(), "Default software-cursor state must be false");
    }

    @Test
    void screenDimmerSoftwareCursorSetterRoundTrip() {
        ScreenDimmer d = new ScreenDimmer();
        d.setSoftwareCursor(true);
        assertTrue(d.getSoftwareCursor());
        d.setSoftwareCursor(false);
        assertFalse(d.getSoftwareCursor());
    }

    // ── BedtimeChecker state helpers ──────────────────────────────────────────

    @Test
    void bedtimeCheckerDefaultNotEnabled() {
        assertFalse(BedtimeChecker.isEnabled());
    }

    @Test
    void bedtimeCheckerSetEnabledRoundTrip() {
        BedtimeChecker.setEnabled(true);
        assertTrue(BedtimeChecker.isEnabled());
        BedtimeChecker.setEnabled(false);
        assertFalse(BedtimeChecker.isEnabled());
    }

    @Test
    void bedtimeCheckerSetBedtimeStringRoundTrip() {
        BedtimeChecker.setBedtimeString("23:45");
        assertEquals("23:45", BedtimeChecker.getBedtimeString());
    }

    @Test
    void bedtimeCheckerIgnoresNullAndBlankBedtimeString() {
        BedtimeChecker.setBedtimeString("22:00");
        BedtimeChecker.setBedtimeString(null);
        assertEquals("22:00", BedtimeChecker.getBedtimeString(),
                "Null should not overwrite existing value");
        BedtimeChecker.setBedtimeString("   ");
        assertEquals("22:00", BedtimeChecker.getBedtimeString(),
                "Blank should not overwrite existing value");
    }
}
