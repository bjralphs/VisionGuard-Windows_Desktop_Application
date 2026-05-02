package com.example.eye_reminder_system;

import java.awt.TrayIcon;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks GitHub Releases for a newer version on a background virtual thread.
 * Any failure (network unavailable, rate-limited, etc.) is silently ignored.
 */
public final class UpdateChecker {

    static final String CURRENT_VERSION = loadVersion();

    /**
     * Reads the application version from the Maven-filtered
     * {@code version.properties}
     * resource. Falls back to {@code "1.0.0"} if the file is missing or unfiltered
     * (e.g. during IDE runs before a Maven build).
     */
    private static String loadVersion() {
        try (InputStream is = UpdateChecker.class.getResourceAsStream("/version.properties")) {
            if (is != null) {
                Properties props = new Properties();
                props.load(is);
                String v = props.getProperty("app.version", "");
                if (!v.isBlank() && !v.contains("${"))
                    return v;
            }
        } catch (Exception ignored) {
        }
        return "1.0.0";
    }

    private static final String API_URL = "https://api.github.com/repos/bjralphs/VisionGuard_Windows.Desktop.Application/releases/latest";

    private UpdateChecker() {
    }

    /**
     * Spawns a virtual thread that calls the GitHub Releases API.
     * If a newer version is found, a tray-icon balloon is shown.
     * Safe to call as soon as {@code trayIcon} is added to the system tray.
     */
    public static void checkAsync(TrayIcon trayIcon) {
        Thread.ofVirtual().name("vg-update-checker").start(() -> {
            try {
                HttpClient client = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(5))
                        .build();
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(API_URL))
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "VisionGuard-App/" + CURRENT_VERSION)
                        .timeout(Duration.ofSeconds(8))
                        .GET()
                        .build();
                HttpResponse<String> response = client.send(request,
                        HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    String latestTag = parseTagName(response.body());
                    if (latestTag != null && isNewer(latestTag, CURRENT_VERSION)) {
                        trayIcon.displayMessage(
                                "VisionGuard Update Available",
                                "Version " + latestTag + " is available. Visit GitHub to download.",
                                TrayIcon.MessageType.INFO);
                    }
                }
            } catch (Exception ignored) {
                // Non-critical: silently skip on any error (offline, rate-limit, etc.)
            }
        });
    }

    /** Pre-compiled pattern used by {@link #parseTagName}. */
    private static final Pattern TAG_NAME_PATTERN = Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"");

    /** Extracts the {@code tag_name} value from a GitHub Releases JSON response. */
    static String parseTagName(String json) {
        Matcher m = TAG_NAME_PATTERN.matcher(json);
        return m.find() ? m.group(1) : null;
    }

    /**
     * Returns {@code true} if {@code tag} is a strictly newer version than
     * {@code current}.
     * Leading {@code v} prefixes are stripped before comparison.
     */
    static boolean isNewer(String tag, String current) {
        String a = tag.startsWith("v") ? tag.substring(1) : tag;
        String b = current.startsWith("v") ? current.substring(1) : current;
        return compareVersions(a, b) > 0;
    }

    private static int compareVersions(String a, String b) {
        // Strip pre-release qualifiers (e.g. "1.0-SNAPSHOT", "2.0-alpha") so
        // that release tags and snapshot versions with the same base compare equal.
        String cleanA = a.replaceAll("-.*$", "");
        String cleanB = b.replaceAll("-.*$", "");
        String[] partsA = cleanA.split("\\.", -1);
        String[] partsB = cleanB.split("\\.", -1);
        int len = Math.max(partsA.length, partsB.length);
        for (int i = 0; i < len; i++) {
            int x = i < partsA.length ? parseIntSafe(partsA[i]) : 0;
            int y = i < partsB.length ? parseIntSafe(partsB[i]) : 0;
            if (x != y)
                return Integer.compare(x, y);
        }
        return 0;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
