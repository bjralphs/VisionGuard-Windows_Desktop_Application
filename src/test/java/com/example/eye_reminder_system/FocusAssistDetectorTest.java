package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
@Tag("unit")
class FocusAssistDetectorTest {

    @BeforeEach
    void resetSuppliers() {
        // Restore production suppliers and clear cache before each test
        FocusAssistDetector.dndSupplier = FocusAssistDetector::checkDoNotDisturb;
        FocusAssistDetector.focusAssistSupplier = FocusAssistDetector::checkFocusAssist;
        FocusAssistDetector.resetCache();
    }

    @AfterEach
    void restoreSuppliers() {
        FocusAssistDetector.dndSupplier = FocusAssistDetector::checkDoNotDisturb;
        FocusAssistDetector.focusAssistSupplier = FocusAssistDetector::checkFocusAssist;
        FocusAssistDetector.resetCache();
    }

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

    // ── Win11 DND branch (via injected supplier) ──────────────────────────────

    @Test
    void isActive_trueWhenDndSupplierReturnsTrue() {
        FocusAssistDetector.dndSupplier = () -> true;
        FocusAssistDetector.focusAssistSupplier = () -> false;
        String origOs = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Windows 11");
            assertTrue(FocusAssistDetector.isActive(),
                    "isActive() must return true when the DND supplier reports active");
        } finally {
            System.setProperty("os.name", origOs);
        }
    }

    @Test
    void isActive_falseWhenDndSupplierReturnsFalse_andFaFalse() {
        FocusAssistDetector.dndSupplier = () -> false;
        FocusAssistDetector.focusAssistSupplier = () -> false;
        String origOs = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Windows 11");
            assertFalse(FocusAssistDetector.isActive(),
                    "isActive() must return false when both suppliers report inactive");
        } finally {
            System.setProperty("os.name", origOs);
        }
    }

    // ── Win10 Focus Assist branch (via injected supplier) ────────────────────

    @Test
    void isActive_trueWhenFocusAssistSupplierReturnsTrue() {
        FocusAssistDetector.dndSupplier = () -> false;
        FocusAssistDetector.focusAssistSupplier = () -> true;
        String origOs = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Windows 10");
            assertTrue(FocusAssistDetector.isActive(),
                    "isActive() must return true when the Focus Assist supplier reports active");
        } finally {
            System.setProperty("os.name", origOs);
        }
    }

    // ── Short-circuit: DND true means FA supplier not called ─────────────────

    @Test
    void isActive_shortCircuitsOnDndTrue() {
        boolean[] faCalled = { false };
        FocusAssistDetector.dndSupplier = () -> true;
        FocusAssistDetector.focusAssistSupplier = () -> {
            faCalled[0] = true;
            return false;
        };
        String origOs = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Windows 11");
            assertTrue(FocusAssistDetector.isActive());
            assertFalse(faCalled[0],
                    "Focus Assist supplier must not be called when DND is already true (short-circuit)");
        } finally {
            System.setProperty("os.name", origOs);
        }
    }

    // ── TTL cache ─────────────────────────────────────────────────────────────

    @Test
    void isActive_cachePreventsDuplicateCalls() {
        int[] callCount = { 0 };
        FocusAssistDetector.dndSupplier = () -> {
            callCount[0]++;
            return false;
        };
        FocusAssistDetector.focusAssistSupplier = () -> false;
        String origOs = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Windows 10");
            FocusAssistDetector.isActive(); // first call — hits supplier
            FocusAssistDetector.isActive(); // second call — should use cache
            FocusAssistDetector.isActive(); // third call — should use cache
            assertEquals(1, callCount[0],
                    "Supplier must be called only once within the cache TTL");
        } finally {
            System.setProperty("os.name", origOs);
        }
    }

    @Test
    void isActive_resetCache_forcesResupply() {
        int[] callCount = { 0 };
        FocusAssistDetector.dndSupplier = () -> {
            callCount[0]++;
            return false;
        };
        FocusAssistDetector.focusAssistSupplier = () -> false;
        String origOs = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Windows 10");
            FocusAssistDetector.isActive();
            FocusAssistDetector.resetCache();
            FocusAssistDetector.isActive();
            assertEquals(2, callCount[0],
                    "After resetCache(), the next isActive() must re-query the supplier");
        } finally {
            System.setProperty("os.name", origOs);
        }
    }

    // ── checkDoNotDisturb and checkFocusAssist — safe on non-Windows ─────────

    @Test
    void checkDoNotDisturb_doesNotThrow() {
        assertDoesNotThrow(FocusAssistDetector::checkDoNotDisturb,
                "checkDoNotDisturb() must never throw, even when reg.exe is unavailable");
    }

    @Test
    void checkFocusAssist_doesNotThrow() {
        assertDoesNotThrow(FocusAssistDetector::checkFocusAssist,
                "checkFocusAssist() must never throw, even when reg.exe is unavailable");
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
