package com.example.eye_reminder_system;

import java.awt.TrayIcon;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Timer;
import java.util.TimerTask;
import java.util.logging.Logger;

/**
 * Fires a tray notification 30 minutes before the user's configured bedtime.
 *
 * <p>
 * A daemon {@link Timer} ticks every 60 seconds. Once the wall-clock time
 * enters a ±2-minute window centred on (bedtime − 30 min) the notification
 * fires once per calendar day and then silences itself until the next day.
 *
 * <p>
 * All state is static because only one bedtime alarm is needed process-wide.
 */
class BedtimeChecker {

    private static final Logger LOG = Logger.getLogger(BedtimeChecker.class.getName());

    /** How many minutes before bedtime the warning fires. */
    static final int WARNING_MINUTES = 30;

    /** Seconds before the target time that the window opens (2 min). */
    private static final int WINDOW_BEFORE_SECONDS = 120;

    /** Seconds after the target time that the window closes (3 min). */
    private static final int WINDOW_AFTER_SECONDS = 180;

    private static volatile boolean enabled = false;
    private static volatile String bedtimeString = "22:30";

    /**
     * ISO date string of the day when the notification last fired; empty = never.
     */
    private static volatile String lastNotifyDate = "";

    private static volatile Timer timer;

    private BedtimeChecker() {
    }

    // ── Lifecycle ──────────────────────────────────────────────────────────────

    /**
     * Starts (or restarts) the 60-second background check timer.
     *
     * @param tray the system-tray icon used to display balloon messages; may be
     *             {@code null} (check will run silently, useful for tests)
     */
    static synchronized void start(TrayIcon tray) {
        stopInternal();
        timer = new Timer("vg-bedtime", /* daemon */ true);
        timer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                checkAndNotify(tray);
            }
        }, 60_000L, 60_000L);
        LOG.fine("BedtimeChecker started");
    }

    /** Cancels the background timer. Safe to call when not running. */
    static synchronized void stop() {
        stopInternal();
    }

    private static void stopInternal() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }

    // ── Configuration ──────────────────────────────────────────────────────────

    static void setEnabled(boolean value) {
        enabled = value;
    }

    static boolean isEnabled() {
        return enabled;
    }

    static void setBedtimeString(String hhmm) {
        if (hhmm != null && !hhmm.isBlank())
            bedtimeString = hhmm.trim();
    }

    static String getBedtimeString() {
        return bedtimeString;
    }

    // ── Core logic ─────────────────────────────────────────────────────────────

    /**
     * Checks whether a notification should fire and, if so, displays it.
     * Package-private so unit tests can call it directly without the timer.
     */
    static void checkAndNotify(TrayIcon tray) {
        if (!enabled)
            return;
        LocalTime bedtime = ScreenDimmer.parseTime(bedtimeString, LocalTime.of(22, 30));
        LocalTime now = LocalTime.now();
        String today = LocalDate.now().toString();

        if (shouldNotify(bedtime, now, today.equals(lastNotifyDate))) {
            lastNotifyDate = today;
            if (tray != null) {
                tray.displayMessage(
                        "Bedtime in " + WARNING_MINUTES + " minutes",
                        "Your set bedtime is " + bedtimeString + ". Time to wind down!",
                        TrayIcon.MessageType.INFO);
            }
        }
    }

    /**
     * Pure logic: returns {@code true} when the notification should fire.
     *
     * <p>
     * The notification window is centred on (bedtime − {@value #WARNING_MINUTES}
     * min).
     * The window opens {@value #WINDOW_BEFORE_SECONDS} s early and closes
     * {@value #WINDOW_AFTER_SECONDS} s late to accommodate 60-second timer jitter.
     * Midnight wrap is handled correctly.
     *
     * @param bedtime         user's configured bedtime
     * @param now             current wall-clock time
     * @param alreadyNotified whether the notification has already fired today
     */
    static boolean shouldNotify(LocalTime bedtime, LocalTime now, boolean alreadyNotified) {
        if (alreadyNotified)
            return false;
        LocalTime target = bedtime.minusMinutes(WARNING_MINUTES);

        // Use seconds-of-day arithmetic; handle midnight wrap with a ±12-hour fold.
        long targetSec = target.toSecondOfDay();
        long nowSec = now.toSecondOfDay();
        long diff = nowSec - targetSec;

        // Fold into (−43200, +43200] to handle midnight wrap
        if (diff < -43200)
            diff += 86400;
        if (diff > 43200)
            diff -= 86400;

        return diff >= -WINDOW_BEFORE_SECONDS && diff < WINDOW_AFTER_SECONDS;
    }

    /** Package-private: resets the last-notify tracking (for tests). */
    static void resetForTest() {
        lastNotifyDate = "";
    }
}
