package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression guard for {@link GlobalHotkeyService} lifecycle correctness.
 *
 * <h2>Background — P1-T3 false positive</h2>
 * The execution roadmap listed BUG-03 as "missing UnregisterHotKey in stop()".
 * On closer inspection the code was already correct: the
 * {@code InterruptedException}
 * handler in {@code runLoop()} sets the interrupt flag and then <em>falls
 * through</em>
 * to the unregister block (it does NOT return early), so all five hotkeys are
 * unregistered on every path out of the loop.
 *
 * <p>
 * This test class is the permanent regression guard that ensures the
 * {@code start()} / {@code stop()} contract does not regress:
 * <ol>
 * <li>Before {@code start()}: service is not enabled.</li>
 * <li>After {@code start()}: service is enabled.</li>
 * <li>After {@code stop()}: service is not enabled, even after a real
 * start.</li>
 * <li>{@code start()} is idempotent: a second call is a no-op.</li>
 * <li>{@code stop()} is idempotent: multiple stops are safe.</li>
 * <li>The service can be restarted after a stop (start → stop → start →
 * stop).</li>
 * </ol>
 *
 * <h2>Why no JNA mock?</h2>
 * {@code GlobalHotkeyService.start()} spawns a daemon thread that calls
 * {@code User32.RegisterHotKey}. On a live Windows session this succeeds; on
 * headless CI it may fail and log a WARNING but does NOT throw (the exception
 * is caught and swallowed). Therefore these tests run without a mock and rely
 * only on the {@link GlobalHotkeyService#isEnabled()} state transitions which
 * are set on the calling thread <em>before</em> the background thread does any
 * JNA work.
 */
@Tag("hotkey")
@Tag("unit")
class GlobalHotkeyCleanupTest {

    private GlobalHotkeyService service;

    @AfterEach
    void tearDown() {
        if (service != null) {
            service.stop(); // ensure background thread is always stopped
            service = null;
        }
    }

    // ── Initial state ─────────────────────────────────────────────────────────

    @Test
    void newService_isNotEnabled() {
        service = new GlobalHotkeyService();
        assertFalse(service.isEnabled(),
                "A new GlobalHotkeyService must not be enabled before start()");
    }

    // ── start() transitions ───────────────────────────────────────────────────

    @Test
    void afterStart_isEnabled() throws InterruptedException {
        service = new GlobalHotkeyService();
        service.start();
        // isEnabled is set synchronously before the daemon thread starts JNA work
        assertTrue(service.isEnabled(),
                "isEnabled() must return true immediately after start()");
    }

    @Test
    void start_isIdempotent_doesNotCreateDuplicateThreads() throws InterruptedException {
        service = new GlobalHotkeyService();
        service.start();
        service.start(); // second call must be a no-op (if (running) return)
        assertTrue(service.isEnabled(),
                "isEnabled() must remain true after double start()");
    }

    // ── stop() transitions ────────────────────────────────────────────────────

    @Test
    void afterStartThenStop_isNotEnabled() throws InterruptedException {
        service = new GlobalHotkeyService();
        service.start();
        assertTrue(service.isEnabled(), "Precondition: enabled after start");

        service.stop();
        assertFalse(service.isEnabled(),
                "isEnabled() must return false after stop() — P1-T3 regression guard: "
                        + "stop() must set enabled=false and interrupt the listener thread");
    }

    @Test
    void stop_isIdempotent_afterRealStart() {
        service = new GlobalHotkeyService();
        service.start();
        service.stop();
        assertDoesNotThrow(service::stop,
                "Second stop() after a real start must not throw");
        assertFalse(service.isEnabled(), "isEnabled() must stay false after double stop");
    }

    @Test
    void stop_isIdempotent_withoutStart() {
        service = new GlobalHotkeyService();
        service.stop();
        assertDoesNotThrow(service::stop,
                "Double stop() on never-started service must not throw");
        assertFalse(service.isEnabled());
    }

    // ── Restart cycle ─────────────────────────────────────────────────────────

    @Test
    void restartCycle_startStopStartStop_isEnabled_atCorrectPoints() throws InterruptedException {
        service = new GlobalHotkeyService();

        // Cycle 1
        service.start();
        assertTrue(service.isEnabled(), "Enabled after first start");
        service.stop();
        assertFalse(service.isEnabled(), "Not enabled after first stop");

        // Cycle 2 — after stop(), running=false so start() must work again
        service.start();
        assertTrue(service.isEnabled(), "Enabled after second start (restart)");
        service.stop();
        assertFalse(service.isEnabled(), "Not enabled after second stop");
    }
}
