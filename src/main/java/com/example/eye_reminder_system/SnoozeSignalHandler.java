package com.example.eye_reminder_system;

import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Lightweight inter-process snooze signal using a sentinel file.
 *
 * <h2>How it works</h2>
 * <ol>
 * <li>At app startup, {@link #registerProtocol()} writes two {@code reg add}
 * entries that register {@code visionguard-snooze:} as a custom URI
 * scheme in {@code HKCU\Software\Classes}.</li>
 * <li>The toast notification XML includes an action button with
 * {@code activationType="protocol"} pointing to
 * {@code visionguard-snooze:5}.</li>
 * <li>When the user clicks the button, Windows invokes the registered
 * PowerShell command, which writes the snooze duration (minutes) to
 * {@code %APPDATA%\VisionGuard\snooze.flag}.</li>
 * <li>The {@link Reminder} countdown timer calls {@link #pollSnoozeMins()}
 * on every one-second tick. If the file exists the timer restarts with
 * the requested duration and the file is deleted.</li>
 * </ol>
 *
 * <p>
 * No background thread is added — the existing {@link Reminder} timer
 * handles polling. The sentinel file approach avoids COM activation, named
 * pipes, or local sockets.
 */
public final class SnoozeSignalHandler {

    private static final Logger LOG = Logger.getLogger(SnoozeSignalHandler.class.getName());

    /** Directory that holds the sentinel file — {@code %APPDATA%\VisionGuard}. */
    private static final String APPDATA = System.getenv().getOrDefault("APPDATA", System.getProperty("user.home"));

    /** Canonical sentinel file location. */
    static final File SENTINEL = new File(new File(APPDATA, "VisionGuard"), "snooze.flag");

    /** Custom URI scheme name used for the toast action button. */
    static final String PROTOCOL = "visionguard-snooze";

    private SnoozeSignalHandler() {
    }

    // ── Protocol registration ─────────────────────────────────────────────────

    /**
     * Returns {@code true} if the {@code visionguard-snooze:} URI scheme is
     * already registered in {@code HKCU\Software\Classes}.
     *
     * <p>
     * Package-private for testing. Always returns {@code false} on
     * non-Windows platforms. Errors are swallowed and treated as "not registered".
     */
    static boolean isProtocolRegistered() {
        if (!System.getProperty("os.name", "").startsWith("Windows"))
            return false;
        try {
            Process p = new ProcessBuilder(
                    "reg", "query",
                    "HKCU\\Software\\Classes\\" + PROTOCOL)
                    .redirectErrorStream(true).start();
            boolean finished = p.waitFor(3, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Registers the {@code visionguard-snooze:} URI scheme in
     * {@code HKCU\Software\Classes} so that Windows can invoke the sentinel
     * writer when the user clicks the "Snooze" toast action button.
     *
     * <p>
     * No-op on non-Windows platforms or when the scheme is already
     * registered (avoids three {@code reg add} subprocess calls on every
     * startup). Errors are logged but never thrown.
     */
    public static void registerProtocol() {
        if (!System.getProperty("os.name", "").startsWith("Windows"))
            return;
        if (isProtocolRegistered())
            return; // skip if already in registry
        try {
            String base = "HKCU\\Software\\Classes\\" + PROTOCOL;
            String sentinelDir = APPDATA + "\\VisionGuard";
            String sentinelFile = APPDATA + "\\VisionGuard\\snooze.flag";

            // PowerShell handler: parse minutes from URI, write sentinel file
            // %1 is substituted by Windows with the protocol URI (e.g.
            // visionguard-snooze:5)
            String handler = "powershell.exe -WindowStyle Hidden -NonInteractive -NoProfile -Command " +
                    "\"if(-not(Test-Path '" + sentinelDir + "')){" +
                    "New-Item -ItemType Directory -Path '" + sentinelDir + "'|Out-Null};" +
                    "$m=('%1' -replace '[^0-9]','');" +
                    "if($m){Set-Content -Path '" + sentinelFile + "' -Value $m}\"";

            run("reg", "add", base,
                    "/ve", "/d", "URL:VisionGuard Snooze Protocol", "/f");
            run("reg", "add", base,
                    "/v", "URL Protocol", "/t", "REG_SZ", "/d", "", "/f");
            run("reg", "add", base + "\\shell\\open\\command",
                    "/ve", "/d", handler, "/f");
        } catch (Exception e) {
            LOG.log(Level.WARNING, "SnoozeSignalHandler: protocol registration failed", e);
        }
    }

    // ── Sentinel polling ──────────────────────────────────────────────────────

    /**
     * Checks for a pending snooze signal using the default sentinel file.
     *
     * @return snooze duration in minutes (1–120), or {@code 0} if no signal
     */
    public static int pollSnoozeMins() {
        return pollSnoozeMins(SENTINEL);
    }

    /**
     * Checks for a pending snooze signal using the supplied sentinel file.
     * Package-private overload used by tests.
     *
     * @param sentinel file to check
     * @return snooze duration in minutes (1–120), or {@code 0} if no signal
     */
    static int pollSnoozeMins(File sentinel) {
        if (!sentinel.exists())
            return 0;
        try {
            String content = Files.readString(sentinel.toPath()).trim();
            sentinel.delete();
            String digits = content.replaceAll("[^0-9]", "");
            if (digits.isEmpty())
                return 5; // default 5 min if malformed
            int mins = Integer.parseInt(digits);
            return (mins >= 1 && mins <= 120) ? mins : 5;
        } catch (Exception e) {
            sentinel.delete();
            return 5; // default on read failure
        }
    }

    // ── Toast XML builder ─────────────────────────────────────────────────────

    /**
     * Builds the toast XML payload with an optional "Snooze 5 min" action
     * button. Extracted as a package-private static method so tests can
     * validate the XML structure without launching a PowerShell process.
     *
     * @param safeTitle           title string already escaped for XML/PowerShell
     * @param safeMessage         body string already escaped for XML/PowerShell
     * @param includeSnoozeAction whether to include the snooze action button
     * @return well-formed toast XML string
     */
    static String buildToastXml(String safeTitle, String safeMessage,
            boolean includeSnoozeAction) {
        String actions = includeSnoozeAction
                ? "<actions>" +
                        "<action content=\"Snooze 5 min\" " +
                        "activationType=\"protocol\" " +
                        "arguments=\"" + PROTOCOL + ":5\"/>" +
                        "</actions>"
                : "";
        return "<toast duration=\"short\">" +
                "<visual><binding template=\"ToastGeneric\">" +
                "<text>" + safeTitle + "</text>" +
                "<text>" + safeMessage + "</text>" +
                "</binding></visual>" +
                actions +
                "</toast>";
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private static void run(String... cmd) throws Exception {
        new ProcessBuilder(cmd).redirectErrorStream(true).start().waitFor();
    }
}
