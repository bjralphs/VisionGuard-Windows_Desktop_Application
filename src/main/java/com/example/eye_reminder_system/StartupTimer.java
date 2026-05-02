package com.example.eye_reminder_system;

import java.util.logging.Logger;

/**
 * Lightweight startup-time profiler.
 *
 * <p>
 * The JVM records {@link System#nanoTime()} at the moment this class is
 * first loaded (i.e. when the class-initialiser runs). Every subsequent call
 * to {@link #elapsedMs()} returns the number of milliseconds elapsed since
 * that point, giving a cheap, allocation-free measure of how long each
 * phase of application startup has taken.
 *
 * <p>
 * Typical usage in {@code EyeReminderApp}:
 * 
 * <pre>{@code
 * StartupTimer.log("tray icon added"); // logs after tray.add()
 * }</pre>
 *
 * <p>
 * Unit-testable without a running JVM because {@link #elapsedMs()} is a
 * pure function of {@code System.nanoTime()}.
 */
final class StartupTimer {

    private static final Logger LOG = Logger.getLogger(StartupTimer.class.getName());

    // Captured once at class-init time — the earliest practical measurement point.
    private static final long INIT_NANOS = System.nanoTime();

    private StartupTimer() {
    }

    /**
     * Returns the number of milliseconds elapsed since this class was first loaded.
     * Always ≥ 0; never throws.
     */
    static long elapsedMs() {
        return Math.max(0L, (System.nanoTime() - INIT_NANOS) / 1_000_000L);
    }

    /**
     * Emits an INFO log entry with the elapsed time and the given {@code phase}
     * label.
     * Safe to call from any thread.
     *
     * @param phase short description of the startup milestone, e.g.
     *              {@code "tray icon added"}
     */
    static void log(String phase) {
        LOG.info(String.format("VisionGuard — %s after %d ms", phase, elapsedMs()));
    }

    /**
     * Emits a WARNING log if the current elapsed time exceeds {@code thresholdMs}.
     * Use this to detect unexpectedly slow startup on end-user machines.
     *
     * <p>
     * No-op if {@code thresholdMs} is ≤ 0. Never throws.
     *
     * @param thresholdMs the soft NFR budget in milliseconds (e.g. 1500)
     */
    static void warnIfSlow(long thresholdMs) {
        if (thresholdMs <= 0)
            return;
        long elapsed = elapsedMs();
        if (elapsed > thresholdMs) {
            LOG.warning(String.format(
                    "VisionGuard startup exceeded NFR budget: %d ms (budget %d ms)",
                    elapsed, thresholdMs));
        }
    }
}
