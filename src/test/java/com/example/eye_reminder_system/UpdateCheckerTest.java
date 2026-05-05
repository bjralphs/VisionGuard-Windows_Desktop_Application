package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@Tag("update")
@Tag("unit")
class UpdateCheckerTest {

    // ── parseTagName ──────────────────────────────────────────────────────────

    @Test
    void parseTagName_typicalResponse() {
        String json = "{\"url\":\"...\",\"tag_name\":\"v1.2.0\",\"name\":\"Release 1.2.0\"}";
        assertEquals("v1.2.0", UpdateChecker.parseTagName(json));
    }

    @Test
    void parseTagName_withSpacesAroundColon() {
        String json = "{\"tag_name\" : \"v2.0.0\"}";
        assertEquals("v2.0.0", UpdateChecker.parseTagName(json));
    }

    @Test
    void parseTagName_noTagReturnsNull() {
        assertEquals(null, UpdateChecker.parseTagName("{\"name\":\"no tag here\"}"));
    }

    @Test
    void parseTagName_emptyJsonReturnsNull() {
        assertNull(UpdateChecker.parseTagName("{}"));
    }

    // ── isNewer ───────────────────────────────────────────────────────────────

    @Test
    void isNewer_patchBump_returnsTrue() {
        assertTrue(UpdateChecker.isNewer("v1.0.1", "1.0.0"));
    }

    @Test
    void isNewer_minorBump_returnsTrue() {
        assertTrue(UpdateChecker.isNewer("1.1.0", "1.0.0"));
    }

    @Test
    void isNewer_majorBump_returnsTrue() {
        assertTrue(UpdateChecker.isNewer("v2.0.0", "1.9.9"));
    }

    @Test
    void isNewer_sameVersion_returnsFalse() {
        assertFalse(UpdateChecker.isNewer("v1.0.0", "1.0.0"));
    }

    @Test
    void isNewer_olderTag_returnsFalse() {
        assertFalse(UpdateChecker.isNewer("0.9.0", "1.0.0"));
    }

    @Test
    void isNewer_currentVersionConstantIsNotNewerThanItself() {
        assertFalse(UpdateChecker.isNewer(
                UpdateChecker.CURRENT_VERSION, UpdateChecker.CURRENT_VERSION));
    }

    // ── Pre-release tag handling (L-06) ───────────────────────────────────────

    @Test
    void isNewer_snapshotTagNewerBaseVersionIsStillNewer() {
        // "2.0-SNAPSHOT" base is 2.0 which is newer than 1.9.0
        assertTrue(UpdateChecker.isNewer("v2.0-SNAPSHOT", "1.9.0"),
                "Pre-release tag with higher base must still be detected as newer");
    }

    @Test
    void isNewer_snapshotTagSameBaseNotNewerThanRelease() {
        // "1.0-SNAPSHOT" strips to 1.0 which equals 1.0 — not newer
        assertFalse(UpdateChecker.isNewer("v1.0-SNAPSHOT", "1.0"),
                "Pre-release tag with identical base version must not be newer");
    }

    @Test
    void isNewer_alphaTagSameBaseNotNewer() {
        assertFalse(UpdateChecker.isNewer("2.0-alpha", "2.0"),
                "Alpha tag with same base version must not be newer");
    }

    @Test
    void isNewer_releaseNewerThanSnapshot() {
        // Release "2.0" versus snapshot current "2.0-SNAPSHOT" — same after strip
        assertFalse(UpdateChecker.isNewer("2.0", "2.0-SNAPSHOT"),
                "Release equal to current snapshot base must not be newer");
    }

    @Test
    void isNewer_preReleaseTagOlderBaseIsNotNewer() {
        assertFalse(UpdateChecker.isNewer("1.0-beta", "1.1.0"),
                "Pre-release tag with lower base must not be newer");
    }

    // ── Two-component vs three-component version strings ──────────────────────

    @Test
    void isNewer_twoVsThreeComponent_equalBase_returnsFalse() {
        // "1.0" must equal "1.0.0" — the missing component defaults to 0
        assertFalse(UpdateChecker.isNewer("1.0", "1.0.0"),
                "\"1.0\" must be treated as equal to \"1.0.0\"");
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0"),
                "\"1.0.0\" must be treated as equal to \"1.0\"");
    }

    @Test
    void isNewer_twoVsThreeComponent_tagHasHigherMinor_returnsTrue() {
        assertTrue(UpdateChecker.isNewer("1.1", "1.0.0"),
                "\"1.1\" (two-part) must be newer than \"1.0.0\"");
    }

    @Test
    void isNewer_threeVsTwoComponent_currentHasHigherMinor_returnsFalse() {
        assertFalse(UpdateChecker.isNewer("1.0", "1.1.0"),
                "\"1.0\" must not be newer than \"1.1.0\"");
    }

    @Test
    void isNewer_singleComponent_equalBase_returnsFalse() {
        // "2" must equal "2.0.0"
        assertFalse(UpdateChecker.isNewer("2", "2.0.0"),
                "Single-component \"2\" must equal \"2.0.0\"");
    }

    @Test
    void isNewer_singleComponent_higherMajor_returnsTrue() {
        assertTrue(UpdateChecker.isNewer("3", "2.9.9"),
                "Single-component major bump must be detected as newer");
    }
}
