package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies that AppColors constants are non-null and match the palette hex
 * values documented in dark.css lines 7–8.
 */
@Tag("ui")
@Tag("unit")
class AppColorsTest {

    private static void assertHex(javafx.scene.paint.Color color, String hex, String name) {
        assertNotNull(color, name + " must not be null");
        javafx.scene.paint.Color expected = javafx.scene.paint.Color.web(hex);
        assertEquals(expected.getRed(), color.getRed(), 1e-6, name + " red mismatch");
        assertEquals(expected.getGreen(), color.getGreen(), 1e-6, name + " green mismatch");
        assertEquals(expected.getBlue(), color.getBlue(), 1e-6, name + " blue mismatch");
    }

    @Test
    void accentCyanMatchesPalette() {
        assertHex(AppColors.ACCENT_CYAN, "#00D4FF", "ACCENT_CYAN");
    }

    @Test
    void dangerRedMatchesPalette() {
        assertHex(AppColors.DANGER_RED, "#FF5C5C", "DANGER_RED");
    }

    @Test
    void successGreenMatchesPalette() {
        assertHex(AppColors.SUCCESS_GREEN, "#4EC98A", "SUCCESS_GREEN");
    }

    @Test
    void warningAmberMatchesPalette() {
        assertHex(AppColors.WARNING_AMBER, "#FFB347", "WARNING_AMBER");
    }

    @Test
    void labelMutedMatchesPalette() {
        assertHex(AppColors.LABEL_MUTED, "#A8B3C2", "LABEL_MUTED");
    }
}
