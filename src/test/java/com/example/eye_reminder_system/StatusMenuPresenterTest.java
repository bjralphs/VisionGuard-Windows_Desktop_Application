package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link StatusMenuPresenter}.
 *
 * <p>
 * All methods under test are pure functions — no JavaFX runtime, no JNA,
 * no file system, no singletons. Tests run headlessly in CI.
 *
 * <p>
 * Covers P4-T1 / P4-T2: 42 test cases across 7 presenter methods.
 */
@Tag("ui")
@Tag("unit")
class StatusMenuPresenterTest {

    // ── WORKDAY_MINUTES constant ──────────────────────────────────────────────

    @Test
    void workdayMinutes_is480() {
        // Single source of truth for goal-computation denominator.
        assertEquals(480, StatusMenuPresenter.WORKDAY_MINUTES,
                "WORKDAY_MINUTES must be 8 * 60 = 480");
    }

    // ── formatTime ─────────────────────────────────────────────────────────────

    @Test
    void formatTime_zero_millis() {
        assertEquals("0 seconds", StatusMenuPresenter.formatTime(0));
    }

    @Test
    void formatTime_30_seconds() {
        assertEquals("30 seconds", StatusMenuPresenter.formatTime(30_000));
    }

    @Test
    void formatTime_1_second() {
        // Singular "second"
        assertEquals("1 second", StatusMenuPresenter.formatTime(1_000));
    }

    @Test
    void formatTime_one_minute_exactly() {
        assertEquals("1 minute 0 seconds", StatusMenuPresenter.formatTime(60_000));
    }

    @Test
    void formatTime_20_minutes_defaultInterval() {
        assertEquals("20 minutes 0 seconds",
                StatusMenuPresenter.formatTime(20L * 60 * 1000));
    }

    @Test
    void formatTime_one_hour_exactly() {
        assertEquals("1 hour 0 minutes 0 seconds",
                StatusMenuPresenter.formatTime(3_600_000L));
    }

    @Test
    void formatTime_complex_1h2m3s() {
        // 1 h 2 m 3 s = 3723 s = 3_723_000 ms
        assertEquals("1 hour 2 minutes 3 seconds",
                StatusMenuPresenter.formatTime(3_723_000L));
    }

    @Test
    void formatTime_45min30sec() {
        // 45 m 30 s = 2730 s = 2_730_000 ms
        assertEquals("45 minutes 30 seconds",
                StatusMenuPresenter.formatTime(2_730_000L));
    }

    @Test
    void formatTime_negative_treatedAsZero() {
        // Negative millis → "0 seconds", no exception
        assertEquals("0 seconds", StatusMenuPresenter.formatTime(-999));
    }

    @Test
    void formatTime_negative_largeValue_doesNotThrow() {
        assertDoesNotThrow(() -> StatusMenuPresenter.formatTime(Long.MIN_VALUE));
    }

    @Test
    void formatTime_largeValue_doesNotThrow() {
        assertDoesNotThrow(() -> StatusMenuPresenter.formatTime(Long.MAX_VALUE));
    }

    // ── computeBreaksGoal ──────────────────────────────────────────────────────

    @Test
    void computeBreaksGoal_20min_yields24() {
        // 480 / 20 = 24
        assertEquals(24, StatusMenuPresenter.computeBreaksGoal(20));
    }

    @Test
    void computeBreaksGoal_60min_yields8() {
        // 480 / 60 = 8
        assertEquals(8, StatusMenuPresenter.computeBreaksGoal(60));
    }

    @Test
    void computeBreaksGoal_120min_yields4() {
        // 480 / 120 = 4
        assertEquals(4, StatusMenuPresenter.computeBreaksGoal(120));
    }

    @Test
    void computeBreaksGoal_largeInterval_yields1() {
        // 480 / 480 = 1 (max(1, ...) = 1)
        assertEquals(1, StatusMenuPresenter.computeBreaksGoal(480));
    }

    @Test
    void computeBreaksGoal_intervalExceedsWorkday_yields1() {
        // 480 / 600 = 0; max(1, 0) = 1
        assertEquals(1, StatusMenuPresenter.computeBreaksGoal(600));
    }

