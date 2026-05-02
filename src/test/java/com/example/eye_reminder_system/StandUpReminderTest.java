package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@Tag("reminder")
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
        assertTrue(StandUpReminder.getCount() >= 0,
                "Stand-up count must never be negative");
    }

    @Test
    void resetCountIfNewDay_doesNotThrow() {
        assertDoesNotThrow(StandUpReminder::resetCountIfNewDay);
    }

    @Test
    void fire_skipsCountIfScreenIsLocked() {
        // Inject a supplier that reports "screen locked" so fire() must return early
        // without touching the count.
        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();

        int before = StandUpReminder.getCount();
        new StandUpReminder().fire();
        int after = StandUpReminder.getCount();

        assertEquals(before, after,
                "fire() must not increment the count when the screen is locked");
    }
}
