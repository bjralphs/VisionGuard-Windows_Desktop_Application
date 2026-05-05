package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * v8.2 edge-case &amp; boundary coverage.
 *
 * <p>
 * Covers scenarios not already exercised by AppExemptionTest or
 * FullscreenAutoPauseTest:
 * manual pause source, resume idempotency, {@code applySmartDisable} null/empty
 * foreground, {@link AppExemptionList} remove-non-existent and mutability
 * guard,
 * {@link AppExemption} blank-validation, and {@link ForegroundAppDetector}
 * geometry boundary cases.
 *
 * <p>
 * All tests are headless — no JavaFX toolkit required.
 */
@Tag("dimmer")
@Tag("unit")
@DisplayName("Smart Disable Edge Cases – v8.2 edge-case & boundary coverage")
class SmartDisableEdgeCasesTest {

    private static final String TEST_PREFS_ROOT = "vg-smart-disable-test";

    @AfterEach
    void cleanupPrefs() throws BackingStoreException {
        Preferences root = Preferences.userRoot();
        if (root.nodeExists(TEST_PREFS_ROOT)) {
            root.node(TEST_PREFS_ROOT).removeNode();
        }
    }

    // ── ScreenDimmer: manual pause source ────────────────────────────────────

    @Test
    @DisplayName("pauseFor(n) adds the manual pause source")
    void dimmer_pauseFor_addsPauseSource() {
        ScreenDimmer d = new ScreenDimmer();
        d.pauseFor(5); // scheduler is null — auto-remove is not scheduled
        assertTrue(d.isPaused());
    }

    @Test
    @DisplayName("pauseFor(n) does not alter isEnabled()")
    void dimmer_pauseFor_doesNotAffectIsEnabled() {
        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.pauseFor(10);
        assertTrue(d.isEnabled(), "isEnabled must remain true while manually paused");
        assertTrue(d.isPaused());
    }

    @Test
    @DisplayName("Calling pauseFor twice keeps the dimmer paused")
    void dimmer_pauseFor_repeatedCall_remainsPaused() {
        ScreenDimmer d = new ScreenDimmer();
        d.pauseFor(1);
        d.pauseFor(2);
        assertTrue(d.isPaused());
    }

    // ── ScreenDimmer: resume idempotency ─────────────────────────────────────

    @Test
    @DisplayName("resumeFromApp() on a non-paused dimmer does not throw")
    void dimmer_resumeFromApp_whenNotPaused_noThrow() {
        ScreenDimmer d = new ScreenDimmer();
        assertDoesNotThrow(d::resumeFromApp);
        assertFalse(d.isPaused());
    }

    @Test
    @DisplayName("resumeFromFullscreen() on a non-paused dimmer does not throw")
    void dimmer_resumeFromFullscreen_whenNotPaused_noThrow() {
        ScreenDimmer d = new ScreenDimmer();
        assertDoesNotThrow(d::resumeFromFullscreen);
        assertFalse(d.isPaused());
    }

    @Test
    @DisplayName("resumeFromApp() after pauseForApp clears getActivePauseApp()")
    void dimmer_resumeFromApp_clearsActivePauseApp() {
        ScreenDimmer d = new ScreenDimmer();
        d.pauseForApp("vlc.exe");
        assertNotNull(d.getActivePauseApp());
        d.resumeFromApp();
        assertNull(d.getActivePauseApp(),
                "getActivePauseApp() must return null after resumeFromApp()");
        assertFalse(d.isPaused());
    }

    // ── applySmartDisable: null / blank foreground exe ───────────────────────

    @Test
    @DisplayName("applySmartDisable with null foreground exe does not pause for app")
    void applySmartDisable_nullForeground_withExemptionList_noAppPause() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael1");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("game.exe", "My Game");

        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.setExemptionList(ael);
        d.applySmartDisable(false, null); // foreground exe unknown

