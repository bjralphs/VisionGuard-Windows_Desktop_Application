package com.example.eye_reminder_system;

import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Central access point for the application's persistent preferences.
 * Settings are stored per-profile under:
 * HKCU\Software\JavaSoft\Prefs\com\example\eye_reminder_system\profiles\<name>
 * Global settings (active profile name) live at the root node.
 */
public final class AppPrefs {

    /**
     * Application display version — read from the Maven-filtered
     * {@code version.properties} resource via {@link UpdateChecker}.
     * Stays in sync with the update-checker automatically; no manual
     * update needed when cutting a release.
     */
    public static final String VERSION = UpdateChecker.CURRENT_VERSION;

    private static final Preferences ROOT = Preferences.userNodeForPackage(EyeReminderApp.class);

    // ── Preference keys ────────────────────────────────────────────────
    static final String KEY_SILENT = "silent";
    static final String KEY_INTERVAL = "interval";
    static final String KEY_STARTUP = "startup";
    static final String KEY_COUNT = "count";
    static final String KEY_COUNT_DATE = "countDate";
    static final String KEY_SOUND_PATH = "soundPath";
    static final String KEY_ACTIVE_PROFILE = "activeProfile";
    /** Global (root-node) flag — suppresses the startup update check when false. */
    static final String KEY_AUTO_UPDATE_ENABLED = "autoUpdateEnabled";

    /** Global (root-node): last active sidebar navigation section. */
    static final String KEY_ACTIVE_SECTION = "activeSection";

    // ── Stand-up reminder keys ─────────────────────────────────────────
    static final String KEY_STANDUP_ENABLED = "standUpEnabled";
    static final String KEY_STANDUP_INTERVAL = "standUpInterval";
    static final String KEY_STANDUP_SOUND = "standUpSoundPath";
    static final String KEY_STANDUP_COUNT = "standUpCount";
    static final String KEY_STANDUP_COUNT_DATE = "standUpCountDate";

    // ── Screen dimmer keys ─────────────────────────────────────────────
    static final String KEY_DIMMER_ENABLED = "dimmerEnabled";
    static final String KEY_DIMMER_BRIGHTNESS = "dimmerBrightness";
    static final String KEY_DIMMER_WARMTH = "dimmerWarmth";
    static final String KEY_DIMMER_SUNRISE = "dimmerSunrise";
    static final String KEY_DIMMER_SUNSET = "dimmerSunset";
    static final String KEY_DIMMER_NIGHT_START = "dimmerNightStart";
    static final String KEY_DIMMER_TRANSITION_STEPS = "dimmerTransitionSteps";
    static final String KEY_DIMMER_HOTKEYS_ENABLED = "dimmerHotkeysEnabled";
    /**
     * Per-profile: forces a software cursor on the overlay stages to fix
     * white-cursor rendering.
     */
    static final String KEY_DIMMER_SOFTWARE_CURSOR = "dimmerSoftwareCursor";

    // ── Screen-filter preset keys (per-profile) ────────────────────────
    /**
     * Per-profile: active preset name — one of "Daytime", "Evening", "Night",
     * "Movie Mode", "Custom".
     */
    static final String KEY_ACTIVE_PRESET = "activePreset";
    /**
     * Per-profile: custom-preset brightness (0–100); written only when
     * {@code activePreset = "Custom"}.
     */
    static final String KEY_PRESET_CUSTOM_BRIGHTNESS = "presetCustomBrightness";
    /**
     * Per-profile: custom-preset warmth (0–100); written only when
     * {@code activePreset = "Custom"}.
     */
    static final String KEY_PRESET_CUSTOM_WARMTH = "presetCustomWarmth";

    // ── v8.2 Smart-Disable keys (per-profile) ─────────────────────────────────
    /**
     * Per-profile: automatically pause the screen filter when any fullscreen
     * app is detected. Default {@code true}.
     */
    static final String KEY_DIMMER_DISABLE_FULLSCREEN = "dimmerDisableFullscreen";

    // ── Bedtime reminder keys (per-profile) ────────────────────────────
    static final String KEY_BEDTIME_ENABLED = "bedtimeEnabled";
    static final String KEY_BEDTIME_TIME = "bedtimeTime";

