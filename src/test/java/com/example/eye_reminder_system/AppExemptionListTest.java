package com.example.eye_reminder_system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Isolated unit tests for {@link AppExemptionList}.
 *
 * <p>
 * Tests use the package-private
 * {@link AppExemptionList#AppExemptionList(Preferences)}
 * constructor to inject a temporary, test-scoped {@link Preferences} node so
 * that
 * production registry keys are never touched.
 */
@Tag("wellness")
@Tag("unit")
class AppExemptionListTest {

    private static final String TEST_NODE_NAME = "com/example/eye_reminder_system/__AelTest__";

    private Preferences testNode;
    private AppExemptionList list;

    @BeforeEach
    void setUp() throws BackingStoreException {
        testNode = Preferences.userRoot().node(TEST_NODE_NAME);
        clearNode();
        list = new AppExemptionList(testNode);
    }

    @AfterEach
    void tearDown() throws BackingStoreException {
        clearNode();
        testNode.removeNode();
    }

    private void clearNode() throws BackingStoreException {
        for (String child : testNode.childrenNames()) {
            testNode.node(child).removeNode();
        }
    }

    // ── Empty list ────────────────────────────────────────────────────────────

    @Test
    void getAll_emptyList_returnsEmpty() {
        assertTrue(list.getAll().isEmpty(), "New list must have no entries");
    }

    @Test
    void contains_onEmpty_returnsFalse() {
        assertFalse(list.contains("chrome.exe"),
                "contains() on empty list must return false");
    }

    // ── add / contains ────────────────────────────────────────────────────────

    @Test
    void add_singleEntry_appearsInGetAll() {
        list.add("chrome.exe", "Google Chrome");
        List<AppExemption> all = list.getAll();
        assertEquals(1, all.size());
        assertEquals("chrome.exe", all.get(0).exe());
        assertEquals("Google Chrome", all.get(0).label());
    }

    @Test
    void add_normalisesCaseToLower() {
        list.add("CHROME.EXE", "Google Chrome");
        assertTrue(list.contains("chrome.exe"),
                "Exe names must be stored and matched case-insensitively");
        assertTrue(list.contains("CHROME.EXE"),
                "contains() must be case-insensitive on lookup too");
    }

    @Test
    void add_duplicate_isNoOp() {
        list.add("chrome.exe", "Google Chrome");
        list.add("chrome.exe", "Chrome Again"); // duplicate — ignored
        list.add("CHROME.EXE", "Chrome Uppercase"); // case duplicate — ignored
        assertEquals(1, list.getAll().size(),
                "Adding a duplicate EXE must not create a second entry");
    }

    @Test
    void add_multipleEntries_preservesInsertionOrder() {
        list.add("a.exe", "Alpha");
        list.add("b.exe", "Beta");
        list.add("c.exe", "Gamma");
        List<AppExemption> all = list.getAll();
        assertEquals("a.exe", all.get(0).exe(), "First inserted must be first");
        assertEquals("b.exe", all.get(1).exe());
        assertEquals("c.exe", all.get(2).exe(), "Last inserted must be last");
    }

    // ── remove ────────────────────────────────────────────────────────────────

    @Test
    void remove_existingEntry_isGone() {
        list.add("vlc.exe", "VLC");
        list.remove("vlc.exe");
        assertFalse(list.contains("vlc.exe"), "Removed entry must not be present");
        assertTrue(list.getAll().isEmpty());
    }

    @Test
    void remove_caseInsensitive() {
        list.add("vlc.exe", "VLC");
        list.remove("VLC.EXE"); // different case
        assertFalse(list.contains("vlc.exe"),
                "remove() must match case-insensitively");
    }

    @Test
    void remove_nonExistent_isNoOp() {
        list.add("chrome.exe", "Chrome");
        list.remove("firefox.exe"); // not present
        assertEquals(1, list.getAll().size(),
                "Removing a non-existent entry must not alter the list");
    }

    @Test
    void remove_fromMiddle_reindexes() {
        list.add("a.exe", "Alpha");
        list.add("b.exe", "Beta");
        list.add("c.exe", "Gamma");
        list.remove("b.exe");
        List<AppExemption> all = list.getAll();
        assertEquals(2, all.size());
        assertEquals("a.exe", all.get(0).exe());
        assertEquals("c.exe", all.get(1).exe());
    }

    // ── Capacity cap and FIFO eviction ────────────────────────────────────────

    @Test
    void add_atCapacity_evictsOldest() {
        // Fill to MAX_SIZE
        for (int i = 0; i < AppExemptionList.MAX_SIZE; i++) {
            list.add("app" + i + ".exe", "App " + i);
        }
        assertEquals(AppExemptionList.MAX_SIZE, list.getAll().size(),
                "List must not exceed MAX_SIZE");

        // Add one more — oldest (app0.exe) should be evicted
        list.add("newcomer.exe", "Newcomer");
        List<AppExemption> all = list.getAll();
        assertEquals(AppExemptionList.MAX_SIZE, all.size(),
                "Adding beyond cap must keep size at MAX_SIZE");
        assertFalse(list.contains("app0.exe"),
                "Oldest entry must be evicted when cap is exceeded");
        assertTrue(list.contains("newcomer.exe"),
                "Newly added entry must be present after eviction");
    }

    @Test
    void add_atCapacityPlusTwo_evictsOldestTwo() {
        for (int i = 0; i < AppExemptionList.MAX_SIZE; i++) {
            list.add("app" + i + ".exe", "App " + i);
        }
        list.add("new1.exe", "New 1"); // evicts app0
        list.add("new2.exe", "New 2"); // evicts app1

        assertFalse(list.contains("app0.exe"), "app0 must have been evicted");
        assertFalse(list.contains("app1.exe"), "app1 must have been evicted");
        assertTrue(list.contains("new1.exe"));
        assertTrue(list.contains("new2.exe"));
    }

    // ── Persistence round-trip ────────────────────────────────────────────────

    @Test
    void persistence_surviveReinstantiation() {
        list.add("persist.exe", "Persistent App");
        // Create a second instance backed by the same Preferences node
        AppExemptionList list2 = new AppExemptionList(testNode);
        assertTrue(list2.contains("persist.exe"),
                "Data must survive re-instantiation from the same Preferences node");
    }

    // ── J-BUG-04 regression: cross-instance visibility ────────────────────────

    /**
     * Regression test for J-BUG-04.
     *
     * <p>
     * {@code AppExemptionList.getAll()} reads from the {@link Preferences}
     * backing store on every call (no in-memory cache). Two separate instances
     * backed by the same node must therefore always see each other's mutations.
     * This is the contract that
     * {@code StatusMenuController.refreshExemptionListFromPrefs()}
     * relies on: even though the panel and tray hold different instances, calling
     * {@code getAll()} on the panel's instance after a tray-side {@code add()} will
     * return the newly added entry.
     */
    @Test
    void twoInstances_sameNode_mutationsVisibleAcrossInstances() {
        // "tray" instance writes
        AppExemptionList trayInstance = new AppExemptionList(testNode);
        trayInstance.add("tray.exe", "Tray App");

        // "panel" instance reads — must see the tray-added entry
        AppExemptionList panelInstance = new AppExemptionList(testNode);
        List<AppExemption> all = panelInstance.getAll();

        assertEquals(1, all.size(), "Panel instance must see the tray-added entry (J-BUG-04)");
        assertEquals("tray.exe", all.get(0).exe());
    }

    @Test
    void twoInstances_sameNode_removeByOneVisibleToOther() {
        list.add("shared.exe", "Shared App");
        AppExemptionList instance2 = new AppExemptionList(testNode);

        // instance2 removes the entry
        instance2.remove("shared.exe");

        // original list must not see the entry on next getAll()
        assertFalse(list.contains("shared.exe"),
                "Remove by second instance must be visible via first instance's getAll() (J-BUG-04)");
    }
}
