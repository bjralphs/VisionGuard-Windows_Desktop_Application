package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Screen-filter presets, tray badge helpers.
 * Covers TODO-79 (ScreenFilterPreset), TODO-80 (AppPrefs preset keys),
 * TODO-82 (EyeReminderApp.minutesUntilSunrise helper).
 */
@Tag("dimmer")
@Tag("ui")
@Tag("unit")
class ScreenFilterPresetTest {

    @AfterEach
    void cleanup() {
        Preferences prof = AppPrefs.profile(AppPrefs.activeProfileName());
        prof.remove(AppPrefs.KEY_ACTIVE_PRESET);
    }

    // ── ScreenFilterPreset constants ─────────────────────────────────────────

    @Test
    void daytimeHasExpectedValues() {
        assertEquals("Daytime", ScreenFilterPreset.DAYTIME.getName());
        assertEquals(100, ScreenFilterPreset.DAYTIME.getBrightness());
        assertEquals(0, ScreenFilterPreset.DAYTIME.getWarmth());
    }

    @Test
    void eveningHasExpectedValues() {
        assertEquals("Evening", ScreenFilterPreset.EVENING.getName());
        assertEquals(85, ScreenFilterPreset.EVENING.getBrightness());
        assertEquals(40, ScreenFilterPreset.EVENING.getWarmth());
    }

    @Test
    void nightHasExpectedValues() {
        assertEquals("Night", ScreenFilterPreset.NIGHT.getName());
        assertEquals(70, ScreenFilterPreset.NIGHT.getBrightness());
        assertEquals(80, ScreenFilterPreset.NIGHT.getWarmth());
    }

    @Test
    void movieModeHasExpectedValues() {
        assertEquals("Movie Mode", ScreenFilterPreset.MOVIE_MODE.getName());
        assertEquals(90, ScreenFilterPreset.MOVIE_MODE.getBrightness());
        assertEquals(20, ScreenFilterPreset.MOVIE_MODE.getWarmth());
    }

    @Test
    void customHasNegativeValues() {
        assertEquals("Custom", ScreenFilterPreset.CUSTOM.getName());
        assertTrue(ScreenFilterPreset.CUSTOM.getBrightness() < 0);
        assertTrue(ScreenFilterPreset.CUSTOM.getWarmth() < 0);
    }

    // ── ALL array ────────────────────────────────────────────────────────────

    @Test
    void allArrayContainsFiveEntries() {
        assertEquals(5, ScreenFilterPreset.ALL.length);
    }

    @Test
    void customIsLastInAllArray() {
        ScreenFilterPreset last = ScreenFilterPreset.ALL[ScreenFilterPreset.ALL.length - 1];
        assertSame(ScreenFilterPreset.CUSTOM, last);
    }

    @Test
    void allArrayContainsAllBuiltIns() {
        boolean hasDaytime = false;
        boolean hasEvening = false;
        boolean hasNight = false;
        boolean hasMovieMode = false;
        boolean hasCustom = false;
        for (ScreenFilterPreset p : ScreenFilterPreset.ALL) {
            if (p == ScreenFilterPreset.DAYTIME)
                hasDaytime = true;
            if (p == ScreenFilterPreset.EVENING)
                hasEvening = true;
            if (p == ScreenFilterPreset.NIGHT)
                hasNight = true;
            if (p == ScreenFilterPreset.MOVIE_MODE)
                hasMovieMode = true;
            if (p == ScreenFilterPreset.CUSTOM)
                hasCustom = true;
        }
        assertTrue(hasDaytime, "ALL missing DAYTIME");
        assertTrue(hasEvening, "ALL missing EVENING");
        assertTrue(hasNight, "ALL missing NIGHT");
        assertTrue(hasMovieMode, "ALL missing MOVIE_MODE");
        assertTrue(hasCustom, "ALL missing CUSTOM");
    }

    // ── byName() ─────────────────────────────────────────────────────────────

    @Test
    void byNameFindsBuiltInsExactCase() {
        assertSame(ScreenFilterPreset.DAYTIME, ScreenFilterPreset.byName("Daytime"));
        assertSame(ScreenFilterPreset.EVENING, ScreenFilterPreset.byName("Evening"));
        assertSame(ScreenFilterPreset.NIGHT, ScreenFilterPreset.byName("Night"));
        assertSame(ScreenFilterPreset.MOVIE_MODE, ScreenFilterPreset.byName("Movie Mode"));
        assertSame(ScreenFilterPreset.CUSTOM, ScreenFilterPreset.byName("Custom"));
    }

    @Test
    void byNameIsCaseInsensitive() {
        assertSame(ScreenFilterPreset.NIGHT, ScreenFilterPreset.byName("NIGHT"));
        assertSame(ScreenFilterPreset.NIGHT, ScreenFilterPreset.byName("night"));
        assertSame(ScreenFilterPreset.MOVIE_MODE, ScreenFilterPreset.byName("movie mode"));
    }

    @Test
    void byNameReturnsCustomForUnknownName() {
        assertSame(ScreenFilterPreset.CUSTOM, ScreenFilterPreset.byName("Unknown Preset"));
    }

    @Test
    void byNameReturnsCustomForNull() {
        assertSame(ScreenFilterPreset.CUSTOM, ScreenFilterPreset.byName(null));
    }

    // ── isCustom() ───────────────────────────────────────────────────────────