        assertNull(d.getActivePauseApp());
        assertFalse(d.isPaused());
    }

    @Test
    @DisplayName("applySmartDisable with empty-string foreground exe does not pause for app")
    void applySmartDisable_emptyForeground_withExemptionList_noAppPause() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael2");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("game.exe", "My Game");

        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.setExemptionList(ael);
        d.applySmartDisable(false, "");

        assertNull(d.getActivePauseApp());
        assertFalse(d.isPaused());
    }

    @Test
    @DisplayName("applySmartDisable resumes app source when foreground becomes null")
    void applySmartDisable_thenNullForeground_resumesApp() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael3");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("vlc.exe", "VLC");

        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.setExemptionList(ael);

        // Tick 1: exempt app is foreground → paused
        d.applySmartDisable(false, "vlc.exe");
        assertTrue(d.isPaused());
        assertEquals("vlc.exe", d.getActivePauseApp());

        // Tick 2: could not determine foreground exe → resume
        d.applySmartDisable(false, null);
        assertFalse(d.isPaused());
        assertNull(d.getActivePauseApp());
    }

    // ── AppExemptionList: remove edge cases ──────────────────────────────────

    @Test
    @DisplayName("remove() of unknown exe does not throw")
    void exemptionList_removeNonExistent_noThrow() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael4");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("notepad.exe", "Notepad");
        assertDoesNotThrow(() -> ael.remove("unknown.exe"));
    }

    @Test
    @DisplayName("remove() of unknown exe leaves the list unchanged")
    void exemptionList_removeNonExistent_listUnchanged() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael5");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("notepad.exe", "Notepad");
        ael.remove("unknown.exe");
        assertEquals(1, ael.getAll().size());
        assertTrue(ael.contains("notepad.exe"));
    }

    @Test
    @DisplayName("getAll() returns an unmodifiable list")
    void exemptionList_getAllIsUnmodifiable() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael6");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("app.exe", "App");
        List<AppExemption> snapshot = ael.getAll();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.add(
                new AppExemption("extra.exe", "Extra")));
    }

    @Test
    @DisplayName("add/remove middle entry preserves remaining order")
    void exemptionList_addRemoveMiddle_orderConsistent() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael7");
        AppExemptionList ael = new AppExemptionList(node);
        ael.add("alpha.exe", "Alpha");
        ael.add("beta.exe", "Beta");
        ael.add("gamma.exe", "Gamma");
        ael.remove("beta.exe");
        List<AppExemption> all = ael.getAll();
        assertEquals(2, all.size());
        assertEquals("alpha.exe", all.get(0).exe());
        assertEquals("gamma.exe", all.get(1).exe());
    }

    @Test
    @DisplayName("contains() on an empty list returns false")
    void exemptionList_containsOnEmptyList_returnsFalse() {
        Preferences node = Preferences.userRoot().node(TEST_PREFS_ROOT + "/ael8");
        AppExemptionList ael = new AppExemptionList(node);
        assertFalse(ael.contains("anything.exe"));
    }

    // ── AppExemption: blank validation ───────────────────────────────────────

    @Test
    @DisplayName("AppExemption rejects blank (whitespace-only) exe")
    void appExemption_blankExeThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> new AppExemption("   ", "My App"));
    }

    @Test
    @DisplayName("AppExemption rejects blank (whitespace-only) label")
    void appExemption_blankLabelThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> new AppExemption("app.exe", "   "));
    }

    // ── ForegroundAppDetector: geometry boundary cases ───────────────────────

    @Test
    @DisplayName("isFullscreen: window inset exactly 2 px on all edges returns true")
    void isFullscreen_exactlyTwoPxInset_allEdges_returnsTrue() {
        // Monitor: 0,0 → 1920,1080; Window: 2,2 → 1918,1078
        // Left: 2 <= 0+2 ✓ Top: 2 <= 0+2 ✓
        // Right: 1918 >= 1920-2 ✓ Bottom: 1078 >= 1080-2 ✓
        assertTrue(ForegroundAppDetector.isFullscreen(
                2, 2, 1918, 1078,
                0, 0, 1920, 1080));
    }

    @Test
    @DisplayName("isFullscreen: window inset 3 px on bottom edge returns false")
    void isFullscreen_threePxInsetBottom_returnsFalse() {
        // Bottom: 1077 < 1080-2=1078 → false
        assertFalse(ForegroundAppDetector.isFullscreen(
                0, 0, 1920, 1077,
                0, 0, 1920, 1080));
    }

    @Test
    @DisplayName("isFullscreen: negative-origin multi-monitor returns true for fullscreen")
    void isFullscreen_negativeMonitorOrigin_returnsTrue() {
        // Secondary monitor at x=-1920; window covers it exactly
        assertTrue(ForegroundAppDetector.isFullscreen(
                -1920, 0, 0, 1080,
                -1920, 0, 0, 1080));
    }

    @Test
    @DisplayName("matchesAny with null collection returns false")
    void matchesAny_nullCollection_returnsFalse() {
        assertFalse(ForegroundAppDetector.matchesAny("app.exe", null));
    }
}
