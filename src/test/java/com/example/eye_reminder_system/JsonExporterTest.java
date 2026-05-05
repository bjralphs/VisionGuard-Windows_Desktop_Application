package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link JsonExporter}.
 *
 * <p>
 * All methods are pure (no prefs, no display) so they run fully headless.
 */
@Tag("unit")
@Tag("startup")
class JsonExporterTest {

    // ── toJson content ────────────────────────────────────────────────────────

    @Test
    void toJson_emptyList_returnsEmptyArray() {
        String json = JsonExporter.toJson(List.of());
        assertEquals("[\n]", json.strip());
    }

    @Test
    void toJson_singleRecord_containsAllFields() {
        DayRecord r = new DayRecord("2026-01-15", 8, 4, 3, 5, 2, 1);
        String json = JsonExporter.toJson(List.of(r));

        assertTrue(json.contains("\"date\":\"2026-01-15\""));
        assertTrue(json.contains("\"eyeBreaks\":8"));
        assertTrue(json.contains("\"naturalBreaks\":5"));
        assertTrue(json.contains("\"lockBreaks\":2"));
        assertTrue(json.contains("\"manualBreaks\":1"));
        assertTrue(json.contains("\"standUps\":4"));
        assertTrue(json.contains("\"focusBlocks\":3"));
    }

    @Test
    void toJson_twoRecords_commaSeparated() {
        List<DayRecord> days = List.of(
                new DayRecord("2026-01-14", 6, 3, 2),
                new DayRecord("2026-01-15", 8, 4, 3));
        String json = JsonExporter.toJson(days);

        // First object should end with comma, second should not
        assertTrue(json.contains("},\n"));
        // Both dates present
        assertTrue(json.contains("\"date\":\"2026-01-14\""));
        assertTrue(json.contains("\"date\":\"2026-01-15\""));
    }

    @Test
    void toJson_startsAndEndsWithBrackets() {
        String json = JsonExporter.toJson(List.of(new DayRecord("2026-01-15", 1, 1, 1)));
        assertTrue(json.startsWith("["));
        assertTrue(json.strip().endsWith("]"));
    }

    @Test
    void toJson_legacyRecord_breakdownFieldsAreZero() {
        // 3-arg constructor leaves natural/lock/manual = 0
        DayRecord legacy = new DayRecord("2026-01-10", 5, 2, 1);
        String json = JsonExporter.toJson(List.of(legacy));

        assertTrue(json.contains("\"naturalBreaks\":0"));
        assertTrue(json.contains("\"lockBreaks\":0"));
        assertTrue(json.contains("\"manualBreaks\":0"));
    }

    // ── jsonEscape ────────────────────────────────────────────────────────────

    @Test
    void jsonEscape_plainAscii_unchanged() {
        assertEquals("2026-01-15", JsonExporter.jsonEscape("2026-01-15"));
    }

    @Test
    void jsonEscape_doubleQuote_escaped() {
        assertEquals("say \\\"hi\\\"", JsonExporter.jsonEscape("say \"hi\""));
    }

    @Test
    void jsonEscape_backslash_escaped() {
        assertEquals("a\\\\b", JsonExporter.jsonEscape("a\\b"));
    }

    @Test
    void jsonEscape_newline_escaped() {
        assertEquals("line1\\nline2", JsonExporter.jsonEscape("line1\nline2"));
    }

    @Test
    void jsonEscape_tab_escaped() {
        assertEquals("col1\\tcol2", JsonExporter.jsonEscape("col1\tcol2"));
    }

    @Test
    void jsonEscape_controlChar_unicodeEscaped() {
        // ASCII 0x01 (SOH) should become \u0001
        assertEquals("\\u0001", JsonExporter.jsonEscape("\u0001"));
    }

    // ── toFile ────────────────────────────────────────────────────────────────

    @Test
    void toFile_writesJsonContent() throws IOException {
        File tmp = File.createTempFile("vg-json-test", ".json");
        tmp.deleteOnExit();

        List<DayRecord> days = List.of(new DayRecord("2026-01-15", 3, 2, 1));
        JsonExporter.toFile(days, tmp);

        String content = Files.readString(tmp.toPath());
        assertTrue(content.contains("\"date\":\"2026-01-15\""));
        assertTrue(content.contains("\"eyeBreaks\":3"));
    }
}
