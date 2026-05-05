package com.example.eye_reminder_system;

import javafx.application.Platform;

import javax.sound.sampled.*;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.Timer;
import java.util.TimerTask;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Independent stand-up / movement reminder.
 * Runs on its own {@link Timer} so it never interferes with the eye-break
 * {@link Reminder}. Fires a notification via {@link PlatformServicesFactory}
 * and plays a configurable sound.
 */
public class StandUpReminder {

    private static final Logger LOG = Logger.getLogger(StandUpReminder.class.getName());

    // ── State ─────────────────────────────────────────────────────────────────

    private Timer timer;
    private volatile long periodInMilliseconds = 60L * 60 * 1000; // default 60 min
    private boolean enabled = true;

    // ── Daily counter (instance — each instance owns its own count so that
    // production's singleton usage is correct and tests get isolated state)
    private volatile int standUpCount = 0;
    private volatile String standUpCountDate = java.time.LocalDate.now().toString();

    private final javafx.scene.image.Image icon = new javafx.scene.image.Image(
            Objects.requireNonNull(getClass().getResourceAsStream("/icon-16.png")));

    // ── Accessors ─────────────────────────────────────────────────────────────

    /**
     * Sets the reminder interval and schedules the next fire (call {@link #start()}
     * afterwards).
     */
    public void setIntervalMinutes(int minutes) {
        periodInMilliseconds = (long) minutes * 60 * 1000;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getCount() {
        return standUpCount;
    }

    /** Resets the daily counter when the calendar date has changed. */
    public void resetCountIfNewDay() {
        String today = java.time.LocalDate.now().toString();
        if (!today.equals(standUpCountDate)) {
            standUpCount = 0;
            standUpCountDate = today;
        }
    }

    // ── Timer control ─────────────────────────────────────────────────────────

    /** Starts (or restarts) the stand-up reminder timer. */
    public void start() {
        if (timer != null)
            timer.cancel();
        if (!enabled)
            return;
        timer = new Timer(true);
        timer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                fire();
            }
        }, periodInMilliseconds, periodInMilliseconds);
    }

    /** Cancels the current timer without sending a notification. */
    public void stop() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }

    /**
     * Defers the next stand-up reminder by {@code minutes} without affecting
     * the eye-break timer.
     */
    public void snooze(int minutes) {
        stop();
        if (!enabled)
            return;
        long snoozeMs = (long) minutes * 60 * 1000;
        timer = new Timer(true);
        // Fire once after snooze, then resume normal period
        timer.schedule(new TimerTask() {
            @Override
            public void run() {
                fire();
                start(); // resume normal cadence after the snoozed fire
            }
        }, snoozeMs);
    }

    // ── Notification ──────────────────────────────────────────────────────────

    void fire() {
        if (ScreenLockDetector.isLocked())
            return;
        standUpCount++;
        StatusMenuController.loadState(); // refresh silent flag

        if (!StatusMenuController.isChecked() && !FocusAssistDetector.isActive()) {
            playSound();
        }

        boolean notified = PlatformServicesFactory.get()
                .showNotification("VisionGuard — Stand Up",
                        "Time to stand up and move for a few minutes!");

        if (!notified) {
            Platform.runLater(this::showFallbackAlert);
        }
    }

    private void showFallbackAlert() {
        Platform.setImplicitExit(false);
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.INFORMATION,
                "Time to stand up and move for a few minutes!");
        alert.setTitle("VisionGuard — Stand Up");
        alert.setHeaderText(null);

        javafx.stage.Stage s = (javafx.stage.Stage) alert.getDialogPane().getScene().getWindow();
        s.getIcons().add(icon);
        s.setAlwaysOnTop(true);
        s.toFront();
        alert.show();

        javafx.animation.PauseTransition delay = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(20));
        delay.setOnFinished(_ -> alert.close());
        delay.play();
    }

    private void playSound() {
        String customPath = AppPrefs.profile(AppPrefs.activeProfileName())
                .get(AppPrefs.KEY_STANDUP_SOUND, "");
        try {
            if (!customPath.isEmpty()) {
                File f = new File(customPath);
                if (f.isFile()) {
                    SoundPlayer.play(f);
                    return;
                }
            }
            URL res = getClass().getResource("/notification.wav");
            if (res == null)
                return;
            SoundPlayer.play(res);
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException e) {
            LOG.log(Level.WARNING, "Stand-up sound playback failed", e);
        }
    }

    /** Plays the configured stand-up sound. Used by the Preview button. */
    static void previewSound() {
        new StandUpReminder().playSound();
    }
}
