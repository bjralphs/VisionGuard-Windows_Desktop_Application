package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless unit tests for {@link DarkModeDetector}.
 *
 * <p>
 * {@code DarkModeDetector.isDarkMode()} delegates to
 * {@link PlatformServicesFactory#get()}{@code .isDarkMode()}, which reads a
 * Windows registry key via JNA. The return value depends on the OS theme at
 * the time of the call, so tests validate contract invariants rather than a
 * specific boolean result.
 *
 * <p>
 * Coverage: V5-GAP-04.
 */
@Tag("platform")
@Tag("unit")
class DarkModeDetectorTest {

    @Test
    void isDarkMode_doesNotThrow() {
        assertDoesNotThrow(DarkModeDetector::isDarkMode,
                "isDarkMode() must never throw on any Windows version or registry state");
    }

    @Test
    void isDarkMode_returnsConsistentResultOnRepeatedCalls() {
        // The detector caches the result internally; two back-to-back calls must
        // agree (same OS theme state during a single test run).
        boolean first = DarkModeDetector.isDarkMode();
        boolean second = DarkModeDetector.isDarkMode();
        assertEquals(first, second,
                "isDarkMode() must return the same value on consecutive calls within a single run");
    }
}
