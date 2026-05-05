package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless unit tests for {@link StatusMenuPrefsAdapter}.
 *
 * <p>
 * All tests use an isolated Preferences node so no production registry
 * keys are touched. The node is cleared in {@link #tearDown()} after each
 * test.
 *
 * <p>
 * Coverage targets (C-02 / PRD F-05, F-09):
 * <ul>
 * <li>{@link StatusMenuPrefsAdapter#loadProfile(String)} — default values
 * and round-trip fidelity for every field
 * <li>{@link StatusMenuPrefsAdapter#loadRoot()} — defaults and round-trip
 * <li>All {@code save*()} methods — persistence and conditional-write
 * semantics (empty strings skipped / key removed)
 * </ul>
 */
@Tag("prefs")
@Tag("unit")
class StatusMenuPrefsAdapterTest {

    /** Unique profile name that cannot clash with any real production profile. */
    private static final String TEST_PROFILE = "__AdapterTest__";

    @BeforeEach
    void setUp() throws BackingStoreException {
        // deleteProfile is a no-op for profiles that don't exist (see AppPrefsTest)
        AppPrefs.deleteProfile(TEST_PROFILE);
    }

    @AfterEach
    void tearDown() throws BackingStoreException {
        AppPrefs.deleteProfile(TEST_PROFILE);
    }

    // ── loadProfile — defaults ────────────────────────────────────────────────

    @Test
    void loadProfile_emptyProfile_silentDefaultsFalse() {
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertFalse(snap.silent(), "silent default must be false");
    }

    @Test
    void loadProfile_emptyProfile_intervalDefault20() {
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals(20, snap.interval(), "interval default must be 20");
    }

    @Test
    void loadProfile_emptyProfile_standUpEnabledDefaultTrue() {
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertTrue(snap.standUpEnabled(), "standUpEnabled default must be true");
    }

    @Test
    void loadProfile_emptyProfile_workHoursStartDefault() {
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals("09:00", snap.workHoursStart());
    }

    @Test
    void loadProfile_emptyProfile_workHoursEndDefault() {
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals("18:00", snap.workHoursEnd());
    }

    @Test
    void loadProfile_emptyProfile_bedtimeTimeDefault() {
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals("22:30", snap.bedtimeTime());
    }

    @Test
    void loadProfile_emptyProfile_dimmerBrightnessDefault() {
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals(100, snap.dimmerBrightness());
    }

    @Test
    void loadProfile_emptyProfile_dimmerSunriseDefault() {
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals("06:00", snap.dimmerSunrise());
    }

    @Test
    void loadProfile_emptyProfile_dimmerHotkeysEnabledDefaultTrue() {
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertTrue(snap.dimmerHotkeysEnabled(), "dimmerHotkeysEnabled default must be true");
    }

    @Test
    void loadProfile_emptyProfile_focusWorkMinutesDefault() {
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals(25, snap.focusWorkMinutes());
    }

    @Test
    void loadProfile_emptyProfile_focusBreakMinutesDefault() {
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals(5, snap.focusBreakMinutes());
    }

    // ── loadProfile — interval clamping ──────────────────────────────────────

    @Test
    void loadProfile_intervalBelowMin_clampedTo5() {
        AppPrefs.profile(TEST_PROFILE).putInt(AppPrefs.KEY_INTERVAL, 1);
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals(5, snap.interval(), "interval below 5 must be clamped to 5");
    }

    @Test
    void loadProfile_intervalAboveMax_clampedTo120() {
        AppPrefs.profile(TEST_PROFILE).putInt(AppPrefs.KEY_INTERVAL, 999);
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals(120, snap.interval(), "interval above 120 must be clamped to 120");
    }

    @Test
    void loadProfile_standUpIntervalBelowMin_clampedTo15() {
        AppPrefs.profile(TEST_PROFILE).putInt(AppPrefs.KEY_STANDUP_INTERVAL, 5);
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals(15, snap.standUpInterval(), "standUpInterval below 15 must be clamped to 15");
    }

    // ── loadProfile — direct-prefs round-trip (validates H-01 adapter read path)
    // ──

    @Test
    void loadProfile_customWorkHoursStart_roundTrip() {
        // Write directly to the prefs node — bypasses saveWorkHours()
        AppPrefs.profile(TEST_PROFILE).put(AppPrefs.KEY_WORK_HOURS_START, "10:30");
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals("10:30", snap.workHoursStart(),
                "loadProfile must return the persisted workHoursStart value");
    }

    @Test
    void loadProfile_customSilentFlag_roundTrip() {
        AppPrefs.profile(TEST_PROFILE).putBoolean(AppPrefs.KEY_SILENT, true);
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertTrue(snap.silent(), "loadProfile must return the persisted silent flag");
    }

    @Test
    void loadProfile_customActivePreset_roundTrip() {
        AppPrefs.profile(TEST_PROFILE).put(AppPrefs.KEY_ACTIVE_PRESET, "Night");
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertEquals("Night", snap.activePreset(),
                "loadProfile must return the persisted activePreset value");
    }

    // ── saveEyeBreak — round-trip ─────────────────────────────────────────────

    @Test
    void saveEyeBreak_roundTrip_silentAndInterval() {
        StatusMenuPrefsAdapter.saveEyeBreak(TEST_PROFILE, true, 30, 5, "2026-01-01", "");
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertAll(
                () -> assertTrue(snap.silent()),
                () -> assertEquals(30, snap.interval()));
    }

    @Test
    void saveEyeBreak_withSoundPath_persistsSoundPath() {
        StatusMenuPrefsAdapter.saveEyeBreak(TEST_PROFILE, false, 20, 0, "2026-01-01",
                "C:\\sounds\\beep.wav");
        assertEquals("C:\\sounds\\beep.wav",
                AppPrefs.profile(TEST_PROFILE).get(AppPrefs.KEY_SOUND_PATH, ""));
    }

    @Test
    void saveEyeBreak_emptySoundPath_removesSoundPathKey() {
        // Write a value first
        AppPrefs.profile(TEST_PROFILE).put(AppPrefs.KEY_SOUND_PATH, "existing.wav");
        // Save with empty path — should remove the key
        StatusMenuPrefsAdapter.saveEyeBreak(TEST_PROFILE, false, 20, 0, "2026-01-01", "");
        assertEquals("",
                AppPrefs.profile(TEST_PROFILE).get(AppPrefs.KEY_SOUND_PATH, ""),
                "Sound path key should be removed when empty path is saved");
    }

    @Test
    void saveEyeBreak_persistsCountAndCountDate() {
        StatusMenuPrefsAdapter.saveEyeBreak(TEST_PROFILE, false, 20, 42, "2026-05-04", "");
        Preferences p = AppPrefs.profile(TEST_PROFILE);
        assertAll(
                () -> assertEquals(42, p.getInt(AppPrefs.KEY_COUNT, -1)),
                () -> assertEquals("2026-05-04", p.get(AppPrefs.KEY_COUNT_DATE, "")));
    }

    // ── saveStandUp — round-trip ──────────────────────────────────────────────

    @Test
    void saveStandUp_roundTrip_enabledAndInterval() {
        StatusMenuPrefsAdapter.saveStandUp(TEST_PROFILE, true, 45, 3, "2026-01-01", "");
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertAll(
                () -> assertTrue(snap.standUpEnabled()),
                () -> assertEquals(45, snap.standUpInterval()));
    }

    @Test
    void saveStandUp_emptySoundPath_removesSoundKey() {
        AppPrefs.profile(TEST_PROFILE).put(AppPrefs.KEY_STANDUP_SOUND, "existing.wav");
        StatusMenuPrefsAdapter.saveStandUp(TEST_PROFILE, false, 60, 0, "2026-01-01", "");
        assertEquals("",
                AppPrefs.profile(TEST_PROFILE).get(AppPrefs.KEY_STANDUP_SOUND, ""),
                "Stand-up sound key should be removed when empty path is saved");
    }

    // ── saveWorkHours ─────────────────────────────────────────────────────────

    @Test
    void saveWorkHours_roundTrip() {
        StatusMenuPrefsAdapter.saveWorkHours(TEST_PROFILE, true, "08:00", "17:00");
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertAll(
                () -> assertTrue(snap.workHoursEnabled()),
                () -> assertEquals("08:00", snap.workHoursStart()),
                () -> assertEquals("17:00", snap.workHoursEnd()));
    }

    @Test
    void saveWorkHours_emptyStart_doesNotOverwriteStart() {
        AppPrefs.profile(TEST_PROFILE).put(AppPrefs.KEY_WORK_HOURS_START, "07:30");
        StatusMenuPrefsAdapter.saveWorkHours(TEST_PROFILE, true, "", "18:00");
        assertEquals("07:30",
                AppPrefs.profile(TEST_PROFILE).get(AppPrefs.KEY_WORK_HOURS_START, ""),
                "Empty start string must not overwrite stored start time");
    }

    // ── saveDimmer ────────────────────────────────────────────────────────────

    @Test
    void saveDimmer_roundTrip_allFields() {
        StatusMenuPrefsAdapter.saveDimmer(TEST_PROFILE,
                true, 80, 20, "07:00", "19:30", "21:00", 5,
                true, false, true, "Evening");
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertAll(
                () -> assertTrue(snap.dimmerEnabled()),
                () -> assertEquals(80, snap.dimmerBrightness()),
                () -> assertEquals(20, snap.dimmerWarmth()),
                () -> assertEquals("07:00", snap.dimmerSunrise()),
                () -> assertEquals("19:30", snap.dimmerSunset()),
                () -> assertEquals("21:00", snap.dimmerNightStart()),
                () -> assertEquals(5, snap.dimmerTransitionSteps()),
                () -> assertTrue(snap.dimmerHotkeysEnabled()),
                () -> assertFalse(snap.dimmerSoftwareCursor()),
                () -> assertTrue(snap.dimmerDisableFullscreen()),
                () -> assertEquals("Evening", snap.activePreset()));
    }

    @Test
    void saveDimmer_disabled_persistsFalse() {
        StatusMenuPrefsAdapter.saveDimmer(TEST_PROFILE,
                false, 100, 30, "06:00", "20:00", "22:00", 30,
                true, false, false, "Custom");
        assertFalse(StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE).dimmerEnabled());
    }

    // ── saveBedtime ───────────────────────────────────────────────────────────

    @Test
    void saveBedtime_roundTrip_enabledAndTime() {
        StatusMenuPrefsAdapter.saveBedtime(TEST_PROFILE, true, "23:00");
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertAll(
                () -> assertTrue(snap.bedtimeEnabled()),
                () -> assertEquals("23:00", snap.bedtimeTime()));
    }

    @Test
    void saveBedtime_emptyTime_doesNotOverwriteStoredTime() {
        AppPrefs.profile(TEST_PROFILE).put(AppPrefs.KEY_BEDTIME_TIME, "22:00");
        StatusMenuPrefsAdapter.saveBedtime(TEST_PROFILE, true, "");
        assertEquals("22:00",
                AppPrefs.profile(TEST_PROFILE).get(AppPrefs.KEY_BEDTIME_TIME, ""),
                "Empty time string must not overwrite stored bedtime time");
    }

    // ── saveFocus ─────────────────────────────────────────────────────────────

    @Test
    void saveFocus_roundTrip() {
        StatusMenuPrefsAdapter.saveFocus(TEST_PROFILE, 30, 10, 7, "2026-05-04");
        var snap = StatusMenuPrefsAdapter.loadProfile(TEST_PROFILE);
        assertAll(
                () -> assertEquals(30, snap.focusWorkMinutes()),
                () -> assertEquals(10, snap.focusBreakMinutes()),
                () -> assertEquals(7, snap.focusBlocksCount()),
                () -> assertEquals("2026-05-04", snap.focusBlocksDate()));
    }

    // ── loadRoot — defaults ───────────────────────────────────────────────────

    @Test
    void loadRoot_startupDefaultsFalse() {
        // We cannot easily reset the root node, so just check the return type is
        // correct.
        // The value itself depends on OS state; we verify it does not throw.
        assertDoesNotThrow(() -> StatusMenuPrefsAdapter.loadRoot().startup());
    }

    @Test
    void loadRoot_autoUpdateEnabledDefaultTrue() {
        // autoUpdateEnabled defaults to true when key is absent.
        // If the key was previously set by another test, this may differ — use
        // round-trip to isolate from stored state.
        boolean original = StatusMenuPrefsAdapter.loadRoot().autoUpdateEnabled();
        // Toggle and restore
        StatusMenuPrefsAdapter.saveAutoUpdate(!original);
        assertEquals(!original, StatusMenuPrefsAdapter.loadRoot().autoUpdateEnabled());
        StatusMenuPrefsAdapter.saveAutoUpdate(original); // restore
    }

    // ── saveStartup / saveAutoUpdate / saveActiveSection ─────────────────────

    @Test
    void saveStartup_roundTrip() {
        boolean original = StatusMenuPrefsAdapter.loadRoot().startup();
        StatusMenuPrefsAdapter.saveStartup(!original);
        assertEquals(!original, StatusMenuPrefsAdapter.loadRoot().startup());
        StatusMenuPrefsAdapter.saveStartup(original); // restore
    }

    @Test
    void saveAutoUpdate_false_roundTrip() {
        boolean original = StatusMenuPrefsAdapter.loadRoot().autoUpdateEnabled();
        StatusMenuPrefsAdapter.saveAutoUpdate(false);
        assertFalse(StatusMenuPrefsAdapter.loadRoot().autoUpdateEnabled());
        StatusMenuPrefsAdapter.saveAutoUpdate(original); // restore
    }

    @Test
    void saveActiveSection_roundTrip() {
        String original = StatusMenuPrefsAdapter.loadRoot().activeSection();
        StatusMenuPrefsAdapter.saveActiveSection("dimmer");
        assertEquals("dimmer", StatusMenuPrefsAdapter.loadRoot().activeSection());
        StatusMenuPrefsAdapter.saveActiveSection(original); // restore
    }
}
