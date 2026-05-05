package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless tests for the 10-minute screen-lock stretch credit (TODO-93).
 *
 * <p>
 * The lock supplier and notify hook are injected so no real timer,
 * system tray, or JavaFX runtime is needed.
 */
@Tag("reminder")
@Tag("unit")
class LockStretchTest {

    private Reminder reminder;
    private boolean locked;
    private int notifyCount;

    @BeforeEach
    void setUp() {
        reminder = new Reminder();
        reminder.initForTest(20 * 60 * 1000L); // 20-min interval
        // Replace notify hook so no Platform/toast calls fire
        reminder.notifyHook = () -> notifyCount++;
        locked = false;
        notifyCount = 0;
        // fresh Reminder instance starts with all counters at zero — no reset needed
        // Inject lock supplier and clear the 30-second cache so changes take effect
        // immediately
        ScreenLockDetector.lockQuerySupplier = () -> locked;
        ScreenLockDetector.resetCache();
    }

    /** Convenience: changes the lock state AND invalidates the 30-second cache. */
    private void setLocked(boolean state) {
        locked = state;
        ScreenLockDetector.resetCache();
    }

    @AfterEach
    void tearDown() {
        ScreenLockDetector.lockQuerySupplier = ScreenLockDetector::queryLocked;
    }

    // ── Lock-stretch credit ───────────────────────────────────────────────────

    @Test
    void noStretchBelow10Min() {
        setLocked(true);
        // 599 locked ticks — just under the 10-min threshold
        for (int i = 0; i < 599; i++)
            reminder.tick();
        assertFalse(reminder.lockCreditApplied, "credit must not apply before 600 s");
        assertFalse(reminder.lockCreditPending, "pending flag must remain false");
    }

    @Test
    void stretchAppliedAt10Min() {
        setLocked(true);
        long rBefore = reminder.getRemainder(); // = userIntervalMs after initForTest
        for (int i = 0; i < 600; i++)
            reminder.tick();
        assertTrue(reminder.lockCreditApplied, "credit must be applied at 600 s");
        assertTrue(reminder.lockCreditPending, "pending flag must be set");
        assertEquals(rBefore + 5L * 60 * 1000, reminder.getRemainder(),
                "remainingMs must increase by exactly 5 min");
    }

    @Test
    void stretchCappedAt2xUserInterval() {
        // Use a 2-minute user interval so the 5-min credit hits the cap.
        // initForTest resets remainingMs = userIntervalMs = 2 min.
        reminder.initForTest(2 * 60 * 1000L);
        setLocked(true);
        for (int i = 0; i < 600; i++)
            reminder.tick();
        // Cap is 2 × 2min = 4min; remainingMs was 2min + 5min stretch → capped at 4min
        assertEquals(4L * 60 * 1000, reminder.getRemainder(),
                "remainingMs must be capped at 2 × userIntervalMs");
    }

    @Test
    void stretchAppliedOncePerLockEvent() {
        setLocked(true);
        for (int i = 0; i < 1200; i++)
            reminder.tick(); // 20 min locked
        assertTrue(reminder.lockCreditApplied);
        // remainingMs should not have grown beyond the one-time stretch
        long expected = Math.min(
                20L * 60 * 1000 + 5L * 60 * 1000,
                2 * 20L * 60 * 1000);
        assertEquals(expected, reminder.getRemainder(),
                "stretch must be applied exactly once per lock event");
    }

    @Test
    void countersResetOnUnlock() {
        setLocked(true);
        for (int i = 0; i < 600; i++)
            reminder.tick(); // get credit applied
        assertTrue(reminder.lockCreditApplied);
        assertEquals(600, reminder.consecutiveLockedSeconds);

        setLocked(false);
        reminder.tick(); // first unlocked tick
        assertEquals(0, reminder.consecutiveLockedSeconds, "consecutiveLockedSeconds must reset");
        assertFalse(reminder.lockCreditApplied, "lockCreditApplied must reset");
        // lockCreditPending must survive the unlock so the next break is classified
        // correctly
        assertTrue(reminder.lockCreditPending, "lockCreditPending must survive unlock");
    }

    @Test
    void lockCreditPendingClearedWhenBreakFires() {
        setLocked(true);
        for (int i = 0; i < 600; i++)
            reminder.tick();
        assertTrue(reminder.lockCreditPending);

        // Unlock and reset to a 1-second interval so one tick fires the break
        setLocked(false);
        reminder.initForTest(1000L);
        reminder.notifyHook = () -> notifyCount++;
        reminder.lockCreditPending = true; // survives initForTest (instance field)
        reminder.tick();

        assertFalse(reminder.lockCreditPending, "pending flag must clear after break fires");
        assertEquals(1, notifyCount);
    }

    // ── No stretch when lock is < 10 min ─────────────────────────────────────

    @Test
    void shortLockThenUnlockNoCredit() {
        setLocked(true);
        for (int i = 0; i < 300; i++)
            reminder.tick(); // 5 min
        setLocked(false);
        reminder.tick(); // unlock
        assertEquals(0, reminder.consecutiveLockedSeconds);
        assertFalse(reminder.lockCreditApplied);
        assertFalse(reminder.lockCreditPending);
    }
}
