package com.example.eye_reminder_system;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Single point of exit for VisionGuard. Stops all background services in a
 * deterministic order so the JVM shuts down cleanly without resource leaks.
 *
 * <p>
 * Call {@link #registerOnExit(Runnable)} from any component that holds
 * JavaFX Timelines or other resources that must be released before the JVM
 * exits. Call {@link #exit()} from all exit paths (tray "Exit" listener and
 * {@link StatusMenuController#terminateProgram()}).
 *
 * <p>
 * The full cleanup sequence runs at most once — concurrent or repeated calls
 * to {@link #exit()} are safe. Thread-safety is achieved via
 * {@link java.util.concurrent.atomic.AtomicBoolean}
 * (guards the one-shot cleanup gate) and
 * {@link java.util.concurrent.CopyOnWriteArrayList}
 * (allows hook registration from any thread without external locking).
 */
final class AppShutdown {

    private AppShutdown() {
    }

    /** Hooks registered by components (e.g., StatusMenuController timelines). */
    private static final CopyOnWriteArrayList<Runnable> hooks = new CopyOnWriteArrayList<>();

    /**
     * Guards against double cleanup when exit() is called from multiple threads.
     */
    private static final AtomicBoolean cleanupDone = new AtomicBoolean(false);

    /**
     * The function invoked at the very end of {@link #exit()} — normally
     * {@code System.exit(0)}. Private to prevent accidental mutation from
     * outside this class; tests override it via
     * {@link #setExitFunctionForTesting(Runnable)}.
     */
    private static Runnable exitFn = () -> System.exit(0);

    /**
     * Replaces the exit function used at the end of {@link #exit()}.
     * <strong>For unit tests only.</strong> Call
     * {@link #resetForTest()} in {@code @AfterEach} to restore the default.
     *
     * @param fn the replacement function; must not be {@code null}
     */
    static void setExitFunctionForTesting(Runnable fn) {
        exitFn = fn;
    }

    /**
     * Registers a hook to be invoked (in registration order) during
     * {@link #exit()}. Hooks are invoked before any background services are
     * stopped, so they may safely interact with those services.
     */
    static void registerOnExit(Runnable hook) {
        hooks.add(hook);
    }

    /**
     * Stops all background services and exits the JVM. Safe to call from any
     * thread. The cleanup sequence runs only once even if called concurrently.
     *
     * <p>
     * Shutdown order:
     * <ol>
     * <li>Registered hooks (e.g., stop JavaFX Timelines)</li>
     * <li>Background services: Reminder, StandUpReminder, ScreenDimmer,
     * GlobalHotkeyService, FocusSession, BedtimeChecker</li>
     * <li>{@code WellnessLog.recordToday()} — persist today's stats</li>
     * <li>{@code Reminder.closeAnyOpenAlert()} — close any open fallback
     * dialog</li>
     * <li>{@code exitFn.run()} — normally {@code System.exit(0)}</li>
     * </ol>
     */
    static void exit() {
        if (!cleanupDone.compareAndSet(false, true)) {
            return; // another thread already started cleanup; let it finish
        }

        // 1. Registered hooks (e.g., JavaFX Timeline stops from StatusMenuController)
        for (Runnable hook : hooks) {
            try {
                hook.run();
            } catch (Exception ignored) {
                // Never let a faulty hook prevent the remaining services from stopping
            }
        }

        // 2. Background services — guard against null (may not be initialised
        // if exit() is called before start() completes)
        Reminder remind = EyeReminderApp.getReminder();
        if (remind != null)
            remind.stop();

        StandUpReminder su = EyeReminderApp.getStandUpReminder();
        if (su != null)
            su.stop();

        ScreenDimmer sd = EyeReminderApp.getScreenDimmer();
        if (sd != null)
            sd.stop();

        GlobalHotkeyService hk = EyeReminderApp.getHotkeyService();
        if (hk != null)
            hk.stop();

        FocusSession fs = EyeReminderApp.getFocusSession();
        if (fs != null)
            fs.stop();

        // BedtimeChecker uses a daemon Timer; stop() is safe to call even when not
        // started.
        BedtimeChecker.stop();

        // 3. Persist today's wellness data before exiting
        WellnessLog.recordToday();

        // 4. Close any lingering fallback Alert so it does not block process exit
        Reminder.closeAnyOpenAlert();

        // 5. Exit (overridable in tests)
        exitFn.run();
    }

    /**
     * Resets shutdown state for unit tests. Must be called in {@code @BeforeEach}
     * (or equivalent) so each test starts from a clean slate.
     * <em>Not for production use.</em>
     */
    static void resetForTest() {
        cleanupDone.set(false);
        hooks.clear();
        exitFn = () -> System.exit(0); // restore default (same class — private access is valid)
    }
}