    @Test
    void computeBreaksGoal_zeroInterval_guardAgainstDivisionByZero() {
        // Zero interval → returns WORKDAY_MINUTES as a safe upper bound
        assertEquals(StatusMenuPresenter.WORKDAY_MINUTES,
                StatusMenuPresenter.computeBreaksGoal(0));
    }

    @Test
    void computeBreaksGoal_negativeInterval_guardAgainstDivisionByZero() {
        assertEquals(StatusMenuPresenter.WORKDAY_MINUTES,
                StatusMenuPresenter.computeBreaksGoal(-1));
    }

    // ── computeStandUpGoal ────────────────────────────────────────────────────

    @Test
    void computeStandUpGoal_disabled_yieldsZero() {
        assertEquals(0, StatusMenuPresenter.computeStandUpGoal(false, 60));
    }

    @Test
    void computeStandUpGoal_disabled_intervalIgnored() {
        assertEquals(0, StatusMenuPresenter.computeStandUpGoal(false, 0));
    }

    @Test
    void computeStandUpGoal_60min_yields8() {
        // 480 / 60 = 8
        assertEquals(8, StatusMenuPresenter.computeStandUpGoal(true, 60));
    }

    @Test
    void computeStandUpGoal_15min_yields32() {
        // 480 / 15 = 32
        assertEquals(32, StatusMenuPresenter.computeStandUpGoal(true, 15));
    }

    @Test
    void computeStandUpGoal_120min_yields4() {
        // 480 / 120 = 4
        assertEquals(4, StatusMenuPresenter.computeStandUpGoal(true, 120));
    }

    @Test
    void computeStandUpGoal_zeroInterval_guardAgainstDivisionByZero() {
        assertEquals(StatusMenuPresenter.WORKDAY_MINUTES,
                StatusMenuPresenter.computeStandUpGoal(true, 0));
    }

    // ── computeFocusMinutes ───────────────────────────────────────────────────

    @Test
    void computeFocusMinutes_idleState_noPartialCredit() {
        // IDLE: partialMin = 0; only completed blocks count
        int result = StatusMenuPresenter.computeFocusMinutes(3, 25, 500, FocusSession.State.IDLE);
        assertEquals(75, result, "3 × 25 = 75; no partial credit in IDLE");
    }

    @Test
    void computeFocusMinutes_breakState_noPartialCredit() {
        // BREAK: partialMin = 0; only completed blocks count
        int result = StatusMenuPresenter.computeFocusMinutes(2, 25, 300, FocusSession.State.BREAK);
        assertEquals(50, result, "2 × 25 = 50; no partial credit in BREAK");
    }

    @Test
    void computeFocusMinutes_workState_halfwayThrough() {
        // WORK, 25-min block, 12 min 30 s remaining (750 s)
        // partialMin = max(0, 25 − 750/60) = max(0, 25 − 12) = 13
        // total = 0 × 25 + 13 = 13
        int result = StatusMenuPresenter.computeFocusMinutes(0, 25, 750, FocusSession.State.WORK);
        assertEquals(13, result);
    }

    @Test
    void computeFocusMinutes_workState_justStarted() {
        // WORK, 25-min block, 24 min 59 s remaining (1499 s)
        // partialMin = max(0, 25 − 1499/60) = max(0, 25 − 24) = 1
        int result = StatusMenuPresenter.computeFocusMinutes(0, 25, 1499, FocusSession.State.WORK);
        assertEquals(1, result);
    }

    @Test
    void computeFocusMinutes_workState_withCompletedBlocks() {
        // 4 completed × 25-min + partial of 10 min
        // remainingSeconds for 10 min elapsed out of 25: (25-10)*60 = 900 s
        // partialMin = max(0, 25 − 900/60) = max(0, 25 − 15) = 10
        int result = StatusMenuPresenter.computeFocusMinutes(4, 25, 900, FocusSession.State.WORK);
        assertEquals(110, result, "4×25 + 10 = 110");
    }

    @Test
    void computeFocusMinutes_workState_remainingEqualsWorkMinutes_partialIsZero() {
        // Full remaining time means no partial credit yet (just started)
        // partialMin = max(0, 25 − 1500/60) = max(0, 25 − 25) = 0
        int result = StatusMenuPresenter.computeFocusMinutes(2, 25, 1500, FocusSession.State.WORK);
        assertEquals(50, result, "2×25 + 0 = 50");
    }

