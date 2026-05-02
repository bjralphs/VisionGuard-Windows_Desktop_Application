package com.example.eye_reminder_system;

/**
 * Immutable record of one day's wellness activity.
 * Used by {@link WellnessLog} and displayed in the {@link HistoryWindow}.
 *
 * <p>
 * The three eye-break breakdown fields ({@link #naturalBreaks},
 * {@link #lockBreaks},
 * {@link #manualBreaks}) were added in v10.1. Days recorded before this version
 * will have all three set to zero; callers should fall back to
 * {@link #eyeBreaks} for
 * those days.
 */
public final class DayRecord {

    private final String date; // ISO-8601 (yyyy-MM-dd)
    private final int eyeBreaks;
    private final int standUps;
    private final int focusBlocks;
    /** Eye breaks that fired via normal countdown. */
    private final int naturalBreaks;
    /**
     * Eye breaks where a screen-lock stretch credit was pending when the break
     * fired.
     */
    private final int lockBreaks;
    /** Self-reported breaks from the "I just rested" manual reset button. */
    private final int manualBreaks;

    /** Full constructor — used by {@link WellnessLog} when loading records. */
    public DayRecord(String date, int eyeBreaks, int standUps, int focusBlocks,
            int naturalBreaks, int lockBreaks, int manualBreaks) {
        this.date = date;
        this.eyeBreaks = eyeBreaks;
        this.standUps = standUps;
        this.focusBlocks = focusBlocks;
        this.naturalBreaks = naturalBreaks;
        this.lockBreaks = lockBreaks;
        this.manualBreaks = manualBreaks;
    }

    /**
     * Backward-compatible constructor — breakdown fields default to zero.
     * Use for legacy data or simple test construction.
     */
    public DayRecord(String date, int eyeBreaks, int standUps, int focusBlocks) {
        this(date, eyeBreaks, standUps, focusBlocks, 0, 0, 0);
    }

    public String getDate() {
        return date;
    }

    public int getEyeBreaks() {
        return eyeBreaks;
    }

    public int getStandUps() {
        return standUps;
    }

    public int getFocusBlocks() {
        return focusBlocks;
    }

    public int getNaturalBreaks() {
        return naturalBreaks;
    }

    public int getLockBreaks() {
        return lockBreaks;
    }

    public int getManualBreaks() {
        return manualBreaks;
    }

    @Override
    public String toString() {
        return "DayRecord{date=" + date
                + ", eyeBreaks=" + eyeBreaks
                + ", standUps=" + standUps
                + ", focusBlocks=" + focusBlocks
                + ", naturalBreaks=" + naturalBreaks
                + ", lockBreaks=" + lockBreaks
                + ", manualBreaks=" + manualBreaks + "}";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof DayRecord other))
            return false;
        return eyeBreaks == other.eyeBreaks
                && standUps == other.standUps
                && focusBlocks == other.focusBlocks
                && naturalBreaks == other.naturalBreaks
                && lockBreaks == other.lockBreaks
                && manualBreaks == other.manualBreaks
                && date.equals(other.date);
    }

    @Override
    public int hashCode() {
        return date.hashCode() * 31 + eyeBreaks * 17 + standUps * 13 + focusBlocks
                + naturalBreaks * 7 + lockBreaks * 5 + manualBreaks * 3;
    }
}
