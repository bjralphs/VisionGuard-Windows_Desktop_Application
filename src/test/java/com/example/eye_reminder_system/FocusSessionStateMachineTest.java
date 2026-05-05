package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * State-machine and profile management tests:
 * <ul>
 * <li>{@link FocusSession} state-machine paths: tick countdown, screen-lock
 * freeze,
 * WORK→BREAK transition with counter increment, BREAK→WORK transition.</li>
 * <li>{@link AppPrefs} profile management: setActiveProfile round-trip,
 * listProfiles sorted order, profile() node non-null, focus-session prefs
 * keys.</li>
 * </ul>
 */
@Tag("focus")
@Tag("unit")
class FocusSessionStateMachineTest {

    // ── FocusSession – setup / teardown ───────────────────────────────────────

    @BeforeEach
    void resetCounterAndLock() {
        // blocksCompleted is now an instance field — each test creates its own
        // FocusSession with a fresh counter. Only the lock supplier needs resetting.
        ScreenLockDetector.lockQuerySupplier = null; // restore real supplier
        ScreenLockDetector.resetCache();
    }

    @AfterEach
    void restoreLockSupplier() {
        ScreenLockDetector.lockQuerySupplier = null;
        ScreenLockDetector.resetCache();
    }

    // ── initStateForTest + accessors ──────────────────────────────────────────

    @Test
    void initStateForTest_work_setsStateAndSeconds() {
        FocusSession fs = new FocusSession();
        fs.initStateForTest(FocusSession.State.WORK, 300);
        assertEquals(FocusSession.State.WORK, fs.getState());
        assertEquals(300, fs.getRemainingSeconds());
    }

    @Test
    void initStateForTest_breakState_setsStateAndSeconds() {
        FocusSession fs = new FocusSession();
        fs.initStateForTest(FocusSession.State.BREAK, 120);
        assertEquals(FocusSession.State.BREAK, fs.getState());
        assertEquals(120, fs.getRemainingSeconds());
    }

    @Test
    void isActive_workState_returnsTrue() {
        FocusSession fs = new FocusSession();
        fs.initStateForTest(FocusSession.State.WORK, 100);
        assertTrue(fs.isActive(), "isActive() must be true when state is WORK");
    }

    @Test
    void isActive_breakState_returnsTrue() {
        FocusSession fs = new FocusSession();
        fs.initStateForTest(FocusSession.State.BREAK, 100);
        assertTrue(fs.isActive(), "isActive() must be true when state is BREAK");
    }

    @Test
    void getRemainingSeconds_decrement_reflects() {
        FocusSession fs = new FocusSession();
        fs.initStateForTest(FocusSession.State.WORK, 10);
        assertEquals(10, fs.getRemainingSeconds());
    }

    // ── tick() countdown ──────────────────────────────────────────────────────

    @Test
    void tick_unlocked_decrementsRemainingSeconds() {
        // Inject unlocked supplier so tick always decrements
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.initStateForTest(FocusSession.State.WORK, 10);
        fs.tick();
        assertEquals(9, fs.getRemainingSeconds(),
                "tick() must decrement remainingSeconds by 1 when screen is unlocked");
    }

    @Test
    void tick_locked_doesNotDecrementRemainingSeconds() {
        // Inject locked supplier — countdown must freeze
        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.initStateForTest(FocusSession.State.WORK, 10);
        fs.tick();
        assertEquals(10, fs.getRemainingSeconds(),
                "tick() must not decrement remainingSeconds while screen is locked");
    }

