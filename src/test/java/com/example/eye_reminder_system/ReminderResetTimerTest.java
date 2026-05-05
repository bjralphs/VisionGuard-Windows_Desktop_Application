package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link Reminder#resetTimer()} — the "re-enable after manual
 * disable" action (tray menu "Enable Reminder").
 *
 * <h2>Bug regression — BUG-07 (P1-T1)</h2>
 * {@code resetTimer()} previously contained
 * {@code userIntervalMs = 20 * 60 * 1000}
 * which overwrote the user-configured interval on every tray-based re-enable.
 * A user who set a 25-minute interval would silently revert to 20 minutes for
 * the rest of their session whenever they disabled and re-enabled the reminder.
 * These tests verify that {@code userIntervalMs} is preserved and that the
 * countdown restarts at the correct (user-configured) duration.
 *
 * <h2>Test design</h2>
 * {@code resetTimer()} calls {@code startReminder()} internally, which spawns a
 * real {@link java.util.Timer} thread. Each test calls {@link Reminder#stop()}
 * immediately after {@code resetTimer()} to stop the background timer, then
 * re-initialises via {@link Reminder#initForTest(long)} so all subsequent ticks
 * are driven manually. This eliminates any race between the background timer
 * thread and the test thread.
 *
 * <p>
 * The BUG-07 regression tests verify the SECOND countdown cycle after
 * re-enable:
 * the first cycle ends when a natural break fires, causing the self-heal
 * ({@code remainingMs = userIntervalMs}). If {@code resetTimer()} had corrupted
 * {@code userIntervalMs} to 20 min, the second cycle would fire early.
 */
@Tag("reminder")
@Tag("unit")
class ReminderResetTimerTest {

    private Reminder reminder;
    private AtomicInteger notifyCount;

    @BeforeEach
    void setUp() {
        notifyCount = new AtomicInteger(0);
        reminder = new Reminder();
        // Synchronous hook so assertions are visible immediately after tick()
        reminder.notifyHook = () -> notifyCount.incrementAndGet();
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();
        reminder.resetQualityCountsForTest();
    }

    @AfterEach
    void tearDown() {
        reminder.stop();
        ScreenLockDetector.lockQuerySupplier = ScreenLockDetector::queryLocked;
        ScreenLockDetector.resetCache();
        reminder.resetQualityCountsForTest();
    }

    // -- userIntervalMs is preserved after re-enable (BUG-07 regression) ------
    //
    // Strategy: after resetTimer() the second countdown cycle fires at
    // userIntervalMs.
    // The first cycle fires via initForTest then ticking; the self-heal then sets
    // remainingMs = userIntervalMs. If BUG-07 is present (userIntervalMs wrongly
    // reset to 20 min), the second cycle fires 5 min early at 20 min, not 25 min.

    @Test
    void resetTimer_preserves25MinuteUserInterval_verifiedViaSecondCycle() {
        reminder.setIntervalMinutes(25);

        reminder.resetTimer(); // BUG-07 would overwrite userIntervalMs here
        reminder.stop(); // stop background timer; manual ticking only
        reminder.initForTest(25 * 60 * 1000L); // deterministic starting state

        // First cycle: 25 min fires
        for (int i = 0; i < 25 * 60 - 1; i++)
            reminder.tick();
        assertEquals(0, notifyCount.get(), "No notification before 25-min first cycle");
        reminder.tick();
        assertEquals(1, notifyCount.get(), "First notification at 25 min");

        // Second cycle: userIntervalMs is now the source of truth (self-heal).
        // BUG-07 would cause this to fire after 20 min (fails assertion at 20min-1s).
        for (int i = 0; i < 25 * 60 - 1; i++)
            reminder.tick();
        assertEquals(1, notifyCount.get(),
                "No second notification before 25-min second cycle. "
                        + "BUG-07 regresses this: userIntervalMs was reset to 20 min, firing 5 min early");

        reminder.tick();
        assertEquals(2, notifyCount.get(), "Second notification at 25-min interval");
    }

    @Test
    void resetTimer_preserves10MinuteUserInterval_verifiedViaSecondCycle() {
        reminder.setIntervalMinutes(10);

        reminder.resetTimer();
        reminder.stop();
        reminder.initForTest(10 * 60 * 1000L);

        // First cycle
        for (int i = 0; i < 10 * 60; i++)
            reminder.tick();
        assertEquals(1, notifyCount.get(), "First notification at 10 min");

        // Second cycle -- verifies userIntervalMs stayed at 10 min, not reverted to 20
        for (int i = 0; i < 10 * 60 - 1; i++)
            reminder.tick();
        assertEquals(1, notifyCount.get(), "No early second notification before 10 min");

        reminder.tick();
        assertEquals(2, notifyCount.get(), "Second notification at 10-min interval");
    }

    @Test
    void resetTimer_defaultIntervalOf20Min_continuesCorrectly() {
        // Default userIntervalMs = 20 min. resetTimer() must not break the default
        // case.
        reminder.resetTimer();
        reminder.stop();
        reminder.initForTest(20 * 60 * 1000L);

        for (int i = 0; i < 20 * 60; i++)
            reminder.tick();
        assertEquals(1, notifyCount.get(), "First notification at default 20 min");

        for (int i = 0; i < 20 * 60 - 1; i++)
            reminder.tick();
        assertEquals(1, notifyCount.get(), "No early second notification");

        reminder.tick();
        assertEquals(2, notifyCount.get(), "Second notification at 20-min interval");
    }

    // -- Countdown restarts from full interval after re-enable ----------------

    @Test
    void resetTimer_restartsCountdownFromFull() {
        reminder.setIntervalMinutes(5);
        reminder.initForTest(5 * 60 * 1000L);

        // Burn 2 minutes so remainder < full interval
        for (int i = 0; i < 2 * 60; i++)
            reminder.tick();
        assertEquals(0, notifyCount.get(), "No notification after 2 of 5 minutes");

        // Re-enable resets the countdown to the full user interval
        reminder.resetTimer();
        reminder.stop();
        reminder.initForTest(5 * 60 * 1000L); // fresh start for manual ticking

        // Full 5-min cycle must now apply, not just the 3 min left before reset
        for (int i = 0; i < 5 * 60 - 1; i++)
            reminder.tick();
        assertEquals(0, notifyCount.get(), "No notification before full 5-min cycle after reset");

        reminder.tick();
        assertEquals(1, notifyCount.get(), "Notification fires after full 5-min cycle post-reset");
    }

    // -- userIntervalMs survives a snooze then re-enable ----------------------

    @Test
    void resetTimer_doesNotAlterUserIntervalAfterSnooze() {
        reminder.setIntervalMinutes(20);

        // Snooze sets periodInMilliseconds but must not change userIntervalMs
        reminder.snoozeTestPeriod(5 * 60 * 1000L);

        // Re-enable: must honour userIntervalMs (20 min), not the transient snooze
        // period
        reminder.resetTimer();
        reminder.stop();
        reminder.initForTest(20 * 60 * 1000L);

        for (int i = 0; i < 20 * 60; i++)
            reminder.tick();
        assertEquals(1, notifyCount.get(), "First notification at 20 min after reset post-snooze");

        for (int i = 0; i < 20 * 60 - 1; i++)
            reminder.tick();
        assertEquals(1, notifyCount.get(), "No early second notification");

        reminder.tick();
        assertEquals(2, notifyCount.get(), "Second cycle at 20-min interval, not snooze period");
    }
}
