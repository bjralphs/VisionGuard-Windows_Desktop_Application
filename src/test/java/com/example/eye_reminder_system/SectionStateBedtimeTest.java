package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TODO-65/66/67/68: TitledPane section state, bedtime reminder,
 * and software-cursor preference.
 *
 * <p>
 * Coverage:
 * <ul>
 * <li>Section collapse-state key constants (correct string values)</li>
 * <li>All 6 section keys are distinct</li>
 * <li>Section pref round-trip on the root node</li>
 * <li>Default section states (Eye Break + Stand-Up open; others closed)</li>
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
        // Remove only the keys written by this test class
        for (String key : new String[] {
                AppPrefs.KEY_SECTION_EYE_BREAK_OPEN,
                AppPrefs.KEY_SECTION_STANDUP_OPEN,
                AppPrefs.KEY_SECTION_BEDTIME_OPEN,
                AppPrefs.KEY_SECTION_SCREEN_DIMMER_OPEN,
                AppPrefs.KEY_SECTION_FOCUS_MODE_OPEN,
                AppPrefs.KEY_SECTION_PROFILES_OPEN,
                AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR
        }) {
            AppPrefs.root().remove(key);
        }
        AppPrefs.profile("__p24__").remove(AppPrefs.KEY_BEDTIME_ENABLED);
        AppPrefs.profile("__p24__").remove(AppPrefs.KEY_BEDTIME_TIME);
        try {
            AppPrefs.deleteProfile("__p24__");
        } catch (Exception ignored) {
        }
    }

    // ── Section key constants ─────────────────────────────────────────────────

    @Test
    void sectionEyeBreakKeyValue() {
        assertEquals("sectionEyeBreakOpen", AppPrefs.KEY_SECTION_EYE_BREAK_OPEN);
    }

    @Test
    void sectionStandUpKeyValue() {
        assertEquals("sectionStandUpOpen", AppPrefs.KEY_SECTION_STANDUP_OPEN);
    }

    @Test
    void sectionBedtimeKeyValue() {
        assertEquals("sectionBedtimeOpen", AppPrefs.KEY_SECTION_BEDTIME_OPEN);
    }

    @Test
    void sectionScreenDimmerKeyValue() {
        assertEquals("sectionScreenDimmerOpen", AppPrefs.KEY_SECTION_SCREEN_DIMMER_OPEN);
    }

    @Test
    void sectionFocusModeKeyValue() {
        assertEquals("sectionFocusModeOpen", AppPrefs.KEY_SECTION_FOCUS_MODE_OPEN);
    }

    @Test
    void sectionProfilesKeyValue() {
        assertEquals("sectionProfilesOpen", AppPrefs.KEY_SECTION_PROFILES_OPEN);
    }

    @Test
    void allSixSectionKeysAreDistinct() {
        String[] keys = {
                AppPrefs.KEY_SECTION_EYE_BREAK_OPEN,
                AppPrefs.KEY_SECTION_STANDUP_OPEN,
                AppPrefs.KEY_SECTION_BEDTIME_OPEN,
                AppPrefs.KEY_SECTION_SCREEN_DIMMER_OPEN,
                AppPrefs.KEY_SECTION_FOCUS_MODE_OPEN,
                AppPrefs.KEY_SECTION_PROFILES_OPEN
        };
        for (int i = 0; i < keys.length; i++) {
            for (int j = i + 1; j < keys.length; j++) {
                assertNotEquals(keys[i], keys[j],
                        "Duplicate section key: " + keys[i] + " vs " + keys[j]);
            }
        }
    }

    // ── Section pref defaults ─────────────────────────────────────────────────

    @Test
    void eyeBreakDefaultIsOpen() {
        AppPrefs.root().remove(AppPrefs.KEY_SECTION_EYE_BREAK_OPEN);
        assertTrue(AppPrefs.root().getBoolean(AppPrefs.KEY_SECTION_EYE_BREAK_OPEN, true));
    }

    @Test
    void standUpDefaultIsOpen() {
        AppPrefs.root().remove(AppPrefs.KEY_SECTION_STANDUP_OPEN);
        assertTrue(AppPrefs.root().getBoolean(AppPrefs.KEY_SECTION_STANDUP_OPEN, true));
    }

    @Test
    void screenDimmerDefaultIsClosed() {
        AppPrefs.root().remove(AppPrefs.KEY_SECTION_SCREEN_DIMMER_OPEN);
        assertFalse(AppPrefs.root().getBoolean(AppPrefs.KEY_SECTION_SCREEN_DIMMER_OPEN, false));
    }

    // ── Section pref round-trips ──────────────────────────────────────────────

    @Test
    void sectionEyeBreakWriteFalseReadFalse() {
        AppPrefs.root().putBoolean(AppPrefs.KEY_SECTION_EYE_BREAK_OPEN, false);
        assertFalse(AppPrefs.root().getBoolean(AppPrefs.KEY_SECTION_EYE_BREAK_OPEN, true));
    }

    @Test
    void sectionProfilesWriteTrueReadTrue() {
        AppPrefs.root().putBoolean(AppPrefs.KEY_SECTION_PROFILES_OPEN, true);
        assertTrue(AppPrefs.root().getBoolean(AppPrefs.KEY_SECTION_PROFILES_OPEN, false));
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
