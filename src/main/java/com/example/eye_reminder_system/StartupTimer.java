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

    /**
     * Emits a WARNING log if the JVM's current used-heap exceeds
     * {@code thresholdBytes}.
     *
     * <p>
     * Used heap is measured as {@code Runtime.totalMemory() - Runtime.freeMemory()}
     * immediately before the comparison; no GC is forced. Call
     * {@code System.gc()} before this method if a precise reading is required.
     *
     * <p>
     * No-op if {@code thresholdBytes} is ≤ 0. Never throws.
     *
     * @param thresholdBytes the soft NFR memory budget in bytes (e.g. 100 * 1024 *
     *                       1024)
     */
    static void warnIfHeavy(long thresholdBytes) {
        if (thresholdBytes <= 0)
            return;
        Runtime rt = Runtime.getRuntime();
        long usedBytes = rt.totalMemory() - rt.freeMemory();
        if (usedBytes > thresholdBytes) {
            LOG.warning(String.format(
                    "VisionGuard heap usage exceeded NFR budget: %d MB (budget %d MB)",
                    usedBytes / (1024 * 1024), thresholdBytes / (1024 * 1024)));
        }
    }
}
