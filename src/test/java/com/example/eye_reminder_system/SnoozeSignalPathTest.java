package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SnoozeSignalHandler#SENTINEL} path-separator fix
 * (G-8).
 *
 * <p>
 * Before the fix, {@code SENTINEL} was constructed as
 * {@code new File(APPDATA, "VisionGuard\\snooze.flag")}.
 * On macOS / Linux the back-slash is treated as part of the filename,
 * making the path structure wrong. After the fix it is constructed as
 * {@code new File(new File(APPDATA, "VisionGuard"), "snooze.flag")}
 * which uses {@link java.io.File#separator} on every platform.
 */
@Tag("reminder")
class SnoozeSignalPathTest {

    // ── SENTINEL path structure ───────────────────────────────────────────────

    /** The immediate parent directory must be named exactly {@code VisionGuard}. */
    @Test
    void sentinelParentDirIsVisionGuard() {
        assertEquals("VisionGuard",
                SnoozeSignalHandler.SENTINEL.getParentFile().getName(),
                "SENTINEL parent directory must be named 'VisionGuard'");
    }

    /** The sentinel filename must be exactly {@code snooze.flag}. */
    @Test
    void sentinelFileNameIsSnoozeFlag() {
        assertEquals("snooze.flag",
                SnoozeSignalHandler.SENTINEL.getName(),
                "SENTINEL filename must be 'snooze.flag'");
    }

    /** The grandparent directory must be non-null (APPDATA resolved correctly). */
    @Test
    void sentinelGrandparentIsNonNull() {
        assertNotNull(SnoozeSignalHandler.SENTINEL.getParentFile().getParentFile(),
                "SENTINEL grandparent (APPDATA dir) must be non-null");
    }

    /**
     * The parent directory name must not itself contain a path separator.
     * This catches the pre-fix bug where the back-slash leaked into the name
     * on non-Windows systems.
     */
    @Test
    void sentinelParentNameContainsNoPathSeparator() {
        String parentName = SnoozeSignalHandler.SENTINEL.getParentFile().getName();
        assertFalse(parentName.contains("\\"),
                "Parent dir name must not contain '\\' but was: " + parentName);
        assertFalse(parentName.contains("/"),
                "Parent dir name must not contain '/' but was: " + parentName);
    }

    // ── Non-Windows safety ────────────────────────────────────────────────────

    /** isProtocolRegistered() must return false and not throw on non-Windows. */
    @Test
    void protocolNotRegisteredOnNonWindows() {
        String orig = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Mac OS X");
            assertFalse(SnoozeSignalHandler.isProtocolRegistered(),
                    "Protocol must not be registered on non-Windows");
        } finally {
            System.setProperty("os.name", orig);
        }
    }
}
