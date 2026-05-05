package com.example.eye_reminder_system;

import org.junit.jupiter.api.*;

import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * v8.2 polling integration: fullscreen auto-pause,
 * per-app exemption matching, and
 * {@code AppPrefs.KEY_DIMMER_DISABLE_FULLSCREEN}.
 *
 * All tests run headless (no JavaFX toolkit). ScreenDimmer instances are
 * created fresh per test; {@code overlayStages} is empty so Platform.runLater
 * guards are never tripped.
 */
@Tag("dimmer")
@Tag("unit")
@DisplayName("Fullscreen Auto-Pause – v8.2 polling integration")
class FullscreenAutoPauseTest {

    private static final String TEST_PREFS_ROOT = "vg-fullscreen-autopause-test";

    @AfterEach
    void cleanupPrefs() throws BackingStoreException {
        Preferences root = Preferences.userRoot();
        if (root.nodeExists(TEST_PREFS_ROOT)) {
            root.node(TEST_PREFS_ROOT).removeNode();
        }
    }

    // ── ScreenDimmer new accessors ────────────────────────────────────────────

    @Test
    @DisplayName("disableForFullscreen default is false")
    void dimmer_disableForFullscreen_defaultFalse() {
        ScreenDimmer d = new ScreenDimmer();
        assertFalse(d.isDisableForFullscreen());
    }

    @Test
    @DisplayName("setDisableForFullscreen round-trips: true")
    void dimmer_setDisableForFullscreen_roundtrip_true() {
        ScreenDimmer d = new ScreenDimmer();
        d.setDisableForFullscreen(true);
        assertTrue(d.isDisableForFullscreen());
    }

    @Test
    @DisplayName("setDisableForFullscreen round-trips: false")
    void dimmer_setDisableForFullscreen_roundtrip_false() {
        ScreenDimmer d = new ScreenDimmer();
        d.setDisableForFullscreen(false);
        assertFalse(d.isDisableForFullscreen());
    }

    @Test
    @DisplayName("getLastForegroundExe is null before any poll")
    void dimmer_lastForegroundExe_nullBeforePoll() {
        ScreenDimmer d = new ScreenDimmer();
        assertNull(d.getLastForegroundExe());
    }

    @Test
    @DisplayName("setExemptionList accepts null without throwing")
    void dimmer_setExemptionList_nullOk() {
        ScreenDimmer d = new ScreenDimmer();
        assertDoesNotThrow(() -> d.setExemptionList(null));
    }

    // ── applySmartDisable when dimmer disabled ────────────────────────────────

    @Test
    @DisplayName("applySmartDisable is a no-op when dimmer disabled")
    void applySmartDisable_disabledDimmer_noops() {
        ScreenDimmer d = new ScreenDimmer();
        // enabled == false by default
        d.applySmartDisable(true, "chrome.exe");
        assertFalse(d.isPaused());
        assertNull(d.getActivePauseApp());
    }

    // ── fullscreen branch ─────────────────────────────────────────────────────

    @Test
    @DisplayName("applySmartDisable pauses for fullscreen when flag enabled")
    void applySmartDisable_fullscreen_pausesWhenFlagOn() {
        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.setDisableForFullscreen(true);
        d.applySmartDisable(true, null);
        assertTrue(d.isPaused());
    }

    @Test
    @DisplayName("applySmartDisable does NOT pause for fullscreen when flag off")
    void applySmartDisable_fullscreen_noopWhenFlagOff() {
        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.setDisableForFullscreen(false);
        d.applySmartDisable(true, null);
        assertFalse(d.isPaused());
    }

    @Test
    @DisplayName("applySmartDisable resumes fullscreen when window goes windowed")
    void applySmartDisable_notFullscreen_resumesFullscreen() {
        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.setDisableForFullscreen(true);
        // First tick: fullscreen active
        d.applySmartDisable(true, null);
        assertTrue(d.isPaused());
        // Second tick: no longer fullscreen
        d.applySmartDisable(false, null);
        assertFalse(d.isPaused());
    }

