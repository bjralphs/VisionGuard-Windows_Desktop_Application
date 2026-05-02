package com.example.eye_reminder_system;

import java.util.Objects;

/**
 * Immutable value type representing one entry in the per-app screen-filter
 * exemption list.
 *
 * @param exe   Lower-case executable base name (e.g. {@code "eldenring.exe"}).
 * @param label Human-readable display name (e.g. {@code "ELDEN RING"}).
 */
public record AppExemption(String exe, String label) {

    /**
     * Compact canonical constructor: normalises {@code exe} to lower-case and trims
     * both fields.
     */
    public AppExemption {
        Objects.requireNonNull(exe, "exe must not be null");
        Objects.requireNonNull(label, "label must not be null");
        exe = exe.strip().toLowerCase();
        label = label.strip();
        if (exe.isEmpty())
            throw new IllegalArgumentException("exe must not be blank");
        if (label.isEmpty())
            throw new IllegalArgumentException("label must not be blank");
    }
}
