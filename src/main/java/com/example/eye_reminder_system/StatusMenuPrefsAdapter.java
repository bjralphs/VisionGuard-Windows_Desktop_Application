package com.example.eye_reminder_system;

import java.util.prefs.Preferences;

/**
 * Pure-Java (no JavaFX) adapter for {@link AppPrefs} profile-level and
 * root-level preference I/O.
 *
 * <p>
 * All logic that reads or writes preference keys for a specific profile is
 * concentrated here, enabling headless unit tests without a running JavaFX
 * toolkit. {@link StatusMenuController} is the only production caller; it
 * delegates the three dedicated save-section methods
 * ({@link StatusMenuController#saveDimmerPrefs()},
 * {@link StatusMenuController#saveFocusPrefs()},
 * {@link StatusMenuController#saveBedtimePrefs()}) to this class.
 *
 * <h2>Design contract</h2>
 * <ul>
 * <li>All methods are {@code static} — no instance state.
 * <li>No JavaFX classes are imported or referenced.
 * <li>Default values match the application defaults used throughout the
 * codebase (see inline comments and {@link AppPrefs} key constants).
 * <li>Clamp logic mirrors the range validation in
 * {@link StatusMenuController} (interval 5–120 min; stand-up 15–120 min).
 * </ul>
 */
class StatusMenuPrefsAdapter {

    // ── Data records ─────────────────────────────────────────────────────────

    /**
     * Immutable snapshot of all per-profile preference settings.
     * Constructed by {@link #loadProfile(String)}.
     */
    record ProfileSnapshot(
            boolean silent,
            int interval, // clamped 5–120
            String soundPath,
            boolean standUpEnabled,
            int standUpInterval, // clamped 15–120
            String standUpSound,
            boolean workHoursEnabled,
            String workHoursStart,
            String workHoursEnd,
            boolean bedtimeEnabled,
            String bedtimeTime,
            boolean dimmerEnabled,
            int dimmerBrightness,
            int dimmerWarmth,
            int dimmerTransitionSteps,
            String dimmerSunrise,
            String dimmerSunset,
            String dimmerNightStart,
            boolean dimmerHotkeysEnabled,
            boolean dimmerSoftwareCursor,
            boolean dimmerDisableFullscreen,
            String activePreset,
            int focusWorkMinutes,
            int focusBreakMinutes,
            int focusBlocksCount,
            String focusBlocksDate) {
    }

    /**
     * Immutable snapshot of root-level settings (not profile-scoped).
     * Constructed by {@link #loadRoot()}.
     */
    record RootSnapshot(
            boolean startup,
            boolean autoUpdateEnabled,
            String activeSection) {
    }

    // ── Load ─────────────────────────────────────────────────────────────────