    // ── per-app exemption branch ──────────────────────────────────────────────

    @Test
    @DisplayName("applySmartDisable pauses for exempt app")
    void applySmartDisable_exemptApp_pausesForApp() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael1");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("notepad.exe", "Notepad");

        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.setExemptionList(ael);
        d.applySmartDisable(false, "notepad.exe");

        assertTrue(d.isPaused());
        assertEquals("notepad.exe", d.getActivePauseApp());
    }

    @Test
    @DisplayName("applySmartDisable case-insensitive exe match")
    void applySmartDisable_exemptApp_caseInsensitive() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael2");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("CHROME.EXE", "Chrome");

        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.setExemptionList(ael);
        d.applySmartDisable(false, "chrome.exe");

        assertTrue(d.isPaused());
    }

    @Test
    @DisplayName("applySmartDisable resumes app when non-exempt app comes to front")
    void applySmartDisable_nonExemptApp_resumesApp() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael3");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("notepad.exe", "Notepad");

        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.setExemptionList(ael);

        // Exempt app in front
        d.applySmartDisable(false, "notepad.exe");
        assertTrue(d.isPaused());

        // Non-exempt app comes to front
        d.applySmartDisable(false, "explorer.exe");
        assertFalse(d.isPaused());
        assertNull(d.getActivePauseApp());
    }

    @Test
    @DisplayName("applySmartDisable null exemptionList leaves no app pause source")
    void applySmartDisable_nullExemptionList_noAppPause() {
        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        // exemptionList is null by default
        d.applySmartDisable(false, "notepad.exe");
        assertFalse(d.isPaused());
        assertNull(d.getActivePauseApp());
    }

    // ── combined: both fullscreen and app sources ─────────────────────────────

    @Test
    @DisplayName("applySmartDisable both fullscreen and exempt app → both sources active")
    void applySmartDisable_bothSources_bothActive() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael4");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("game.exe", "My Game");

        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.setDisableForFullscreen(true);
        d.setExemptionList(ael);

        d.applySmartDisable(true, "game.exe");
        assertTrue(d.isPaused());
        assertEquals("game.exe", d.getActivePauseApp());

        // Remove app source — still paused due to fullscreen
        d.resumeFromApp();
        assertTrue(d.isPaused());

        // Remove fullscreen source — now unpaused
        d.resumeFromFullscreen();
        assertFalse(d.isPaused());
    }

    @Test
    @DisplayName("applySmartDisable removes both sources on clear tick")
    void applySmartDisable_clearTick_bothSourcesRemoved() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael5");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("game.exe", "My Game");

        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.setDisableForFullscreen(true);
        d.setExemptionList(ael);

        // Both sources activated
        d.applySmartDisable(true, "game.exe");
        assertTrue(d.isPaused());

        // Both sources cleared in one tick
        d.applySmartDisable(false, "explorer.exe");
        assertFalse(d.isPaused());
    }

    // ── AppPrefs key ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("KEY_DIMMER_DISABLE_FULLSCREEN constant has expected value")
    void appPrefs_dimmerDisableFullscreenKey_value() {
        assertEquals("dimmerDisableFullscreen", AppPrefs.KEY_DIMMER_DISABLE_FULLSCREEN);
    }

    @Test
    @DisplayName("KEY_DIMMER_DISABLE_FULLSCREEN can be persisted and read back")
    void appPrefs_dimmerDisableFullscreenKey_persistsAndReads() throws BackingStoreException {
        Preferences prof = Preferences.userRoot().node(TEST_PREFS_ROOT + "/profFs");
        prof.putBoolean(AppPrefs.KEY_DIMMER_DISABLE_FULLSCREEN, false);
        prof.flush();
        assertFalse(prof.getBoolean(AppPrefs.KEY_DIMMER_DISABLE_FULLSCREEN, true));
    }
}
