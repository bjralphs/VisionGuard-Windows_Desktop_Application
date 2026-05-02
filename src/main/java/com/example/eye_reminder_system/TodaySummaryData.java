package com.example.eye_reminder_system;

/**
 * Immutable snapshot of today's wellness stats passed to
 * {@link TodaySummaryWidget}.
 */
public final class TodaySummaryData {

    public final int breaksCompleted;
    public final int breaksGoal;
    public final int standupsCompleted;
    public final int standupsGoal;
    /** Total focus minutes accumulated today. */
    public final int focusMinutesToday;
    /** Milliseconds until next scheduled eye break (may be negative if overdue). */
    public final long nextBreakMs;
    /** 24-element array (index = hour 0–23) with activity scores 0–100. */
    public final int[] hourlyActivity;

    public TodaySummaryData(int breaksCompleted, int breaksGoal,
            int standupsCompleted, int standupsGoal,
            int focusMinutesToday, long nextBreakMs,
            int[] hourlyActivity) {
        this.breaksCompleted = breaksCompleted;
        this.breaksGoal = breaksGoal;
        this.standupsCompleted = standupsCompleted;
        this.standupsGoal = standupsGoal;
        this.focusMinutesToday = focusMinutesToday;
        this.nextBreakMs = nextBreakMs;
        this.hourlyActivity = (hourlyActivity != null) ? hourlyActivity.clone() : new int[24];
    }
}
