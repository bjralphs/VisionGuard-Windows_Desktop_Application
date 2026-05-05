package com.example.eye_reminder_system;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import javax.sound.sampled.*;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import javafx.util.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Objects;
import java.util.Timer;
import java.util.TimerTask;
import java.util.logging.Level;
import java.util.logging.Logger;

public class Reminder {

    private static final Logger LOG = Logger.getLogger(Reminder.class.getName());

    private Timer timer;

    private volatile long remainingMs;
    /** The transient (possibly snoozed) interval for the current cycle. */
    private volatile long periodInMilliseconds = 20 * 60 * 1000;
    /**
     * The user-configured interval — restored after each notification so snooze
     * self-heals.
     */
    private volatile long userIntervalMs = 20 * 60 * 1000;

    // ── Work-hours gate ────────────────────────────────────────────────────────
    private volatile boolean workHoursEnabled = false;
    private volatile LocalTime workStart = LocalTime.of(9, 0);
    private volatile LocalTime workEnd = LocalTime.of(18, 0);
    /**
     * Set inside {@link #tick()} so {@link #isOutsideWorkHours()} is always fresh.
     */
    volatile boolean outsideWorkHoursState = false;
    /**
     * Provides the current wall-clock time. Override in unit tests with a fixed
     * supplier to control the work-hours gate without depending on the real clock.
     */
    static java.util.function.Supplier<LocalTime> clockSupplier = LocalTime::now;

    private volatile int reminderCount = 0;
    private volatile String countDate = java.time.LocalDate.now().toString();

    // ── Lock-stretch credit (TODO-93) ─────────────────────────────────────────
    /** Incremented each locked tick; reset to 0 on the first unlocked tick. */
    volatile int consecutiveLockedSeconds = 0;
    /**
     * True once the 10-min stretch credit has been applied for the current lock
     * event.
     */
    volatile boolean lockCreditApplied = false;
    /**
     * Set when lock credit is applied; cleared when the next notification fires.
     * Causes that notification to be counted as a {@code lockBreak} rather than a
     * {@code naturalBreak}.
     */
    volatile boolean lockCreditPending = false;

    // ── Break quality tracking (TODO-96) ──────────────────────────────────────
    /** Breaks that fired normally via the countdown reaching zero. */
    volatile int naturalBreakCount = 0;
    /**
     * Breaks where a screen-lock stretch credit was pending when the break fired.
     */
    volatile int lockBreakCount = 0;
    /** Self-reported breaks from the "I just rested" manual reset button. */
    volatile int manualBreakCount = 0;

    private javafx.scene.image.Image customIcon; // lazy-loaded on first fallback alert

    /**
     * Test hook: replace with a side-effect-free lambda in unit tests to avoid
     * JavaFX/system calls.
     *
     * <p>
     * The production default dispatches {@link #sendReminderNotification()} on
     * a virtual thread so the one-second {@link Timer} tick is never blocked by
     * the PowerShell toast subprocess (which can take several seconds on a cold
     * JVM). Tests override this with a synchronous lambda so assertions are
     * immediately visible after {@link #tick()} returns.
     */
    Runnable notifyHook = () -> Thread.ofVirtual()
            .name("vg-notify")
            .start(this::sendReminderNotification);

    /**
     * For unit tests only: sets the user interval and remaining time without
     * starting a real background {@link Timer}.
     */
    void initForTest(long intervalMs) {
        userIntervalMs = intervalMs;
        periodInMilliseconds = intervalMs;
        remainingMs = intervalMs;
        outsideWorkHoursState = false;
    }

    /**
     * For unit tests only: overrides the transient period and remaining time to
     * simulate a snooze without touching {@code userIntervalMs}.
     */
    void snoozeTestPeriod(long snoozeMs) {
        periodInMilliseconds = snoozeMs;
        remainingMs = snoozeMs;
    }

    public long getRemainder() {
        return remainingMs;
    }

    /**
     * Configures the work-hours gate. When {@code enabled} is true, {@link #tick()}
     * suppresses notifications and holds the countdown at the full interval outside
     * [start, end]. Pass the same value for start and end to effectively disable.
     */
    public void setWorkHours(boolean enabled, LocalTime start, LocalTime end) {
        workHoursEnabled = enabled;
        workStart = start;
        workEnd = end;
    }

    /**
     * @return {@code true} if the gate is active and the current time is outside
     *         the work window.
     */
    boolean isOutsideWorkHours() {
        return outsideWorkHoursState;
    }

    /**
     * Resets the countdown to the user-configured interval without restarting
     * the {@link Timer}. Use this for the "I just rested" manual reset button.
     * Records one {@code manualBreak} in the break quality counts.
     */
    public void resetTimerToUserInterval() {
        periodInMilliseconds = userIntervalMs;
        remainingMs = userIntervalMs;
        manualBreakCount++;
    }

