package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ScreenLockDetector} and its wiring into feature timers.
 *
 * <p>
 * All tests inject a simulated lock state via
 * {@link ScreenLockDetector#lockQuerySupplier}
 * so no real OS process is spawned during CI runs. The supplier and cache are
 * restored to their defaults in {@code @BeforeEach} / {@code @AfterEach}.
 */
@Tag("platform")
class ScreenLockDetectorTest {

    @BeforeEach
    @AfterEach
    void restoreDefaults() {
        ScreenLockDetector.lockQuerySupplier = ScreenLockDetector::queryLocked;
        ScreenLockDetector.resetCache();
    }

    // ── Core API ──────────────────────────────────────────────────────────────

    @Test
    void isLocked_neverThrows() {
        assertDoesNotThrow(() -> ScreenLockDetector.isLocked(),
                "isLocked() must never throw on any platform");
    }

    @Test
    void queryLocked_neverThrows() {
        assertDoesNotThrow(() -> ScreenLockDetector.queryLocked(),
                "queryLocked() must never throw even if tasklist.exe is unavailable");
    }

    @Test
    void isLocked_stableUnderRapidCalls() {
        // Call 50 times without resetting the cache — must never throw
        for (int i = 0; i < 50; i++) {
            assertDoesNotThrow(() -> ScreenLockDetector.isLocked());
        }
    }

    // ── Supplier injection ────────────────────────────────────────────────────

    @Test
    void supplierInjection_lockedTrue_returnsTrue() {
        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();
        assertTrue(ScreenLockDetector.isLocked(),
                "isLocked() must honour injected supplier returning true");
    }

    @Test
    void supplierInjection_lockedFalse_returnsFalse() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();
        assertFalse(ScreenLockDetector.isLocked(),
                "isLocked() must honour injected supplier returning false");
    }

    @Test
    void resetCache_allowsSupplierChangeToTakeEffect() {
        // Prime cache with 'locked'
        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();
        assertTrue(ScreenLockDetector.isLocked());

        // Swap supplier and expire cache — new value must be visible
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();
        assertFalse(ScreenLockDetector.isLocked(),
                "After resetCache() the updated supplier value must be returned");
    }

    @Test
    void cache_preventsImmediateSupplierChange() {
        // Prime cache with 'locked'
        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();
        assertTrue(ScreenLockDetector.isLocked()); // primes cache

        // Swap supplier WITHOUT resetting cache — cached value must persist
        ScreenLockDetector.lockQuerySupplier = () -> false;
        assertTrue(ScreenLockDetector.isLocked(),
                "Without resetCache() the cached value must be preserved");
    }

    // ── FocusSession tick wiring ──────────────────────────────────────────────

    @Test
    void focusSession_tick_freezesCountdownWhenLocked() {
        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.initStateForTest(FocusSession.State.WORK, 100);
        fs.tick(); // should be a no-op while locked

        assertEquals(100, fs.getRemainingSeconds(),
                "Countdown must not decrement while the screen is locked");
    }

    @Test
    void focusSession_tick_decrementsWhenUnlocked() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.initStateForTest(FocusSession.State.WORK, 100);
        fs.tick();

        assertEquals(99, fs.getRemainingSeconds(),
                "Countdown must decrement normally when the screen is unlocked");
    }

    // ── StandUpReminder fire() wiring ─────────────────────────────────────────

    @Test
    void standUp_fire_doesNotIncrementCountWhenLocked() {
        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();

        StandUpReminder reminder = new StandUpReminder();
        int countBefore = StandUpReminder.getCount();
        reminder.fire(); // guarded by isLocked() — must return early

        assertEquals(countBefore, StandUpReminder.getCount(),
                "Stand-up count must not increment while the screen is locked");
    }
}
