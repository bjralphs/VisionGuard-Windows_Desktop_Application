package com.example.eye_reminder_system;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.List;

/**
 * Serialises {@link DayRecord} collections to CSV format.
 *
 * <p>
 * Pure utility class — all methods are static and have no side effects
 * beyond writing to the supplied {@link File}. This makes the serialisation
 * logic independently testable without a display or preferences backend.
 */
public final class CsvExporter {

    private CsvExporter() {
    }

    /**
     * Serialises the given records to a CSV string with a header row.
     *
     * <p>
     * Column order:
     * {@code Date, Eye Breaks, Natural Breaks, Lock Breaks, Manual Breaks, Stand-Ups, Focus Blocks}.
     * The three break-quality columns ({@code Natural Breaks}, {@code Lock Breaks},
     * {@code Manual Breaks}) were added in v10.8 to match the {@link DayRecord}
     * fields introduced in TODO-96. Records created before v10.8 will have all
     * three set to {@code 0}.
     *
     * @param days list of {@link DayRecord} objects (any order)
     * @return well-formed RFC 4180 CSV content including a trailing newline on the
     *         last row
     */
    public static String toCsv(List<DayRecord> days) {
        StringBuilder sb = new StringBuilder();
        sb.append("Date,Eye Breaks,Natural Breaks,Lock Breaks,Manual Breaks,Stand-Ups,Focus Blocks\n");
        for (DayRecord day : days) {
            sb.append(csvEscape(day.getDate())).append(',')
                    .append(day.getEyeBreaks()).append(',')
                    .append(day.getNaturalBreaks()).append(',')
                    .append(day.getLockBreaks()).append(',')
                    .append(day.getManualBreaks()).append(',')
                    .append(day.getStandUps()).append(',')
                    .append(day.getFocusBlocks()).append('\n');
        }
        return sb.toString();
    }

    /**
     * Escapes a CSV field per RFC 4180: if the value contains a comma,
     * double-quote,
     * or newline the entire field is wrapped in double-quotes and any embedded
     * double-quotes are doubled.
     */
    private static String csvEscape(String field) {
        if (field.contains(",") || field.contains("\"") || field.contains("\n")) {
            return "\"" + field.replace("\"", "\"\"") + "\"";
        }
        return field;
    }

    /**
     * Writes the CSV representation of {@code days} to {@code file},
     * creating or overwriting it.
     *
     * @param days list of records to export
     * @param file destination file (created if absent; overwritten if present)
     * @throws IOException if the file cannot be written
     */
    public static void toFile(List<DayRecord> days, File file) throws IOException {
        try (FileWriter fw = new FileWriter(file)) {
            fw.write(toCsv(days));
        }
    }
}
