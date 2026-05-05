package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the work-hours gate in {@link Reminder#tick()} (TODO-92)
 * and the manual-reset feature {@link Reminder#resetTimerToUserInterval()}
 * (TODO-95).
 *
 * <p>
 * Tests override {@link Reminder#clockSupplier} with a fixed {@link LocalTime}
 * to control the gate without depending on the real wall clock. All tests use
 * {@link Reminder#initForTest(long)} to configure the reminder headlessly.
 *
 * <p>
 * Lock state is neutralised via {@link ScreenLockDetector#lockQuerySupplier}
 * so screen-lock behaviour does not interfere with work-hours assertions.
 */
@Tag("reminder")
@Tag("unit")
class WorkHoursGateTest {

    private static final long INTERVAL_MS = 3_000L; // 3 s — fast for tests
    private static final LocalTime WORK_START = LocalTime.of(9, 0);
    private static final LocalTime WORK_END = LocalTime.of(18, 0);

    private Reminder reminder;
    private AtomicInteger notifyCount;
    private Supplier<Boolean> savedLockSupplier;
    private Supplier<LocalTime> savedClockSupplier;

    @BeforeEach
    void setUp() {
        savedLockSupplier = ScreenLockDetector.lockQuerySupplier;
        savedClockSupplier = Reminder.clockSupplier;
        ScreenLockDetector.lockQuerySupplier = () -> false; // always unlocked
        ScreenLockDetector.resetCache();

        notifyCount = new AtomicInteger(0);
        reminder = new Reminder();
        reminder.notifyHook = notifyCount::incrementAndGet;
        reminder.initForTest(INTERVAL_MS);
    }

    @AfterEach
    void tearDown() {
        ScreenLockDetector.lockQuerySupplier = savedLockSupplier;
        Reminder.clockSupplier = savedClockSupplier;
        ScreenLockDetector.resetCache();
    }

    // ── Gate disabled (default) ───────────────────────────────────────────────

    @Test
    void gateDisabled_notificationsFireNormally() {
        // No setWorkHours call → gate off by default
        reminder.tick();
        reminder.tick();
        reminder.tick(); // 3 s interval exhausted → fire
        assertEquals(1, notifyCount.get(),
                "Gate disabled: notification must fire at the end of the countdown");
    }

    @Test
    void gateDisabled_outsideWorkHoursStateFalse() {
        Reminder.clockSupplier = () -> LocalTime.of(3, 0); // deep night, but gate is off
        reminder.tick();
        assertFalse(reminder.isOutsideWorkHours(),
                "Gate disabled: outsideWorkHoursState must always be false");
    }

    // ── Outside work hours ────────────────────────────────────────────────────

    @Test
    void outsideHours_beforeStart_notificationSuppressed() {
        reminder.setWorkHours(true, WORK_START, WORK_END);
        Reminder.clockSupplier = () -> LocalTime.of(8, 59); // just before 09:00
        for (int i = 0; i < 5; i++)
            reminder.tick();
        assertEquals(0, notifyCount.get(),
                "Before work start: notification must be suppressed");
    }

    @Test
    void outsideHours_afterEnd_notificationSuppressed() {
        reminder.setWorkHours(true, WORK_START, WORK_END);
        Reminder.clockSupplier = () -> LocalTime.of(20, 0); // well after 18:00
        for (int i = 0; i < 5; i++)
            reminder.tick();
        assertEquals(0, notifyCount.get(),
                "After work end: notification must be suppressed");
    }

    @Test
    void outsideHours_countdownRemainsAtFullInterval() {
        reminder.setWorkHours(true, WORK_START, WORK_END);
        Reminder.clockSupplier = () -> LocalTime.of(22, 30);
        reminder.tick(); // should not decrement — should reset to full
        assertEquals(INTERVAL_MS, reminder.getRemainder(),
                "Outside hours: remainingMs must be held at userIntervalMs each tick");
    }

    @Test
    void outsideHours_stateIsTrue() {
        reminder.setWorkHours(true, WORK_START, WORK_END);
        Reminder.clockSupplier = () -> LocalTime.of(6, 0);
        reminder.tick();
        assertTrue(reminder.isOutsideWorkHours(),
                "Outside hours: outsideWorkHoursState must be true");
    }

    // ── Inside work hours ─────────────────────────────────────────────────────

    @Test
    void insideHours_notificationsFireNormally() {
        reminder.setWorkHours(true, WORK_START, WORK_END);
        Reminder.clockSupplier = () -> LocalTime.of(14, 0); // mid-day
        reminder.tick();
        reminder.tick();
        reminder.tick(); // exhaust 3 s interval
        assertEquals(1, notifyCount.get(),
                "Inside hours: notification must fire at the end of the countdown");
    }

    @Test
    void insideHours_stateIsFalse() {
        reminder.setWorkHours(true, WORK_START, WORK_END);
        Reminder.clockSupplier = () -> LocalTime.of(12, 0);
        reminder.tick();
        assertFalse(reminder.isOutsideWorkHours(),
                "Inside hours: outsideWorkHoursState must be false");
    }

    // ── Boundary conditions ───────────────────────────────────────────────────

    @Test
    void atExactStartTime_isInsideHours() {
        // 09:00.isBefore(09:00) == false → inside hours (inclusive start)
        reminder.setWorkHours(true, WORK_START, WORK_END);
        Reminder.clockSupplier = () -> LocalTime.of(9, 0);
        reminder.tick();
        reminder.tick();
        reminder.tick();
        assertEquals(1, notifyCount.get(),
                "Exactly at work start: notification must fire (start is inclusive)");
    }

    @Test
    void oneSecondBeforeEnd_isInsideHours() {
        reminder.setWorkHours(true, WORK_START, WORK_END);
        Reminder.clockSupplier = () -> LocalTime.of(17, 59, 59);
        reminder.tick();
        reminder.tick();
        reminder.tick();
        assertEquals(1, notifyCount.get(),
                "One second before work end: inside hours, notification must fire");
    }

    @Test
    void atExactEndTime_isInsideHours() {
        // 18:00.isAfter(18:00) == false → inside hours (inclusive end)
        reminder.setWorkHours(true, WORK_START, WORK_END);
        Reminder.clockSupplier = () -> LocalTime.of(18, 0);
        reminder.tick();
        reminder.tick();
        reminder.tick();
        assertEquals(1, notifyCount.get(),
                "Exactly at work end: not strictly after, so inside hours — notification fires");
    }

    @Test
    void oneSecondAfterEnd_isOutsideHours() {
        reminder.setWorkHours(true, WORK_START, WORK_END);
        Reminder.clockSupplier = () -> LocalTime.of(18, 0, 1);
        for (int i = 0; i < 5; i++)
            reminder.tick();
        assertEquals(0, notifyCount.get(),
                "One second after work end: outside hours, notification suppressed");
    }

    // ── Transition: outside → inside ─────────────────────────────────────────

    @Test
    void transitionFromOutsideToInside_notificationFires() {
        reminder.setWorkHours(true, WORK_START, WORK_END);
        // First tick outside hours — countdown is reset to INTERVAL_MS (3000)
        Reminder.clockSupplier = () -> LocalTime.of(8, 0);
        reminder.tick();
        assertEquals(INTERVAL_MS, reminder.getRemainder(),
                "Outside hours: countdown must be reset to full interval");
        // Now switch to inside hours — 3 more ticks should exhaust the interval
        Reminder.clockSupplier = () -> LocalTime.of(10, 0);
        reminder.tick();
        reminder.tick();
        reminder.tick();
        assertEquals(1, notifyCount.get(),
                "After transitioning to inside hours, notification must fire normally");
    }

    // ── resetTimerToUserInterval (TODO-95) ───────────────────────────────────

    @Test
    void resetTimer_setsRemainingToUserInterval() {
        reminder.initForTest(5_000);
        reminder.tick();
        reminder.tick(); // decrement to 3000
        reminder.resetTimerToUserInterval();
        assertEquals(5_000, reminder.getRemainder(),
                "resetTimerToUserInterval must restore remainingMs to userIntervalMs");
    }

    @Test
    void resetTimer_doesNotFireNotification() {
        reminder.initForTest(5_000);
        reminder.tick();
        reminder.tick(); // 3000 remaining — no fire yet
        reminder.resetTimerToUserInterval();
        assertEquals(0, notifyCount.get(),
                "resetTimerToUserInterval must not fire a notification");
    }

    @Test
    void resetTimer_afterResetCountdownRunsFullCycle() {
        // 2-second interval: reset, then 2 ticks → should fire exactly once
        reminder.initForTest(2_000);
        reminder.resetTimerToUserInterval(); // explicit reset before any decrement
        reminder.tick();
        reminder.tick(); // 2000 → 1000 → 0, fire
        assertEquals(1, notifyCount.get(),
                "After resetTimerToUserInterval, next full cycle must fire once");
    }

    @Test
    void resetTimer_doesNotAlterUserInterval() {
        // After a reset, the next automatic cycle should still use userIntervalMs (5 s)
        reminder.initForTest(5_000);
        reminder.resetTimerToUserInterval();
        // Exhaust one cycle (5 ticks on 5 s)
        for (int i = 0; i < 5; i++)
            reminder.tick();
        assertEquals(1, notifyCount.get(), "First cycle fires once");
        // After the fire, remainingMs should be reset to 5000 again
        assertEquals(5_000, reminder.getRemainder(),
                "After notification, remainingMs must be reset to userIntervalMs (5 s)");
    }
}
