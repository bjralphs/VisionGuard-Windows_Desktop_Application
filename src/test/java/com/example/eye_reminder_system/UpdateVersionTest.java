package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Version injection and dark-mode timed cache.
 *
 * <ul>
 * <li>G-3 full: {@link UpdateChecker#CURRENT_VERSION} is injected from
 * Maven-filtered {@code version.properties} at build time.</li>
 * <li>G-4 full: {@link DarkModeDetector#isDarkMode()} re-checks the OS
 * theme after the TTL expires; repeated calls are safe.</li>
 * </ul>
 */
@Tag("update")
@Tag("unit")
class UpdateVersionTest {

    // ── G-3: version injected from filtered properties ────────────────────────

    /** After Maven filtering, the version must not contain a raw ${…} token. */
    @Test
    void versionDoesNotContainMavenToken() {
        assertFalse(UpdateChecker.CURRENT_VERSION.contains("${"),
                "version.properties was not filtered — raw token present: "
                        + UpdateChecker.CURRENT_VERSION);
    }

    /** The injected version must have at least two dot-separated numeric parts. */
    @Test
    void versionIsSemVer() {
        String v = UpdateChecker.CURRENT_VERSION;
        // Strip leading 'v' and optional '-SNAPSHOT' qualifier
        String clean = v.startsWith("v") ? v.substring(1) : v;
        clean = clean.replaceFirst("-SNAPSHOT$", "");
        String[] parts = clean.split("\\.");
        assertTrue(parts.length >= 2,
                "Version must be at least major.minor but was: " + v);
        for (String part : parts) {
            assertDoesNotThrow(() -> Integer.parseInt(part),
                    "Each version component must be numeric: " + part + " in " + v);
        }
    }

    /** Older tag is correctly detected as older than CURRENT_VERSION. */
    @Test
    void olderTagNotNewerThanCurrent() {
        assertFalse(UpdateChecker.isNewer("0.0.1", UpdateChecker.CURRENT_VERSION),
                "0.0.1 must not be newer than " + UpdateChecker.CURRENT_VERSION);
    }

    // ── G-4: dark-mode timed cache ────────────────────────────────────────────

    /** Calling isDarkMode() five times in quick succession must not throw. */
    @Test
    void darkModeMultipleCallsDoNotThrow() {
        assertDoesNotThrow(() -> {
            for (int i = 0; i < 5; i++) {
                DarkModeDetector.isDarkMode();
            }
        }, "Repeated isDarkMode() calls must be safe");
    }

    /** isDarkMode() returns the same value in a short window (TTL not expired). */
    @Test
    void darkModeStableWithinTtlWindow() {
        boolean first = DarkModeDetector.isDarkMode();
        boolean second = DarkModeDetector.isDarkMode();
        assertEquals(first, second,
                "isDarkMode() must return a stable value within the TTL window");
    }

    // ── M-02: AppPrefs.VERSION in sync with UpdateChecker.CURRENT_VERSION ─────

    @Test
    void appPrefsVersionMatchesUpdateCheckerVersion() {
        assertEquals(UpdateChecker.CURRENT_VERSION, AppPrefs.VERSION,
                "AppPrefs.VERSION must match UpdateChecker.CURRENT_VERSION "
                        + "so the header and update comparison use the same value");
    }

    // ── Phase 4: production release guards ─────────────────────────────────────

    /**
     * Fails if a SNAPSHOT or pre-release qualifier slips into a production build.
     */
    @Test
    void versionHasNoSnapshotQualifier() {
        String v = UpdateChecker.CURRENT_VERSION;
        assertFalse(v.toUpperCase().contains("SNAPSHOT"),
                "Production build must not use SNAPSHOT version: " + v);
    }

    /**
     * Version must have exactly three dot-separated numeric components
     * (major.minor.patch).
     */
    @Test
    void versionIsThreePartSemVer() {
        String v = UpdateChecker.CURRENT_VERSION;
        String clean = v.startsWith("v") ? v.substring(1) : v;
        String[] parts = clean.split("\\.", -1);
        assertEquals(3, parts.length,
                "Version must be major.minor.patch but was: " + v);
        for (String part : parts) {
            assertDoesNotThrow(() -> Integer.parseInt(part),
                    "Each component must be numeric: '" + part + "' in " + v);
        }
    }

    /** Sanity-check that 1.0.0 is considered older than a hypothetical 2.0.0. */
    @Test
    void productionVersion_olderThanNextMajor() {
        assertTrue(UpdateChecker.isNewer("2.0.0", UpdateChecker.CURRENT_VERSION),
                "2.0.0 must be considered newer than the current production version");
    }
}