    @Test
    void tick_multipleTimes_accumulatesDecrement() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.initStateForTest(FocusSession.State.WORK, 5);
        fs.tick();
        fs.tick();
        fs.tick();
        assertEquals(2, fs.getRemainingSeconds(),
                "Three ticks on a 5-second session must yield 2 remaining");
    }

    @Test
    void tick_atZeroAlready_staysAtZero() {
        // remainingSeconds is already 0 (IDLE), tick must not go negative
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        // State IDLE, seconds already 0
        fs.tick();
        assertTrue(fs.getRemainingSeconds() >= 0,
                "remainingSeconds must never go negative");
    }

    @Test
    void tick_withNullCallback_doesNotThrow() {
        // tickCallback is null by default — notifyTick() must be a no-op
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        fs.initStateForTest(FocusSession.State.WORK, 3);
        assertDoesNotThrow(fs::tick,
                "tick() with a null tickCallback must not throw NullPointerException");
    }

    // ── onBlockComplete() — WORK → BREAK transition ───────────────────────────

    @Test
    void tick_workBlockExpires_transitionsToBreak() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        fs.initStateForTest(FocusSession.State.WORK, 1);
        // Tick once: remainingSeconds hits 0 → onBlockComplete() → BREAK
        fs.tick();
        assertEquals(FocusSession.State.BREAK, fs.getState(),
                "A WORK block with 1 second left must transition to BREAK after one tick");
    }

    @Test
    void tick_workBlockExpires_incrementsBlocksCompleted() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setBlocksCompleted(2, LocalDate.now().toString()); // prime the counter on this instance
        fs.setTickCallback(null);
        fs.initStateForTest(FocusSession.State.WORK, 1);
        fs.tick();
        assertEquals(3, fs.getBlocksCompleted(),
                "Completing a WORK block must increment the daily block counter by 1");
    }

    @Test
    void tick_workBlockExpires_breakSecondsSetFromConfig() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setBreakMinutes(3); // 180 seconds
        fs.setTickCallback(null);
        fs.initStateForTest(FocusSession.State.WORK, 1);
        fs.tick();
        assertEquals(3 * 60, fs.getRemainingSeconds(),
                "After WORK→BREAK transition remainingSeconds must equal breakMinutes * 60");
    }

    // ── onBlockComplete() — BREAK → WORK transition ───────────────────────────

    @Test
    void tick_breakBlockExpires_transitionsToWork() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        fs.initStateForTest(FocusSession.State.BREAK, 1);
        fs.tick();
        assertEquals(FocusSession.State.WORK, fs.getState(),
                "A BREAK block with 1 second left must transition back to WORK after one tick");
    }

    @Test
    void tick_breakBlockExpires_doesNotIncrementBlocksCompleted() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setBlocksCompleted(5, LocalDate.now().toString()); // prime the counter on this instance
        fs.setTickCallback(null);
        fs.initStateForTest(FocusSession.State.BREAK, 1);
        fs.tick();
        assertEquals(5, fs.getBlocksCompleted(),
                "Completing a BREAK block must NOT increment the daily block counter");
    }

    @Test
    void tick_breakBlockExpires_workSecondsSetFromConfig() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setWorkMinutes(20); // 1200 seconds
        fs.setTickCallback(null);
        fs.initStateForTest(FocusSession.State.BREAK, 1);
        fs.tick();
        assertEquals(20 * 60, fs.getRemainingSeconds(),
                "After BREAK→WORK transition remainingSeconds must equal workMinutes * 60");
    }

    // ── AppPrefs profile management ───────────────────────────────────────────

    private static final String PROFILE_A = "__focusSessionProfileA__";
    private static final String PROFILE_B = "__focusSessionProfileB__";
    private String savedActiveProfile;

    @BeforeEach
    void saveActiveProfile() {
        savedActiveProfile = AppPrefs.activeProfileName();
        AppPrefs.deleteProfile(PROFILE_A);
        AppPrefs.deleteProfile(PROFILE_B);
    }

    @AfterEach
    void restoreActiveProfile() {
        AppPrefs.deleteProfile(PROFILE_A);
        AppPrefs.deleteProfile(PROFILE_B);
        AppPrefs.setActiveProfile(savedActiveProfile);
    }

    @Test
    void setActiveProfile_roundTrip() {
        AppPrefs.setActiveProfile(PROFILE_A);
        assertEquals(PROFILE_A, AppPrefs.activeProfileName(),
                "activeProfileName() must return the name just set by setActiveProfile()");
    }

    @Test
    void setActiveProfile_then_restoreOriginal() {
        String original = AppPrefs.activeProfileName();
        AppPrefs.setActiveProfile("__temp_phase14__");
        AppPrefs.setActiveProfile(original);
        assertEquals(original, AppPrefs.activeProfileName(),
                "Restoring the original active profile must be reflected immediately");
        AppPrefs.deleteProfile("__temp_phase14__");
    }

    @Test
    void listProfiles_sorted_whenMultipleExist() {
        // Write two profiles so listProfiles() has something to sort
        AppPrefs.profile(PROFILE_B).put("dummy", "1");
        AppPrefs.profile(PROFILE_A).put("dummy", "1");
        String[] profiles = AppPrefs.listProfiles();
        // Both must appear in alphabetical order (since their names have the same
        // prefix
        // and differ only in A/B suffix the sort order is deterministic)
        int idxA = Arrays.asList(profiles).indexOf(PROFILE_A);
        int idxB = Arrays.asList(profiles).indexOf(PROFILE_B);
        assertTrue(idxA >= 0 && idxB >= 0, "Both test profiles must appear in listProfiles()");
        assertTrue(idxA < idxB,
                "listProfiles() must return profiles in alphabetical order (A before B)");
    }

    @Test
    void profile_node_isNonNull() {
        assertNotNull(AppPrefs.profile(PROFILE_A),
                "profile() must return a non-null Preferences node");
    }

    @Test
    void focusPrefKeys_areNonEmpty() {
        // Verify the focus-session key constants are all non-blank
        assertAll(
                () -> assertFalse(AppPrefs.KEY_FOCUS_WORK_MINUTES.isEmpty()),
                () -> assertFalse(AppPrefs.KEY_FOCUS_BREAK_MINUTES.isEmpty()),
                () -> assertFalse(AppPrefs.KEY_FOCUS_BLOCKS_COUNT.isEmpty()),
                () -> assertFalse(AppPrefs.KEY_FOCUS_BLOCKS_DATE.isEmpty()));
    }

    @Test
    void deleteProfile_nonExistent_doesNotThrow() {
        // Deleting a profile that was never created must be silent
        assertDoesNotThrow(
                () -> AppPrefs.deleteProfile("__NonExistent_Phase14__"),
                "deleteProfile() on an unknown profile must not throw");
    }
}
