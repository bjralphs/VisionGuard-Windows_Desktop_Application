package com.example.eye_reminder_system;

import java.util.function.Supplier;

/**
 * Detects whether the Windows workstation is currently locked (LogonUI screen
 * visible) using a cached {@code tasklist} query.
 *
 * <p>
 * The check is performed at most once every {@value #CHECK_INTERVAL_MS} ms;
 * between checks the last result is returned from a volatile field, keeping
 * the per-second overhead negligible.
 *
 * <p>
 * <b>Testability</b>: {@link #lockQuerySupplier} may be replaced in unit
 * tests to inject a simulated lock state without requiring a real OS query.
 * Call {@link #resetCache()} after replacing the supplier so the injected
 * value takes effect immediately.
 */
final class ScreenLockDetector {

    private ScreenLockDetector() {
    }

    // ── Cache ─────────────────────────────────────────────────────────────────

    static final long CHECK_INTERVAL_MS = 30_000L; // 30 s

    private static volatile boolean locked = false;
    private static volatile long lastCheck = 0;

    // ── Injectable supplier (replaced in tests) ───────────────────────────────

    /**
     * Supplier that performs the actual lock-state query.
     * Replace in unit tests to inject a simulated lock state.
     */
    static Supplier<Boolean> lockQuerySupplier = ScreenLockDetector::queryLocked;

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Returns {@code true} when the workstation appears to be locked.
     * <p>
     * Always returns {@code false} on non-Windows systems and on any error.
     * Caches the result for {@value #CHECK_INTERVAL_MS} ms to avoid spawning
     * a subprocess on every timer tick.
     */
    static boolean isLocked() {
        if (!System.getProperty("os.name", "").startsWith("Windows"))
            return false;
        long now = System.currentTimeMillis();
        if (now - lastCheck >= CHECK_INTERVAL_MS) {
            lastCheck = now;
            locked = lockQuerySupplier.get();
        }
        return locked;
    }

    /**
     * Forces the next {@link #isLocked()} call to re-query the OS instead of
     * returning the cached value. Used in tests to reset state between scenarios.
     */
    static void resetCache() {
        lastCheck = 0;
    }

    // ── OS query ──────────────────────────────────────────────────────────────

    /**
     * Queries whether {@code LogonUI.exe} is running via {@code tasklist.exe}.
     * When LogonUI is running the Windows lock screen is visible.
     * <p>
     * Package-private for unit-test access; never throws.
     */
    static boolean queryLocked() {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "tasklist", "/FI", "IMAGENAME eq LogonUI.exe", "/FO", "CSV", "/NH");
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            String output = new String(proc.getInputStream().readAllBytes()).trim();
            proc.waitFor();
            return output.toLowerCase().contains("logonui.exe");
        } catch (Exception ignored) {
        }
        return false;
    }
}
