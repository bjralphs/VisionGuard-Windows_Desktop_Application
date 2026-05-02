package com.example.eye_reminder_system;

/**
 * Facade for native system notifications.
 * Delegates to {@link PlatformServicesFactory} so the same call site in
 * {@link Reminder} works on both Windows and macOS without modification.
 */
public final class ToastNotifier {

    private ToastNotifier() {
    }

    /**
     * Attempts to display a native notification via the current OS implementation.
     *
     * @param title   Short heading text
     * @param message Body text
     * @return {@code true} if the notification was delivered successfully
     */
    public static boolean show(String title, String message) {
        return PlatformServicesFactory.get().showNotification(title, message);
    }
}
