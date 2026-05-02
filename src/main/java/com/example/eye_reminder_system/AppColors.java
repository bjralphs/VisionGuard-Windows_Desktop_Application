package com.example.eye_reminder_system;

import javafx.scene.paint.Color;

/**
 * Shared JavaFX {@link Color} constants that match the application's design
 * palette defined in {@code dark.css} (lines 7–8).
 *
 * <p>
 * Centralising these values here ensures that Java code
 * ({@link StatusMenuController},
 * {@link HistoryController}, etc.) and the stylesheet never silently drift
 * apart.
 * Any future palette change requires updating only this file and
 * {@code dark.css}.
 *
 * <p>
 * Palette reference (from {@code dark.css}):
 * 
 * <pre>
 *   Accent  #00D4FF   Hover #35E1FF   Press #00B8E0
 *   Danger  #FF5C5C
 *   Success #4EC98A
 *   Warning #FFB347
 * </pre>
 */
final class AppColors {

    private AppColors() {
    }

    /**
     * Cyan accent — used for active state indicators and sparkline eye-break bars.
     */
    static final Color ACCENT_CYAN = Color.web("#00D4FF");

    /** Red danger — used for paused/inactive state indicators. */
    static final Color DANGER_RED = Color.web("#FF5C5C");

    /** Green success — used for stand-up sparkline bars. */
    static final Color SUCCESS_GREEN = Color.web("#4EC98A");

    /** Amber warning — used for focus-block sparkline bars. */
    static final Color WARNING_AMBER = Color.web("#FFB347");

    /** Muted label colour — used for sparkline row labels. */
    static final Color LABEL_MUTED = Color.web("#A8B3C2");
}
