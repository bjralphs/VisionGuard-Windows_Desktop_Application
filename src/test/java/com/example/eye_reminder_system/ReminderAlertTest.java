package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * G-9 cleanup.
 *
 * <ul>
 * <li><b>G-9</b>: {@link Reminder#closeAnyOpenAlert()} is a public static
 * method that safely handles the "no alert open" case; it is called by
 * {@link StatusMenuController#terminateProgram()} before
 * {@code System.exit()}.</li>
 * <li><b>G-4 (Windows)</b>: {@link WindowsPlatformServices#isDarkMode()} uses
 * a 5-minute TTL cache so mid-session theme switches are detected.</li>
 * </ul>
 */
@Tag("reminder")
@Tag("unit")
class ReminderAlertTest {

    // ── G-4: WindowsPlatformServices isDarkMode timed cache ───────────────────

    /**
     * Repeated rapid calls to {@link WindowsPlatformServices#isDarkMode()} must
     * return the same value (cache is not expired within milliseconds).
     */
    @Test
    void windowsPlatformServicesDarkModeStableWithinTtl() {
        WindowsPlatformServices svc = new WindowsPlatformServices();
        boolean first = svc.isDarkMode();
        boolean second = svc.isDarkMode();
        assertEquals(first, second,
                "isDarkMode() must return a stable cached value within the TTL");
    }

    /** {@link WindowsPlatformServices#isDarkMode()} must not throw. */
    @Test
    void windowsPlatformServicesDarkModeDoesNotThrow() {
        assertDoesNotThrow(() -> new WindowsPlatformServices().isDarkMode());
    }

    // ── G-9: Reminder.closeAnyOpenAlert() ────────────────────────────────────

    /**
     * Calling {@link Reminder#closeAnyOpenAlert()} when no alert is open
     * must be a safe no-op (no exception, no hang).
     */
    @Test
    void closeAnyOpenAlertIsNoOpWhenNoneOpen() {
        assertDoesNotThrow(Reminder::closeAnyOpenAlert,
                "closeAnyOpenAlert() must not throw when no alert is showing");
    }

    /**
     * Calling {@link Reminder#closeAnyOpenAlert()} twice in a row must not
     * throw; the second call sees a null reference and must be silent.
     */
    @Test
    void closeAnyOpenAlertIdempotent() {
        assertDoesNotThrow(() -> {
            Reminder.closeAnyOpenAlert();
            Reminder.closeAnyOpenAlert();
        }, "closeAnyOpenAlert() must be idempotent");
    }
}
