package com.example.eye_reminder_system;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@Tag("focus")
@Tag("unit")
class FocusSessionTest {

    @BeforeEach
    void resetCounter() {
        // No global state to reset — blocksCompleted is now an instance field.
        // Each test that exercises the counter creates its own FocusSession instance,
        // which starts with blocksCompleted = 0.
    }

    // ── formatRemaining() ─────────────────────────────────────────────────────

    @Test
    void formatRemaining_idle_returnsIdle() {
        assertEquals("Idle", FocusSession.formatRemaining(FocusSession.State.IDLE, 0));
    }

    @Test
    void formatRemaining_idle_ignoresSeconds() {
        assertEquals("Idle", FocusSession.formatRemaining(FocusSession.State.IDLE, 9999));
    }

    @Test
    void formatRemaining_work_formatsMinutesAndSeconds() {
        assertEquals("Work: 24:45 remaining",
                FocusSession.formatRemaining(FocusSession.State.WORK, 24 * 60 + 45));
    }

    @Test
    void formatRemaining_break_formatsMinutesAndSeconds() {
        assertEquals("Break: 4:59 remaining",
                FocusSession.formatRemaining(FocusSession.State.BREAK, 4 * 60 + 59));
    }

    @Test
    void formatRemaining_work_zero_seconds() {
        assertEquals("Work: 0:00 remaining",
                FocusSession.formatRemaining(FocusSession.State.WORK, 0));
    }

    @Test
    void formatRemaining_work_exactMinute() {
        assertEquals("Work: 25:00 remaining",
                FocusSession.formatRemaining(FocusSession.State.WORK, 25 * 60));
    }

    // ── resetCountIfNewDay() ──────────────────────────────────────────────────

    @Test
    void resetCountIfNewDay_sameDay_doesNotReset() {
        FocusSession fs = new FocusSession();
        fs.setBlocksCompleted(3, java.time.LocalDate.now().toString());
        fs.resetCountIfNewDay();
        assertEquals(3, fs.getBlocksCompleted());
    }

    @Test
    void resetCountIfNewDay_pastDate_resetsCount() {
        FocusSession fs = new FocusSession();
        fs.setBlocksCompleted(5, "2000-01-01"); // old date
        fs.resetCountIfNewDay();
        assertEquals(0, fs.getBlocksCompleted());
    }

    @Test
    void resetCountIfNewDay_emptyDate_resetsCount() {
        FocusSession fs = new FocusSession();
        fs.setBlocksCompleted(2, "");
        fs.resetCountIfNewDay();
        assertEquals(0, fs.getBlocksCompleted());
    }

    // ── Accessor defaults ─────────────────────────────────────────────────────

    @Test
    void newSession_defaultState_isIdle() {
        FocusSession fs = new FocusSession();
        assertEquals(FocusSession.State.IDLE, fs.getState());
    }

    @Test
    void newSession_defaultIsNotActive() {
        assertFalse(new FocusSession().isActive());
    }

    @Test
    void setWorkMinutes_clampedToRange() {
        FocusSession fs = new FocusSession();
        fs.setWorkMinutes(0);
        assertEquals(1, fs.getWorkMinutes(), "Should clamp to minimum 1");
        fs.setWorkMinutes(999);
        assertEquals(90, fs.getWorkMinutes(), "Should clamp to maximum 90");
    }

    @Test
    void setBreakMinutes_clampedToRange() {
        FocusSession fs = new FocusSession();
        fs.setBreakMinutes(0);
        assertEquals(1, fs.getBreakMinutes(), "Should clamp to minimum 1");
        fs.setBreakMinutes(999);
        assertEquals(30, fs.getBreakMinutes(), "Should clamp to maximum 30");
    }
}
