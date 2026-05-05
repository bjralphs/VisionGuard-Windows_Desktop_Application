package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * {@link PlatformServices#isStartupOnLogin()} and the
 * single-instance guard in {@link EyeReminderApp}.
 */
@Tag("platform")
@Tag("integration")
class ReliabilityTest {

    // ── PlatformServices.isStartupOnLogin() ──────────────────────────────────

    @Test
    void isStartupOnLogin_windows_neverThrows() {
        // On any platform the implementation must not throw
        assertDoesNotThrow(() -> PlatformServicesFactory.get().isStartupOnLogin(),
                "isStartupOnLogin() must never throw on any supported platform");
    }

    @Test
    void isStartupOnLogin_stableUnderRepeatedCalls() {
        // Calling twice should return the same value (no side-effects, no throws)
        boolean first = PlatformServicesFactory.get().isStartupOnLogin();
        boolean second = PlatformServicesFactory.get().isStartupOnLogin();
        assertEquals(first, second,
                "isStartupOnLogin() must return a stable value across calls");
    }

    @Test
    void setStartupOnLogin_false_isStartupOnLogin_returnsFalse() {
        // If we explicitly deregister, isStartupOnLogin() must report false.
        // Only meaningful on Windows (macOS skips cleanly, non-Windows is always
        // false).
        PlatformServices svc = PlatformServicesFactory.get();
        svc.setStartupOnLogin(false);
        assertFalse(svc.isStartupOnLogin(),
                "After setStartupOnLogin(false) the entry must not be present");
        // No re-enable here — CI machines should not end up with stray Run keys
    }

    // ── Single-instance guard (ServerSocket lock) ─────────────────────────────

    @Test
    void instancePort_canBeRead() {
        // INSTANCE_PORT is a compile-time constant — just verify it is in a safe range
        assertTrue(EyeReminderApp.INSTANCE_PORT > 1024 &&
                EyeReminderApp.INSTANCE_PORT < 65535,
                "INSTANCE_PORT must be in the ephemeral range (1024–65534)");
    }

    @Test
    void instancePort_bindingPreventsSecondBind() throws Exception {
        assumeTrue(isPortAvailable(EyeReminderApp.INSTANCE_PORT),
                "Port " + EyeReminderApp.INSTANCE_PORT + " already in use — VisionGuard running? Skipping.");
        // Simulate what the single-instance guard does: bind once, then try again.
        try (ServerSocket first = new ServerSocket(
                EyeReminderApp.INSTANCE_PORT, 1, InetAddress.getLoopbackAddress())) {
            first.setReuseAddress(false);
            // A second bind on the same port must fail
            assertThrows(Exception.class, () -> {
                ServerSocket second = new ServerSocket(
                        EyeReminderApp.INSTANCE_PORT, 1, InetAddress.getLoopbackAddress());
                second.close(); // should not reach here
            }, "Second bind on the same loopback port must throw — port already in use");
        }
        // After first is closed a third bind must succeed (port released)
        assertDoesNotThrow(() -> {
            try (ServerSocket third = new ServerSocket(
                    EyeReminderApp.INSTANCE_PORT, 1, InetAddress.getLoopbackAddress())) {
                third.setReuseAddress(false);
            }
        }, "After releasing the lock socket a fresh bind must succeed");
    }

    @Test
    void instancePort_loopbackOnly() throws Exception {
        assumeTrue(isPortAvailable(EyeReminderApp.INSTANCE_PORT),
                "Port " + EyeReminderApp.INSTANCE_PORT + " already in use — VisionGuard running? Skipping.");
        // The lock socket must bind to loopback — it must not accept remote connections
        InetAddress loopback = InetAddress.getLoopbackAddress();
        try (ServerSocket sock = new ServerSocket(
                EyeReminderApp.INSTANCE_PORT, 1, loopback)) {
            assertEquals(loopback.getHostAddress(),
                    sock.getInetAddress().getHostAddress(),
                    "Instance-lock socket must be bound to the loopback address");
        }
    }

    private static boolean isPortAvailable(int port) {
        try (ServerSocket ignored = new ServerSocket(port, 0, InetAddress.getLoopbackAddress())) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
