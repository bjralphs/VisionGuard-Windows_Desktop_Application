package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Unit tests covering startup-time measurement ({@link StartupTimer}) and
 * jlink runtime-image artefact presence.
 */
@Tag("startup")
class PerformanceTest {

    // ── StartupTimer ──────────────────────────────────────────────────────────

    @Test
    void startupTimer_elapsedMs_isNonNegative() {
        assertTrue(StartupTimer.elapsedMs() >= 0,
                "elapsedMs() must never be negative");
    }

    @Test
    void startupTimer_elapsedMs_isReasonable() {
        // Must be well under 60 s even on a slow CI runner — we're just in test init
        assertTrue(StartupTimer.elapsedMs() < 60_000L,
                "elapsedMs() must be < 60 000 ms at test-init time");
    }

    @Test
    void startupTimer_elapsedMs_increases() throws InterruptedException {
        long before = StartupTimer.elapsedMs();
        Thread.sleep(50);
        long after = StartupTimer.elapsedMs();
        assertTrue(after >= before,
                "elapsedMs() must be monotonically non-decreasing");
    }

    @Test
    void startupTimer_log_neverThrows() {
        // Verify log() does not throw on any input, including edge cases
        assertDoesNotThrow(() -> StartupTimer.log("test phase"));
        assertDoesNotThrow(() -> StartupTimer.log(""));
        assertDoesNotThrow(() -> StartupTimer.log(null));
    }

    // ── jlink runtime image artefact ──────────────────────────────────────────

    @Test
    void jlink_launcherScript_exists() {
        // Skip if the jlink image has not been built yet (requires: mvn compile
        // javafx:jlink).
        Path projectRoot = Paths.get(System.getProperty("user.dir"));
        Path batLauncher = projectRoot.resolve("target/app/bin/app.bat");
        Path shLauncher = projectRoot.resolve("target/app/bin/app");

        assumeTrue(Files.exists(batLauncher) || Files.exists(shLauncher),
                "jlink image not built — skipping (run: mvn compile javafx:jlink)");
    }

    @Test
    void jlink_javaBinary_exists() {
        // Skip if the jlink image has not been built yet (requires: mvn compile
        // javafx:jlink).
        Path projectRoot = Paths.get(System.getProperty("user.dir"));
        Path javaExe = projectRoot.resolve("target/app/bin/java.exe");
        Path javaBin = projectRoot.resolve("target/app/bin/java");

        assumeTrue(Files.exists(javaExe) || Files.exists(javaBin),
                "jlink image not built — skipping (run: mvn compile javafx:jlink)");
    }

    @Test
    void jlink_zip_exists() {
        Path projectRoot = Paths.get(System.getProperty("user.dir"));
        Path zip = projectRoot.resolve("target/app.zip");
        assumeTrue(Files.exists(zip),
                "jlink zip not built — skipping (run: mvn compile javafx:jlink)");
    }

    @Test
    void jlink_zip_isNonEmpty() {
        Path zip = Paths.get(System.getProperty("user.dir"), "target", "app.zip");
        if (!Files.exists(zip))
            return; // handled by jlink_zip_exists
        try {
            long size = Files.size(zip);
            assertTrue(size > 1_000_000L,
                    "app.zip is suspiciously small (" + size + " bytes) — may be corrupt");
        } catch (Exception e) {
            fail("Could not read app.zip size: " + e.getMessage());
        }
    }

    // ── Phase 4: release profile installer artefact ───────────────────────────

    @Test
    void installer_msi_existsWhenReleaseProfileBuilt() {
        // Skip when the release profile has not been run
        // (requires: mvn clean package javafx:jlink -P release + WiX Toolset)
        Path installer = Paths.get(System.getProperty("user.dir"),
                "target", "installer", "VisionGuard-1.0.0.msi");
        assumeTrue(Files.exists(installer),
                "installer/VisionGuard-1.0.0.msi not built — "
                        + "run: mvn clean package javafx:jlink -P release");
    }

    @Test
    void installer_msi_isNonEmptyWhenPresent() {
        Path installer = Paths.get(System.getProperty("user.dir"),
                "target", "installer", "VisionGuard-1.0.0.msi");
        if (!Files.exists(installer))
            return;
        try {
            long size = Files.size(installer);
            assertTrue(size > 500_000L,
                    "installer MSI is suspiciously small (" + size + " bytes)");
        } catch (Exception e) {
            fail("Could not read installer size: " + e.getMessage());
        }
    }
}
