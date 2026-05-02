package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for wellness trend utilities:
 * {@link SparklineHelper}, {@link CsvExporter}, and
 * {@link WellnessLog#loadRecentDaysWithZeros(int)}.
 */
@Tag("wellness")
class WellnessTrendsTest {

    @BeforeEach
    void cleanBefore() throws BackingStoreException {
        purge();
    }

    @AfterEach
    void cleanAfter() throws BackingStoreException {
        purge();
    }

    private void purge() throws BackingStoreException {
        Preferences historyRoot = AppPrefs.root().node("history");
        for (String child : historyRoot.childrenNames()) {
            historyRoot.node(child).removeNode();
        }
    }

    // ── SparklineHelper ───────────────────────────────────────────────────────

    @Test
    void sparkline_zeroMax_returnsMinHeight() {
        assertEquals(SparklineHelper.MIN_BAR_HEIGHT,
                SparklineHelper.normalizeBarHeight(0, 0), 1e-9,
                "When max=0 every bar must render at minimum height");
    }

    @Test
    void sparkline_valueEqualsMax_returnsMaxHeight() {
        assertEquals(SparklineHelper.MAX_BAR_HEIGHT,
                SparklineHelper.normalizeBarHeight(10, 10), 1e-9,
                "The tallest bar must exactly equal MAX_BAR_HEIGHT");
    }

    @Test
    void sparkline_halfValue_returnsHalfMaxHeight() {
        double expected = SparklineHelper.MAX_BAR_HEIGHT / 2.0;
        assertEquals(expected,
                SparklineHelper.normalizeBarHeight(5, 10), 1e-9,
                "Half of max must produce half of MAX_BAR_HEIGHT");
    }

    @Test
    void sparkline_zeroValue_returnsMinHeight() {
        assertEquals(SparklineHelper.MIN_BAR_HEIGHT,
                SparklineHelper.normalizeBarHeight(0, 10), 1e-9,
                "Zero-value bar must render at MIN_BAR_HEIGHT (visible stub)");
    }

    @Test
    void sparkline_negativeMax_returnsMinHeight() {
        assertEquals(SparklineHelper.MIN_BAR_HEIGHT,
                SparklineHelper.normalizeBarHeight(5, -1), 1e-9,
                "Negative max must be treated as zero — all bars at MIN_BAR_HEIGHT");
    }

    @Test
    void sparkline_customMaxBarHeight_scales() {
        double custom = 100.0;
        assertEquals(custom,
                SparklineHelper.normalizeBarHeight(3, 3, custom), 1e-9,
                "Custom maxBarHeight must be honoured for the tallest bar");
    }

    @Test
    void sparkline_minHeightIsPositive() {
        assertTrue(SparklineHelper.MIN_BAR_HEIGHT > 0,
                "MIN_BAR_HEIGHT must be positive so bars are always visible");
    }

    // ── CsvExporter ───────────────────────────────────────────────────────────

    @Test
    void csv_emptyList_onlyHeader() {
        String csv = CsvExporter.toCsv(List.of());
        assertEquals("Date,Eye Breaks,Stand-Ups,Focus Blocks\n", csv);
    }

    @Test
    void csv_singleRecord_correctFormat() {
        DayRecord r = new DayRecord("2026-04-29", 8, 4, 3);
        String csv = CsvExporter.toCsv(List.of(r));
        assertTrue(csv.startsWith("Date,Eye Breaks,Stand-Ups,Focus Blocks\n"));
        assertTrue(csv.contains("2026-04-29,8,4,3\n"));
    }

    @Test
    void csv_multipleRecords_allPresent() {
        List<DayRecord> days = List.of(
                new DayRecord("2026-04-29", 5, 3, 2),
                new DayRecord("2026-04-28", 3, 1, 1));
        String csv = CsvExporter.toCsv(days);
        assertTrue(csv.contains("2026-04-29,5,3,2\n"));
        assertTrue(csv.contains("2026-04-28,3,1,1\n"));
    }

    @Test
    void csv_toFile_writesCorrectContent(@TempDir java.nio.file.Path dir) throws Exception {
        File file = dir.resolve("export.csv").toFile();
        DayRecord r = new DayRecord("2026-04-29", 7, 2, 1);
        CsvExporter.toFile(List.of(r), file);
        String content = Files.readString(file.toPath());
        assertTrue(content.contains("Date,Eye Breaks,Stand-Ups,Focus Blocks"));
        assertTrue(content.contains("2026-04-29,7,2,1"));
    }

    @Test
    void csv_dateContainingComma_isQuoted() {
        // RFC 4180: a field containing a comma must be wrapped in double-quotes.
        DayRecord r = new DayRecord("2026,bad", 1, 0, 0);
        String csv = CsvExporter.toCsv(List.of(r));
        assertTrue(csv.contains("\"2026,bad\""),
                "Date field containing ',' must be quoted in the CSV output");
    }

    @Test
    void csv_dateContainingDoubleQuote_isEscaped() {
        // RFC 4180: a field containing a double-quote must wrap the value in
        // double-quotes and double any embedded double-quotes.
        DayRecord r = new DayRecord("say\"hi\"", 2, 0, 0);
        String csv = CsvExporter.toCsv(List.of(r));
        assertTrue(csv.contains("\"say\"\"hi\"\"\""),
                "Date field containing '\"' must be double-quoted and internal quotes doubled");
    }

    // ── WellnessLog.loadRecentDaysWithZeros ───────────────────────────────────

    @Test
    void loadRecentDaysWithZeros_alwaysReturnsExactlyN() {
        List<DayRecord> days = WellnessLog.loadRecentDaysWithZeros(7);
        assertEquals(7, days.size(),
                "Must return exactly 7 elements regardless of stored data");
    }

    @Test
    void loadRecentDaysWithZeros_missingDays_haveZeroCounts() {
        // No data stored — all 7 days should have zero counts
        List<DayRecord> days = WellnessLog.loadRecentDaysWithZeros(7);
        for (DayRecord d : days) {
            assertEquals(0, d.getEyeBreaks(), "Missing day eye breaks must be 0");
            assertEquals(0, d.getStandUps(), "Missing day stand-ups must be 0");
            assertEquals(0, d.getFocusBlocks(), "Missing day focus blocks must be 0");
        }
    }

    @Test
    void loadRecentDaysWithZeros_orderedOldestFirst() {
        List<DayRecord> days = WellnessLog.loadRecentDaysWithZeros(7);
        assertEquals(7, days.size());
        // First element must be oldest (6 days ago), last must be today
        String expectedOldest = LocalDate.now().minusDays(6).toString();
        String expectedNewest = LocalDate.now().toString();
        assertEquals(expectedOldest, days.get(0).getDate(), "First entry must be oldest");
        assertEquals(expectedNewest, days.get(6).getDate(), "Last entry must be today");
    }

    @Test
    void loadRecentDaysWithZeros_storedDayReflected() {
        String today = LocalDate.now().toString();
        WellnessLog.recordDay(today, 6, 3, 2);
        List<DayRecord> days = WellnessLog.loadRecentDaysWithZeros(7);
        DayRecord todayRecord = days.get(days.size() - 1);
        assertEquals(today, todayRecord.getDate());
        assertEquals(6, todayRecord.getEyeBreaks());
        assertEquals(3, todayRecord.getStandUps());
        assertEquals(2, todayRecord.getFocusBlocks());
    }
}
