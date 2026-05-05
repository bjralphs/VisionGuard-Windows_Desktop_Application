package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * v8.2 smart-disable foundations.
 * Covers TODO-86 (AppExemption + AppExemptionList), TODO-87
 * (ForegroundAppDetector
 * pure geometry/matching), and TODO-90 (ScreenDimmer pause-source stack).
 */
@Tag("dimmer")
@Tag("unit")
class AppExemptionTest {

    private static final String TEST_ROOT_PATH = "vg-app-exemption-test";

    @AfterEach
    void cleanup() {
        try {
            Preferences parent = Preferences.userRoot();
            if (parent.nodeExists(TEST_ROOT_PATH)) {
                parent.node(TEST_ROOT_PATH).removeNode();
            }
        } catch (Exception ignored) {
        }
    }

    // ── AppExemption record ───────────────────────────────────────────────────

    @Test
    void appExemption_normalizesExeToLowerCase() {
        AppExemption e = new AppExemption("Notepad.EXE", "Notepad");
        assertEquals("notepad.exe", e.exe());
    }

    @Test
    void appExemption_trimsLabel() {
        AppExemption e = new AppExemption("app.exe", "  My App  ");
        assertEquals("My App", e.label());
    }

    @Test
    void appExemption_nullExeThrows() {
        assertThrows(NullPointerException.class, () -> new AppExemption(null, "label"));
    }

    @Test
    void appExemption_nullLabelThrows() {
        assertThrows(NullPointerException.class, () -> new AppExemption("app.exe", null));
    }