    /**
     * Read all profile-level settings for the named profile.
     *
     * <p>
     * Integer fields that have valid ranges are clamped here; the returned
     * snapshot always contains in-range values.
     *
     * @param name profile name (see {@link AppPrefs#listProfiles()})
     * @return populated snapshot; never {@code null}
     */
    static ProfileSnapshot loadProfile(String name) {
        Preferences p = AppPrefs.profile(name);
        return new ProfileSnapshot(
                p.getBoolean(AppPrefs.KEY_SILENT, false),
                clamp(p.getInt(AppPrefs.KEY_INTERVAL, 20), 5, 120),
                p.get(AppPrefs.KEY_SOUND_PATH, ""),
                p.getBoolean(AppPrefs.KEY_STANDUP_ENABLED, true),
                clamp(p.getInt(AppPrefs.KEY_STANDUP_INTERVAL, 60), 15, 120),
                p.get(AppPrefs.KEY_STANDUP_SOUND, ""),
                p.getBoolean(AppPrefs.KEY_WORK_HOURS_ENABLED, false),
                p.get(AppPrefs.KEY_WORK_HOURS_START, "09:00"),
                p.get(AppPrefs.KEY_WORK_HOURS_END, "18:00"),
                p.getBoolean(AppPrefs.KEY_BEDTIME_ENABLED, false),
                p.get(AppPrefs.KEY_BEDTIME_TIME, "22:30"),
                p.getBoolean(AppPrefs.KEY_DIMMER_ENABLED, false),
                p.getInt(AppPrefs.KEY_DIMMER_BRIGHTNESS, 100),
                p.getInt(AppPrefs.KEY_DIMMER_WARMTH, 30),
                p.getInt(AppPrefs.KEY_DIMMER_TRANSITION_STEPS, 30),
                p.get(AppPrefs.KEY_DIMMER_SUNRISE, "06:00"),
                p.get(AppPrefs.KEY_DIMMER_SUNSET, "20:00"),
                p.get(AppPrefs.KEY_DIMMER_NIGHT_START, "22:00"),
                p.getBoolean(AppPrefs.KEY_DIMMER_HOTKEYS_ENABLED, true),
                p.getBoolean(AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR, false),
                p.getBoolean(AppPrefs.KEY_DIMMER_DISABLE_FULLSCREEN, false),
                p.get(AppPrefs.KEY_ACTIVE_PRESET, "Custom"),
                p.getInt(AppPrefs.KEY_FOCUS_WORK_MINUTES, 25),
                p.getInt(AppPrefs.KEY_FOCUS_BREAK_MINUTES, 5),
                p.getInt(AppPrefs.KEY_FOCUS_BLOCKS_COUNT, 0),
                p.get(AppPrefs.KEY_FOCUS_BLOCKS_DATE, ""));
    }

