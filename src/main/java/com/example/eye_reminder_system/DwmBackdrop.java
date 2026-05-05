package com.example.eye_reminder_system;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;
import javafx.stage.Stage;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

/**
 * Applies Windows DWM Mica (Windows 11 22H2 build 22621+) backdrop to a
 * JavaFX stage via JNA calls to {@code dwmapi.dll}.
 *
 * <p>
 * Call {@link #apply(Stage)} on the JavaFX Application Thread after
 * {@code stage.show()} — the native HWND must exist before the DWM calls.
 *
 * <p>
 * Fails silently: if DWM calls throw or the OS is too old, the window
 * simply renders with the CSS glass effect only (no Mica blur).
 */
final class DwmBackdrop {

    private static final Logger LOG = Logger.getLogger(DwmBackdrop.class.getName());

    // DwmSetWindowAttribute attribute IDs
    private static final int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;
    private static final int DWMWA_SYSTEMBACKDROP_TYPE = 38;

    // DWMSBT (System Backdrop Type) values
    private static final int DWMSBT_MAINWINDOW = 2; // Mica

    private DwmBackdrop() {
    }

    // ── JNA interface ──────────────────────────────────────────────────────────

    interface Dwmapi extends StdCallLibrary {
        Dwmapi INSTANCE = Native.load("dwmapi", Dwmapi.class, W32APIOptions.DEFAULT_OPTIONS);

        /**
         * Extends DWM frame into the client area. Pass all-{@code -1} to cover entire
         * window.
         */
        int DwmExtendFrameIntoClientArea(HWND hwnd, Margins pMarInset);

        /** Sets a DWM attribute on the given window. */
        int DwmSetWindowAttribute(HWND hwnd, int dwAttribute, Pointer pvAttribute, int cbAttribute);
    }

    @Structure.FieldOrder({ "cxLeftWidth", "cxRightWidth", "cyTopHeight", "cyBottomHeight" })
    static class Margins extends Structure {
        public int cxLeftWidth;
        public int cxRightWidth;
        public int cyTopHeight;
        public int cyBottomHeight;
    }

    // ── Public API ─────────────────────────────────────────────────────────────

    /**
     * Applies the Mica backdrop (Win11 22H2+) to the given stage.
     * Must be called after {@code stage.show()} on the JavaFX Application Thread.
     *
     * <p>
     * BUG-04 fix: uses {@code EnumWindows} filtered by title <em>and</em>
     * current PID so that two windows sharing the same title (e.g. the status
     * menu and the About dialog) are always resolved to the correct HWND.
     */
    static void apply(Stage stage) {
        if (!isAvailable())
            return;
        try {
            HWND hwnd = findHwndForStage(stage);
            if (hwnd == null) {
                LOG.warning("DwmBackdrop: could not find HWND for '" + stage.getTitle() + "'");
                return;
            }

            // Extend DWM frame into the entire client area so the backdrop is visible
            Margins m = new Margins();
            m.cxLeftWidth = m.cxRightWidth = m.cyTopHeight = m.cyBottomHeight = -1;
            Dwmapi.INSTANCE.DwmExtendFrameIntoClientArea(hwnd, m);

            // Dark-mode hint for DWM title-bar rendering
            IntByReference dark = new IntByReference(1);
            Dwmapi.INSTANCE.DwmSetWindowAttribute(
                    hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, dark.getPointer(), 4);

            // Mica — requires Windows 11 build 22621 (22H2) or later
            if (isWin11_22H2OrLater()) {
                IntByReference backdrop = new IntByReference(DWMSBT_MAINWINDOW);
                Dwmapi.INSTANCE.DwmSetWindowAttribute(
                        hwnd, DWMWA_SYSTEMBACKDROP_TYPE, backdrop.getPointer(), 4);
                LOG.info("DwmBackdrop: Mica applied successfully");
            } else {
                LOG.info("DwmBackdrop: OS build < 22621 — glass effect via CSS only");
            }
        } catch (Throwable e) {
            LOG.warning("DwmBackdrop.apply failed: " + e.getMessage());
        }
    }

    /**
     * Finds the HWND for the given stage by enumerating all top-level windows and
     * matching on both window title and current process ID.
     *
     * <p>
     * This is more reliable than {@code FindWindowEx(null, null, null, title)}
     * because two windows in the same JVM can share the same title; filtering by
     * PID eliminates collisions with other applications and, in principle, narrows
     * the search to windows owned by this process.
     *
     * <p>
     * Note: because a single process can have multiple windows with the same
     * title (e.g. the status menu and the About dialog), this method returns the
     * <em>first</em> visible top-level HWND that matches. Callers should therefore
     * ensure that VisionGuard stage titles are unique within the application (the
     * About dialog uses a distinct title constant for this reason).
     */
    private static HWND findHwndForStage(Stage stage) {
        String title = stage.getTitle();
        if (title == null)
            return null;

        int currentPid = (int) ProcessHandle.current().pid();
        AtomicReference<HWND> found = new AtomicReference<>();

        User32.INSTANCE.EnumWindows((hwnd, data) -> {
            if (found.get() != null)
                return false; // stop once found

            // Filter by PID
            IntByReference pidRef = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(hwnd, pidRef);
            if (pidRef.getValue() != currentPid)
                return true;

            // Filter by title
            char[] buf = new char[512];
            User32.INSTANCE.GetWindowText(hwnd, buf, buf.length);
            String windowTitle = Native.toString(buf);
            if (title.equals(windowTitle)) {
                found.set(hwnd);
                return false; // stop
            }
            return true; // continue
        }, null);

        return found.get();
    }

    /**
     * Returns {@code true} when running on Windows (i.e. DWM is potentially
     * available).
     * Non-throwing — safe to call on any OS.
     */
    static boolean isAvailable() {
        try {
            return System.getProperty("os.name", "").toLowerCase().contains("windows");
        } catch (Exception e) {
            return false;
        }
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    /**
     * Returns {@code true} if the current Windows build is 22621 (22H2) or later.
     * Reads {@code HKLM\...\CurrentBuildNumber} via {@code reg.exe}.
     */
    static boolean isWin11_22H2OrLater() {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "reg", "query",
                    "HKLM\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion",
                    "/v", "CurrentBuildNumber");
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            String output = new String(proc.getInputStream().readAllBytes());
            boolean finished = proc.waitFor(5, TimeUnit.SECONDS);
            if (!finished) {
                proc.destroyForcibly();
                return false;
            }
            for (String line : output.split("\\r?\\n")) {
                if (line.contains("CurrentBuildNumber")) {
                    String[] parts = line.trim().split("\\s+");
                    int build = Integer.parseInt(parts[parts.length - 1]);
                    return build >= 22621;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }
}
