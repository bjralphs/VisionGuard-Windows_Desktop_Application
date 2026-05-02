package com.example.eye_reminder_system;

import java.util.Objects;

/**
 * Immutable screen-filter preset — a named pair of brightness (0–100) and
 * warmth (0–100) values.
 *
 * <p>
 * Four built-in presets cover the most common use cases. The {@link #CUSTOM}
 * sentinel (brightness = warmth = -1) signals that the user is controlling the
 * manual sliders directly rather than a named preset.
 *
 * <p>
 * Built-in values:
 * <table border="1">
 * <tr>
 * <th>Name</th>
 * <th>Brightness</th>
 * <th>Warmth</th>
 * <th>Intended use</th>
 * </tr>
 * <tr>
 * <td>Daytime</td>
 * <td>100</td>
 * <td>0</td>
 * <td>Full-brightness neutral display</td>
 * </tr>
 * <tr>
 * <td>Evening</td>
 * <td>85</td>
 * <td>40</td>
 * <td>Slight warm-dim at end of work day</td>
 * </tr>
 * <tr>
 * <td>Night</td>
 * <td>70</td>
 * <td>80</td>
 * <td>Deep amber for late-night work</td>
 * </tr>
 * <tr>
 * <td>Movie Mode</td>
 * <td>90</td>
 * <td>20</td>
 * <td>Slightly warm, minimal dim for video</td>
 * </tr>
 * </table>
 */
public final class ScreenFilterPreset {

    // ── Built-in presets ──────────────────────────────────────────────────────

    /** Full brightness, no warmth tint — for daytime use. */
    public static final ScreenFilterPreset DAYTIME = new ScreenFilterPreset("Daytime", 100, 0);

    /** Slight dim and warmth — for end-of-day use. */
    public static final ScreenFilterPreset EVENING = new ScreenFilterPreset("Evening", 85, 40);

    /** Significant dim and deep amber — for late-night use. */
    public static final ScreenFilterPreset NIGHT = new ScreenFilterPreset("Night", 70, 80);

    /** Minimal dim, light warmth — for video playback. */
    public static final ScreenFilterPreset MOVIE_MODE = new ScreenFilterPreset("Movie Mode", 90, 20);

    /**
     * Sentinel indicating manual slider control.
     * {@link #getBrightness()} and {@link #getWarmth()} both return {@code -1}.
     * {@link #isCustom()} returns {@code true}.
     */
    public static final ScreenFilterPreset CUSTOM = new ScreenFilterPreset("Custom", -1, -1);

    /** All presets in display order (the last entry is always {@link #CUSTOM}). */
    public static final ScreenFilterPreset[] ALL = {
            DAYTIME, EVENING, NIGHT, MOVIE_MODE, CUSTOM
    };

    // ── Fields ────────────────────────────────────────────────────────────────

    private final String name;
    private final int brightness;
    private final int warmth;

    /**
     * Creates a new preset. Negative brightness/warmth values are only valid
     * for the {@link #CUSTOM} sentinel.
     *
     * @param name       display name (must not be null)
     * @param brightness 0–100, or -1 for the Custom sentinel
     * @param warmth     0–100, or -1 for the Custom sentinel
     */
    public ScreenFilterPreset(String name, int brightness, int warmth) {
        this.name = Objects.requireNonNull(name, "name");
        this.brightness = brightness;
        this.warmth = warmth;
    }

    // ── Accessors ─────────────────────────────────────────────────────────────

    /** Display name used in the ComboBox and tray menu. */
    public String getName() {
        return name;
    }

    /**
     * Brightness level (0 = darkest, 100 = no dimming), or -1 for {@link #CUSTOM}.
     */
    public int getBrightness() {
        return brightness;
    }

    /**
     * Warmth level (0 = neutral, 100 = maximum amber), or -1 for {@link #CUSTOM}.
     */
    public int getWarmth() {
        return warmth;
    }

    /** Returns {@code true} if this is the {@link #CUSTOM} sentinel. */
    public boolean isCustom() {
        return brightness < 0;
    }

    // ── Lookups ───────────────────────────────────────────────────────────────

    /**
     * Finds the preset whose {@link #getName()} matches {@code name}
     * case-insensitively. Returns {@link #CUSTOM} when no match is found
     * or when {@code name} is {@code null}.
     *
     * @param name the preset name to look up
     * @return matching preset, or {@link #CUSTOM}
     */
    public static ScreenFilterPreset byName(String name) {
        if (name == null)
            return CUSTOM;
        for (ScreenFilterPreset p : ALL) {
            if (p.name.equalsIgnoreCase(name))
                return p;
        }
        return CUSTOM;
    }

    // ── Object contract ───────────────────────────────────────────────────────

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof ScreenFilterPreset p))
            return false;
        return brightness == p.brightness
                && warmth == p.warmth
                && name.equals(p.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, brightness, warmth);
    }

    @Override
    public String toString() {
        return name;
    }
}
