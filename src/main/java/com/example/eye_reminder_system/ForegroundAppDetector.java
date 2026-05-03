package com.example.eye_reminder_system;

import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.Psapi;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;

import java.nio.file.Paths;
import java.util.Collection;
import java.util.logging.Logger;

/**
 * Utility for detecting the current foreground application and whether it is
 * running fullscreen.
 *
 * <p>
 * The pure static methods {@link #isFullscreen} and {@link #matchesAny} are
 * fully testable without a display. The JNA-backed methods
 * {@link #getForegroundExeName} and {@link #isForegroundFullscreen} degrade
 * gracefully by returning {@code null}/{@code false} on any failure (e.g.
 * access
 * denied, JNA unavailable).
 */
public final class ForegroundAppDetector {

    private static final Logger LOG = Logger.getLogger(ForegroundAppDetector.class.getName());

    /**
     * {@code PROCESS_QUERY_LIMITED_INFORMATION (0x1000)} — sufficient for
     * {@code Psapi.GetModuleFileNameExW} and accessible to non-elevated callers
     * for virtually all processes, including most system and protected processes.
     * Supersedes the previously used
     * {@code PROCESS_QUERY_INFORMATION | PROCESS_VM_READ
     * (0x0410)} which was denied for elevated processes and unnecessarily requested
     * VM-read access.
     */
    private static final int OPEN_PROCESS_FLAGS = 0x1000;

    private ForegroundAppDetector() {
    }

    // ── Pure geometry / matching logic (headless-testable) ────────────────────

    /**
     * Returns {@code true} when the window rect covers the monitor rect within
     * a 2-pixel tolerance on all four edges.
     *
     * @param winLeft   window left edge
     * @param winTop    window top edge
     * @param winRight  window right edge
     * @param winBottom window bottom edge
     * @param monLeft   monitor left edge
     * @param monTop    monitor top edge
     * @param monRight  monitor right edge
     * @param monBottom monitor bottom edge
     */
    public static boolean isFullscreen(int winLeft, int winTop, int winRight, int winBottom,
            int monLeft, int monTop, int monRight, int monBottom) {
        return winLeft <= monLeft + 2
                && winTop <= monTop + 2
                && winRight >= monRight - 2
                && winBottom >= monBottom - 2;
    }

    /**
     * Returns {@code true} when {@code exeName} matches any entry in
     * {@code exemptList}, ignoring case.
     *
     * @param exeName    EXE base name to test (e.g. {@code "Code.exe"}), may be
     *                   {@code null}
     * @param exemptList collection of EXE names to compare against
     */
    public static boolean matchesAny(String exeName, Collection<String> exemptList) {
        if (exeName == null || exemptList == null || exemptList.isEmpty())
            return false;
        String lower = exeName.toLowerCase();
        return exemptList.stream().anyMatch(e -> e != null && e.toLowerCase().equals(lower));
    }

    // ── JNA-backed live detection ─────────────────────────────────────────────

    /**
     * Returns the lower-case base file name of the current foreground process
     * (e.g. {@code "eldenring.exe"}), or {@code null} if detection fails.
     *
     * <p>
     * Requires JNA {@code jna-platform} on the module path.
     *
     * @return the lower-case EXE base name of the foreground window's process
     *         (e.g. {@code "chrome.exe"}), or {@code null} if the foreground
     *         window owner cannot be determined (no foreground window, access
     *         denied, PID is zero, or {@code GetModuleFileNameExW} returns
     *         an empty path)
     */
    public static String getForegroundExeName() {
        try {
            WinDef.HWND hwnd = User32.INSTANCE.GetForegroundWindow();
            if (hwnd == null)
                return null;

            IntByReference pidRef = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(hwnd, pidRef);
            int pid = pidRef.getValue();
            if (pid == 0)
                return null;

            WinNT.HANDLE hProc = Kernel32.INSTANCE.OpenProcess(OPEN_PROCESS_FLAGS, false, pid);
            if (hProc == null)
                return null;
            try {
                char[] buf = new char[512];
                int len = Psapi.INSTANCE.GetModuleFileNameExW(hProc, null, buf, buf.length);
                if (len == 0)
                    return null;
                String fullPath = new String(buf, 0, len);
                return Paths.get(fullPath).getFileName().toString().toLowerCase();
            } finally {
                Kernel32.INSTANCE.CloseHandle(hProc);
            }
        } catch (Exception e) {
            LOG.fine("getForegroundExeName failed: " + e.getMessage());
            return null;
        }
    }

    /**
     * Returns {@code true} when the current foreground window covers the primary
     * screen within a 2-pixel tolerance.
     *
     * <p>
     * Returns {@code false} on any JNA failure.
     */
    public static boolean isForegroundFullscreen() {
        try {
            WinDef.HWND hwnd = User32.INSTANCE.GetForegroundWindow();
            if (hwnd == null)
                return false;

            WinDef.RECT rect = new WinDef.RECT();
            User32.INSTANCE.GetWindowRect(hwnd, rect);

            java.awt.Rectangle screen = java.awt.GraphicsEnvironment
                    .getLocalGraphicsEnvironment()
                    .getDefaultScreenDevice()
                    .getDefaultConfiguration()
                    .getBounds();

            return isFullscreen(rect.left, rect.top, rect.right, rect.bottom,
                    screen.x, screen.y, screen.x + screen.width, screen.y + screen.height);
        } catch (Exception e) {
            LOG.fine("isForegroundFullscreen failed: " + e.getMessage());
            return false;
        }
    }
}
