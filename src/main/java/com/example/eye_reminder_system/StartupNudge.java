package com.example.eye_reminder_system;

import java.awt.TrayIcon;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Delivers a single "good morning" tray balloon on startup when the user
 * did not meet yesterday's eye-break minimum.
 *
 * <h3>Trigger conditions (all must hold)</h3>
 * <ol>
 * <li>The work-hours gate is enabled for the active profile.</li>
 * <li>The current wall-clock time is within 30 minutes of (or after) the
 * configured work-hours start time — i.e. the user is about to begin
 * or has just started their work day.</li>
 * <li>Yesterday's {@link WellnessLog} entry has fewer than
 * {@link #BREAK_TARGET} eye breaks.</li>
 * <li>Yesterday's data actually exists in the log (zero-entry guard).</li>
 * </ol>
 *
 * <h3>Testability</h3>
 * The static suppliers {@link #clockSupplier},
 * {@link #yesterdayRecordSupplier},
 * and {@link #prefsSupplier} can be replaced in unit tests to avoid real-clock,
 * real-prefs, and real-tray dependencies.
 */
class StartupNudge {

    /** Minimum number of eye breaks to have met yesterday's target. */
    static final int BREAK_TARGET = 8;

    /** Minutes before workHoursStart within which the nudge is still shown. */
    static final int WINDOW_BEFORE_START_MINUTES = 30;

    // ── Injectable suppliers (replaced in unit tests) ─────────────────────────

    /** Returns the current wall-clock time. */
    static Supplier<LocalTime> clockSupplier = LocalTime::now;

    /**
     * Returns the {@link DayRecord} for a given ISO date string, or {@code null}
     * if no data exists for that date. The default implementation queries
     * {@link WellnessLog}.
     */
    static Function<String, DayRecord> yesterdayRecordSupplier = StartupNudge::loadYesterdayRecord;

    /**
     * Returns a {@link NudgePrefs} view of the active profile preferences.
     * The default reads from {@link AppPrefs}.
     */
    static Supplier<NudgePrefs> prefsSupplier = StartupNudge::loadNudgePrefs;

    private StartupNudge() {
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Evaluates the nudge conditions and, if met, shows a balloon message on the
     * supplied {@code trayIcon}. Safe to call from any thread.
     *
     * @param trayIcon the system-tray icon; may be {@code null} (nudge is skipped
     *                 silently — useful during startup before the tray is ready)
     */
    static void checkAndNotify(TrayIcon trayIcon) {
        if (trayIcon == null)
            return;

        NudgePrefs prefs = prefsSupplier.get();
        if (!prefs.workHoursEnabled() || prefs.workStart() == null)
            return;

        if (!isWithinStartWindow(clockSupplier.get(), prefs.workStart()))
            return;

        String yesterdayDate = LocalDate.now().minusDays(1).toString();
        DayRecord yesterday = yesterdayRecordSupplier.apply(yesterdayDate);
        // No nudge if yesterday has no recorded data (e.g. first day using the app)
        if (yesterday == null)
            return;

        int breaks = yesterday.getEyeBreaks();
        if (breaks >= BREAK_TARGET)
            return; // target met — no nudge

        trayIcon.displayMessage(
                "Good morning — VisionGuard",
                "Yesterday you completed " + breaks + "/" + BREAK_TARGET
                        + " eye breaks. Let\u2019s do better today!",
                TrayIcon.MessageType.INFO);
    }

    // ── Package-private helpers (also used by tests) ──────────────────────────

    /**
     * Returns {@code true} if {@code now} is within
     * {@link #WINDOW_BEFORE_START_MINUTES}
     * minutes before {@code workStart}, or at/after {@code workStart} (same
     * minute).
     *
     * <p>
     * The window wraps around midnight correctly: e.g. a 09:00 start with a
     * 23 h 45 min "before" time is still handled, though in practice work-hours
     * start times are always morning hours so this is defensive.
     */
    static boolean isWithinStartWindow(LocalTime now, LocalTime workStart) {
        long minutesUntilStart = now.until(workStart, ChronoUnit.MINUTES);
        // minutesUntilStart < 0 means we are already past workStart
        // minutesUntilStart > 12*60 means we are far before (>12 h away, handle
        // midnight wrap)
        if (minutesUntilStart < 0 || minutesUntilStart > 12 * 60) {
            // Past workStart for this calendar day — still within nudge window
            // (show nudge any time on or after work start, up to ~12 h later)
            return minutesUntilStart < 0 && minutesUntilStart >= -(12 * 60);
        }
        return minutesUntilStart <= WINDOW_BEFORE_START_MINUTES;
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private static DayRecord loadYesterdayRecord(String date) {
        List<DayRecord> recent = WellnessLog.loadRecentDays(2);
        return recent.stream()
                .filter(r -> r.getDate().equals(date))
                .findFirst()
                .orElse(null);
    }

    private static NudgePrefs loadNudgePrefs() {
        java.util.prefs.Preferences prof = AppPrefs.profile(AppPrefs.activeProfileName());
        boolean enabled = prof.getBoolean(AppPrefs.KEY_WORK_HOURS_ENABLED, false);
        String startStr = prof.get(AppPrefs.KEY_WORK_HOURS_START, "09:00");
        LocalTime start = ScreenDimmer.parseTime(startStr, null);
        return new NudgePrefs(enabled, start);
    }

    // ── Value type ────────────────────────────────────────────────────────────

    /**
     * Immutable snapshot of the prefs needed for nudge evaluation.
     * Kept package-private so tests can construct instances directly.
     */
    record NudgePrefs(boolean workHoursEnabled, LocalTime workStart) {
    }
}
