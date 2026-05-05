package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link TodaySummaryData}.
 *
 * <p>
 * Coverage:
 * <ul>
 * <li>All six scalar fields stored correctly by the constructor</li>
 * <li>{@code hourlyActivity} is defensively cloned — mutation of the source
 * array after construction must not affect the stored copy</li>
 * <li>{@code null} {@code hourlyActivity} produces a 24-element zero-filled
 * array rather than a {@code NullPointerException}</li>
 * <li>Stored {@code hourlyActivity} has exactly 24 elements</li>
 * </ul>
 */
@Tag("startup")
@Tag("unit")
class TodaySummaryDataTest {

    // ── Scalar fields ─────────────────────────────────────────────────────────

    @Test
    void constructor_storesBreaksCompletedAndGoal() {
        var d = new TodaySummaryData(3, 24, 0, 0, 0, 0L, null);
        assertEquals(3, d.breaksCompleted, "breaksCompleted must be stored as-is");
        assertEquals(24, d.breaksGoal, "breaksGoal must be stored as-is");
    }

    @Test
    void constructor_storesStandupsCompletedAndGoal() {
        var d = new TodaySummaryData(0, 0, 5, 16, 0, 0L, null);
        assertEquals(5, d.standupsCompleted, "standupsCompleted must be stored as-is");
        assertEquals(16, d.standupsGoal, "standupsGoal must be stored as-is");
    }

    @Test
    void constructor_storesFocusMinutesToday() {
        var d = new TodaySummaryData(0, 0, 0, 0, 75, 0L, null);
        assertEquals(75, d.focusMinutesToday, "focusMinutesToday must be stored as-is");
    }

    @Test
    void constructor_storesNextBreakMs_positive() {
        var d = new TodaySummaryData(0, 0, 0, 0, 0, 1_200_000L, null);
        assertEquals(1_200_000L, d.nextBreakMs, "nextBreakMs must be stored as-is (positive)");
    }

    @Test
    void constructor_storesNextBreakMs_negative() {
        // Negative value signals overdue break — must be stored unchanged
        var d = new TodaySummaryData(0, 0, 0, 0, 0, -5_000L, null);
        assertEquals(-5_000L, d.nextBreakMs, "nextBreakMs must be stored as-is (negative — overdue)");
    }

    // ── hourlyActivity — null guard ───────────────────────────────────────────

    @Test
    void constructor_nullHourlyActivity_producesZeroArray() {
        var d = new TodaySummaryData(0, 0, 0, 0, 0, 0L, null);
        assertNotNull(d.hourlyActivity,
                "null hourlyActivity must produce a non-null array, not NPE");
        assertEquals(24, d.hourlyActivity.length,
                "null hourlyActivity must produce a 24-element array");
        for (int v : d.hourlyActivity) {
            assertEquals(0, v, "All elements must be zero when source was null");
        }
    }

    // ── hourlyActivity — defensive copy ──────────────────────────────────────

    @Test
    void constructor_hourlyActivity_isDefensivelyCopied() {
        int[] source = new int[24];
        source[10] = 42;
        var d = new TodaySummaryData(0, 0, 0, 0, 0, 0L, source);

        // Mutate the original array after construction
        source[10] = 99;

        assertEquals(42, d.hourlyActivity[10],
                "hourlyActivity must be a defensive clone — post-construction mutation of source must not affect the stored array");
    }

    @Test
    void constructor_hourlyActivity_hasExactly24Elements() {
        int[] source = new int[24];
        var d = new TodaySummaryData(0, 0, 0, 0, 0, 0L, source);
        assertEquals(24, d.hourlyActivity.length,
                "hourlyActivity must always have exactly 24 hourly buckets");
    }

    @Test
    void constructor_hourlyActivity_valuesPreserved() {
        int[] source = new int[24];
        source[0] = 10;
        source[12] = 50;
        source[23] = 100;
        var d = new TodaySummaryData(0, 0, 0, 0, 0, 0L, source);
        assertEquals(10, d.hourlyActivity[0], "Hour 0 value must be preserved");
        assertEquals(50, d.hourlyActivity[12], "Hour 12 value must be preserved");
        assertEquals(100, d.hourlyActivity[23], "Hour 23 value must be preserved");
    }
}