    @Test
    void computeFocusMinutes_zeroBlocksZeroRemainingIdle() {
        int result = StatusMenuPresenter.computeFocusMinutes(0, 25, 0, FocusSession.State.IDLE);
        assertEquals(0, result);
    }

    // ── labelToSteps ──────────────────────────────────────────────────────────

    @Test
    void labelToSteps_instant() {
        assertEquals(0, StatusMenuPresenter.labelToSteps("Instant"));
    }

    @Test
    void labelToSteps_fast() {
        assertEquals(5, StatusMenuPresenter.labelToSteps("Fast (5 s)"));
    }

    @Test
    void labelToSteps_natural() {
        assertEquals(30, StatusMenuPresenter.labelToSteps("Natural (30 s)"));
    }

    @Test
    void labelToSteps_slow() {
        assertEquals(60, StatusMenuPresenter.labelToSteps("Slow (60 s)"));
    }

    @Test
    void labelToSteps_unknown_defaultsToNatural() {
        assertEquals(30, StatusMenuPresenter.labelToSteps("Something else"));
    }

    @Test
    void labelToSteps_null_defaultsToNatural() {
        assertEquals(30, StatusMenuPresenter.labelToSteps(null));
    }

    @Test
    void labelToSteps_empty_defaultsToNatural() {
        assertEquals(30, StatusMenuPresenter.labelToSteps(""));
    }

    // ── stepsToLabel ──────────────────────────────────────────────────────────

    @Test
    void stepsToLabel_zero_isInstant() {
        assertEquals("Instant", StatusMenuPresenter.stepsToLabel(0));
    }

    @Test
    void stepsToLabel_5_isFast() {
        assertEquals("Fast (5 s)", StatusMenuPresenter.stepsToLabel(5));
    }

    @Test
    void stepsToLabel_30_isNatural() {
        assertEquals("Natural (30 s)", StatusMenuPresenter.stepsToLabel(30));
    }

    @Test
    void stepsToLabel_60_isSlow() {
        assertEquals("Slow (60 s)", StatusMenuPresenter.stepsToLabel(60));
    }

    @Test
    void stepsToLabel_unknownValue_defaultsToNatural() {
        assertEquals("Natural (30 s)", StatusMenuPresenter.stepsToLabel(99));
    }

    @Test
    void stepsToLabel_negativeValue_defaultsToNatural() {
        assertEquals("Natural (30 s)", StatusMenuPresenter.stepsToLabel(-1));
    }

    // ── labelToSteps / stepsToLabel round-trip ────────────────────────────────

    @Test
    void roundTrip_allKnownLabels() {
        String[] labels = { "Instant", "Fast (5 s)", "Natural (30 s)", "Slow (60 s)" };
        for (String label : labels) {
            int steps = StatusMenuPresenter.labelToSteps(label);
            String back = StatusMenuPresenter.stepsToLabel(steps);
            assertEquals(label, back,
                    "Round-trip failed for label '" + label + "'");
        }
    }

    // ── clamp ─────────────────────────────────────────────────────────────────

    @Test
    void clamp_belowMin_returnsMin() {
        assertEquals(5, StatusMenuPresenter.clamp(0, 5, 120));
    }

    @Test
    void clamp_atMin_returnsMin() {
        assertEquals(5, StatusMenuPresenter.clamp(5, 5, 120));
    }

    @Test
    void clamp_withinRange_returnsValue() {
        assertEquals(60, StatusMenuPresenter.clamp(60, 5, 120));
    }

    @Test
    void clamp_atMax_returnsMax() {
        assertEquals(120, StatusMenuPresenter.clamp(120, 5, 120));
    }

    @Test
    void clamp_aboveMax_returnsMax() {
        assertEquals(120, StatusMenuPresenter.clamp(999, 5, 120));
    }

    @Test
    void clamp_minEqualsMax_returnsMin() {
        assertEquals(20, StatusMenuPresenter.clamp(50, 20, 20));
    }
}
