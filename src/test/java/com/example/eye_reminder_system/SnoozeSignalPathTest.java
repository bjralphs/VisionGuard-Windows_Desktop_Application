package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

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
@Tag("unit")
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

    // ── pollSnoozeMins — sentinel-absent ──────────────────────────────────────

    @Test
    void pollSnoozeMins_noSentinelFile_returnsZero(@TempDir Path dir) {
        File absent = dir.resolve("snooze.flag").toFile();
        assertEquals(0, SnoozeSignalHandler.pollSnoozeMins(absent),
                "Must return 0 when no sentinel file exists");
    }

    // ── pollSnoozeMins — valid range ──────────────────────────────────────────

    @Test
    void pollSnoozeMins_value5_returns5(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "5");
        assertEquals(5, SnoozeSignalHandler.pollSnoozeMins(sentinel));
    }

    @Test
    void pollSnoozeMins_lowerBound1_returns1(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "1");
        assertEquals(1, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Lower bound of range [1, 120] must be accepted");
    }

    @Test
    void pollSnoozeMins_upperBound120_returns120(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "120");
        assertEquals(120, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Upper bound of range [1, 120] must be accepted");
    }

    @Test
    void pollSnoozeMins_uriLikeContent_extractsDigits(@TempDir Path dir) throws Exception {
        // The PowerShell handler may leave the raw URI value in the file
        File sentinel = writeSentinel(dir, "visionguard-snooze:10");
        assertEquals(10, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Must extract digits from URI-like content");
    }

    @Test
    void pollSnoozeMins_whitespaceAroundDigits_isHandled(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "  15  ");
        assertEquals(15, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Leading/trailing whitespace must be trimmed before parsing");
    }

    // ── pollSnoozeMins — out-of-range → default 5 ────────────────────────────

    @Test
    void pollSnoozeMins_zero_returnsDefault5(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "0");
        assertEquals(5, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Value 0 is below range [1, 120]; default 5 must be returned");
    }

    @Test
    void pollSnoozeMins_121_returnsDefault5(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "121");
        assertEquals(5, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Value 121 exceeds range [1, 120]; default 5 must be returned");
    }

    @Test
    void pollSnoozeMins_negative_returnsDefault5(@TempDir Path dir) throws Exception {
        // Digits-only extraction strips the minus sign, so "-5" → "5"
        // but that happens to be in range; use a definitely-invalid value instead
        File sentinel = writeSentinel(dir, "999");
        assertEquals(5, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Value far above 120 must return default 5");
    }

    // ── pollSnoozeMins — malformed → default 5 ───────────────────────────────

    @Test
    void pollSnoozeMins_emptyFile_returnsDefault5(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "");
        assertEquals(5, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Empty sentinel file must return default 5 minutes");
    }

    @Test
    void pollSnoozeMins_alphabeticContent_returnsDefault5(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "abc");
        assertEquals(5, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Non-numeric content must return default 5 minutes");
    }

    @Test
    void pollSnoozeMins_specialCharsOnly_returnsDefault5(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "!@#$%");
        assertEquals(5, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Special-character-only content must return default 5 minutes");
    }

    // ── pollSnoozeMins — sentinel deleted after read ──────────────────────────

    @Test
    void pollSnoozeMins_deletesFileAfterRead(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "5");
        SnoozeSignalHandler.pollSnoozeMins(sentinel);
        assertFalse(sentinel.exists(),
                "Sentinel file must be deleted after a successful poll");
    }

    @Test
    void pollSnoozeMins_deletesFileOnMalformed(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "not-a-number");
        SnoozeSignalHandler.pollSnoozeMins(sentinel);
        assertFalse(sentinel.exists(),
                "Sentinel file must be deleted even when content is malformed");
    }

    @Test
    void pollSnoozeMins_subsequentPoll_returnsZero(@TempDir Path dir) throws Exception {
        File sentinel = writeSentinel(dir, "30");
        assertEquals(30, SnoozeSignalHandler.pollSnoozeMins(sentinel));
        // Second poll — file should be gone
        assertEquals(0, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Second poll must return 0 (sentinel already deleted)");
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static File writeSentinel(Path dir, String content) throws Exception {
        Path p = dir.resolve("snooze.flag");
        Files.writeString(p, content);
        return p.toFile();
    }
}