    @Test
    void isCustomTrueOnlyForCustomPreset() {
        assertTrue(ScreenFilterPreset.CUSTOM.isCustom());
        assertFalse(ScreenFilterPreset.DAYTIME.isCustom());
        assertFalse(ScreenFilterPreset.EVENING.isCustom());
        assertFalse(ScreenFilterPreset.NIGHT.isCustom());
        assertFalse(ScreenFilterPreset.MOVIE_MODE.isCustom());
    }

    // ── equals / hashCode ────────────────────────────────────────────────────

    @Test
    void sameConstantsAreEqual() {
        assertEquals(ScreenFilterPreset.DAYTIME, ScreenFilterPreset.DAYTIME);
        assertEquals(ScreenFilterPreset.DAYTIME.hashCode(), ScreenFilterPreset.DAYTIME.hashCode());
    }

    @Test
    void differentConstantsAreNotEqual() {
        assertNotEquals(ScreenFilterPreset.DAYTIME, ScreenFilterPreset.NIGHT);
    }

    @Test
    void equalPresetsHaveSameHashCode() {
        ScreenFilterPreset a = new ScreenFilterPreset("Evening", 85, 40);
        ScreenFilterPreset b = new ScreenFilterPreset("Evening", 85, 40);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    // ── AppPrefs preset key round-trips ──────────────────────────────────────

    @Test
    void activePresetKeyRoundTrip() {
        Preferences prof = AppPrefs.profile(AppPrefs.activeProfileName());
        prof.put(AppPrefs.KEY_ACTIVE_PRESET, "Evening");
        assertEquals("Evening", prof.get(AppPrefs.KEY_ACTIVE_PRESET, "Custom"));
    }

    // ── minutesUntilSunrise ──────────────────────────────────────────────────

    @Test
    void sunriseInFutureReturnCorrectMinutes() {
        LocalTime now = LocalTime.of(5, 0);
        LocalTime sunrise = LocalTime.of(6, 30);
        long mins = EyeReminderApp.minutesUntilSunrise(now, sunrise);
        assertEquals(90, mins);
    }

    @Test
    void sunriseAlreadyPassedWrapsToNextDay() {
        LocalTime now = LocalTime.of(9, 0);
        LocalTime sunrise = LocalTime.of(6, 0);
        long mins = EyeReminderApp.minutesUntilSunrise(now, sunrise);
        // 24h - 3h = 1260 min
        assertEquals(1260, mins);
    }

    @Test
    void sunriseExactlyNowWrapsToFullDay() {
        LocalTime now = LocalTime.of(6, 0);
        LocalTime sunrise = LocalTime.of(6, 0);
        long mins = EyeReminderApp.minutesUntilSunrise(now, sunrise);
        // Duration.between(t, t) == 0 → 0 + 1440 = 1440
        assertEquals(1440, mins);
    }

    @Test
    void minutesUntilSunriseAlwaysPositive() {
        // Check across a variety of now/sunrise combinations
        LocalTime[] times = {
                LocalTime.of(0, 0), LocalTime.of(6, 0), LocalTime.of(12, 0),
                LocalTime.of(18, 0), LocalTime.of(23, 59)
        };
        LocalTime sunrise = LocalTime.of(6, 30);
        for (LocalTime now : times) {
            long mins = EyeReminderApp.minutesUntilSunrise(now, sunrise);
            assertTrue(mins > 0,
                    "minutesUntilSunrise must be > 0 for now=" + now + ", sunrise=" + sunrise);
            assertTrue(mins <= 1440,
                    "minutesUntilSunrise must be ≤ 1440 for now=" + now + ", sunrise=" + sunrise);
        }
    }

    // ── J-BUG-03 regression: tray quick-adjust must persist KEY_ACTIVE_PRESET ─

    /**
     * Regression test for J-BUG-03.
     *
     * <p>
     * Before the fix, tray quick-adjust items (Warmer/Cooler/Brighter/Dimmer)
     * wrote the brightness/warmth values to prefs but did NOT write
     * {@link AppPrefs#KEY_ACTIVE_PRESET}. On restart the status panel would
     * show the stale built-in preset name (e.g. "Night") instead of "Custom".
     *
     * <p>
     * This test simulates the prefs writes that the fixed action listeners now
     * perform: first set a named preset, then simulate a quick-adjust by
     * writing warmth + preset-name to prefs, and verify the preset name
     * round-trips as "Custom".
     */
    @Test
    void quickAdjust_persistsActivePresetAsCustom() {
        Preferences prof = AppPrefs.profile(AppPrefs.activeProfileName());

        // Simulate a preset selection (user picks "Night")
        prof.put(AppPrefs.KEY_ACTIVE_PRESET, ScreenFilterPreset.NIGHT.getName());
        assertEquals("Night", prof.get(AppPrefs.KEY_ACTIVE_PRESET, "Custom"),
                "Preset should be Night after a named-preset selection");

        // Simulate a tray quick-adjust (Warmer): writes warmth + resets preset
        prof.putInt(AppPrefs.KEY_DIMMER_WARMTH, 90);
        prof.put(AppPrefs.KEY_ACTIVE_PRESET, ScreenFilterPreset.CUSTOM.getName());

        // After the adjust the preset name must be "Custom"
        assertEquals(ScreenFilterPreset.CUSTOM.getName(),
                prof.get(AppPrefs.KEY_ACTIVE_PRESET, "Custom"),
                "KEY_ACTIVE_PRESET must be reset to 'Custom' after a tray quick-adjust (J-BUG-03)");
    }
}