    @Test
    void appExemption_equalityByNormalisedFields() {
        AppExemption a = new AppExemption("code.exe", "VS Code");
        AppExemption b = new AppExemption("CODE.EXE", "VS Code");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    // ── AppExemptionList ──────────────────────────────────────────────────────

    private AppExemptionList newList() {
        return new AppExemptionList(
                Preferences.userRoot().node(TEST_ROOT_PATH + "/" + AppExemptionList.NODE_NAME));
    }

    @Test
    void exemptionList_emptyOnInit() {
        assertTrue(newList().getAll().isEmpty());
    }

    @Test
    void exemptionList_addAndGetAll() {
        AppExemptionList list = newList();
        list.add("game.exe", "My Game");
        List<AppExemption> all = list.getAll();
        assertEquals(1, all.size());
        assertEquals("game.exe", all.get(0).exe());
        assertEquals("My Game", all.get(0).label());
    }

    @Test
    void exemptionList_containsIsCaseInsensitive() {
        AppExemptionList list = newList();
        list.add("eldenring.exe", "ELDEN RING");
        assertTrue(list.contains("EldenRing.EXE"));
        assertTrue(list.contains("eldenring.exe"));
    }

    @Test
    void exemptionList_duplicateAddIsNoOp() {
        AppExemptionList list = newList();
        list.add("app.exe", "App");
        list.add("APP.EXE", "App");
        assertEquals(1, list.getAll().size());
    }

    @Test
    void exemptionList_remove() {
        AppExemptionList list = newList();
        list.add("app.exe", "App");
        list.remove("APP.EXE");
        assertFalse(list.contains("app.exe"));
        assertTrue(list.getAll().isEmpty());
    }

    @Test
    void exemptionList_orderPreserved() {
        AppExemptionList list = newList();
        list.add("alpha.exe", "Alpha");
        list.add("beta.exe", "Beta");
        list.add("gamma.exe", "Gamma");
        List<AppExemption> all = list.getAll();
        assertEquals("alpha.exe", all.get(0).exe());
        assertEquals("beta.exe", all.get(1).exe());
        assertEquals("gamma.exe", all.get(2).exe());
    }

    @Test
    void exemptionList_capEvictsOldest() {
        AppExemptionList list = newList();
        for (int i = 0; i < AppExemptionList.MAX_SIZE; i++) {
            list.add("app" + i + ".exe", "App " + i);
        }
        assertEquals(AppExemptionList.MAX_SIZE, list.getAll().size());
        list.add("overflow.exe", "Overflow");
        List<AppExemption> all = list.getAll();
        assertEquals(AppExemptionList.MAX_SIZE, all.size());
        assertFalse(list.contains("app0.exe"), "Oldest entry should have been evicted");
        assertTrue(list.contains("overflow.exe"), "New entry should be present");
    }

    @Test
    void exemptionList_roundTripPersistence() {
        AppExemptionList list1 = newList();
        list1.add("persist.exe", "Persistent App");
        // Re-open from the same backing node
        AppExemptionList list2 = new AppExemptionList(
                Preferences.userRoot().node(TEST_ROOT_PATH + "/" + AppExemptionList.NODE_NAME));
        assertTrue(list2.contains("persist.exe"));
        assertEquals("Persistent App", list2.getAll().get(0).label());
    }

    // ── ForegroundAppDetector — isFullscreen geometry ────────────────────────

    @Test
    void isFullscreen_exactMatch_returnsTrue() {
        assertTrue(ForegroundAppDetector.isFullscreen(
                0, 0, 1920, 1080,
                0, 0, 1920, 1080));
    }

    @Test
    void isFullscreen_withinTwoPxTolerance_returnsTrue() {
        // Window extends 1 px beyond monitor on every edge (still within 2 px)
        assertTrue(ForegroundAppDetector.isFullscreen(
                -1, -1, 1921, 1081,
                0, 0, 1920, 1080));
    }

    @Test
    void isFullscreen_threePixelInsetOnRight_returnsFalse() {
        // winRight = 1917; monRight - 2 = 1918 → 1917 < 1918 → false
        assertFalse(ForegroundAppDetector.isFullscreen(
                0, 0, 1917, 1080,
                0, 0, 1920, 1080));
    }

    @Test
    void isFullscreen_windowedRect_returnsFalse() {
        assertFalse(ForegroundAppDetector.isFullscreen(
                100, 100, 800, 600,
                0, 0, 1920, 1080));
    }

    // ── ForegroundAppDetector — matchesAny ───────────────────────────────────

    @Test
    void matchesAny_exactMatch_returnsTrue() {
        assertTrue(ForegroundAppDetector.matchesAny(
                "eldenring.exe", List.of("eldenring.exe", "code.exe")));
    }

    @Test
    void matchesAny_caseInsensitive_returnsTrue() {
        assertTrue(ForegroundAppDetector.matchesAny(
                "ELDENRING.EXE", List.of("eldenring.exe")));
    }

    @Test
    void matchesAny_noMatch_returnsFalse() {
        assertFalse(ForegroundAppDetector.matchesAny(
                "notepad.exe", List.of("eldenring.exe", "code.exe")));
    }

    @Test
    void matchesAny_nullExeName_returnsFalse() {
        assertFalse(ForegroundAppDetector.matchesAny(null, List.of("app.exe")));
    }

    @Test
    void matchesAny_emptyList_returnsFalse() {
        assertFalse(ForegroundAppDetector.matchesAny("app.exe", List.of()));
    }

    // ── ScreenDimmer pause-source stack ──────────────────────────────────────

    @Test
    void dimmer_notPausedOnCreation() {
        assertFalse(new ScreenDimmer().isPaused());
    }

    @Test
    void dimmer_activePauseAppNullOnCreation() {
        assertNull(new ScreenDimmer().getActivePauseApp());
    }

    @Test
    void dimmer_pauseWhileFullscreen_isPaused() {
        ScreenDimmer d = new ScreenDimmer();
        d.pauseWhileFullscreen();
        assertTrue(d.isPaused());
    }

    @Test
    void dimmer_twoSourcesRemoveOneStillPaused() {
        ScreenDimmer d = new ScreenDimmer();
        d.pauseWhileFullscreen(); // adds "fullscreen"
        d.pauseForApp("game.exe"); // adds "app:game.exe"
        d.resumeFromFullscreen(); // removes "fullscreen" only
        assertTrue(d.isPaused(), "app source should keep dimmer paused");
    }

    @Test
    void dimmer_removeAllSourcesNotPaused() {
        ScreenDimmer d = new ScreenDimmer();
        d.pauseWhileFullscreen();
        d.pauseForApp("game.exe");
        d.resumeFromFullscreen();
        d.resumeFromApp();
        assertFalse(d.isPaused());
    }

    @Test
    void dimmer_getActivePauseAppReturnsNormalisedName() {
        ScreenDimmer d = new ScreenDimmer();
        d.pauseForApp("EldenRing.exe");
        assertEquals("eldenring.exe", d.getActivePauseApp());
    }

    @Test
    void dimmer_pauseForAppReplacesOldAppSource() {
        ScreenDimmer d = new ScreenDimmer();
        d.pauseForApp("game1.exe");
        d.pauseForApp("game2.exe");
        assertEquals("game2.exe", d.getActivePauseApp());
    }

    @Test
    void dimmer_isEnabledUnaffectedByPauseSources() {
        ScreenDimmer d = new ScreenDimmer();
        d.setEnabled(true);
        d.pauseWhileFullscreen();
        assertTrue(d.isEnabled(), "isEnabled should not be affected by pause sources");
        assertTrue(d.isPaused());
    }

    // ── AppPrefs key presence ─────────────────────────────────────────────────

    @Test
    void appPrefs_disableFullscreenKeyExists() {
        assertEquals("dimmerDisableFullscreen", AppPrefs.KEY_DIMMER_DISABLE_FULLSCREEN);
    }
}
