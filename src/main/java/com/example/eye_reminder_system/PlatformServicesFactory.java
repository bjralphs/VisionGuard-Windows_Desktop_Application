package com.example.eye_reminder_system;

/**
 * Selects the correct {@link PlatformServices} implementation at runtime.
 * Windows is the only supported platform; {@link WindowsPlatformServices} is
 * always returned.
 */
public final class PlatformServicesFactory {

    private static final PlatformServices INSTANCE = new WindowsPlatformServices();

    private PlatformServicesFactory() {
    }

    /** Returns the singleton {@link PlatformServices}. */
    public static PlatformServices get() {
        return INSTANCE;
    }
}
