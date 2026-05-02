package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Coverage closure for
 * <ul>
 * <li>{@link FocusSession#start()} / {@link FocusSession#stop()} /
 * {@code shutdown()} — scheduler lifecycle without a running JavaFX
 * platform.</li>
 * <li>{@link FocusAssistDetector#checkDoNotDisturb()} and
 * {@link FocusAssistDetector#checkFocusAssist()} — package-private registry
 * methods called on Windows; non-Windows early-return path of
 * {@link FocusAssistDetector#isActive()}.</li>
 * <li>{@link ScreenLockDetector#isLocked()} non-Windows early-return path.</li>
 * </ul>
 */
@Tag("focus")
class FocusSessionSchedulerTest {

    // ── Setup / teardown ──────────────────────────────────────────────────────

    @BeforeEach
    @AfterEach
    void resetLockSupplierAndCounter() {
        ScreenLockDetector.lockQuerySupplier = ScreenLockDetector::queryLocked;
        ScreenLockDetector.resetCache();
        FocusSession.setBlocksCompleted(0, LocalDate.now().toString());
    }

    // ── FocusSession.stop() — headless (no prior start) ───────────────────────

    @Test
    void stop_whenIdleAndNoScheduler_doesNotThrow() {
        // stop() with scheduler == null must be a safe no-op-like call
        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        assertDoesNotThrow(fs::stop,
                "stop() with no prior start() must not throw");
    }

    @Test
    void stop_setsStateToIdle() {
        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        fs.initStateForTest(FocusSession.State.WORK, 200);
        fs.stop();
        assertEquals(FocusSession.State.IDLE, fs.getState(),
                "stop() must set state to IDLE");
    }

    @Test
    void stop_setsRemainingSecondsToZero() {
        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        fs.initStateForTest(FocusSession.State.WORK, 200);
        fs.stop();
        assertEquals(0, fs.getRemainingSeconds(),
                "stop() must set remainingSeconds to 0");
    }

    @Test
    void stop_isActiveReturnsFalse() {
        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        fs.initStateForTest(FocusSession.State.BREAK, 100);
        fs.stop();
        assertFalse(fs.isActive(),
                "isActive() must be false after stop()");
    }

    // ── FocusSession.start() + stop() — exercises scheduler lifecycle ─────────

    @Test
    void start_setsStateToWork() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        fs.start();
        try {
            assertEquals(FocusSession.State.WORK, fs.getState(),
                    "start() must set state to WORK");
        } finally {
            fs.stop(); // always clean up scheduler
        }
    }

    @Test
    void start_setsCorrectRemainingSeconds() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setWorkMinutes(10);
        fs.setTickCallback(null);
        fs.start();
        try {
            assertEquals(10 * 60, fs.getRemainingSeconds(),
                    "start() must initialise remainingSeconds to workMinutes * 60");
        } finally {
            fs.stop();
        }
    }

    @Test
    void start_isActiveReturnsTrue() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        fs.start();
        try {
            assertTrue(fs.isActive(),
                    "isActive() must be true immediately after start()");
        } finally {
            fs.stop();
        }
    }

    @Test
    void start_thenStop_stateIsIdle() {
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        fs.start();
        fs.stop();
        assertEquals(FocusSession.State.IDLE, fs.getState(),
                "State must be IDLE after start() followed by stop()");
    }

    @Test
    void start_thenStop_doesNotThrow() {
        // Exercises scheduler creation (start) and scheduler.shutdown() (stop)
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        assertDoesNotThrow(() -> {
            fs.start();
            fs.stop();
        }, "start() followed immediately by stop() must not throw");
    }

    @Test
    void start_calledTwice_doesNotThrow() {
        // Second start() must shut down the first scheduler before creating a new one
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();

        FocusSession fs = new FocusSession();
        fs.setTickCallback(null);
        assertDoesNotThrow(() -> {
            fs.start();
            fs.start(); // re-entrant start — must shut down previous scheduler first
            fs.stop();
        }, "Calling start() twice must not throw — shutdown() must be idempotent");
    }

    // ── FocusAssistDetector — package-private helpers ─────────────────────────

    @Test
    void checkDoNotDisturb_neverThrows() {
        // Calls reg.exe on Windows; must not throw on any platform
        assertDoesNotThrow(FocusAssistDetector::checkDoNotDisturb,
                "checkDoNotDisturb() must never throw");
    }

    @Test
    void checkFocusAssist_neverThrows() {
        assertDoesNotThrow(FocusAssistDetector::checkFocusAssist,
                "checkFocusAssist() must never throw");
    }

    // ── FocusAssistDetector.isActive() — non-Windows early-return path ────────

    @Test
    void focusAssistDetector_isActive_nonWindows_returnsFalse() {
        String original = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Linux");
            assertFalse(FocusAssistDetector.isActive(),
                    "isActive() must return false on non-Windows platforms");
        } finally {
            System.setProperty("os.name", original);
        }
    }

    // ── ScreenLockDetector.isLocked() — non-Windows early-return path ─────────

    @Test
    void screenLockDetector_isLocked_nonWindows_returnsFalse() {
        String original = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Linux");
            ScreenLockDetector.resetCache();
            assertFalse(ScreenLockDetector.isLocked(),
                    "isLocked() must return false on non-Windows platforms");
        } finally {
            System.setProperty("os.name", original);
            ScreenLockDetector.resetCache();
        }
    }
}
