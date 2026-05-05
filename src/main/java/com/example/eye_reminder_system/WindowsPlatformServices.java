package com.example.eye_reminder_system;

import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Windows implementation of {@link PlatformServices}.
 * <ul>
 * <li>Dark mode — reads {@code HKCU\...\Personalize\AppsUseLightTheme} via
 * {@code reg.exe}</li>
 * <li>Notifications — native toast via PowerShell WinRT binding</li>
 * <li>Startup — {@code HKCU\Software\Microsoft\Windows\CurrentVersion\Run} via
 * {@code reg.exe}</li>
 * </ul>
 */
final class WindowsPlatformServices implements PlatformServices {

    private static final Logger LOG = Logger.getLogger(WindowsPlatformServices.class.getName());

    private static final String STARTUP_REG_KEY = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run";
    private static final String STARTUP_VALUE = "VisionGuard";
    private static final String APP_ID = "VisionGuard";

    /**
     * Cached result of the last dark-mode registry query. Re-checked every 5
     * minutes.
     */
    private volatile boolean darkMode;
    private volatile long darkModeCheckedAt = 0;
    private static final long DARK_MODE_TTL_MS = 5L * 60 * 1000;

    WindowsPlatformServices() {
        this.darkMode = detectDarkMode();
        this.darkModeCheckedAt = System.currentTimeMillis();
    }

    @Override
    public boolean isDarkMode() {
        long now = System.currentTimeMillis();
        if (now - darkModeCheckedAt > DARK_MODE_TTL_MS) {
            darkMode = detectDarkMode();
            darkModeCheckedAt = now;
        }
        return darkMode;
    }

    @Override
    public boolean showNotification(String title, String message) {
        // Escape single-quotes for safe PowerShell string embedding
        // Escape XML special characters in title/message
        String safeTitle = escapeXml(title.replace("'", "''"));
        String safeMessage = escapeXml(message.replace("'", "''"));

        String toastXml = SnoozeSignalHandler.buildToastXml(safeTitle, safeMessage, true);

        String ps = String.format(
                """
                        [void][Windows.UI.Notifications.ToastNotificationManager,Windows.UI.Notifications,ContentType=WindowsRuntime]
                        [void][Windows.Data.Xml.Dom.XmlDocument,Windows.Data.Xml.Dom.XmlDocument,ContentType=WindowsRuntime]
                        $xml = [Windows.Data.Xml.Dom.XmlDocument]::new()
                        $xml.LoadXml('%s')
                        $toast = [Windows.UI.Notifications.ToastNotification]::new($xml)
                        [Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier('%s').Show($toast)
                        """,
                toastXml.replace("'", "''"), APP_ID);

        try {
            Process proc = new ProcessBuilder(
                    "powershell.exe", "-NonInteractive", "-NoProfile", "-Command", ps)
                    .redirectErrorStream(true)
                    .start();
            boolean finished = proc.waitFor(10, TimeUnit.SECONDS);
            if (!finished) {
                proc.destroyForcibly();
                return false;
            }
            int exit = proc.exitValue();
            return exit == 0;
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Toast notification failed", e);
            return false;
        }
    }

    private static String escapeXml(String s) {
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    @Override
    public void setStartupOnLogin(boolean enable) {
        try {
            if (enable) {
                String exe = ProcessHandle.current().info().command().orElse(null);
                if (exe == null)
                    return;
                new ProcessBuilder("reg", "add", STARTUP_REG_KEY,
                        "/v", STARTUP_VALUE, "/t", "REG_SZ", "/d", exe, "/f")
                        .start().waitFor();
            } else {
                new ProcessBuilder("reg", "delete", STARTUP_REG_KEY,
                        "/v", STARTUP_VALUE, "/f")
                        .start().waitFor();
            }
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Startup registry update failed", e);
        }
    }

    @Override
    public boolean isStartupOnLogin() {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "reg", "query", STARTUP_REG_KEY, "/v", STARTUP_VALUE);
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            String output = new String(proc.getInputStream().readAllBytes());
            proc.waitFor();
            return output.contains(STARTUP_VALUE);
        } catch (Exception ignored) {
        }
        return false;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static boolean detectDarkMode() {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "reg", "query",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                    "/v", "AppsUseLightTheme");
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            String output = new String(proc.getInputStream().readAllBytes());
            proc.waitFor();
            for (String line : output.split("\\r?\\n")) {
                if (line.contains("AppsUseLightTheme")) {
                    return line.trim().endsWith("0x0");
                }
            }
        } catch (Exception ignored) {
            // Default to dark mode if registry is unavailable
        }
        return true;
    }
}
