package com.example.eye_reminder_system;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Persists and retrieves daily wellness statistics.
 *
 * <p>
 * Data is stored in {@code java.util.prefs} under the application root node
 * at the path {@code history/<date>} (ISO-8601 yyyy-MM-dd). Each date node
 * holds three integer keys: {@code eyeBreaks}, {@code standUps}, and
 * {@code focusBlocks}.
 *
 * <p>
 * On Windows this resolves to:
 * {@code HKCU\Software\JavaSoft\Prefs\com\example\eye_reminder_system\history\<date>}
 */
public final class WellnessLog {

    private static final String HISTORY_NODE = "history";
    private static final String KEY_EYE_BREAKS = "eyeBreaks";
    private static final String KEY_STAND_UPS = "standUps";
    private static final String KEY_FOCUS_BLOCKS = "focusBlocks";
    private static final String KEY_NATURAL_BREAKS = "naturalBreaks";
    private static final String KEY_LOCK_BREAKS = "lockBreaks";
    private static final String KEY_MANUAL_BREAKS = "manualBreaks";

    // Private constructor — utility class
    private WellnessLog() {
    }

    // ── Write ─────────────────────────────────────────────────────────────────

    /**
     * Records (or overwrites) an entry for the given date, including the
     * three eye-break quality breakdown fields (TODO-96).
     * Safe to call from any thread.
     */
    public static void recordDay(String date, int eyeBreaks, int standUps, int focusBlocks,
            int naturalBreaks, int lockBreaks, int manualBreaks) {
        Preferences node = AppPrefs.root().node(HISTORY_NODE).node(date);
        node.putInt(KEY_EYE_BREAKS, eyeBreaks);
        node.putInt(KEY_STAND_UPS, standUps);
        node.putInt(KEY_FOCUS_BLOCKS, focusBlocks);
        node.putInt(KEY_NATURAL_BREAKS, naturalBreaks);
        node.putInt(KEY_LOCK_BREAKS, lockBreaks);
        node.putInt(KEY_MANUAL_BREAKS, manualBreaks);
    }

    /**
     * Backward-compatible overload — breakdown fields are not persisted.
     * Prefer the 7-argument form for new call sites.
     */
    public static void recordDay(String date, int eyeBreaks, int standUps, int focusBlocks) {
        recordDay(date, eyeBreaks, standUps, focusBlocks, 0, 0, 0);
    }

    /**
     * Convenience wrapper that reads today's live counters and persists them.
     * Intended to be called just before the app exits and when opening the
     * history window so today's partial stats are always current.
     */
    public static void recordToday() {
        // Reset daily counters if midnight has passed before reading.
        // All counter methods are now instance methods — always call through
        // the application singletons so tests are not affected by stale static state.
        Reminder reminder = EyeReminderApp.getReminder();
        if (reminder != null)
            reminder.resetCountIfNewDay();

        StandUpReminder su = EyeReminderApp.getStandUpReminder();
        if (su != null)
            su.resetCountIfNewDay();

        FocusSession fs = EyeReminderApp.getFocusSession();
        if (fs != null)
            fs.resetCountIfNewDay();

        recordDay(
                LocalDate.now().toString(),
                reminder != null ? reminder.getCount() : 0,
                su != null ? su.getCount() : 0,
                fs != null ? fs.getBlocksCompleted() : 0,
                reminder != null ? reminder.getNaturalBreakCount() : 0,
                reminder != null ? reminder.getLockBreakCount() : 0,
                reminder != null ? reminder.getManualBreakCount() : 0);
    }

    // ── Read ──────────────────────────────────────────────────────────────────