    /**
     * Sets the reminder interval. Call {@link #startReminder()} afterwards to
     * apply.
     */
    public void setIntervalMinutes(int minutes) {
        userIntervalMs = (long) minutes * 60 * 1000;
        periodInMilliseconds = userIntervalMs;
    }

    /**
     * Delays the next reminder by {@code minutes} without changing the
     * user-configured interval. After the snooze fires, cadence returns to
     * the saved interval automatically.
     *
     * <p>
     * <b>Design note (BUG-06 resolved — intentional):</b> {@code setIsPaused(true)}
     * is set deliberately so that the system tray menu shows "Enable Reminder"
     * during an active snooze. This means the tray "Enable Reminder" action
     * cancels the snooze early, which is the intended UX. The timer IS still
     * running; the paused flag here means "user has deferred, tray reflects
     * deferral" rather than "timer is stopped".
     */
    void snoozeForMinutes(int minutes) {
        periodInMilliseconds = (long) minutes * 60 * 1000;
        startReminder();
        // Intentional: marks the reminder as "paused" in the tray so that
        // "Enable Reminder" acts as a snooze-cancel. See design note above.
        EyeReminderApp.setIsPaused(true);
    }

    /** Resets the daily counter when the calendar date has changed. */
    public void resetCountIfNewDay() {
        String today = java.time.LocalDate.now().toString();
        if (!today.equals(countDate)) {
            reminderCount = 0;
            countDate = today;
            naturalBreakCount = 0;
            lockBreakCount = 0;
            manualBreakCount = 0;
        }
    }

    public int getCount() {
        return reminderCount;
    }

    public int getNaturalBreakCount() {
        return naturalBreakCount;
    }

    public int getLockBreakCount() {
        return lockBreakCount;
    }

    public int getManualBreakCount() {
        return manualBreakCount;
    }

    /** Resets all break quality counters — for unit tests only. */
    void resetQualityCountsForTest() {
        naturalBreakCount = 0;
        lockBreakCount = 0;
        manualBreakCount = 0;
    }

