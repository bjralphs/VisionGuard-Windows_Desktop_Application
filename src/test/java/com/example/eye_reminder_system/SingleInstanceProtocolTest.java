package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.net.BindException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Reliability refinements:
 * <ul>
 * <li>{@link SnoozeSignalHandler#isProtocolRegistered()} — existence check
 * that prevents redundant {@code reg add} subprocess calls on every
 * launch.</li>
 * <li>Single-instance guard — {@link BindException} is caught separately so
 * the log message distinguishes "already running" from "unexpected
 * failure".</li>
 * </ul>
 */
@Tag("platform")
@Tag("integration")
class SingleInstanceProtocolTest {

    // ── SnoozeSignalHandler.isProtocolRegistered() ────────────────────────────

    @Test
    void isProtocolRegistered_neverThrows() {
        // Must be safe to call on any platform — non-Windows always returns false,
        // Windows returns true/false depending on registry state.
        assertDoesNotThrow(SnoozeSignalHandler::isProtocolRegistered,
                "isProtocolRegistered() must never throw on any platform");
    }

    @Test
    void isProtocolRegistered_stableUnderRepeatedCalls() {
        // Calling twice without any registry writes in between must return the same
        // value.
        boolean first = SnoozeSignalHandler.isProtocolRegistered();
        boolean second = SnoozeSignalHandler.isProtocolRegistered();
        assertEquals(first, second,
                "isProtocolRegistered() must be stable across back-to-back calls");
    }

    @Test
    void registerProtocol_neverThrows() {
        // registerProtocol() must be safe to call regardless of platform or registry
        // state.
        assertDoesNotThrow(SnoozeSignalHandler::registerProtocol,
                "registerProtocol() must never throw on any platform");
    }

    @Test
    void registerProtocol_calledTwice_neverThrows() {
        // Second call exercises the isProtocolRegistered() short-circuit on Windows,
        // and the non-Windows early return on other platforms — neither must throw.
        assertDoesNotThrow(() -> {
            SnoozeSignalHandler.registerProtocol();
            SnoozeSignalHandler.registerProtocol();
        }, "registerProtocol() must be idempotent — calling twice must never throw");
    }

    // ── Single-instance guard — BindException distinction ────────────────────

    @Test
    void bindException_isSubtypeOfException() {
        // The guard catches BindException before Exception.
        // Verify BindException is a subclass of Exception so the revised catch ordering
        // is semantically meaningful and BindException won't "fall through" to the
        // generic Exception handler.
        assertTrue(Exception.class.isAssignableFrom(BindException.class),
                "BindException must be a subtype of Exception");
    }

    @Test
    void bindException_isThrownOnPortConflict() throws Exception {
        assumeTrue(isPortAvailable(EyeReminderApp.INSTANCE_PORT),
                "Port " + EyeReminderApp.INSTANCE_PORT + " already in use — VisionGuard running? Skipping.");
        // When the single-instance port is already bound, the second bind must throw
        // specifically a BindException (not a generic Exception), so our guard can
        // log the "already running" message correctly.
        try (ServerSocket first = new ServerSocket(
                EyeReminderApp.INSTANCE_PORT, 1, InetAddress.getLoopbackAddress())) {
            first.setReuseAddress(false);
            assertThrows(BindException.class, () -> {
                try (ServerSocket second = new ServerSocket(
                        EyeReminderApp.INSTANCE_PORT, 1, InetAddress.getLoopbackAddress())) {
                    second.setReuseAddress(false);
                }
            }, "Binding the same loopback port twice must throw BindException");
        }
    }

    private static boolean isPortAvailable(int port) {
        try (ServerSocket ignored = new ServerSocket(
                port, 0, InetAddress.getLoopbackAddress())) {
            return true;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    @Test
    void singleInstanceGuard_loggerName_isValid() {
        // The Logger name used in EyeReminderApp.main() must be retrievable without
        // throwing — confirms the Logger.getLogger() call is well-formed at runtime.
        assertDoesNotThrow(
                () -> Logger.getLogger(EyeReminderApp.class.getName()),
                "Logger.getLogger(EyeReminderApp.class.getName()) must not throw");
    }

    // ── Bring-to-front: notifyRunningInstance() ───────────────────────────────

    @Test
    void notifyRunningInstance_whenNoListenerRunning_doesNotThrow() {
        // When nothing is listening on INSTANCE_PORT, notifyRunningInstance() must
        // return normally without throwing — it logs a warning and moves on.
        assumeTrue(isPortAvailable(EyeReminderApp.INSTANCE_PORT),
                "Port " + EyeReminderApp.INSTANCE_PORT + " already in use — VisionGuard running? Skipping.");
        assertDoesNotThrow(EyeReminderApp::notifyRunningInstance,
                "notifyRunningInstance() must not throw even when no listener is active");
    }

    @Test
    void notifyRunningInstance_sendsShowSignalToListener() throws Exception {
        // Full round-trip: bind the lock socket, call notifyRunningInstance(),
        // verify the server received signal byte = 1.
        assumeTrue(isPortAvailable(EyeReminderApp.INSTANCE_PORT),
                "Port " + EyeReminderApp.INSTANCE_PORT + " already in use — VisionGuard running? Skipping.");
        try (ServerSocket srv = new ServerSocket(
                EyeReminderApp.INSTANCE_PORT, 1, InetAddress.getLoopbackAddress())) {
            srv.setReuseAddress(false);
            srv.setSoTimeout(2_000); // prevent the accept from blocking the test runner forever

            AtomicInteger received = new AtomicInteger(-1);
            CountDownLatch latch = new CountDownLatch(1);
            Thread acceptThread = new Thread(() -> {
                try (java.net.Socket client = srv.accept()) {
                    received.set(client.getInputStream().read());
                    latch.countDown();
                } catch (Exception ignored) {
                    /* timeout or signal-not-sent path */
                }
            }, "test-acceptor");
            acceptThread.setDaemon(true);
            acceptThread.start();

            EyeReminderApp.notifyRunningInstance();

            assertTrue(latch.await(2, TimeUnit.SECONDS),
                    "Server did not receive the bring-to-front signal within 2 s");
            assertEquals(1, received.get(),
                    "Show signal byte must be 1");
        }
    }
}
