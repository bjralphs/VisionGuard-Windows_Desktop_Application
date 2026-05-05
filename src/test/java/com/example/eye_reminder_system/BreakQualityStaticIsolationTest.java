package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guards the per-instance isolation contract for {@link Reminder}'s
 * break-quality
 * counters ({@code naturalBreakCount}, {@code lockBreakCount},
 * {@code manualBreakCount}).
 *
 * <h2>BUG-01 — Fixed (P3-T1)</h2>
 * These counters were previously declared {@code static volatile} fields, which
 * caused cross-instance counter bleed in multi-instance test runs. They have
 * been
 * converted to regular (non-static) instance fields. Each {@code Reminder}
 * instance now owns its own counters; no shared state exists.
 *
 * <h2>Purpose of these tests</h2>
 * <ol>
 * <li>Verify that {@code resetQualityCountsForTest()} reliably zeroes every
 * counter on a given instance.</li>
 * <li>Verify that counter mutations on one {@code Reminder} instance are
 * <em>not</em> visible through a different instance (per-instance
 * isolation).</li>
 * <li>Serve as a regression guard against accidental re-introduction of static
 * counter state.</li>
 * </ol>
 */
@Tag("reminder")
@Tag("unit")
class BreakQualityStaticIsolationTest {

    @BeforeEach
    void setUp() {
        // No shared static counter state to clear — each test creates fresh instances.
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();
    }

    @AfterEach
    void tearDown() {
        ScreenLockDetector.lockQuerySupplier = ScreenLockDetector::queryLocked;
        ScreenLockDetector.resetCache();
    }

    // ── resetQualityCountsForTest() contract ──────────────────────────────────

    @Test
    void resetQualityCounts_zeroeNaturalBreaks() {
        Reminder r = makeReminder();
        tick(r); // fires one natural break
        assertEquals(1, r.getNaturalBreakCount()); // precondition
        r.resetQualityCountsForTest();
        assertEquals(0, r.getNaturalBreakCount(),
                "resetQualityCountsForTest() must zero naturalBreakCount");
    }

    @Test
    void resetQualityCounts_zeroesManualBreaks() {
        Reminder r = makeReminder();
        r.resetTimerToUserInterval(); // increments manualBreakCount
        assertEquals(1, r.getManualBreakCount());
        r.resetQualityCountsForTest();
        assertEquals(0, r.getManualBreakCount(),
                "resetQualityCountsForTest() must zero manualBreakCount");
    }

    @Test
    void resetQualityCounts_zeroesLockBreaks() {
        // Drive the reminder through the lock-stretch path to produce a lockBreak.
        // Use a 20-minute interval so the 5-min lock credit doesn't get capped.
        Reminder r = new Reminder();
        r.initForTest(20 * 60 * 1000L); // 20-min interval
        r.notifyHook = () -> {
        };

        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache();
        // Simulate 600 consecutive locked ticks to earn the stretch credit
        for (int i = 0; i < 600; i++) {
            r.tick();
        }
        // lockCreditPending is now set; directly set remainingMs to 1 second so
        // the next unlocked tick fires the notification immediately
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();
        // Force remainingMs = 1000 so the next tick fires
        r.initForTest(1000L); // resets remainingMs without touching lockCreditPending
        // lockCreditPending is still true from the lock loop above
        r.tick(); // should fire with lockCreditPending → lockBreakCount++

        assertEquals(1, r.getLockBreakCount(), "precondition: one lockBreak");
        r.resetQualityCountsForTest();
        assertEquals(0, r.getLockBreakCount(),
                "resetQualityCountsForTest() must zero lockBreakCount");
    }

    @Test
    void resetQualityCounts_isIdempotent() {
        Reminder r = makeReminder();
        tick(r);
        r.resetQualityCountsForTest();
        r.resetQualityCountsForTest(); // second call must not throw or produce negative
        assertEquals(0, r.getNaturalBreakCount());
        assertEquals(0, r.getLockBreakCount());
        assertEquals(0, r.getManualBreakCount());
    }

    // ── Per-instance isolation (BUG-01 regression guard) ─────────────────────

    @Test
    void naturalBreakCount_isIsolatedPerInstance() {
        // BUG-01 regression: counters are now instance fields.
        // Ticking r2 must NOT affect r1's naturalBreakCount.
        Reminder r1 = makeReminder();
        Reminder r2 = makeReminder();

        tick(r1); // r1.naturalBreakCount → 1
        tick(r2); // r2.naturalBreakCount → 1; r1 unaffected

        assertEquals(1, r1.getNaturalBreakCount(),
                "r1 must have its own naturalBreakCount of 1 — BUG-01 regression guard");
        assertEquals(1, r2.getNaturalBreakCount(),
                "r2 must have its own naturalBreakCount of 1 — BUG-01 regression guard");
    }

    @Test
    void manualBreakCount_isIsolatedPerInstance() {
        // BUG-01 regression: manual resets on r1 must not affect r2's counter.
        Reminder r1 = makeReminder();
        Reminder r2 = makeReminder();

        r1.resetTimerToUserInterval(); // r1.manualBreakCount → 1
        r2.resetTimerToUserInterval(); // r2.manualBreakCount → 1; r1 unaffected

        assertEquals(1, r1.getManualBreakCount(),
                "r1 must have its own manualBreakCount of 1 — BUG-01 regression guard");
        assertEquals(1, r2.getManualBreakCount(),
                "r2 must have its own manualBreakCount of 1 — BUG-01 regression guard");
    }

    @Test
    void qualityCountsStartAtZero_forFreshInstance() {
        // A freshly created Reminder must have all counters at zero.
        Reminder r = makeReminder();
        assertEquals(0, r.getNaturalBreakCount(), "naturalBreakCount must start at 0");
        assertEquals(0, r.getLockBreakCount(), "lockBreakCount must start at 0");
        assertEquals(0, r.getManualBreakCount(), "manualBreakCount must start at 0");
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * Creates a {@code Reminder} configured with a 1-second interval and a
     * no-op notify hook so tests are instant and fully headless.
     */
    private static Reminder makeReminder() {
        Reminder r = new Reminder();
        r.initForTest(1000L);
        r.notifyHook = () -> {
        };
        return r;
    }

    /**
     * Ticks {@code r} exactly once, which fires the notification immediately
     * because {@code initForTest(1000)} sets {@code remainingMs = 1000} and
     * each tick decrements by 1000.
     */
    private static void tick(Reminder r) {
        r.tick();
    }
}
