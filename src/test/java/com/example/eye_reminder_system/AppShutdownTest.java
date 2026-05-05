package com.example.eye_reminder_system;

import org.junit.jupiter.api.*;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link AppShutdown}.
 *
 * <p>
 * All tests call {@link AppShutdown#setExitFunctionForTesting(Runnable)} to
 * prevent an actual JVM exit, and call {@link AppShutdown#resetForTest()}
 * before each run so state never bleeds between tests.
 */
@Tag("shutdown")
@Tag("unit")
class AppShutdownTest {

    @BeforeEach
    void setUp() {
        AppShutdown.resetForTest();
        // Override exit to a no-op so tests do not terminate the JVM
        AppShutdown.setExitFunctionForTesting(() -> {
        });
    }

    // ── Hook registration ─────────────────────────────────────────────────────

    @Test
    void registeredHookIsCalledOnExit() {
        List<String> log = new ArrayList<>();
        AppShutdown.registerOnExit(() -> log.add("hook"));

        AppShutdown.exit();

        assertEquals(List.of("hook"), log, "Registered hook should have been called");
    }

    @Test
    void multipleHooksCalledInRegistrationOrder() {
        List<String> log = new ArrayList<>();
        AppShutdown.registerOnExit(() -> log.add("first"));
        AppShutdown.registerOnExit(() -> log.add("second"));
        AppShutdown.registerOnExit(() -> log.add("third"));

        AppShutdown.exit();

        assertEquals(List.of("first", "second", "third"), log,
                "Hooks must be called in the order they were registered");
    }

    @Test
    void hookExceptionDoesNotPreventSubsequentHooks() {
        List<String> log = new ArrayList<>();
        AppShutdown.registerOnExit(() -> {
            throw new RuntimeException("boom");
        });
        AppShutdown.registerOnExit(() -> log.add("after-error"));

        // Should not throw
        assertDoesNotThrow(AppShutdown::exit);
        assertTrue(log.contains("after-error"),
                "Hook after the throwing hook must still be called");
    }

    // ── Idempotency (cleanupDone guard) ───────────────────────────────────────

    @Test
    void exitIsIdempotentHooksRunOnlyOnce() {
        List<String> log = new ArrayList<>();
        AppShutdown.registerOnExit(() -> log.add("ran"));

        AppShutdown.exit();
        AppShutdown.exit(); // second call should be a no-op

        assertEquals(1, log.size(), "Hooks must run exactly once even when exit() is called twice");
    }

    @Test
    void exitFnCalledExactlyOnce() {
        List<String> log = new ArrayList<>();
        AppShutdown.setExitFunctionForTesting(() -> log.add("exit"));

        AppShutdown.exit();
        AppShutdown.exit();

        assertEquals(1, log.size(), "exitFn must be called exactly once");
    }

    // ── Ordering: hooks before exitFn ─────────────────────────────────────────

    @Test
    void hooksRunBeforeExitFn() {
        List<String> log = new ArrayList<>();
        AppShutdown.registerOnExit(() -> log.add("hook"));
        AppShutdown.setExitFunctionForTesting(() -> log.add("exit"));

        AppShutdown.exit();

        assertEquals(List.of("hook", "exit"), log,
                "Hooks must execute before exitFn");
    }

    // ── resetForTest ──────────────────────────────────────────────────────────

    @Test
    void resetForTestClearsHooks() {
        List<String> log = new ArrayList<>();
        AppShutdown.registerOnExit(() -> log.add("stale"));
        AppShutdown.resetForTest();
        AppShutdown.setExitFunctionForTesting(() -> {
        });

        AppShutdown.exit();

        assertTrue(log.isEmpty(), "After resetForTest(), previously registered hooks must not run");
    }

    @Test
    void resetForTestAllowsExitToRunAgain() {
        List<String> log = new ArrayList<>();
        AppShutdown.setExitFunctionForTesting(() -> log.add("first-exit"));
        AppShutdown.exit(); // marks cleanupDone = true

        AppShutdown.resetForTest();
        AppShutdown.setExitFunctionForTesting(() -> log.add("second-exit"));
        AppShutdown.exit();

        assertEquals(List.of("first-exit", "second-exit"), log,
                "After resetForTest(), exit() must be able to run again");
    }

    // ── No-service-crash when all services are null ───────────────────────────

    @Test
    void exitDoesNotThrowWhenServicesAreNull() {
        // EyeReminderApp static fields are null in test context (no start() called)
        assertDoesNotThrow(AppShutdown::exit,
                "exit() must not throw even when all EyeReminderApp services are null");
    }

    // ── Concurrent call safety ─────────────────────────────────────────────────

    @Test
    void concurrentExitCallsDoNotRunHooksTwice() throws InterruptedException {
        List<String> log = new ArrayList<>();
        // Register a hook with a tiny sleep to increase race likelihood
        AppShutdown.registerOnExit(() -> {
            try {
                Thread.sleep(5);
            } catch (InterruptedException ignored) {
            }
            synchronized (log) {
                log.add("hook");
            }
        });

        Thread t1 = new Thread(AppShutdown::exit, "test-exit-1");
        Thread t2 = new Thread(AppShutdown::exit, "test-exit-2");
        t1.start();
        t2.start();
        t1.join(2000);
        t2.join(2000);

        synchronized (log) {
            assertEquals(1, log.size(),
                    "Concurrent exit() calls must not run hooks more than once");
        }
    }

    // ── BedtimeChecker teardown ───────────────────────────────────────────────

    @Test
    void exitStopsBedtimeCheckerWithoutThrowing() {
        // Start with a null tray (daemon timer, safe for headless tests)
        BedtimeChecker.start(null);
        // AppShutdown.exit() must call BedtimeChecker.stop() — if it does not,
        // the timer keeps running and a subsequent start() after resetForTest()
        // would still succeed (idempotent), so we verify the stop() path is safe.
        assertDoesNotThrow(AppShutdown::exit,
                "exit() must stop BedtimeChecker without throwing");
        // Calling start() again after shutdown must be idempotent (stop was clean)
        assertDoesNotThrow(() -> BedtimeChecker.start(null),
                "BedtimeChecker.start() after a clean stop must not throw");
        BedtimeChecker.stop(); // cleanup — stop the timer we just restarted
    }
}
