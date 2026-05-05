package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for toast XML generation
 * ({@link SnoozeSignalHandler#buildToastXml})
 * and sentinel-file snooze signal polling
 * ({@link SnoozeSignalHandler#pollSnoozeMins}).
 */
@Tag("reminder")
@Tag("unit")
class NotificationActionTest {

    // ── buildToastXml ─────────────────────────────────────────────────────────

    @Test
    void buildToastXml_containsTitle() {
        String xml = SnoozeSignalHandler.buildToastXml("My Title", "Some body", false);
        assertTrue(xml.contains("My Title"), "XML must embed the title text");
    }

    @Test
    void buildToastXml_containsMessage() {
        String xml = SnoozeSignalHandler.buildToastXml("Title", "My Message", false);
        assertTrue(xml.contains("My Message"), "XML must embed the message text");
    }

    @Test
    void buildToastXml_withActions_containsSnoozeButton() {
        String xml = SnoozeSignalHandler.buildToastXml("T", "M", true);
        assertTrue(xml.contains("<actions>"), "Must include <actions> element when includeSnoozeAction=true");
        assertTrue(xml.contains("<action"), "Must include <action> element");
        assertTrue(xml.contains("Snooze 5 min"), "Action button label must be 'Snooze 5 min'");
        assertTrue(xml.contains("activationType=\"protocol\""),
                "Action must use protocol activation type");
        assertTrue(xml.contains(SnoozeSignalHandler.PROTOCOL + ":5"),
                "Action arguments must include protocol URI with 5-minute duration");
    }

    @Test
    void buildToastXml_withoutActions_noActionsElement() {
        String xml = SnoozeSignalHandler.buildToastXml("T", "M", false);
        assertFalse(xml.contains("<actions>"), "Must not include <actions> element when includeSnoozeAction=false");
        assertFalse(xml.contains("<action"), "Must not include <action> element");
    }

    @Test
    void buildToastXml_isWellFormedToast() {
        String xml = SnoozeSignalHandler.buildToastXml("Title", "Body", true);
        assertTrue(xml.startsWith("<toast"), "Root element must be <toast>");
        assertTrue(xml.contains("</toast>"), "Must close <toast> element");
        assertTrue(xml.contains("ToastGeneric"), "Must use ToastGeneric binding template");
    }

    @Test
    void buildToastXml_specialCharsPassedThrough() {
        // Caller is expected to pre-escape; builder should not double-escape
        String xml = SnoozeSignalHandler.buildToastXml("A &amp; B", "Body", false);
        assertTrue(xml.contains("A &amp; B"), "Pre-escaped XML entities must be preserved");
    }

    // ── pollSnoozeMins (sentinel file) ────────────────────────────────────────

    @Test
    void pollSnoozeMins_noFile_returnsZero(@TempDir java.nio.file.Path dir) {
        File absent = dir.resolve("snooze.flag").toFile();
        assertEquals(0, SnoozeSignalHandler.pollSnoozeMins(absent),
                "Should return 0 when sentinel file does not exist");
    }

    @Test
    void pollSnoozeMins_withValidContent_returnsMinutes(@TempDir java.nio.file.Path dir) throws Exception {
        File sentinel = dir.resolve("snooze.flag").toFile();
        Files.writeString(sentinel.toPath(), "10");
        assertEquals(10, SnoozeSignalHandler.pollSnoozeMins(sentinel));
    }

    @Test
    void pollSnoozeMins_deletesFileAfterReading(@TempDir java.nio.file.Path dir) throws Exception {
        File sentinel = dir.resolve("snooze.flag").toFile();
        Files.writeString(sentinel.toPath(), "5");
        SnoozeSignalHandler.pollSnoozeMins(sentinel);
        assertFalse(sentinel.exists(), "Sentinel file must be deleted after reading");
    }

    @Test
    void pollSnoozeMins_invalidContent_returnsDefaultFive(@TempDir java.nio.file.Path dir) throws Exception {
        File sentinel = dir.resolve("snooze.flag").toFile();
        Files.writeString(sentinel.toPath(), "not-a-number");
        assertEquals(5, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Malformed content should fall back to 5-minute default");
    }

    @Test
    void pollSnoozeMins_outOfRange_clampsToDefault(@TempDir java.nio.file.Path dir) throws Exception {
        File sentinel = dir.resolve("snooze.flag").toFile();
        Files.writeString(sentinel.toPath(), "9999");
        assertEquals(5, SnoozeSignalHandler.pollSnoozeMins(sentinel),
                "Value outside [1,120] must be clamped to 5-minute default");
    }

    @Test
    void pollSnoozeMins_minBoundary_acceptedAsIs(@TempDir java.nio.file.Path dir) throws Exception {
        File sentinel = dir.resolve("snooze.flag").toFile();
        Files.writeString(sentinel.toPath(), "1");
        assertEquals(1, SnoozeSignalHandler.pollSnoozeMins(sentinel));
    }

    @Test
    void pollSnoozeMins_maxBoundary_acceptedAsIs(@TempDir java.nio.file.Path dir) throws Exception {
        File sentinel = dir.resolve("snooze.flag").toFile();
        Files.writeString(sentinel.toPath(), "120");
        assertEquals(120, SnoozeSignalHandler.pollSnoozeMins(sentinel));
    }

    // ── FocusAssistDetector smoke test ────────────────────────────────────────

    @Test
    void focusAssistDetector_isActive_doesNotThrow() {
        // We cannot assert the return value (it's system-dependent),
        // but it must never throw regardless of OS or registry state.
        assertDoesNotThrow(FocusAssistDetector::isActive);
    }

    @Test
    void focusAssistDetector_nonWindowsOs_returnsFalse() {
        // On non-Windows systems the method must always return false.
        // On Windows CI this is skipped via the isActive() contract.
        if (!System.getProperty("os.name", "").startsWith("Windows")) {
            assertFalse(FocusAssistDetector.isActive());
        }
    }
}