    /**
     * Cancels the background {@link Timer} and releases its thread. Safe to
     * call even if the timer was never started. Called by {@link AppShutdown}
     * as part of the ordered shutdown sequence.
     */
    public void stop() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }

    public void startReminder() {
        if (timer != null) {
            timer.cancel();
        }
        Platform.setImplicitExit(false);
        timer = new Timer(true);
        remainingMs = periodInMilliseconds;
        // Single countdown task: drives both the display and the notification.
        // Previously two independent tasks caused permanent phase-drift after a
        // screen lock because the notification task ran on wall-clock time while
        // the countdown was frozen. Now one clock drives everything.
        timer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                tick();
                StatusMenuController.setRemainingTime(); // keep header + lock state live
            }
        }, 0, 1000);
    }

    /**
     * One countdown tick. Extracted for unit-test access — tests call this
     * directly instead of waiting for the real 1-second {@link Timer}.
     * Does NOT update the JavaFX UI; the timer task does that via
     * {@link StatusMenuController#setRemainingTime()} after each tick.
     */
    void tick() {
        // Check for snooze signal from toast action button (Windows only)
        int snoozeMins = SnoozeSignalHandler.pollSnoozeMins();
        if (snoozeMins > 0) {
            periodInMilliseconds = (long) snoozeMins * 60 * 1000;
            startReminder();
            EyeReminderApp.setIsPaused(true);
            return;
        }
        // Screen-lock handling: freeze countdown and apply 5-min stretch credit after
        // 10 consecutive locked minutes (TODO-93).
        if (ScreenLockDetector.isLocked()) {
            consecutiveLockedSeconds++;
            if (consecutiveLockedSeconds >= 600 && !lockCreditApplied) {
                long extended = remainingMs + 5L * 60 * 1000;
                remainingMs = Math.min(extended, 2 * userIntervalMs);
                lockCreditApplied = true;
                lockCreditPending = true;
            }
            return;
        }
        // First unlocked tick after a lock event: reset per-lock counters.
        // lockCreditPending is intentionally NOT reset here — it stays set until
        // the next notification fires so that break can be classified correctly.
        consecutiveLockedSeconds = 0;
        lockCreditApplied = false;
        // Work-hours gate: suppress notifications and hold the countdown at full
        if (workHoursEnabled) {
            LocalTime now = clockSupplier.get();
            boolean outside = now.isBefore(workStart) || now.isAfter(workEnd);
            outsideWorkHoursState = outside;
            if (outside) {
                remainingMs = userIntervalMs;
                return;
            }
        } else {
            outsideWorkHoursState = false;
        }
        remainingMs -= 1000;
        if (remainingMs <= 0) {
            // Restore user-configured interval so snooze self-heals
            periodInMilliseconds = userIntervalMs;
            remainingMs = userIntervalMs;
            // Classify the break (TODO-96)
            if (lockCreditPending) {
                lockBreakCount++;
                lockCreditPending = false;
            } else {
                naturalBreakCount++;
            }
            notifyHook.run();
        }
    }

    /**
     * Re-enables the reminder after a manual disable (tray "Enable Reminder"
     * action).
     * Restarts the countdown using the user-configured interval
     * ({@link #userIntervalMs});
     * does NOT reset the interval to the factory default.
     *
     * <p>
     * Contrast with {@link #resetTimerToUserInterval()} which resets the
     * countdown <em>without</em> restarting the underlying {@link Timer}.
     */
    public void resetTimer() {
        periodInMilliseconds = userIntervalMs;
        startReminder();
        EyeReminderApp.setIsPaused(false);
    }

    public void snoozeForHours(int hours) {
        // Sets only the transient period — userIntervalMs is preserved so the
        // next cycle after this snooze fires resumes the saved cadence.
        periodInMilliseconds = (long) hours * 3_600_000L;
        startReminder();
        EyeReminderApp.setIsPaused(true);
    }

    public void setTimeToEndOfDay() {
        LocalTime now = LocalTime.now();
        Instant nowInstant = now.atDate(LocalDate.now()).atZone(ZoneId.systemDefault()).toInstant();
        Instant endOfDayInstant = LocalTime.MAX.atDate(LocalDate.now()).atZone(ZoneId.systemDefault()).toInstant();

        // Calculate the difference in milliseconds using JavaFX Duration
        Duration durationUntilEndOfDay = Duration.millis(endOfDayInstant.toEpochMilli() - nowInstant.toEpochMilli());

        EyeReminderApp.setIsPaused(true);

        periodInMilliseconds = (long) durationUntilEndOfDay.toMillis();
        startReminder(); // Restart the timer with the new period
    }

    private void sendReminderNotification() {
        Platform.setImplicitExit(false);
        EyeReminderApp.setIsPaused(false);
        reminderCount++;
        StatusMenuController.loadState();

        if (!StatusMenuController.isChecked() && !FocusAssistDetector.isActive()) {
            playNotificationSound();
        }

        // Try native Windows toast first; fall back to JavaFX Alert
        boolean toasted = ToastNotifier.show("VisionGuard - Reminder",
                "Look 20 feet away for 20 seconds!");

        if (!toasted) {
            // Toast failed — show JavaFX Alert on the FX thread
            if (!Platform.isFxApplicationThread()) {
                Platform.runLater(this::showFallbackAlert);
            } else {
                showFallbackAlert();
            }
        }
    }

    private static volatile Alert openFallbackAlert = null;

    /**
     * Closes any fallback {@link Alert} that is currently shown on screen.
     * Called by {@link StatusMenuController#terminateProgram()} before
     * {@code System.exit()} so the window does not stay open after shutdown.
     * Safe to call from any thread; no-op if no alert is showing.
     */
    public static void closeAnyOpenAlert() {
        Alert a = openFallbackAlert;
        if (a != null) {
            openFallbackAlert = null;
            if (Platform.isFxApplicationThread()) {
                a.close();
            } else {
                Platform.runLater(a::close);
            }
        }
    }

    private void showFallbackAlert() {
        Platform.setImplicitExit(false);
        if (customIcon == null)
            customIcon = new javafx.scene.image.Image(
                    Objects.requireNonNull(getClass().getResourceAsStream("/icon-16.png")));
        Alert alert = new Alert(Alert.AlertType.INFORMATION, "Look 20 feet away for 20 seconds!");
        alert.setTitle("VisionGuard - Reminder");
        alert.setHeaderText(null);

        Stage dialogStage = (Stage) alert.getDialogPane().getScene().getWindow();
        dialogStage.getIcons().add(customIcon);
        dialogStage.setAlwaysOnTop(true);
        dialogStage.toFront();

        openFallbackAlert = alert;
        alert.show();

        PauseTransition delay = new PauseTransition(Duration.seconds(30));
        delay.setOnFinished(_ -> {
            openFallbackAlert = null;
            alert.close();
        });
        delay.play();
    }

    private void playNotificationSound() {
        String customPath = AppPrefs.profile(AppPrefs.activeProfileName())
                .get(AppPrefs.KEY_SOUND_PATH, "");
        try {
            if (!customPath.isEmpty()) {
                File soundFile = new File(customPath);
                if (soundFile.isFile()) {
                    SoundPlayer.play(soundFile);
                    return;
                }
            }
            URL soundResource = getClass().getResource("/notification.wav");
            if (soundResource == null)
                return;
            SoundPlayer.play(soundResource);
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException e) {
            LOG.log(Level.WARNING, "Notification sound playback failed", e);
        }
    }

    /** Plays the currently configured sound. Used by the Preview button. */
    static void previewSound() {
        new Reminder().playNotificationSound();
    }
}
