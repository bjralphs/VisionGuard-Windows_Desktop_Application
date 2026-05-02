package com.example.eye_reminder_system;

/**
 * Facade for OS dark-mode detection.
 * Delegates to {@link PlatformServicesFactory} so the same call site works on
 * both Windows and macOS without any changes to {@link StatusMenu} or
 * {@link About}.
 */
public final class DarkModeDetector {

    private DarkModeDetector() {
    }

    /**
     * Returns {@code true} if the OS is currently using dark mode.
     * The result is cached inside the underlying {@link PlatformServices}
     * implementation.
     */
    public static boolean isDarkMode() {
        return PlatformServicesFactory.get().isDarkMode();
    }
}
