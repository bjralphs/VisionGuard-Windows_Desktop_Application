package com.example.eye_reminder_system;

/**
 * Abstracts OS-specific operations so the rest of the application can run
 * without change on both Windows and macOS.
 */
public interface PlatformServices {

    /**
     * Returns {@code true} if the OS is currently using dark mode.
     * Implementations are expected to cache the result.
     */
    boolean isDarkMode();

    /**
     * Attempts to display a native system notification.
     *
     * @param title   Short heading text
     * @param message Body text
     * @return {@code true} if the notification was delivered successfully
     */
    boolean showNotification(String title, String message);

    /**
     * Registers or deregisters the application as a login/startup item.
     * The running executable path is resolved from {@link ProcessHandle}.
     *
     * @param enable {@code true} to enable startup, {@code false} to disable
     */
    void setStartupOnLogin(boolean enable);

    /**
     * Reads the current state of the OS login/startup entry for this application.
     * Returns {@code false} on any error or if the entry does not exist.
     */
    boolean isStartupOnLogin();
}
