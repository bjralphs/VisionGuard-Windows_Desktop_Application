package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Gap-closure tests.
 *
 * <ul>
 * <li>G-1 regression — {@link FocusAssistDetector#isActive()} guard is
 * present and returns {@code false} on non-Windows.</li>
 * <li>G-2 — CI workflow file exists in the repository.</li>
 * <li>G-3 — {@link UpdateChecker#CURRENT_VERSION} is a parseable,
 * non-placeholder version string.</li>
 * <li>G-4 — {@link DarkModeDetector#isDarkMode()} never throws.</li>
 * <li>G-8 pre-conditions — {@link SnoozeSignalHandler#SENTINEL} has
 * the expected path structure.</li>
 * </ul>
 */
@Tag("focus")
class FocusAssistDetectorTest {

    // ── G-1: FocusAssist guard regression ────────────────────────────────────

    /** isActive() must return false and not throw on any non-Windows OS. */
    @Test
    void focusAssistFalseOnNonWindows() {
        String orig = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Linux");
            assertFalse(FocusAssistDetector.isActive(),
                    "FocusAssistDetector.isActive() must return false on non-Windows");
        } finally {
            System.setProperty("os.name", orig);
        }
    }

    // ── G-2: CI workflow file ─────────────────────────────────────────────────

    /** The GitHub Actions workflow file must exist in the repository root. */
    @Test
    void ciWorkflowFileExists() {
        // Resolve relative to the working directory used by Maven (project root)
        File wf = new File(".github/workflows/ci.yml");
        assertTrue(wf.exists(),
                "CI workflow must exist at .github/workflows/ci.yml (G-2)");
    }

    // ── G-3: UpdateChecker.CURRENT_VERSION ───────────────────────────────────

    @Test
    void currentVersionIsNotNull() {
        assertNotNull(UpdateChecker.CURRENT_VERSION);
    }

    @Test
    void currentVersionIsNotBlank() {
        assertFalse(UpdateChecker.CURRENT_VERSION.isBlank(),
                "CURRENT_VERSION must not be blank");
    }

    @Test
    void currentVersionIsNotUnresolvedPlaceholder() {
        assertFalse(UpdateChecker.CURRENT_VERSION.contains("${"),
                "CURRENT_VERSION must not contain an unresolved Maven placeholder: "
                        + UpdateChecker.CURRENT_VERSION);
    }

    @Test
    void currentVersionUsableInIsNewer() {
        // isNewer must not throw when called with the real CURRENT_VERSION
        assertDoesNotThrow(() -> UpdateChecker.isNewer("99.0.0", UpdateChecker.CURRENT_VERSION));
        assertTrue(UpdateChecker.isNewer("99.0.0", UpdateChecker.CURRENT_VERSION),
                "99.0.0 must be newer than " + UpdateChecker.CURRENT_VERSION);
    }

    // ── G-4: DarkModeDetector ─────────────────────────────────────────────────

    @Test
    void darkModeDetectionDoesNotThrow() {
        assertDoesNotThrow(DarkModeDetector::isDarkMode,
                "DarkModeDetector.isDarkMode() must never throw (G-4)");
    }
}
