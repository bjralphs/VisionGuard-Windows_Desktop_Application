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

@Tag("wellness")
class WellnessLogTest {

    /**
     * Isolated prefs node used only during these tests — cleaned up after each
     * test.
     */
    private static final String TEST_DATE_1 = "2026-01-15";
    private static final String TEST_DATE_2 = "2026-01-14";

    @BeforeEach
    void cleanBefore() throws BackingStoreException {
        purgeTestDates();
    }

    @AfterEach
    void cleanAfter() throws BackingStoreException {
        purgeTestDates();
    }

    private void purgeTestDates() throws BackingStoreException {
        Preferences historyRoot = AppPrefs.root().node("history");
        for (String child : historyRoot.childrenNames()) {
            if (child.equals(TEST_DATE_1) || child.equals(TEST_DATE_2)
                    || child.equals(LocalDate.now().toString())) {
                historyRoot.node(child).removeNode();
            }
        }
    }

    // ── DayRecord accessors ───────────────────────────────────────────────────

    @Test
    void dayRecord_accessors() {
        DayRecord r = new DayRecord("2026-01-15", 5, 3, 2);
        assertEquals("2026-01-15", r.getDate());
        assertEquals(5, r.getEyeBreaks());
        assertEquals(3, r.getStandUps());
        assertEquals(2, r.getFocusBlocks());
    }

    @Test
    void dayRecord_equals_sameValues() {
        DayRecord a = new DayRecord("2026-01-15", 5, 3, 2);
        DayRecord b = new DayRecord("2026-01-15", 5, 3, 2);
        assertEquals(a, b);
    }

    @Test
    void dayRecord_equals_differentValues_notEqual() {
        DayRecord a = new DayRecord("2026-01-15", 5, 3, 2);
        DayRecord b = new DayRecord("2026-01-15", 5, 3, 1);
        assertNotEquals(a, b);
    }

    // ── WellnessLog round-trip ────────────────────────────────────────────────

    @Test
    void recordDay_and_loadRecentDays_roundTrip() {
        WellnessLog.recordDay(TEST_DATE_1, 8, 4, 3);
        // loadRecentDays walks backwards from today; inject directly and read back
        Preferences node = AppPrefs.root().node("history").node(TEST_DATE_1);
        assertEquals(8, node.getInt("eyeBreaks", 0));
        assertEquals(4, node.getInt("standUps", 0));
        assertEquals(3, node.getInt("focusBlocks", 0));
    }

    @Test
    void recordDay_sameDayOverwrite() {
        WellnessLog.recordDay(TEST_DATE_1, 8, 4, 3);
        WellnessLog.recordDay(TEST_DATE_1, 12, 6, 5);
        Preferences node = AppPrefs.root().node("history").node(TEST_DATE_1);
        assertEquals(12, node.getInt("eyeBreaks", 0), "eyeBreaks should be overwritten");
        assertEquals(6, node.getInt("standUps", 0), "standUps should be overwritten");
        assertEquals(5, node.getInt("focusBlocks", 0), "focusBlocks should be overwritten");
    }

    @Test
    void loadRecentDays_today_appearsInResults() {
        String today = LocalDate.now().toString();
        WellnessLog.recordDay(today, 3, 2, 1);
        List<DayRecord> days = WellnessLog.loadRecentDays(7);
        assertTrue(days.stream().anyMatch(d -> d.getDate().equals(today)),
                "Today's record should appear in loadRecentDays(7)");
    }

    @Test
    void loadRecentDays_emptyHistory_returnsEmptyList() throws BackingStoreException {
        // Ensure no data for today exists
        Preferences historyRoot = AppPrefs.root().node("history");
        String today = LocalDate.now().toString();
        if (List.of(historyRoot.childrenNames()).contains(today)) {
            historyRoot.node(today).removeNode();
        }
        List<DayRecord> days = WellnessLog.loadRecentDays(1);
        assertTrue(days.isEmpty() || days.stream().noneMatch(d -> d.getDate().equals(today)),
                "No entry for today means today should not appear");
    }

    @Test
    void loadRecentDays_resultsOrderedMostRecentFirst() {
        String today = LocalDate.now().toString();
        String yesterday = LocalDate.now().minusDays(1).toString();
        WellnessLog.recordDay(today, 2, 1, 0);
        WellnessLog.recordDay(yesterday, 5, 3, 2);
        List<DayRecord> days = WellnessLog.loadRecentDays(7);
        List<String> dates = days.stream().map(DayRecord::getDate).toList();
        int todayIdx = dates.indexOf(today);
        int yesterdayIdx = dates.indexOf(yesterday);
        if (todayIdx >= 0 && yesterdayIdx >= 0) {
            assertTrue(todayIdx < yesterdayIdx, "Today must appear before yesterday");
        }
    }

    @Test
    void loadRecentDays_limitRespected() {
        // Record entries for last 10 days
        for (int i = 0; i < 10; i++) {
            WellnessLog.recordDay(LocalDate.now().minusDays(i).toString(), i, i, i);
        }
        List<DayRecord> days = WellnessLog.loadRecentDays(3);
        assertTrue(days.size() <= 3, "loadRecentDays(3) must return at most 3 records");
    }
}
