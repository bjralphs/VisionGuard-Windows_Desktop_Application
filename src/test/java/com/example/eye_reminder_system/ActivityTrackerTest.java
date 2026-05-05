package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ActivityTracker}: the 24-hour wellness activity
 * accumulator that drives the TodaySummaryWidget graph.
 */
@Tag("startup")
@Tag("unit")
class ActivityTrackerTest {

    @BeforeEach
    @AfterEach
    void reset() {
        ActivityTracker.resetForTest();
    }

    // ── getSnapshot ───────────────────────────────────────────────────────────

    @Test
    void getSnapshot_returnsDefensiveCopy() {
        // Mutating the returned array must not affect internal state.
        int[] snap1 = ActivityTracker.getSnapshot();
        snap1[0] = 99;
        int[] snap2 = ActivityTracker.getSnapshot();
        assertNotEquals(99, snap2[0],
                "getSnapshot() must return a defensive copy, not the backing array");
    }

    @Test
    void getSnapshot_initiallyAllZeros() {
        int[] snap = ActivityTracker.getSnapshot();
        assertEquals(24, snap.length, "Snapshot must have exactly 24 hourly buckets");
        for (int v : snap) {
            assertEquals(0, v, "All buckets must be zero after reset");
        }
    }

    // ── snapshotHour — delta accumulation ────────────────────────────────────

    @Test
    void snapshotHour_accumulatesDelta_inCurrentHour() {
        // First call establishes baseline: 3 breaks, 1 standup, 2 focus blocks
        ActivityTracker.snapshotHour(3, 1, 2);

        int[] snap = ActivityTracker.getSnapshot();
        // delta = max(0,3)*12 + max(0,1)*10 + max(0,2)*8 = 36+10+16 = 62
        int hour = java.time.LocalTime.now().getHour();
        assertEquals(62, snap[hour],
                "snapshotHour() must accumulate deltas into the current hour's bucket");
    }

    @Test
    void snapshotHour_secondCallAddsIncrementalDelta() {
        // First snapshot: baseline of 2 breaks
        ActivityTracker.snapshotHour(2, 0, 0);
        // Second snapshot: 1 more break (total 3)
        ActivityTracker.snapshotHour(3, 0, 0);

        int[] snap = ActivityTracker.getSnapshot();
        int hour = java.time.LocalTime.now().getHour();
        // Total: first delta = 2*12=24, second delta = 1*12=12 → 36
        assertEquals(36, snap[hour],
                "snapshotHour() must add only the incremental delta on subsequent calls");
    }

    @Test
    void snapshotHour_noNegativeDelta_countersNeverDecrement() {
        // Establish a baseline: 5 breaks
        ActivityTracker.snapshotHour(5, 5, 5);
        int[] after1 = ActivityTracker.getSnapshot();
        int hour = java.time.LocalTime.now().getHour();
        int bucketAfterFirst = after1[hour];

        // Simulate a rollback/reset where values went DOWN — must be a no-op
        ActivityTracker.snapshotHour(3, 3, 3);
        int[] after2 = ActivityTracker.getSnapshot();
        assertEquals(bucketAfterFirst, after2[hour],
                "Negative deltas (counter rollback) must be ignored — buckets never decrement");
    }

    // ── snapshotHour — midnight reset ─────────────────────────────────────────

    @Test
    void snapshotHour_midnightReset_clearsAllBuckets() {
        // Accumulate some data for "today"
        ActivityTracker.snapshotHour(3, 1, 2);
        // Force midnight reset by blanking the tracked date
        ActivityTracker.resetForTest();
        // First call after reset re-initialises
        ActivityTracker.snapshotHour(1, 0, 0);

        int[] snap = ActivityTracker.getSnapshot();
        int hour = java.time.LocalTime.now().getHour();
        // Only the fresh delta (1*12=12) should appear; old data must be gone
        assertEquals(12, snap[hour],
                "After resetForTest() the previous day's data must not bleed into new buckets");
    }

    // ── snapshotHour — bucket clamping ───────────────────────────────────────

    @Test
    void snapshotHour_bucket_clampedAt100() {
        // Call many times to push the bucket well above 100
        for (int i = 0; i < 20; i++) {
            ActivityTracker.snapshotHour(i * 10, i * 10, i * 10);
        }

        int[] snap = ActivityTracker.getSnapshot();
        for (int v : snap) {
            assertTrue(v <= 100,
                    "No hourly bucket may exceed 100 (score is capped at 100)");
        }
    }
}
