package com.example.eye_reminder_system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Logger;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Persists the per-app screen-filter exemption list using
 * {@link java.util.prefs.Preferences}.
 *
 * <p>
 * Entries are stored as child nodes under the {@value #NODE_NAME} node of
 * the global preferences root. Each child node is named by its zero-based
 * index and contains two string values: {@code exe} and {@code label}. The
 * list is capped at {@value #MAX_SIZE} entries; adding beyond the cap evicts
 * the oldest (index 0) entry first.
 */
public final class AppExemptionList {

    /** Maximum number of exemption entries retained. */
    public static final int MAX_SIZE = 20;

    /** Preferences node name relative to the global root. */
    static final String NODE_NAME = "dimmerExemptions";

    private static final String KEY_EXE = "exe";
    private static final String KEY_LABEL = "label";

    private static final Logger LOG = Logger.getLogger(AppExemptionList.class.getName());

    private final Preferences node;

    /**
     * Creates an {@code AppExemptionList} backed by the application's global
     * preferences.
     */
    public AppExemptionList() {
        this(AppPrefs.root().node(NODE_NAME));
    }

    /** Package-private constructor for unit tests. */
    AppExemptionList(Preferences node) {
        this.node = node;
    }

    // ── Queries ───────────────────────────────────────────────────────────────

    /**
     * Returns an immutable snapshot of all exemptions in insertion order
     * (oldest first). Returns an empty list on backing-store failure.
     */
    public List<AppExemption> getAll() {
        try {
            String[] names = node.childrenNames();
            if (names.length == 0)
                return List.of();
            Arrays.sort(names, Comparator.comparingInt(Integer::parseInt));
            List<AppExemption> result = new ArrayList<>(names.length);
            for (String name : names) {
                Preferences child = node.node(name);
                String exe = child.get(KEY_EXE, null);
                String label = child.get(KEY_LABEL, null);
                if (exe != null && label != null) {
                    result.add(new AppExemption(exe, label));
                }
            }
            return List.copyOf(result);
        } catch (BackingStoreException e) {
            return List.of();
        }
    }

    /**
     * Returns {@code true} when the EXE base name is in the list
     * (case-insensitive).
     */
    public boolean contains(String exe) {
        String lower = exe.strip().toLowerCase();
        return getAll().stream().anyMatch(e -> e.exe().equals(lower));
    }

    // ── Mutations ─────────────────────────────────────────────────────────────

    /**
     * Adds an exemption. If {@code exe} (case-insensitive) is already present
     * this is a no-op. If the list is at capacity the oldest entry is evicted
     * before adding.
     */
    public void add(String exe, String label) {
        if (contains(exe))
            return;
        List<AppExemption> current = new ArrayList<>(getAll());
        if (current.size() >= MAX_SIZE) {
            current.remove(0);
        }
        current.add(new AppExemption(exe, label));
        saveAll(current);
    }

    /**
     * Removes the exemption whose EXE matches {@code exe} (case-insensitive).
     * No-op if not found.
     */
    public void remove(String exe) {
        String lower = exe.strip().toLowerCase();
        List<AppExemption> current = new ArrayList<>(getAll());
        if (current.removeIf(e -> e.exe().equals(lower))) {
            saveAll(current);
        }
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private void saveAll(List<AppExemption> list) {
        try {
            for (String name : node.childrenNames()) {
                node.node(name).removeNode();
            }
            for (int i = 0; i < list.size(); i++) {
                Preferences child = node.node(String.valueOf(i));
                child.put(KEY_EXE, list.get(i).exe());
                child.put(KEY_LABEL, list.get(i).label());
            }
            node.flush();
        } catch (BackingStoreException e) {
            LOG.warning("AppExemptionList: could not persist changes: " + e.getMessage());
        }
    }
}