    /**
     * Returns a list of {@link DayRecord} objects for the last {@code n}
     * calendar days (today first), skipping days that have no stored data.
     *
     * @param n number of past days to look back (1 = today only)
     * @return list ordered from most recent to oldest, possibly shorter than
     *         {@code n}
     */
    public static List<DayRecord> loadRecentDays(int n) {
        List<DayRecord> result = new ArrayList<>();
        Preferences historyRoot = AppPrefs.root().node(HISTORY_NODE);
        String[] storedDates;
        try {
            storedDates = historyRoot.childrenNames();
        } catch (BackingStoreException e) {
            return result; // prefs backend unavailable — return empty list
        }
        List<String> stored = Arrays.asList(storedDates);
        for (int i = 0; i < n; i++) {
            String date = LocalDate.now().minusDays(i).toString();
            if (stored.contains(date)) {
                Preferences node = historyRoot.node(date);
                result.add(new DayRecord(
                        date,
                        node.getInt(KEY_EYE_BREAKS, 0),
                        node.getInt(KEY_STAND_UPS, 0),
                        node.getInt(KEY_FOCUS_BLOCKS, 0),
                        node.getInt(KEY_NATURAL_BREAKS, 0),
                        node.getInt(KEY_LOCK_BREAKS, 0),
                        node.getInt(KEY_MANUAL_BREAKS, 0)));
            }
        }
        return result;
    }

    /**
     * Returns exactly {@code n} {@link DayRecord} objects for the last {@code n}
     * calendar days, ordered <em>oldest-first</em> (suitable for left-to-right
     * bar charts). Days that have no stored data are represented by a record
     * with all-zero counts.
     *
     * @param n number of past days (1 = today only)
     * @return list of exactly {@code n} entries, oldest entry at index 0
     */
    public static List<DayRecord> loadRecentDaysWithZeros(int n) {
        Preferences historyRoot = AppPrefs.root().node(HISTORY_NODE);
        String[] storedDates;
        try {
            storedDates = historyRoot.childrenNames();
        } catch (BackingStoreException e) {
            storedDates = new String[0];
        }
        List<String> stored = Arrays.asList(storedDates);
        List<DayRecord> result = new ArrayList<>();
        // Iterate oldest → newest (i = n-1 down to 0)
        for (int i = n - 1; i >= 0; i--) {
            String date = LocalDate.now().minusDays(i).toString();
            if (stored.contains(date)) {
                Preferences node = historyRoot.node(date);
                result.add(new DayRecord(
                        date,
                        node.getInt(KEY_EYE_BREAKS, 0),
                        node.getInt(KEY_STAND_UPS, 0),
                        node.getInt(KEY_FOCUS_BLOCKS, 0),
                        node.getInt(KEY_NATURAL_BREAKS, 0),
                        node.getInt(KEY_LOCK_BREAKS, 0),
                        node.getInt(KEY_MANUAL_BREAKS, 0)));
            } else {
                result.add(new DayRecord(date, 0, 0, 0));
            }
        }
        return result; // exactly n elements, oldest first
    }

    /**
     * Returns one {@link DayRecord} per calendar day from {@code from} to
     * {@code to} (inclusive), ordered oldest-first. Days that have no stored
     * data are represented by a record with all-zero counts.
     *
     * @param from first date of the range (inclusive)
     * @param to   last date of the range (inclusive); must be ≥ {@code from}
     * @return list of {@code (to − from + 1)} entries, oldest first; empty list
     *         when {@code from} is after {@code to}
     */
    public static List<DayRecord> loadDateRangeWithZeros(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            return new ArrayList<>();
        }
        Preferences historyRoot = AppPrefs.root().node(HISTORY_NODE);
        String[] storedDates;
        try {
            storedDates = historyRoot.childrenNames();
        } catch (BackingStoreException e) {
            storedDates = new String[0];
        }
        List<String> stored = Arrays.asList(storedDates);
        List<DayRecord> result = new ArrayList<>();
        LocalDate cursor = from;
        while (!cursor.isAfter(to)) {
            String date = cursor.toString();
            if (stored.contains(date)) {
                Preferences node = historyRoot.node(date);
                result.add(new DayRecord(
                        date,
                        node.getInt(KEY_EYE_BREAKS, 0),
                        node.getInt(KEY_STAND_UPS, 0),
                        node.getInt(KEY_FOCUS_BLOCKS, 0),
                        node.getInt(KEY_NATURAL_BREAKS, 0),
                        node.getInt(KEY_LOCK_BREAKS, 0),
                        node.getInt(KEY_MANUAL_BREAKS, 0)));
            } else {
                result.add(new DayRecord(date, 0, 0, 0));
            }
            cursor = cursor.plusDays(1);
        }
        return result;
    }
}
