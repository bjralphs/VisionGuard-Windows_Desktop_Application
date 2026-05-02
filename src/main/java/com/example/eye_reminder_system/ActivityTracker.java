package com.example.eye_reminder_system;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;

/**
 * Tracks per-hour wellness activity scores for today's summary chart.
 *
 * <p>
 * Each call to {@link #snapshotHour} computes the delta in break/stand-up/focus
 * counts since the last call and accumulates that into the current hour's
 * bucket.
 * All state resets automatically at midnight.
 */
public final class ActivityTracker {

    private static final int[] hourly = new int[24];
    private static String trackedDate = "";
    private static int lastBreaks = 0;
    private static int lastStandups = 0;
    private static int lastFocusBlocks = 0;

    private ActivityTracker() {
    }

    /**
     * Called from {@code StatusMenuController.refreshCount()} with current
     * cumulative totals.
     * Adds any increments since the last call to the current hour's activity
     * bucket.
     */
    public static synchronized void snapshotHour(int breaks, int standups, int focusBlocks) {
        String today = LocalDate.now().toString();
        if (!today.equals(trackedDate)) {
            Arrays.fill(hourly, 0);
            trackedDate = today;
            lastBreaks = 0;
            lastStandups = 0;
            lastFocusBlocks = 0;
        }

        int hour = LocalTime.now().getHour();
        int delta = Math.max(0, breaks - lastBreaks) * 12
                + Math.max(0, standups - lastStandups) * 10
                + Math.max(0, focusBlocks - lastFocusBlocks) * 8;

        if (delta > 0) {
            hourly[hour] = Math.min(100, hourly[hour] + delta);
        }

        lastBreaks = breaks;
        lastStandups = standups;
        lastFocusBlocks = focusBlocks;
    }

    /** Returns a defensive copy of the 24-element hourly activity array. */
    public static synchronized int[] getSnapshot() {
        return hourly.clone();
    }

    /** Resets all static state. Package-private — for unit tests only. */
    static synchronized void resetForTest() {
        Arrays.fill(hourly, 0);
        trackedDate = "";
        lastBreaks = 0;
        lastStandups = 0;
        lastFocusBlocks = 0;
    }
}