    /**
     * Read root-level settings (not profile-scoped).
     *
     * @return populated snapshot; never {@code null}
     */
    static RootSnapshot loadRoot() {
        Preferences r = AppPrefs.root();
        return new RootSnapshot(
                r.getBoolean(AppPrefs.KEY_STARTUP, false),
                r.getBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true),
                r.get(AppPrefs.KEY_ACTIVE_SECTION, "eyeBreak"));
    }

    // ── Save: profile-scoped ─────────────────────────────────────────────────

    /**
     * Persist eye-break section settings for the given profile.
     *
     * @param soundPath empty string removes the key (resets to default/silent)
     */
    static void saveEyeBreak(String profileName,
            boolean silent, int interval,
            int eyeBreakCount, String eyeBreakCountDate,
            String soundPath) {
        Preferences p = AppPrefs.profile(profileName);
        p.putBoolean(AppPrefs.KEY_SILENT, silent);
        p.putInt(AppPrefs.KEY_INTERVAL, interval);
        p.putInt(AppPrefs.KEY_COUNT, eyeBreakCount);
        p.put(AppPrefs.KEY_COUNT_DATE, eyeBreakCountDate);
        if (soundPath.isEmpty())
            p.remove(AppPrefs.KEY_SOUND_PATH);
        else
            p.put(AppPrefs.KEY_SOUND_PATH, soundPath);
    }

    /**
     * Persist stand-up reminder settings for the given profile.
     *
     * @param soundPath empty string removes the key
     */
    static void saveStandUp(String profileName,
            boolean enabled, int intervalMin,
            int count, String countDate,
            String soundPath) {
        Preferences p = AppPrefs.profile(profileName);
        p.putBoolean(AppPrefs.KEY_STANDUP_ENABLED, enabled);
        p.putInt(AppPrefs.KEY_STANDUP_INTERVAL, intervalMin);
        p.putInt(AppPrefs.KEY_STANDUP_COUNT, count);
        p.put(AppPrefs.KEY_STANDUP_COUNT_DATE, countDate);
        if (soundPath.isEmpty())
            p.remove(AppPrefs.KEY_STANDUP_SOUND);
        else
            p.put(AppPrefs.KEY_STANDUP_SOUND, soundPath);
    }

    /**
     * Persist work-hours gate settings for the given profile.
     *
     * @param start start time string (e.g. "09:00"); skipped if empty
     * @param end   end time string (e.g. "18:00"); skipped if empty
     */
    static void saveWorkHours(String profileName,
            boolean enabled, String start, String end) {
        Preferences p = AppPrefs.profile(profileName);
        p.putBoolean(AppPrefs.KEY_WORK_HOURS_ENABLED, enabled);
        if (!start.isEmpty())
            p.put(AppPrefs.KEY_WORK_HOURS_START, start);
        if (!end.isEmpty())
            p.put(AppPrefs.KEY_WORK_HOURS_END, end);
    }

    /**
     * Persist screen-dimmer settings for the given profile.
     *
     * @param steps transition step count (maps to speed label via
     *              {@link StatusMenuPresenter#stepsToLabel(int)})
     */
    static void saveDimmer(String profileName,
            boolean enabled, int brightness, int warmth,
            String sunrise, String sunset, String nightStart,
            int steps,
            boolean hotkeys, boolean softCursor,
            boolean disableFullscreen,
            String activePreset) {
        Preferences p = AppPrefs.profile(profileName);
        p.putBoolean(AppPrefs.KEY_DIMMER_ENABLED, enabled);
        p.putInt(AppPrefs.KEY_DIMMER_BRIGHTNESS, brightness);
        p.putInt(AppPrefs.KEY_DIMMER_WARMTH, warmth);
        p.put(AppPrefs.KEY_DIMMER_SUNRISE, sunrise);
        p.put(AppPrefs.KEY_DIMMER_SUNSET, sunset);
        p.put(AppPrefs.KEY_DIMMER_NIGHT_START, nightStart);
        p.putInt(AppPrefs.KEY_DIMMER_TRANSITION_STEPS, steps);
        p.putBoolean(AppPrefs.KEY_DIMMER_HOTKEYS_ENABLED, hotkeys);
        p.putBoolean(AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR, softCursor);
        p.putBoolean(AppPrefs.KEY_DIMMER_DISABLE_FULLSCREEN, disableFullscreen);
        p.put(AppPrefs.KEY_ACTIVE_PRESET, activePreset);
    }

    /**
     * Persist bedtime settings for the given profile.
     *
     * @param time bedtime string (e.g. "22:30"); skipped if empty
     */
    static void saveBedtime(String profileName, boolean enabled, String time) {
        Preferences p = AppPrefs.profile(profileName);
        p.putBoolean(AppPrefs.KEY_BEDTIME_ENABLED, enabled);
        if (!time.isEmpty())
            p.put(AppPrefs.KEY_BEDTIME_TIME, time);
    }

    /**
     * Persist focus-session settings for the given profile.
     */
    static void saveFocus(String profileName,
            int workMin, int breakMin,
            int blocksCount, String blocksDate) {
        Preferences p = AppPrefs.profile(profileName);
        p.putInt(AppPrefs.KEY_FOCUS_WORK_MINUTES, workMin);
        p.putInt(AppPrefs.KEY_FOCUS_BREAK_MINUTES, breakMin);
        p.putInt(AppPrefs.KEY_FOCUS_BLOCKS_COUNT, blocksCount);
        p.put(AppPrefs.KEY_FOCUS_BLOCKS_DATE, blocksDate);
    }

    // ── Save: root-scoped ────────────────────────────────────────────────────

    /** Persist the "launch at login" flag in the root preferences node. */
    static void saveStartup(boolean enabled) {
        AppPrefs.root().putBoolean(AppPrefs.KEY_STARTUP, enabled);
    }

    /** Persist the auto-update-check flag in the root preferences node. */
    static void saveAutoUpdate(boolean enabled) {
        AppPrefs.root().putBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, enabled);
    }

    /** Persist the active navigation section in the root preferences node. */
    static void saveActiveSection(String section) {
        AppPrefs.root().put(AppPrefs.KEY_ACTIVE_SECTION, section);
    }

    // ── Utility ──────────────────────────────────────────────────────────────

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private StatusMenuPrefsAdapter() {
    } // non-instantiable utility class
}
