package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

@Tag("prefs")
class AppPrefsTest {

    private static final String TEST_PROFILE = "__TestProfile_Unit__";
    private String originalActiveProfile;

    @BeforeEach
    void saveState() {
        originalActiveProfile = AppPrefs.activeProfileName();
        // Clean up any leftover test profile from a previous failed run
        AppPrefs.deleteProfile(TEST_PROFILE);
    }

    @AfterEach
    void restoreState() {
        AppPrefs.deleteProfile(TEST_PROFILE);
        AppPrefs.setActiveProfile(originalActiveProfile);
    }

    @Test
    void defaultProfileName_isDefault() {
        assertEquals("Default", AppPrefs.DEFAULT_PROFILE);
    }

    @Test
    void keyConstants_areNonEmpty() {
        assertAll(
                () -> assertFalse(AppPrefs.KEY_SILENT.isEmpty()),
                () -> assertFalse(AppPrefs.KEY_INTERVAL.isEmpty()),
                () -> assertFalse(AppPrefs.KEY_STARTUP.isEmpty()),
                () -> assertFalse(AppPrefs.KEY_SOUND_PATH.isEmpty()),
                () -> assertFalse(AppPrefs.KEY_COUNT.isEmpty()),
                () -> assertFalse(AppPrefs.KEY_COUNT_DATE.isEmpty()),
                () -> assertFalse(AppPrefs.KEY_ACTIVE_PROFILE.isEmpty()));
    }

    @Test
    void listProfiles_alwaysContainsDefault() {
        String[] profiles = AppPrefs.listProfiles();
        assertTrue(Arrays.asList(profiles).contains(AppPrefs.DEFAULT_PROFILE));
    }

    @Test
    void profileCrud_writeReadDelete() {
        // Write
        AppPrefs.profile(TEST_PROFILE).putInt(AppPrefs.KEY_INTERVAL, 42);
        // Read back
        int val = AppPrefs.profile(TEST_PROFILE).getInt(AppPrefs.KEY_INTERVAL, -1);
        assertEquals(42, val);
        // Delete
        AppPrefs.deleteProfile(TEST_PROFILE);
        // After deletion the node is recreated empty; default value is returned
        int afterDel = AppPrefs.profile(TEST_PROFILE).getInt(AppPrefs.KEY_INTERVAL, -1);
        assertEquals(-1, afterDel);
    }

    @Test
    void deleteDefaultProfile_isNoOp() {
        assertDoesNotThrow(() -> AppPrefs.deleteProfile(AppPrefs.DEFAULT_PROFILE));
        // Default must still be present
        assertTrue(Arrays.asList(AppPrefs.listProfiles()).contains(AppPrefs.DEFAULT_PROFILE));
    }

    @Test
    void activeProfileName_neverNull() {
        assertNotNull(AppPrefs.activeProfileName());
        assertFalse(AppPrefs.activeProfileName().isEmpty());
    }

    // ── isValidProfileName (L-07) ───────────────────────────────────────────────

    @Test
    void isValidProfileName_regularName_returnsTrue() {
        assertTrue(AppPrefs.isValidProfileName("Work"));
        assertTrue(AppPrefs.isValidProfileName("Home Setup"));
        assertTrue(AppPrefs.isValidProfileName("Default"));
    }

    @Test
    void isValidProfileName_null_returnsFalse() {
        assertFalse(AppPrefs.isValidProfileName(null));
    }

    @Test
    void isValidProfileName_blank_returnsFalse() {
        assertFalse(AppPrefs.isValidProfileName(""));
        assertFalse(AppPrefs.isValidProfileName("   "));
    }

    @Test
    void isValidProfileName_slash_returnsFalse() {
        assertFalse(AppPrefs.isValidProfileName("Work/Home"),
                "Slash would create unintended sub-nodes");
    }

    @Test
    void isValidProfileName_nulChar_returnsFalse() {
        assertFalse(AppPrefs.isValidProfileName("bad\0name"),
                "NUL character must be rejected");
    }

    @Test
    void isValidProfileName_exactlyMaxLength_returnsTrue() {
        String maxName = "A".repeat(java.util.prefs.Preferences.MAX_NAME_LENGTH);
        assertTrue(AppPrefs.isValidProfileName(maxName),
                "Name of exactly MAX_NAME_LENGTH chars must be valid");
    }

    @Test
    void isValidProfileName_overMaxLength_returnsFalse() {
        String longName = "A".repeat(java.util.prefs.Preferences.MAX_NAME_LENGTH + 1);
        assertFalse(AppPrefs.isValidProfileName(longName),
                "Name exceeding MAX_NAME_LENGTH must be rejected");
    }

    @Test
    void profileWithInvalidName_fallsBackToDefault() {
        // profile() must silently use DEFAULT_PROFILE for invalid names
        // (regression guard: must not throw an IllegalArgumentException)
        assertDoesNotThrow(() -> AppPrefs.profile("bad/name"),
                "profile() with slash must not throw");
        assertDoesNotThrow(() -> AppPrefs.profile(""),
                "profile() with blank name must not throw");
        assertDoesNotThrow(() -> AppPrefs.profile(null),
                "profile() with null must not throw");
    }
}
