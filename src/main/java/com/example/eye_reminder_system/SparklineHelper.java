package com.example.eye_reminder_system;

/**
 * Pure functions for normalising wellness counts into pixel bar heights
 * for the history-window sparkline chart.
 *
 * <p>
 * Extracted from {@link HistoryController} so the scaling arithmetic can
 * be unit-tested without a JavaFX display.
 */
public final class SparklineHelper {

    /** Maximum rendered bar height in pixels. */
    public static final double MAX_BAR_HEIGHT = 50.0;

    /**
     * Minimum rendered bar height in pixels — a stub so zero-value bars remain
     * visible.
     */
    public static final double MIN_BAR_HEIGHT = 4.0;

    private SparklineHelper() {
    }

    /**
     * Normalises a single bar value to a pixel height using
     * {@link #MAX_BAR_HEIGHT} as the ceiling.
     *
     * @param value the data value for this bar (≥ 0)
     * @param max   the maximum value across all bars in the series (≥ 0)
     * @return pixel height in [{@link #MIN_BAR_HEIGHT}, {@link #MAX_BAR_HEIGHT}]
     */
    public static double normalizeBarHeight(int value, int max) {
        return normalizeBarHeight(value, max, MAX_BAR_HEIGHT);
    }

    /**
     * Normalises a single bar value to a pixel height.
     *
     * <ul>
     * <li>If {@code max ≤ 0} all bars render at {@link #MIN_BAR_HEIGHT}.</li>
     * <li>The tallest bar (value == max) renders at exactly
     * {@code maxBarHeight}.</li>
     * <li>Zero-value bars render at {@link #MIN_BAR_HEIGHT} (stub), not 0.</li>
     * </ul>
     *
     * @param value        the data value for this bar (≥ 0)
     * @param max          the maximum value across all bars in the series (≥ 0)
     * @param maxBarHeight the pixel height assigned to the tallest bar
     * @return pixel height in [{@link #MIN_BAR_HEIGHT}, {@code maxBarHeight}]
     */
    public static double normalizeBarHeight(int value, int max, double maxBarHeight) {
        if (max <= 0)
            return MIN_BAR_HEIGHT;
        return Math.max(MIN_BAR_HEIGHT, (value / (double) max) * maxBarHeight);
    }
}
