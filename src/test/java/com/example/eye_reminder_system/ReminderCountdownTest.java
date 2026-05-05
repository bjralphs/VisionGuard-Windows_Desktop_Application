package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link Reminder}'s countdown-tick logic.
 *
 * <p>
 * Tests call {@link Reminder#tick()} directly instead of relying on the
 * real 1-second {@link java.util.Timer} so they run instantly and
 * deterministically.
 * The {@link Reminder#notifyHook} is replaced with a counter to avoid
 * JavaFX/system
 * calls. {@link ScreenLockDetector#lockQuerySupplier} is injected for lock
 * scenarios.
 */
@Tag("reminder")
@Tag("unit")
class ReminderCountdownTest {

    private Supplier<Boolean> savedLockSupplier;
    private AtomicInteger notifyCount;
    private Reminder reminder;

    @BeforeEach
    void setUp() {
        savedLockSupplier = ScreenLockDetector.lockQuerySupplier;
        ScreenLockDetector.lockQuerySupplier = () -> false; // unlocked by default
        ScreenLockDetector.resetCache();

        notifyCount = new AtomicInteger(0);
        reminder = new Reminder();
        reminder.notifyHook = () -> notifyCount.incrementAndGet();
    }

    @AfterEach
    void tearDown() {
        ScreenLockDetector.lockQuerySupplier = savedLockSupplier;
        ScreenLockDetector.resetCache();
    }

    // ── Basic countdown ───────────────────────────────────────────────────────

    @Test
    void tick_decrementsRemainingMs() {
        reminder.initForTest(5_000);
        reminder.tick();
        assertEquals(4_000, reminder.getRemainder(),
                "One tick must decrement remainingMs by 1000 ms");
    }

    @Test
    void tick_firesNotificationWhenCountdownReachesZero() {
        reminder.initForTest(3_000); // 3-second interval
        reminder.tick(); // 2000
        reminder.tick(); // 1000
        reminder.tick(); // 0 → fire
        assertEquals(1, notifyCount.get(),
                "Notification must fire exactly once when countdown reaches zero");
    }

    @Test
    void tick_doesNotFireBeforeCountdownReachesZero() {
        reminder.initForTest(3_000);
        reminder.tick(); // 2000
        reminder.tick(); // 1000
        assertEquals(0, notifyCount.get(),
                "Notification must not fire before countdown reaches zero");
    }

    @Test
    void tick_resetsRemainingMsAfterNotification() {
        reminder.initForTest(3_000);
        reminder.tick();
        reminder.tick();
        reminder.tick(); // countdown → 0, fire + reset
        assertEquals(3_000, reminder.getRemainder(),
                "remainingMs must reset to userIntervalMs after notification fires");
    }

    @Test
    void tick_multipleFullCycles_firesOncePerCycle() {
        reminder.initForTest(2_000);
        // Cycle 1
        reminder.tick();
        reminder.tick();
        assertEquals(1, notifyCount.get(), "Must fire once after cycle 1");
        // Cycle 2
        reminder.tick();
        reminder.tick();
        assertEquals(2, notifyCount.get(), "Must fire again after cycle 2");
    }

    // ── Screen-lock interaction ───────────────────────────────────────────────

    @Test
    void tick_freezesCountdownWhileLocked() {
        reminder.initForTest(5_000);
        reminder.tick(); // 4000

        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();

        reminder.tick(); // locked — should NOT decrement
        reminder.tick(); // locked — should NOT decrement
        assertEquals(4_000, reminder.getRemainder(),
                "Countdown must not decrement while screen is locked");
    }

    @Test
    void tick_noNotificationWhileLocked() {
        reminder.initForTest(2_000);
        reminder.tick(); // 1000

        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();

        // Tick many more times while locked — must never reach 0
        for (int i = 0; i < 10; i++)
            reminder.tick();
        assertEquals(0, notifyCount.get(),
                "Notification must not fire while screen is locked");
    }

    @Test
    void tick_resumesAndFiresAfterUnlock() {
        reminder.initForTest(3_000);
        reminder.tick(); // 2000

        // Lock
        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();
        reminder.tick(); // frozen at 2000

        // Unlock and finish countdown
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();
        reminder.tick(); // 1000
        reminder.tick(); // 0 → fire

        assertEquals(1, notifyCount.get(),
                "Notification must fire once countdown resumes after unlock");
    }

    @Test
    void tick_lockDuringLastSecond_doesNotFireEarly() {
        reminder.initForTest(2_000);
        reminder.tick(); // 1000

        // Lock with exactly 1000 ms remaining
        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();
        reminder.tick(); // frozen — must NOT fire
        assertEquals(0, notifyCount.get(),
                "Must not fire when locked with exactly 1 second remaining");
    }

    // ── Snooze restores user interval ─────────────────────────────────────────

    @Test
    void tick_snoozeRestoresUserInterval() {
        reminder.initForTest(5_000); // user wants 5-second intervals
        reminder.snoozeTestPeriod(2_000); // snooze for 2 s only

        // Run through the 2-second snooze
        reminder.tick(); // 1000
        reminder.tick(); // 0 → fire, must reset to userIntervalMs (5000)

        assertEquals(1, notifyCount.get(), "Notification must fire after snooze");
        assertEquals(5_000, reminder.getRemainder(),
                "After snooze fires, remainingMs must reset to the user-configured interval");
    }

    @Test
    void tick_snoozeDoesNotAlterUserInterval() {
        reminder.initForTest(5_000);
        reminder.snoozeTestPeriod(2_000); // 2-second snooze

        reminder.tick();
        reminder.tick(); // snooze fires → resets to 5000

        // Second cycle must be 5 seconds
        reminder.tick();
        reminder.tick();
        reminder.tick();
        reminder.tick();
        assertEquals(1, notifyCount.get(), "Must not fire mid-cycle after snooze reset");
        reminder.tick();
        assertEquals(2, notifyCount.get(), "Must fire at 5s on the second cycle");
    }
}
