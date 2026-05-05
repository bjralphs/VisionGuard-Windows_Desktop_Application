package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless tests for break quality tracking (TODO-96):
 * {@code naturalBreaks}, {@code lockBreaks}, {@code manualBreaks} —
 * from counter increments in {@link Reminder} through {@link DayRecord}
 * and {@link WellnessLog} persistence round-trips.
 */
@Tag("wellness")
@Tag("unit")
class BreakQualityTest {

    private static final String TEST_DATE = "2026-01-10";

    private Reminder reminder;
    private int notifyCount;

    @BeforeEach
    void setUp() throws BackingStoreException {
        reminder = new Reminder();
        reminder.initForTest(1000L); // 1-second interval for fast countdown tests
        reminder.notifyHook = () -> notifyCount++;
        notifyCount = 0;
        // fresh Reminder instance starts with all counters at zero — no reset needed
        ScreenLockDetector.lockQuerySupplier = () -> false; // unlocked by default
        ScreenLockDetector.resetCache(); // invalidate any cached lock state from previous tests
        purgeTestDate();
    }

    @AfterEach
    void tearDown() throws BackingStoreException {
        ScreenLockDetector.lockQuerySupplier = ScreenLockDetector::queryLocked;
        purgeTestDate();
    }

    private void purgeTestDate() throws BackingStoreException {
        Preferences historyRoot = AppPrefs.root().node("history");
        for (String child : historyRoot.childrenNames()) {
            if (child.equals(TEST_DATE)) {
                historyRoot.node(child).removeNode();
            }
        }
    }

    // ── Counter increments in Reminder ────────────────────────────────────────

    @Test
    void naturalBreakIncrement() {
        // One tick fires the break (interval = 1 s, remainingMs starts at 1 s)
        reminder.tick();
        assertEquals(1, reminder.getNaturalBreakCount(), "one natural break should be recorded");
        assertEquals(0, reminder.getLockBreakCount());
        assertEquals(0, reminder.getManualBreakCount());
    }

    @Test
    void multipleNaturalBreaksAccumulate() {
        reminder.tick(); // break 1
        reminder.tick(); // break 2 (interval resets after each break)
        assertEquals(2, reminder.getNaturalBreakCount());
    }

    @Test
    void lockBreakIncrement() {
        // Apply lock credit by simulating > 10 min of locked ticks
        reminder.initForTest(20 * 60 * 1000L);
        reminder.notifyHook = () -> notifyCount++;
        ScreenLockDetector.lockQuerySupplier = () -> true;
        ScreenLockDetector.resetCache(); // flush cache so locked state takes effect
        for (int i = 0; i < 600; i++)
            reminder.tick(); // credit applied, pending=true
        assertTrue(reminder.lockCreditPending);

        // Unlock and let countdown fire (reset to 1s for speed)
        ScreenLockDetector.lockQuerySupplier = () -> false;
        ScreenLockDetector.resetCache();
        reminder.initForTest(1000L);
        reminder.lockCreditPending = true; // preserved after initForTest (instance field)
        reminder.tick();

        assertEquals(1, reminder.getLockBreakCount(), "one lock break should be recorded");
        assertEquals(0, reminder.getNaturalBreakCount(), "must not count as natural");
        assertEquals(0, reminder.getManualBreakCount());
    }

    @Test
    void lockBreakPendingFlagClearsAfterFire() {
        reminder.lockCreditPending = true;
        reminder.tick(); // fires break, clears flag
        assertFalse(reminder.lockCreditPending);
        assertEquals(1, reminder.getLockBreakCount());
    }

    @Test
    void manualBreakIncrement() {
        reminder.resetTimerToUserInterval();
        assertEquals(1, reminder.getManualBreakCount(), "one manual break should be recorded");
        assertEquals(0, reminder.getNaturalBreakCount());
        assertEquals(0, reminder.getLockBreakCount());
    }

    @Test
    void manualBreakDoesNotFireNotifyHook() {
        reminder.resetTimerToUserInterval();
        assertEquals(0, notifyCount, "manual reset must not fire notifyHook");
    }

    @Test
    void resetQualityCountsForTestClearsAll() {
        reminder.tick(); // naturalBreakCount = 1
        reminder.resetTimerToUserInterval(); // manualBreakCount = 1
        reminder.resetQualityCountsForTest();
        assertEquals(0, reminder.getNaturalBreakCount());
        assertEquals(0, reminder.getManualBreakCount());
        assertEquals(0, reminder.getLockBreakCount());
    }

    // ── DayRecord breakdown fields ────────────────────────────────────────────

    @Test
    void dayRecordFullConstructorStoresBreakdown() {
        DayRecord r = new DayRecord("2026-01-10", 7, 3, 2, 5, 1, 1);
        assertEquals(5, r.getNaturalBreaks());
        assertEquals(1, r.getLockBreaks());
        assertEquals(1, r.getManualBreaks());
        // Total notification count is still eyeBreaks
        assertEquals(7, r.getEyeBreaks());
    }

    @Test
    void dayRecordCompatConstructorHasZeroBreakdown() {
        DayRecord r = new DayRecord("2026-01-10", 4, 2, 1);
        assertEquals(0, r.getNaturalBreaks());
        assertEquals(0, r.getLockBreaks());
        assertEquals(0, r.getManualBreaks());
    }

    @Test
    void dayRecordEqualsIncludesBreakdownFields() {
        DayRecord a = new DayRecord("2026-01-10", 7, 3, 2, 5, 1, 1);
        DayRecord b = new DayRecord("2026-01-10", 7, 3, 2, 5, 1, 1);
        DayRecord c = new DayRecord("2026-01-10", 7, 3, 2, 4, 2, 1); // different breakdown
        assertEquals(a, b);
        assertNotEquals(a, c);
    }

    // ── WellnessLog persistence round-trip ────────────────────────────────────

    @Test
    void wellnessLogRecordDayPersistsBreakdown() throws BackingStoreException {
        WellnessLog.recordDay(TEST_DATE, 7, 3, 2, 5, 1, 1);

        Preferences node = AppPrefs.root().node("history").node(TEST_DATE);
        assertEquals(7, node.getInt("eyeBreaks", -1));
        assertEquals(5, node.getInt("naturalBreaks", -1));
        assertEquals(1, node.getInt("lockBreaks", -1));
        assertEquals(1, node.getInt("manualBreaks", -1));
    }

    @Test
    void wellnessLogLoadRecentDaysIncludesBreakdown() {
        WellnessLog.recordDay(
                LocalDate.now().toString(), 6, 2, 1, 4, 1, 1);

        List<DayRecord> days = WellnessLog.loadRecentDays(1);
        assertFalse(days.isEmpty());
        DayRecord today = days.get(0);
        assertEquals(4, today.getNaturalBreaks());
        assertEquals(1, today.getLockBreaks());
        assertEquals(1, today.getManualBreaks());
    }

    @Test
    void wellnessLogLoadRecentDaysWithZerosIncludesBreakdown() {
        WellnessLog.recordDay(
                LocalDate.now().toString(), 6, 2, 1, 3, 2, 1);

        List<DayRecord> week = WellnessLog.loadRecentDaysWithZeros(7);
        assertEquals(7, week.size());
        // Today is index 6 (oldest-first ordering)
        DayRecord today = week.get(6);
        assertEquals(3, today.getNaturalBreaks());
        assertEquals(2, today.getLockBreaks());
        assertEquals(1, today.getManualBreaks());
    }
}
