package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TODO-60/61/62: Global hotkeys (brightness, warmth, dimmer toggle).
 *
 * <p>
 * Tests cover:
 * <ul>
 * <li>{@link AppPrefs#KEY_DIMMER_HOTKEYS_ENABLED} key constant</li>
 * <li>Pref round-trip for the hotkey-enabled flag</li>
 * <li>{@link GlobalHotkeyService} initial state (not enabled, not running)</li>
 * <li>Hotkey ID constants are unique integers</li>
 * <li>{@code stop()} on a never-started service does not throw</li>
 * <li>{@link GlobalHotkeyService#applyAdjustment} — brightness &amp; warmth
 * clamping, warmth adjustment, and enable-toggle logic — exercised headlessly
 * via the package-private static helper (no JavaFX or JNA needed)</li>
 * </ul>
 */
@Tag("prefs")
class GlobalHotkeyTest {

    // ── AppPrefs key constant ─────────────────────────────────────────────────

    @Test
    void appPrefsHotkeysEnabledKeyValue() {
        assertEquals("dimmerHotkeysEnabled", AppPrefs.KEY_DIMMER_HOTKEYS_ENABLED,
                "Pref key must match expected backing-store name");
    }

    // ── Pref round-trip ───────────────────────────────────────────────────────

    private static final String TEST_PROFILE = "__globalHotkeyTestProfile__";

    @AfterEach
    void cleanupTestProfile() {
        try {
            AppPrefs.deleteProfile(TEST_PROFILE);
        } catch (Exception ignored) {
        }
    }

    @Test
    void prefRoundTripHotkeysDefaultIsTrue() {
        Preferences prof = AppPrefs.profile(TEST_PROFILE);
        boolean loaded = prof.getBoolean(AppPrefs.KEY_DIMMER_HOTKEYS_ENABLED, true);
        assertTrue(loaded, "Default for hotkey-enabled pref should be true");
    }

    @Test
    void prefRoundTripHotkeysWriteFalseReadFalse() {
        Preferences prof = AppPrefs.profile(TEST_PROFILE);
        prof.putBoolean(AppPrefs.KEY_DIMMER_HOTKEYS_ENABLED, false);
        boolean loaded = prof.getBoolean(AppPrefs.KEY_DIMMER_HOTKEYS_ENABLED, true);
        assertFalse(loaded, "Persisted false must survive a pref read");
    }

    // ── GlobalHotkeyService initial state ─────────────────────────────────────

    @Test
    void serviceInitiallyNotEnabled() {
        GlobalHotkeyService svc = new GlobalHotkeyService();
        assertFalse(svc.isEnabled(), "New service must not be enabled until start() is called");
    }

    @Test
    void stopOnUnstartedServiceDoesNotThrow() {
        GlobalHotkeyService svc = new GlobalHotkeyService();
        assertDoesNotThrow(svc::stop, "stop() on an un-started service must not throw");
    }

    @Test
    void stopAfterStopIsIdempotent() {
        GlobalHotkeyService svc = new GlobalHotkeyService();
        svc.stop();
        assertDoesNotThrow(svc::stop, "Second stop() must be idempotent");
        assertFalse(svc.isEnabled());
    }

    // ── Hotkey ID uniqueness ──────────────────────────────────────────────────

    @Test
    void hotkeyIdsAreDistinct() {
        int[] ids = {
                GlobalHotkeyService.HK_BRIGHTNESS_UP,
                GlobalHotkeyService.HK_BRIGHTNESS_DOWN,
                GlobalHotkeyService.HK_WARMTH_UP,
                GlobalHotkeyService.HK_WARMTH_DOWN,
                GlobalHotkeyService.HK_TOGGLE
        };
        Set<Integer> unique = new java.util.HashSet<>();
        for (int id : ids)
            unique.add(id);
        assertEquals(ids.length, unique.size(), "Every hotkey ID must be unique");
    }

    @Test
    void hotkeyIdsArePositive() {
        assertTrue(GlobalHotkeyService.HK_BRIGHTNESS_UP > 0);
        assertTrue(GlobalHotkeyService.HK_BRIGHTNESS_DOWN > 0);
        assertTrue(GlobalHotkeyService.HK_WARMTH_UP > 0);
        assertTrue(GlobalHotkeyService.HK_WARMTH_DOWN > 0);
        assertTrue(GlobalHotkeyService.HK_TOGGLE > 0);
    }

    // ── applyAdjustment — state logic (headless, no FX/JNA) ──────────────────

    @Test
    void brightnessUpIncrementsByFive() {
        ScreenDimmer d = new ScreenDimmer();
        d.setBrightness(50);
        GlobalHotkeyService.applyAdjustment(GlobalHotkeyService.HK_BRIGHTNESS_UP, d);
        assertEquals(55, d.getBrightness());
    }

    @Test
    void brightnessDownDecrementsByFive() {
        ScreenDimmer d = new ScreenDimmer();
        d.setBrightness(50);
        GlobalHotkeyService.applyAdjustment(GlobalHotkeyService.HK_BRIGHTNESS_DOWN, d);
        assertEquals(45, d.getBrightness());
    }

    @Test
    void brightnessUpClampsAt100() {
        ScreenDimmer d = new ScreenDimmer();
        d.setBrightness(98);
        GlobalHotkeyService.applyAdjustment(GlobalHotkeyService.HK_BRIGHTNESS_UP, d);
        // setBrightness(103) → clamped to 100
        assertEquals(100, d.getBrightness(), "Brightness must clamp at 100");
    }

    @Test
    void brightnessDownClampsAt0() {
        ScreenDimmer d = new ScreenDimmer();
        d.setBrightness(2);
        GlobalHotkeyService.applyAdjustment(GlobalHotkeyService.HK_BRIGHTNESS_DOWN, d);
        // setBrightness(-3) → clamped to 0
        assertEquals(0, d.getBrightness(), "Brightness must clamp at 0");
    }

    @Test
    void warmthUpIncrementsByFive() {
        ScreenDimmer d = new ScreenDimmer();
        d.setWarmth(40);
        GlobalHotkeyService.applyAdjustment(GlobalHotkeyService.HK_WARMTH_UP, d);
        assertEquals(45, d.getWarmth());
    }

    @Test
    void warmthDownDecrementsByFive() {
        ScreenDimmer d = new ScreenDimmer();
        d.setWarmth(40);
        GlobalHotkeyService.applyAdjustment(GlobalHotkeyService.HK_WARMTH_DOWN, d);
        assertEquals(35, d.getWarmth());
    }

    @Test
    void toggleFlipsEnabledFromFalseToTrue() {
        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(false);
        GlobalHotkeyService.applyAdjustment(GlobalHotkeyService.HK_TOGGLE, d);
        assertTrue(d.isEnabled(), "Toggle must flip false → true");
    }

    @Test
    void toggleFlipsEnabledFromTrueToFalse() {
        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        GlobalHotkeyService.applyAdjustment(GlobalHotkeyService.HK_TOGGLE, d);
        assertFalse(d.isEnabled(), "Toggle must flip true → false");
    }

    @Test
    void unknownHotkeyIdIsIgnored() {
        ScreenDimmer d = new ScreenDimmer();
        d.setBrightness(70);
        d.setWarmth(30);
        GlobalHotkeyService.applyAdjustment(999, d);
        assertEquals(70, d.getBrightness(), "Unknown ID must not change brightness");
        assertEquals(30, d.getWarmth(), "Unknown ID must not change warmth");
    }
}
