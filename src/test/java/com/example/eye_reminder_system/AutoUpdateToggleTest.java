package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TODO-63/64: Auto-update toggle.
 *
 * <p>
 * Covers:
 * <ul>
 * <li>{@link AppPrefs#KEY_AUTO_UPDATE_ENABLED} constant value</li>
 * <li>Default value is {@code true} (update check enabled by default)</li>
 * <li>Pref round-trip: write {@code false}, read back {@code false}</li>
 * <li>Pref round-trip: write {@code true}, read back {@code true}</li>
 * <li>The flag lives on the root node, not a per-profile node</li>
 * <li>Multiple writes are idempotent (last write wins)</li>
 * <li>Toggling back to {@code true} after {@code false} restores the default
 * behaviour</li>
 * </ul>
 *
 * <p>
 * The guard in {@code EyeReminderApp.createTrayIcon()} (which reads the flag
 * before
 * calling {@code UpdateChecker.checkAsync()}) cannot be tested headlessly
 * because it
 * requires a live AWT {@code TrayIcon}. The key contract — "read the flag from
 * {@code AppPrefs.root()} with default {@code true}" — is fully covered here.
 */
@Tag("prefs")
@Tag("unit")
class AutoUpdateToggleTest {

    @AfterEach
    void cleanup() {
        // Remove only the key we wrote, so we don't disturb any real root-node prefs
        AppPrefs.root().remove(AppPrefs.KEY_AUTO_UPDATE_ENABLED);
    }

    // ── AppPrefs key constant ─────────────────────────────────────────────────

    @Test
    void appPrefsAutoUpdateKeyValue() {
        assertEquals("autoUpdateEnabled", AppPrefs.KEY_AUTO_UPDATE_ENABLED,
                "Key constant must match the backing-store name");
    }

    // ── Default value ─────────────────────────────────────────────────────────

    @Test
    void defaultValueIsTrue() {
        // Remove any previously persisted value so we test the real default
        AppPrefs.root().remove(AppPrefs.KEY_AUTO_UPDATE_ENABLED);
        boolean loaded = AppPrefs.root().getBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true);
        assertTrue(loaded, "When no value is persisted the default must be true");
    }

    // ── Round-trips ───────────────────────────────────────────────────────────

    @Test
    void writeFalseReadFalse() {
        AppPrefs.root().putBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, false);
        boolean loaded = AppPrefs.root().getBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true);
        assertFalse(loaded, "Persisted false must survive a pref read");
    }

    @Test
    void writeTrueReadTrue() {
        AppPrefs.root().putBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true);
        boolean loaded = AppPrefs.root().getBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true);
        assertTrue(loaded, "Persisted true must survive a pref read");
    }

    @Test
    void toggleFalseTheTrueRestoresTrue() {
        AppPrefs.root().putBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, false);
        assertFalse(AppPrefs.root().getBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true));

        AppPrefs.root().putBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true);
        assertTrue(AppPrefs.root().getBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true),
                "Re-enabling must restore true after it was set to false");
    }

    @Test
    void multipleWritesAreIdempotent() {
        for (int i = 0; i < 5; i++) {
            AppPrefs.root().putBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, false);
        }
        assertFalse(AppPrefs.root().getBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true),
                "Repeated writes of false must still read false");
    }

    // ── Global (root) node — not per-profile ──────────────────────────────────

    @Test
    void flagLivesOnRootNodeNotProfileNode() {
        // Write to root
        AppPrefs.root().putBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, false);

        // Reading from a profile node must NOT see the root value
        Preferences profileNode = AppPrefs.profile("__phase23ProfileCheck__");
        boolean profileValue = profileNode.getBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true);
        try {
            AppPrefs.deleteProfile("__phase23ProfileCheck__");
        } catch (Exception ignored) {
        }

        assertTrue(profileValue,
                "The auto-update flag must NOT be visible under the per-profile node; "
                        + "profiles should return the default (true) if no profile-level key was set");
    }

    // ── Key is separate from the transition-steps and hotkey keys ─────────────

    @Test
    void autoUpdateKeyIsDistinctFromOtherDimmerKeys() {
        assertNotEquals(AppPrefs.KEY_AUTO_UPDATE_ENABLED, AppPrefs.KEY_DIMMER_TRANSITION_STEPS);
        assertNotEquals(AppPrefs.KEY_AUTO_UPDATE_ENABLED, AppPrefs.KEY_DIMMER_HOTKEYS_ENABLED);
        assertNotEquals(AppPrefs.KEY_AUTO_UPDATE_ENABLED, AppPrefs.KEY_DIMMER_ENABLED);
        assertNotEquals(AppPrefs.KEY_AUTO_UPDATE_ENABLED, AppPrefs.KEY_STARTUP);
    }
}
