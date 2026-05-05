package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@Tag("platform")
@Tag("unit")
class PlatformServicesFactoryTest {

    @Test
    void get_returnsNonNull() {
        assertNotNull(PlatformServicesFactory.get());
    }

    @Test
    void get_returnsSameInstanceOnRepeatedCalls() {
        assertSame(PlatformServicesFactory.get(), PlatformServicesFactory.get());
    }

    @Test
    void get_returnsWindowsServicesOnWindows() {
        assertInstanceOf(WindowsPlatformServices.class, PlatformServicesFactory.get(),
                "Factory must always return WindowsPlatformServices");
    }

    @Test
    void get_implementsAllMethods() {
        PlatformServices svc = PlatformServicesFactory.get();
        // isDarkMode() must return a boolean without throwing
        assertDoesNotThrow(svc::isDarkMode);
        // setStartupOnLogin false is a safe no-op on all platforms (deregister when not
        // registered)
        assertDoesNotThrow(() -> svc.setStartupOnLogin(false));
    }
}
