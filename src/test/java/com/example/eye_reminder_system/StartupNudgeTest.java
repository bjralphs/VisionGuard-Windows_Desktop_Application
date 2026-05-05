package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link StartupNudge}.
 *
 * <p>
 * All live dependencies are replaced with injected lambdas:
 * <ul>
 * <li>{@link StartupNudge#clockSupplier} — fixed {@link LocalTime}</li>
 * <li>{@link StartupNudge#yesterdayRecordSupplier} — returns a
 * {@link DayRecord}
 * or {@code null}</li>
 * <li>{@link StartupNudge#prefsSupplier} — returns a
 * {@link StartupNudge.NudgePrefs}
 * directly</li>
 * </ul>
 *
 * <p>
 * The {@code TrayIcon} is replaced with {@code null} (nudge suppressed) or
 * a {@link MockTrayIcon} that counts {@code displayMessage} calls. Because
 * {@link java.awt.TrayIcon} is a concrete AWT class (not an interface), the
 * tests that need to observe balloon invocations use a separate counter
 * variable
 * injected via a thin wrapper — see {@link #nudgeCount}.
 *
 * <p>
 * Tests that pass {@code null} as the tray icon verify the null-guard in
 * {@link StartupNudge#checkAndNotify}.
 */
@Tag("reminder")
@Tag("unit")
class StartupNudgeTest {

    private static final LocalTime WORK_START = LocalTime.of(9, 0);
    private static final String YESTERDAY = LocalDate.now().minusDays(1).toString();

    // Saved originals
    private Supplier<LocalTime> savedClock;
    private Function<String, DayRecord> savedRecord;
    private Supplier<StartupNudge.NudgePrefs> savedPrefs;

    /** Counts how many times the nudge logic decided to show a balloon. */
    private AtomicInteger nudgeCount;

    @BeforeEach
    void setUp() {
        savedClock = StartupNudge.clockSupplier;
        savedRecord = StartupNudge.yesterdayRecordSupplier;
        savedPrefs = StartupNudge.prefsSupplier;
        nudgeCount = new AtomicInteger(0);
    }

    @AfterEach
    void tearDown() {
        StartupNudge.clockSupplier = savedClock;
        StartupNudge.yesterdayRecordSupplier = savedRecord;
        StartupNudge.prefsSupplier = savedPrefs;
    }

    // ── Helper: inject a counting nudge via a subclassed TrayIcon ────────────

    /**
     * Returns a proxy that increments {@code nudgeCount} every time
     * {@code displayMessage} is called. We subclass TrayIcon with a 1×1 image
     * to avoid Headless/AWTError — the display call is intercepted before any
     * real AWT painting happens via an override in the anonymous class.
     */
    private java.awt.TrayIcon countingTrayIcon() {
        java.awt.Image img = new java.awt.image.BufferedImage(1, 1,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        return new java.awt.TrayIcon(img) {
            @Override
            public void displayMessage(String caption, String text,
                    java.awt.TrayIcon.MessageType type) {
                nudgeCount.incrementAndGet();
            }
        };
    }

    private static StartupNudge.NudgePrefs enabledPrefs() {
        return new StartupNudge.NudgePrefs(true, WORK_START);
    }

    private static StartupNudge.NudgePrefs disabledPrefs() {
        return new StartupNudge.NudgePrefs(false, WORK_START);
    }

    private static DayRecord recordWith(int breaks) {
        return new DayRecord(YESTERDAY, breaks, 0, 0);
    }

    // ── Null-tray guard ───────────────────────────────────────────────────────

    @Test
    void nullTrayIcon_doesNotThrow() {
        StartupNudge.prefsSupplier = () -> enabledPrefs(); // not needed, but safe
        // Must not throw even before tray is available
        assertDoesNotThrow(() -> StartupNudge.checkAndNotify(null));
    }

    // ── Gate disabled ─────────────────────────────────────────────────────────

    @Test
    void gateDisabled_noNudge() {
        StartupNudge.clockSupplier = () -> WORK_START;
        StartupNudge.prefsSupplier = StartupNudgeTest::disabledPrefs;
        StartupNudge.yesterdayRecordSupplier = _ -> recordWith(0);

        StartupNudge.checkAndNotify(countingTrayIcon());
        assertEquals(0, nudgeCount.get(), "Gate disabled: no nudge expected");
    }

    @Test
    void nullWorkStart_noNudge() {
        // workHoursEnabled=true but start parsed as null (empty/invalid string)
        StartupNudge.clockSupplier = () -> LocalTime.of(9, 0);
        StartupNudge.prefsSupplier = () -> new StartupNudge.NudgePrefs(true, null);
        StartupNudge.yesterdayRecordSupplier = _ -> recordWith(0);

        StartupNudge.checkAndNotify(countingTrayIcon());
        assertEquals(0, nudgeCount.get(), "Null workStart: no nudge expected");
    }

    // ── Window conditions ─────────────────────────────────────────────────────

    @Test
    void exactlyAtWorkStart_nudgeFires() {
        StartupNudge.clockSupplier = () -> WORK_START;
        StartupNudge.prefsSupplier = StartupNudgeTest::enabledPrefs;
        StartupNudge.yesterdayRecordSupplier = _ -> recordWith(2); // below target

        StartupNudge.checkAndNotify(countingTrayIcon());
        assertEquals(1, nudgeCount.get(), "Exactly at work start: nudge must fire");
    }

    @Test
    void thirtyMinutesBeforeStart_nudgeFires() {
        StartupNudge.clockSupplier = () -> WORK_START.minusMinutes(30);
        StartupNudge.prefsSupplier = StartupNudgeTest::enabledPrefs;
        StartupNudge.yesterdayRecordSupplier = _ -> recordWith(0);

        StartupNudge.checkAndNotify(countingTrayIcon());
        assertEquals(1, nudgeCount.get(), "30 min before start: nudge must fire");
    }

    @Test
    void thirtyOneMinutesBeforeStart_noNudge() {
        StartupNudge.clockSupplier = () -> WORK_START.minusMinutes(31);
        StartupNudge.prefsSupplier = StartupNudgeTest::enabledPrefs;
        StartupNudge.yesterdayRecordSupplier = _ -> recordWith(0);

        StartupNudge.checkAndNotify(countingTrayIcon());
        assertEquals(0, nudgeCount.get(), "31 min before start: outside window, no nudge");
    }

    @Test
    void oneMinuteAfterStart_nudgeFires() {
        StartupNudge.clockSupplier = () -> WORK_START.plusMinutes(1);
        StartupNudge.prefsSupplier = StartupNudgeTest::enabledPrefs;
        StartupNudge.yesterdayRecordSupplier = _ -> recordWith(1);

        StartupNudge.checkAndNotify(countingTrayIcon());
        assertEquals(1, nudgeCount.get(), "1 min after start: still in window, nudge fires");
    }

    @Test
    void twoHoursAfterStart_nudgeFires() {
        // Nudge fires throughout the working day (up to ~12 h after start)
        StartupNudge.clockSupplier = () -> WORK_START.plusHours(2);
        StartupNudge.prefsSupplier = StartupNudgeTest::enabledPrefs;
        StartupNudge.yesterdayRecordSupplier = _ -> recordWith(0);

        StartupNudge.checkAndNotify(countingTrayIcon());
        assertEquals(1, nudgeCount.get(), "2 h after start: nudge fires (within 12 h window)");
    }

    // ── Yesterday's break-count conditions ───────────────────────────────────

    @Test
    void yesterdayTargetMet_noNudge() {
        StartupNudge.clockSupplier = () -> WORK_START;
        StartupNudge.prefsSupplier = StartupNudgeTest::enabledPrefs;
        StartupNudge.yesterdayRecordSupplier = _ -> recordWith(StartupNudge.BREAK_TARGET);

        StartupNudge.checkAndNotify(countingTrayIcon());
        assertEquals(0, nudgeCount.get(), "Yesterday target met: no nudge");
    }

    @Test
    void yesterdayOneBelow_nudgeFires() {
        StartupNudge.clockSupplier = () -> WORK_START;
        StartupNudge.prefsSupplier = StartupNudgeTest::enabledPrefs;
        StartupNudge.yesterdayRecordSupplier = _ -> recordWith(StartupNudge.BREAK_TARGET - 1);

        StartupNudge.checkAndNotify(countingTrayIcon());
        assertEquals(1, nudgeCount.get(), "One below target: nudge fires");
    }

    @Test
    void yesterdayZeroBreaks_nudgeFires() {
        StartupNudge.clockSupplier = () -> WORK_START;
        StartupNudge.prefsSupplier = StartupNudgeTest::enabledPrefs;
        StartupNudge.yesterdayRecordSupplier = _ -> recordWith(0);

        StartupNudge.checkAndNotify(countingTrayIcon());
        assertEquals(1, nudgeCount.get(), "Zero breaks yesterday: nudge fires");
    }

    @Test
    void noYesterdayData_noNudge() {
        StartupNudge.clockSupplier = () -> WORK_START;
        StartupNudge.prefsSupplier = StartupNudgeTest::enabledPrefs;
        StartupNudge.yesterdayRecordSupplier = _ -> null; // no record

        StartupNudge.checkAndNotify(countingTrayIcon());
        assertEquals(0, nudgeCount.get(), "No yesterday data: no nudge");
    }

    // ── isWithinStartWindow helper ────────────────────────────────────────────

    @Test
    void windowHelper_exactlyAtStart_true() {
        assertTrue(StartupNudge.isWithinStartWindow(WORK_START, WORK_START));
    }

    @Test
    void windowHelper_29MinBefore_true() {
        assertTrue(StartupNudge.isWithinStartWindow(WORK_START.minusMinutes(29), WORK_START));
    }

    @Test
    void windowHelper_30MinBefore_true() {
        assertTrue(StartupNudge.isWithinStartWindow(WORK_START.minusMinutes(30), WORK_START));
    }

    @Test
    void windowHelper_31MinBefore_false() {
        assertFalse(StartupNudge.isWithinStartWindow(WORK_START.minusMinutes(31), WORK_START));
    }

    @Test
    void windowHelper_1MinAfter_true() {
        assertTrue(StartupNudge.isWithinStartWindow(WORK_START.plusMinutes(1), WORK_START));
    }

    @Test
    void windowHelper_6HoursAfter_true() {
        assertTrue(StartupNudge.isWithinStartWindow(WORK_START.plusHours(6), WORK_START));
    }
}
