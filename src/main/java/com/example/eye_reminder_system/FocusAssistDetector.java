package com.example.eye_reminder_system;

import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * Detects whether Windows Do Not Disturb / Focus Assist is currently active.
 *
 * <p>
 * When active the application should still show visual notifications but
 * suppress audio so it respects the user's chosen quiet period.
 *
 * <ul>
 * <li><b>Windows 11</b>: checks
 * {@code HKCU\...\Notifications\Settings DoNotDisturb = 0x1} via
 * {@code reg.exe}</li>
 * <li><b>Windows 10 Focus Assist</b> (active / in-use): checks for the
 * presence of the CloudStore quiet-hours Data value, which Windows
 * writes only while Focus Assist is actually engaged.</li>
 * <li><b>Non-Windows</b>: always returns {@code false}.</li>
 * </ul>
 *
 * <p>
 * Both checks are fast subprocess calls that fail gracefully. The method
 * is called once per notification event, not on a background timer.
 */
public final class FocusAssistDetector {

    /** Registry path for Windows 11 Do Not Disturb global toggle. */
    private static final String DND_KEY = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Notifications\\Settings";

    /**
     * Windows 10 Focus Assist "active session" key.
     * The {@code Data} value is present only while Focus Assist is running.
     */
    private static final String FA_KEY = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\CloudStore\\" +
            "Store\\Cache\\DefaultAccount\\" +
            "$$windows.data.notifications.quiethourssettings\\Current";

    private FocusAssistDetector() {
    }

    // ── TTL cache (avoid spawning reg.exe on every poll cycle) ────────────────
    private static volatile boolean cachedActive = false;
    private static volatile long cacheTimestamp = 0L;
    private static final long CACHE_TTL_MS = 30_000L;

    /**
     * Injectable suppliers that back each registry check.
     *
     * <p>
     * Replace in unit tests to simulate Win11 DND or Win10 Focus Assist
     * being active without spawning real {@code reg.exe} processes.
     * Call {@link #resetCache()} after swapping suppliers so the new values
     * take effect on the very next {@link #isActive()} call.
     */
    static BooleanSupplier dndSupplier = FocusAssistDetector::checkDoNotDisturb;
    static BooleanSupplier focusAssistSupplier = FocusAssistDetector::checkFocusAssist;

    /**
     * Forces the next {@link #isActive()} call to re-query the OS instead of
     * returning the cached value. Used in tests to reset state between scenarios.
     */
    static void resetCache() {
        cacheTimestamp = 0L;
    }

    /**
     * Returns {@code true} if the OS is currently suppressing notifications.
     * Result is cached for 30 seconds to avoid spawning reg.exe on every call.
     * Safe to call from any thread; never throws.
     */
    public static boolean isActive() {
        if (!System.getProperty("os.name", "").startsWith("Windows"))
            return false;
        long now = System.currentTimeMillis();
        if (now - cacheTimestamp < CACHE_TTL_MS)
            return cachedActive;
        boolean result = dndSupplier.getAsBoolean() || focusAssistSupplier.getAsBoolean();
        cachedActive = result;
        cacheTimestamp = now;
        return result;
    }

    // ── Package-private for testing ───────────────────────────────────────────

    /**
     * Queries the Windows 11 Do Not Disturb registry value.
     * Returns {@code true} when {@code DoNotDisturb} equals {@code 0x1}.
     */
    static boolean checkDoNotDisturb() {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "reg", "query", DND_KEY, "/v", "DoNotDisturb");
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            String output = new String(proc.getInputStream().readAllBytes());
            boolean finished1 = proc.waitFor(5, TimeUnit.SECONDS);
            if (!finished1) {
                proc.destroyForcibly();
                return false;
            }
            for (String line : output.split("\\r?\\n")) {
                if (line.contains("DoNotDisturb")) {
                    return line.trim().endsWith("0x1");
                }
            }
        } catch (Exception ignored) {
            // reg.exe unavailable or permission denied — default to false
        }
        return false;
    }

    /**
     * Checks for the Windows 10 Focus Assist active-session registry entry.
     * Windows writes this value only while Focus Assist is actively engaged.
     */
    static boolean checkFocusAssist() {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "reg", "query", FA_KEY, "/v", "Data");
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            String output = new String(proc.getInputStream().readAllBytes());
            boolean finished2 = proc.waitFor(5, TimeUnit.SECONDS);
            if (!finished2) {
                proc.destroyForcibly();
                return false;
            }
            // Exit 0 + "Data" in output means the value exists → FA is active
            return proc.exitValue() == 0 && output.contains("Data");
        } catch (Exception ignored) {
        }
        return false;
    }
}
