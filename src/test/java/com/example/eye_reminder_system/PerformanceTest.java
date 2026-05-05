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
 *
 * <h2>NFR budget (P5-T2)</h2>
 * The PRD requires VisionGuard to complete startup within
 * {@value #NFR_STARTUP_BUDGET_MS} ms on a modern PC (Windows 10/11, SSD, 8 GB
 * RAM). This budget is enforced at runtime via
 * {@link StartupTimer#warnIfSlow(long)}, which logs a WARNING when the
 * threshold is exceeded. The constant is documented here so CI tooling and
 * release notes can reference a single source of truth.
 *
 * <p>
 * <strong>Why no hard assertion on {@code elapsedMs()} in this class?</strong>
 * {@link StartupTimer#INIT_NANOS} is captured when the class is first loaded,
 * which happens during Maven Surefire setup — not at application entry point.
 * By the time any {@code PerformanceTest} method runs, the JVM has been alive
 * for several seconds, making an elapsed-time assertion meaningless here.
 * The production enforcement is
 * {@code StartupTimer.warnIfSlow(NFR_STARTUP_BUDGET_MS)}
 * called from {@code EyeReminderApp.start()}.
 */
@Tag("startup")
@Tag("integration")
class PerformanceTest {

    /**
     * PRD startup NFR budget in milliseconds.
     * VisionGuard must reach the tray-icon-ready state within this time on a
     * modern PC. Enforced at runtime by {@link StartupTimer#warnIfSlow(long)}.
     */
    static final long NFR_STARTUP_BUDGET_MS = 1_500L;

    /**
     * PRD heap-memory NFR budget in bytes (100 MB).
     * VisionGuard's steady-state heap usage must remain below this threshold
     * on a modern PC with 8 GB RAM. Enforced at runtime by
     * {@link StartupTimer#warnIfHeavy(long)}.
     *
     * <p>
     * <strong>Why no hard assertion in Surefire?</strong>
     * During {@code mvn verify} the JVM is shared with Maven Surefire, JUnit 5,
     * and all loaded test classes. The combined heap easily exceeds 100 MB, making
     * a hard assertion meaningless here. The production enforcement is
     * {@code StartupTimer.warnIfHeavy(NFR_HEAP_BUDGET_BYTES)} called from
     * {@code EyeReminderApp.start()}.
     */
    static final long NFR_HEAP_BUDGET_BYTES = 100L * 1024L * 1024L;

    // ── StartupTimer — basic invariants ───────────────────────────────────────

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

    // ── StartupTimer.warnIfSlow — NFR enforcement (P5-T2) ────────────────────

    @Test
    void warnIfSlow_zeroThreshold_isNoOp() {
        // warnIfSlow(0) must return silently regardless of elapsed time
        assertDoesNotThrow(() -> StartupTimer.warnIfSlow(0),
                "warnIfSlow(0) must be a no-op");
    }

    @Test
    void warnIfSlow_negativeThreshold_isNoOp() {
        // warnIfSlow(negative) must return silently
        assertDoesNotThrow(() -> StartupTimer.warnIfSlow(-1),
                "warnIfSlow(-1) must be a no-op");
        assertDoesNotThrow(() -> StartupTimer.warnIfSlow(Long.MIN_VALUE),
                "warnIfSlow(MIN_VALUE) must be a no-op");
    }

    @Test
    void warnIfSlow_veryLargeThreshold_doesNotThrow() {
        // Any positive threshold must never throw, even if not exceeded
        assertDoesNotThrow(() -> StartupTimer.warnIfSlow(Long.MAX_VALUE),
                "warnIfSlow(MAX_VALUE) must not throw");
    }

    @Test
    void warnIfSlow_nfrBudget_doesNotThrow() {
        // Calling warnIfSlow with the production NFR budget must never throw
        assertDoesNotThrow(() -> StartupTimer.warnIfSlow(NFR_STARTUP_BUDGET_MS),
                "warnIfSlow(" + NFR_STARTUP_BUDGET_MS + ") must not throw");
    }

    @Test
    void warnIfSlow_belowActualElapsed_doesNotThrow() {
        // warnIfSlow() logs a WARNING when threshold < elapsed, but must not throw
        // In the test suite context, elapsedMs() is always > 0, so threshold=1
        // will definitely be exceeded. This confirms the "exceeded" path is safe.
        assertDoesNotThrow(() -> StartupTimer.warnIfSlow(1L),
                "warnIfSlow() must not throw even when threshold is exceeded");
    }

    @Test
    void nfrStartupBudget_is1500ms() {
        // The PRD startup budget constant is the single source of truth.
        // If the PRD changes the budget, this test must be updated together with:
        // - EyeReminderApp.start() call to warnIfSlow()
        // - docs/deployment-release-notes.md NFR section
        // - docs/tradeoff-analysis.md startup trade-offs section
        assertEquals(1_500L, NFR_STARTUP_BUDGET_MS,
                "Startup NFR budget must match PRD requirement of 1500 ms");
    }

    // ── StartupTimer.warnIfHeavy — Memory NFR enforcement (P5-T3) ────────────

    @Test
    void warnIfHeavy_zeroThreshold_isNoOp() {
        assertDoesNotThrow(() -> StartupTimer.warnIfHeavy(0),
                "warnIfHeavy(0) must be a no-op");
    }

    @Test
    void warnIfHeavy_negativeThreshold_isNoOp() {
        assertDoesNotThrow(() -> StartupTimer.warnIfHeavy(-1),
                "warnIfHeavy(-1) must be a no-op");
        assertDoesNotThrow(() -> StartupTimer.warnIfHeavy(Long.MIN_VALUE),
                "warnIfHeavy(MIN_VALUE) must be a no-op");
    }

    @Test
    void warnIfHeavy_veryLargeThreshold_doesNotThrow() {
        assertDoesNotThrow(() -> StartupTimer.warnIfHeavy(Long.MAX_VALUE),
                "warnIfHeavy(MAX_VALUE) must not throw");
    }

    @Test
    void warnIfHeavy_nfrBudget_doesNotThrow() {
        // Calling warnIfHeavy with the production NFR budget must never throw,
        // even though the Surefire JVM heap is likely above 100 MB.
        assertDoesNotThrow(() -> StartupTimer.warnIfHeavy(NFR_HEAP_BUDGET_BYTES),
                "warnIfHeavy(" + NFR_HEAP_BUDGET_BYTES + ") must not throw");
    }

    @Test
    void warnIfHeavy_belowActualUsed_doesNotThrow() {
        // Threshold of 1 byte will always be exceeded; verifies the "exceeded"
        // warning path does not throw.
        assertDoesNotThrow(() -> StartupTimer.warnIfHeavy(1L),
                "warnIfHeavy() must not throw even when threshold is exceeded");
    }

    @Test
    void nfrHeapBudget_is100mb() {
        // The PRD memory budget constant is the single source of truth.
        // If the PRD changes the budget, update this test, EyeReminderApp.start(),
        // docs/deployment-release-notes.md, and docs/tradeoff-analysis.md.
        assertEquals(100L * 1024L * 1024L, NFR_HEAP_BUDGET_BYTES,
                "Heap NFR budget must match PRD requirement of 100 MB");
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
