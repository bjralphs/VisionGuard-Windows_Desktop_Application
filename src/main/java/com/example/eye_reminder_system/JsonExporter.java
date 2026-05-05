package com.example.eye_reminder_system;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.List;

/**
 * Serialises {@link DayRecord} collections to a JSON array.
 *
 * <p>
 * Pure utility class — all methods are static and have no side effects
 * beyond writing to the supplied {@link File}. No external JSON library is
 * required; the schema is a simple flat object per day.
 *
 * <p>
 * Output schema (one object per day, array ordered by caller's list order):
 * 
 * <pre>
 * [
 *   {
 *     "date": "2026-01-15",
 *     "eyeBreaks": 8,
 *     "naturalBreaks": 5,
 *     "lockBreaks": 2,
 *     "manualBreaks": 1,
 *     "standUps": 4,
 *     "focusBlocks": 3
 *   },
 *   ...
 * ]
 * </pre>
 *
 * <p>
 * Days recorded before v10.8 (which introduced break-quality tracking) will
 * have {@code naturalBreaks}, {@code lockBreaks}, and {@code manualBreaks} all
 * set to {@code 0}.
 */
public final class JsonExporter {

    private JsonExporter() {
    }

    /**
     * Serialises the given records to a JSON string.
     *
     * @param days list of {@link DayRecord} objects (any order)
     * @return well-formed JSON array
     */
    public static String toJson(List<DayRecord> days) {
        StringBuilder sb = new StringBuilder("[\n");
        for (int i = 0; i < days.size(); i++) {
            DayRecord d = days.get(i);
            sb.append("  {")
                    .append("\"date\":\"").append(jsonEscape(d.getDate())).append("\",")
                    .append("\"eyeBreaks\":").append(d.getEyeBreaks()).append(",")
                    .append("\"naturalBreaks\":").append(d.getNaturalBreaks()).append(",")
                    .append("\"lockBreaks\":").append(d.getLockBreaks()).append(",")
                    .append("\"manualBreaks\":").append(d.getManualBreaks()).append(",")
                    .append("\"standUps\":").append(d.getStandUps()).append(",")
                    .append("\"focusBlocks\":").append(d.getFocusBlocks())
                    .append("}");
            if (i < days.size() - 1) {
                sb.append(",");
            }
            sb.append("\n");
        }
        sb.append("]");
        return sb.toString();
    }

    /**
     * Writes the JSON representation of {@code days} to {@code file},
     * creating or overwriting it.
     *
     * @param days list of records to export
     * @param file destination file (created if absent; overwritten if present)
     * @throws IOException if the file cannot be written
     */
    public static void toFile(List<DayRecord> days, File file) throws IOException {
        try (FileWriter fw = new FileWriter(file)) {
            fw.write(toJson(days));
        }
    }

    /**
     * Escapes a string value for safe embedding in a JSON string literal.
     * Handles backslash, double-quote, and the standard JSON control characters.
     */
    static String jsonEscape(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}
