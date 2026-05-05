package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@Tag("reminder")
@Tag("unit")
class StandUpReminderTest {

    @BeforeEach
    @AfterEach
    void restoreLockSupplier() {
        ScreenLockDetector.lockQuerySupplier = ScreenLockDetector::queryLocked;
        ScreenLockDetector.resetCache();
    }

    @Test
    void defaultInterval_is60min() {
        // periodInMilliseconds is private; verify via reflection.
        StandUpReminder r = new StandUpReminder();
        try {
            var f = StandUpReminder.class.getDeclaredField("periodInMilliseconds");
            f.setAccessible(true);
            long ms = (long) f.get(r);
            assertEquals(60L * 60 * 1000, ms, "Default period must be 60 minutes in milliseconds");
        } catch (ReflectiveOperationException e) {
            fail("Could not read periodInMilliseconds via reflection: " + e.getMessage());
        }
    }

    @Test
    void isEnabled_defaultsToTrue() {
        StandUpReminder r = new StandUpReminder();
        assertTrue(r.isEnabled(), "StandUpReminder must be enabled by default");
    }

    @Test
    void setEnabled_false_disables() {
        StandUpReminder r = new StandUpReminder();
        r.setEnabled(false);
        assertFalse(r.isEnabled());
    }

    @Test
    void setEnabled_true_enables() {
        StandUpReminder r = new StandUpReminder();
        r.setEnabled(false);
        r.setEnabled(true);
        assertTrue(r.isEnabled());
    }

    @Test
    void setIntervalMinutes_doesNotThrow() {
        StandUpReminder r = new StandUpReminder();
        assertDoesNotThrow(() -> r.setIntervalMinutes(30));
        assertDoesNotThrow(() -> r.setIntervalMinutes(120));
        assertDoesNotThrow(() -> r.setIntervalMinutes(15));
    }

    @Test
    void stop_whenNotStarted_doesNotThrow() {
        StandUpReminder r = new StandUpReminder();
        assertDoesNotThrow(r::stop);
    }

    @Test
    void stop_afterStart_doesNotThrow() {
        StandUpReminder r = new StandUpReminder();
        r.setIntervalMinutes(120); // long interval so it doesn't actually fire
        r.start();
        assertDoesNotThrow(r::stop);
    }

    @Test
    void getCount_isNonNegative() {
        assertTrue(new StandUpReminder().getCount() >= 0,
                "Stand-up count must never be negative");
    }

    @Test
    void resetCountIfNewDay_doesNotThrow() {
        assertDoesNotThrow(() -> new StandUpReminder().resetCountIfNewDay());
    }

    @Test
    void fire_skipsCountIfScreenIsLocked() {
        // Inject a supplier that reports "screen locked" so fire() must return early
        // without touching the count.
        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();

        StandUpReminder r = new StandUpReminder();
        int before = r.getCount();
        r.fire();
        int after = r.getCount();

        assertEquals(before, after,
                "fire() must not increment the count when the screen is locked");
    }

    // ── BUG-02 regression: per-instance isolation (counters are no longer static)
    // ──────

    @Test
    void getCount_twoInstances_areIndependent() {
        // BUG-02 regression guard: standUpCount is now an instance field, not static.
        // Directly manipulate r1's counter via reflection (same pattern as
        // defaultInterval_is60min) so we avoid calling fire() which requires
        // the JavaFX toolkit in the non-locked path.
        StandUpReminder r1 = new StandUpReminder();
        StandUpReminder r2 = new StandUpReminder();

        try {
            var f = StandUpReminder.class.getDeclaredField("standUpCount");
            f.setAccessible(true);
            f.setInt(r1, 5); // prime r1's counter to 5
        } catch (ReflectiveOperationException e) {
            fail("Could not set standUpCount via reflection: " + e.getMessage());
        }

        assertEquals(5, r1.getCount(),
                "BUG-02 regression: r1.getCount() must reflect its own instance counter");
        assertEquals(0, r2.getCount(),
                "BUG-02 regression: r2.getCount() must be 0 \u2014 unaffected by r1's counter");
    }

    @Test
    void resetCountIfNewDay_perInstance_doesNotAffectOtherInstances() {
        StandUpReminder r1 = new StandUpReminder();
        StandUpReminder r2 = new StandUpReminder();

        // Both start with today's date; calling resetCountIfNewDay on r1 is a no-op
        // for today (date matches). Verify r2 is still independent.
        r1.resetCountIfNewDay();
        assertEquals(0, r1.getCount(), "resetCountIfNewDay no-op for today: count stays 0");
        assertEquals(0, r2.getCount(), "r2 count unaffected by r1.resetCountIfNewDay()");
    }
}
