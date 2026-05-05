package com.example.eye_reminder_system;

/**
 * Pure-computation presenter helpers for {@link StatusMenuController}.
 *
 * <p>
 * All methods are stateless, have no JavaFX or JNA dependencies, and are
 * safe to call from any thread. Extracting them here makes unit testing
 * possible without a live JavaFX runtime (P4-T1 / TD-01).
 *
 * <p>
 * Production callers go through the package-private statics below.
 * {@link StatusMenuController} retains its public surface (e.g.
 * {@code formatTime}) as thin delegates so external callers are unaffected.
 */
final class StatusMenuPresenter {

    /**
     * Duration of a nominal workday in minutes, used for daily goal
     * calculations.
     */
    static final int WORKDAY_MINUTES = 8 * 60; // 480

    private StatusMenuPresenter() {
    }

    // ── Time formatting ────────────────────────────────────────────────────────

    /**
     * Formats a millisecond duration into a human-readable countdown string.
     *
     * <ul>
     * <li>{@code 0} → {@code "0 seconds"}
     * <li>{@code 30_000} → {@code "30 seconds"}
     * <li>{@code 60_000} → {@code "1 minute 0 seconds"}
     * <li>{@code 3_723_000} → {@code "1 hour 2 minutes 3 seconds"}
     * </ul>
     *
     * <p>
     * Negative values are treated as zero (no overflow or exception).
     */
    static String formatTime(long millis) {
        long totalSeconds = Math.max(0L, millis) / 1000;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        var sb = new StringBuilder();
        if (hours > 0)
            sb.append(hours).append(hours == 1 ? " hour " : " hours ");
        if (hours > 0 || minutes > 0)
            sb.append(minutes).append(minutes == 1 ? " minute " : " minutes ");
        sb.append(seconds).append(seconds == 1 ? " second" : " seconds");

        return sb.toString().trim();
    }

    // ── Daily goal calculations ────────────────────────────────────────────────

    /**
     * Computes the daily eye-break goal assuming an 8-hour workday.
     *
     * <p>
     * Returns {@code max(1, WORKDAY_MINUTES / breakIntervalMin)}.
     * Guards against division by zero: a zero or negative interval returns
     * {@link #WORKDAY_MINUTES} (one break per minute — effectively uncapped).
     */
    static int computeBreaksGoal(int breakIntervalMin) {
        if (breakIntervalMin <= 0)
            return WORKDAY_MINUTES;
        return Math.max(1, WORKDAY_MINUTES / breakIntervalMin);
    }

    /**
     * Computes the daily stand-up goal assuming an 8-hour workday, or 0 if
     * stand-ups are disabled.
     *
     * <p>
     * When enabled: {@code max(1, WORKDAY_MINUTES / suIntervalMin)}.
     * Guards against division by zero the same way as
     * {@link #computeBreaksGoal}.
     */
    static int computeStandUpGoal(boolean suEnabled, int suIntervalMin) {
        if (!suEnabled)
            return 0;
        if (suIntervalMin <= 0)
            return WORKDAY_MINUTES;
        return Math.max(1, WORKDAY_MINUTES / suIntervalMin);
    }

    /**
     * Computes the total focus-session minutes logged today.
     *
     * <p>
     * Adds the contribution of completed blocks plus a partial credit for
     * an in-progress WORK block:
     * 
     * <pre>
     *   partialMin  = WORK state ? max(0, workMinutes − remainingSeconds / 60) : 0
     *   totalFocusMin = blocksCompleted * workMinutes + partialMin
     * </pre>
     *
     * @param blocksCompleted  completed Pomodoro work-blocks today
     * @param workMinutes      configured minutes per work block
     * @param remainingSeconds seconds remaining in the current block (≥ 0)
     * @param state            current {@link FocusSession.State}
     */
    static int computeFocusMinutes(int blocksCompleted, int workMinutes,
            int remainingSeconds, FocusSession.State state) {
        int partialMin = (state == FocusSession.State.WORK)
                ? Math.max(0, workMinutes - remainingSeconds / 60)
                : 0;
        return blocksCompleted * workMinutes + partialMin;
    }

    // ── Transition-speed label ↔ step-count mapping ────────────────────────────

    /**
     * Maps the transition-speed display label (shown in the UI ComboBox) to a
     * ScreenDimmer step count. Unknown labels map to the "Natural (30 s)"
     * default.
     */
    static int labelToSteps(String label) {
        if (label == null)
            return 30;
        return switch (label) {
            case "Instant" -> 0;
            case "Fast (5 s)" -> 5;
            case "Slow (60 s)" -> 60;
            default -> 30; // "Natural (30 s)" or any unrecognised value
        };
    }

    /**
     * Maps a ScreenDimmer step count back to the display label shown in the
     * UI ComboBox. Unrecognised step counts map to "Natural (30 s)".
     */
    static String stepsToLabel(int steps) {
        return switch (steps) {
            case 0 -> "Instant";
            case 5 -> "Fast (5 s)";
            case 60 -> "Slow (60 s)";
            default -> "Natural (30 s)";
        };
    }

    // ── General utilities ──────────────────────────────────────────────────────

    /**
     * Clamps {@code v} to the inclusive range {@code [min, max]}.
     * If {@code min > max}, returns {@code min}.
     */
    static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