    // ── Section collapse state keys (root-node, global) ───────────────
    static final String KEY_SECTION_EYE_BREAK_OPEN = "sectionEyeBreakOpen";
    static final String KEY_SECTION_STANDUP_OPEN = "sectionStandUpOpen";
    static final String KEY_SECTION_BEDTIME_OPEN = "sectionBedtimeOpen";
    static final String KEY_SECTION_SCREEN_DIMMER_OPEN = "sectionScreenDimmerOpen";
    static final String KEY_SECTION_FOCUS_MODE_OPEN = "sectionFocusModeOpen";
    static final String KEY_SECTION_PROFILES_OPEN = "sectionProfilesOpen";

    // ── Work hours gate keys (per-profile) ────────────────────────────────────
    static final String KEY_WORK_HOURS_ENABLED = "workHoursEnabled";
    static final String KEY_WORK_HOURS_START = "workHoursStart";
    static final String KEY_WORK_HOURS_END = "workHoursEnd";

    // ── Focus session keys ─────────────────────────────────────────────
    static final String KEY_FOCUS_WORK_MINUTES = "focusWorkMinutes";
    static final String KEY_FOCUS_BREAK_MINUTES = "focusBreakMinutes";
    static final String KEY_FOCUS_BLOCKS_COUNT = "focusBlocksCount";
    static final String KEY_FOCUS_BLOCKS_DATE = "focusBlocksDate";

    static final String NODE_PROFILES = "profiles";
    static final String DEFAULT_PROFILE = "Default";

    /**
     * Maximum allowed length for a profile name, per PRD spec (F-09, F-27).
     * This is tighter than {@link java.util.prefs.Preferences#MAX_NAME_LENGTH}
     * (80); the registry can store longer keys, but the PRD limits the UI-facing
     * name to 32 characters to keep tray menus readable.
     */
    static final int MAX_PROFILE_NAME_LENGTH = 32;

    private AppPrefs() {
    }

    /** The root node for all VisionGuard preferences. */
    static Preferences root() {
        return ROOT;
    }

    /**
     * Returns {@code true} when {@code name} is a valid profile name.
     *
     * <p>
     * A valid name must:
     * <ul>
     * <li>be non-null and non-blank</li>
     * <li>match {@code [A-Za-z0-9 _-]{1,32}} — the PRD-specified character set
     * (ASCII alphanumeric, space, underscore, hyphen) with a maximum length of
     * {@value #MAX_PROFILE_NAME_LENGTH} characters (F-09, F-27)</li>
     * </ul>
     *
     * <p>
     * Note: the underlying {@link java.util.prefs.Preferences} backing store
     * supports node names up to 80 characters, but the PRD limits profile names to
     * 32 to keep tray menus and the profile list readable.
     */
    static boolean isValidProfileName(String name) {
        if (name == null || name.isBlank())
            return false;
        return name.matches("[A-Za-z0-9 _-]{1,32}");
    }

    /** Returns the Preferences node for a named profile. */
    static Preferences profile(String name) {
        if (!isValidProfileName(name))
            name = DEFAULT_PROFILE;
        return ROOT.node(NODE_PROFILES + "/" + name);
    }

    /** Returns the currently active profile name (never null). */
    static String activeProfileName() {
        return ROOT.get(KEY_ACTIVE_PROFILE, DEFAULT_PROFILE);
    }

    /** Sets the active profile name and flushes to backing store. */
    static void setActiveProfile(String name) {
        ROOT.put(KEY_ACTIVE_PROFILE, name);
        try {
            ROOT.flush();
        } catch (BackingStoreException ignored) {
        }
    }

    /**
     * Lists all saved profile names.
     * Ensures the Default profile node exists so there is always at least one.
     */
    static String[] listProfiles() {
        try {
            Preferences node = ROOT.node(NODE_PROFILES);
            if (node.childrenNames().length == 0) {
                // Bootstrap: write default values into the Default profile
                Preferences def = profile(DEFAULT_PROFILE);
                def.putBoolean(KEY_SILENT, false);
                def.putInt(KEY_INTERVAL, 20);
                def.flush();
            }
            String[] names = node.childrenNames();
            java.util.Arrays.sort(names);
            return names;
        } catch (BackingStoreException e) {
            return new String[] { DEFAULT_PROFILE };
        }
    }

    /** Removes a named profile. The Default profile cannot be deleted. */
    static void deleteProfile(String name) {
        if (DEFAULT_PROFILE.equals(name))
            return;
        try {
            profile(name).removeNode();
        } catch (BackingStoreException e) {
            System.err.println("Could not delete profile '" + name + "': " + e.getMessage());
        }
    }
}
