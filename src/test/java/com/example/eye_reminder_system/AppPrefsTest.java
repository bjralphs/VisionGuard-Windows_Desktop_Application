package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

@Tag("prefs")
@Tag("unit")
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
        void isValidProfileName_exactlyPrdMaxLength_returnsTrue() {
                // PRD caps profile names at MAX_PROFILE_NAME_LENGTH (32); exactly 32 valid
                // chars must pass
                String maxName = "A".repeat(AppPrefs.MAX_PROFILE_NAME_LENGTH);
                assertTrue(AppPrefs.isValidProfileName(maxName),
                                "Name of exactly " + AppPrefs.MAX_PROFILE_NAME_LENGTH + " chars must be valid");
        }

        @Test
        void isValidProfileName_overPrdMaxLength_returnsFalse() {
                // 33+ character names exceed the PRD limit of 32
                String longName = "A".repeat(AppPrefs.MAX_PROFILE_NAME_LENGTH + 1);
                assertFalse(AppPrefs.isValidProfileName(longName),
                                "Name exceeding MAX_PROFILE_NAME_LENGTH must be rejected");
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

        // ── Extended validation edge cases (P2-T4 / P4-T3) ──────────────────────
        //
        // The PRD (F-09, F-27) specifies [A-Za-z0-9 _-]{1,32} as the valid character
        // set. These tests verify the IMPLEMENTED regex behaviour (P4-T3).

        @Test
        void isValidProfileName_singleChar_returnsTrue() {
                // Minimum viable name: one non-blank character
                assertTrue(AppPrefs.isValidProfileName("A"),
                                "Single-character name must be valid");
                assertTrue(AppPrefs.isValidProfileName("1"),
                                "Single digit must be valid");
                assertTrue(AppPrefs.isValidProfileName("-"),
                                "Single hyphen must be valid (current permissive impl)");
        }

        @Test
        void isValidProfileName_underscoreAndHyphen_returnsTrue() {
                // PRD explicitly allows _ and - ; code must too
                assertTrue(AppPrefs.isValidProfileName("Work_Profile"),
                                "Underscore must be allowed");
                assertTrue(AppPrefs.isValidProfileName("Home-Setup"),
                                "Hyphen must be allowed");
                assertTrue(AppPrefs.isValidProfileName("Late-Night_Focus"),
                                "Mixed hyphen and underscore must be allowed");
        }

        @Test
        void isValidProfileName_leadingTrailingSpaces_returnsTrue() {
                // Space is explicitly in the PRD character set [A-Za-z0-9 _-].
                // Leading/trailing spaces on an otherwise valid name are therefore permitted.
                assertTrue(AppPrefs.isValidProfileName(" Work "),
                                "Leading/trailing spaces are permitted — space is in the PRD charset");
                assertTrue(AppPrefs.isValidProfileName(" Home Setup "),
                                "Embedded spaces with leading/trailing spaces must be valid");
        }

        @Test
        void isValidProfileName_backslash_returnsFalse() {
                // Backslash is not in the PRD charset [A-Za-z0-9 _-] — must be rejected
                assertFalse(AppPrefs.isValidProfileName("Work\\Home"),
                                "Backslash is not in the PRD character set and must be rejected");
        }

        @Test
        void isValidProfileName_tabAndNewline_returnsFalse() {
                // Tab and newline are whitespace control characters not in [A-Za-z0-9 _-]
                assertFalse(AppPrefs.isValidProfileName("A\tB"),
                                "Tab character is not in the PRD charset and must be rejected");
                assertFalse(AppPrefs.isValidProfileName("A\nB"),
                                "Newline character is not in the PRD charset and must be rejected");
        }

        @Test
        void isValidProfileName_unicodeLetter_returnsFalse() {
                // PRD charset [A-Za-z0-9 _-] is ASCII-only; non-ASCII characters are rejected
                assertFalse(AppPrefs.isValidProfileName("Büro"),
                                "Accented characters are outside the PRD charset and must be rejected");
                assertFalse(AppPrefs.isValidProfileName("会議"),
                                "CJK characters are outside the PRD charset and must be rejected");
        }

        @Test
        void isValidProfileName_multipleSlashes_returnsFalse() {
                // All slash positions must be rejected, not just the first
                assertFalse(AppPrefs.isValidProfileName("a/b/c"),
                                "Multiple slashes must be rejected");
                assertFalse(AppPrefs.isValidProfileName("/leading"),
                                "Leading slash must be rejected");
                assertFalse(AppPrefs.isValidProfileName("trailing/"),
                                "Trailing slash must be rejected");
        }

        @Test
        void isValidProfileName_onlySpaces_returnsFalse() {
                // isBlank() returns true for all-whitespace strings
                assertFalse(AppPrefs.isValidProfileName("\t"),
                                "Tab-only string is blank — must be rejected");
                assertFalse(AppPrefs.isValidProfileName("\n"),
                                "Newline-only string is blank — must be rejected");
                assertFalse(AppPrefs.isValidProfileName(" \t "),
                                "Mixed whitespace-only string is blank — must be rejected");
        }

        @Test
        void isValidProfileName_prdMaxLength_constant() {
                // PRD caps profile names at 32 characters (F-09, F-27)
                assertEquals(32, AppPrefs.MAX_PROFILE_NAME_LENGTH,
                                "MAX_PROFILE_NAME_LENGTH must be 32 per PRD spec");
                // The underlying Preferences backing store supports up to 80 chars;
                // AppPrefs enforces the tighter PRD limit in isValidProfileName().
                assertEquals(80, java.util.prefs.Preferences.MAX_NAME_LENGTH,
                                "Preferences.MAX_NAME_LENGTH must be 80 — backing store has more headroom than PRD allows");
        }

        // ── Exception-path behavioral contracts ─────────────────────────────────────

        /**
         * setActiveProfile() must never throw even if flush encounters backing-store
         * errors.
         */
        @Test
        void setActiveProfile_doesNotThrow() {
                assertDoesNotThrow(() -> AppPrefs.setActiveProfile(TEST_PROFILE),
                                "setActiveProfile() must not propagate BackingStoreException");
        }

        /** setActiveProfile() / activeProfileName() round-trip preserves the value. */
        @Test
        void setActiveProfile_roundTrip() {
                String saved = AppPrefs.activeProfileName();
                try {
                        AppPrefs.setActiveProfile(TEST_PROFILE);
                        assertEquals(TEST_PROFILE, AppPrefs.activeProfileName(),
                                        "activeProfileName() must reflect value written by setActiveProfile()");
                } finally {
                        AppPrefs.setActiveProfile(saved);
                }
        }

        /**
         * listProfiles() must always return at least one element (the Default profile).
         */
        @Test
        void listProfiles_neverReturnsEmpty() {
                String[] profiles = AppPrefs.listProfiles();
                assertTrue(profiles.length >= 1,
                                "listProfiles() must always return at least one profile");
        }

        /** deleteProfile() on a non-existent profile must not throw. */
        @Test
        void deleteProfile_nonExistentProfile_isNoOp() {
                assertDoesNotThrow(() -> AppPrefs.deleteProfile("__NotARealProfile_9999__"),
                                "deleteProfile() on a non-existent profile must not throw");
        }
}
