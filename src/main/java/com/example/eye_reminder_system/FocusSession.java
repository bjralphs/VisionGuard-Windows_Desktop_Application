package com.example.eye_reminder_system;

import javafx.application.Platform;

import java.time.LocalDate;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Pomodoro-style focus timer.
 *
 * <p>
 * The session cycles automatically: IDLE → WORK → BREAK → WORK → …
 * A one-second internal tick decrements {@link #remainingSeconds}. At zero
 * the state transitions and a notification is fired via
 * {@link PlatformServices}.
 *
 * <p>
 * Stand-up reminders are suppressed during WORK blocks and restored at BREAK /
 * IDLE transitions so deep-work sessions are not interrupted by movement
 * alerts.
 *
 * <p>
 * Static methods ({@link #formatRemaining}, {@link #resetCountIfNewDay}) are
 * side-effect-free and safe to call from unit tests without a running JavaFX
 * platform.
 */
public final class FocusSession {

    // ── State enum ────────────────────────────────────────────────────────────

    public enum State {
        IDLE, WORK, BREAK
    }

    // ── Configurable durations ────────────────────────────────────────────────

    private int workMinutes = 25;
    private int breakMinutes = 5;

    // ── Runtime state ─────────────────────────────────────────────────────────

    private volatile State currentState = State.IDLE;
    private volatile int remainingSeconds = 0;

    // ── Daily block counter (instance — each instance owns its own count so that
    // production's singleton usage is correct and tests get isolated state)
    private volatile int blocksCompleted = 0;
    private volatile String blocksDate = "";

    // ── Scheduler ─────────────────────────────────────────────────────────────

    private ScheduledExecutorService scheduler;

    // ── UI update callback (set by StatusMenuController) ─────────────────────

    private Runnable tickCallback;

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    /**
     * Starts a new WORK block, cancelling any in-progress session.
     * Also pauses stand-up reminders for the duration of the work phase.
     */
    public void start() {
        shutdown();
        currentState = State.WORK;
        remainingSeconds = workMinutes * 60;

        // Pause stand-up interruptions during focused work
        StandUpReminder su = EyeReminderApp.getStandUpReminder();
        if (su != null)
            su.stop();

        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "vg-focus-session");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleAtFixedRate(this::tick, 1, 1, TimeUnit.SECONDS);
        notifyTick();
    }

    /**
     * Stops the current session and returns to {@link State#IDLE}.
     * Restores stand-up reminders if they were enabled.
     */
    public void stop() {
        shutdown();
        currentState = State.IDLE;
        remainingSeconds = 0;
        restoreStandUp();
        notifyTick();
    }

    /** Returns {@code true} when a WORK or BREAK block is running. */
    public boolean isActive() {
        return currentState != State.IDLE;
    }

    // ── Accessors ─────────────────────────────────────────────────────────────

    public State getState() {
        return currentState;
    }

    public int getRemainingSeconds() {
        return remainingSeconds;
    }

    public int getWorkMinutes() {
        return workMinutes;
    }

    public void setWorkMinutes(int v) {
        this.workMinutes = Math.max(1, Math.min(90, v));
    }

    public int getBreakMinutes() {
        return breakMinutes;
    }

    public void setBreakMinutes(int v) {
        this.breakMinutes = Math.max(1, Math.min(30, v));
    }

    /** Sets the UI refresh callback invoked (on the FX thread) every second. */
    public void setTickCallback(Runnable cb) {
        this.tickCallback = cb;
    }

    // ── Daily block counter ───────────────────────────────────────────────────

    public int getBlocksCompleted() {
        return blocksCompleted;
    }

    public void setBlocksCompleted(int count, String date) {
        blocksCompleted = count;
        blocksDate = date;
    }

    /** Resets the daily counter if the stored date differs from today. */
    public void resetCountIfNewDay() {
        String today = LocalDate.now().toString();
        if (!today.equals(blocksDate)) {
            blocksCompleted = 0;
            blocksDate = today;
        }
    }

    // ── Testable static helpers ───────────────────────────────────────────────

    /**
     * Formats the countdown as a human-readable string.
     * <ul>
     * <li>IDLE → {@code "Idle"}</li>
     * <li>WORK → {@code "Work: M:SS remaining"}</li>
     * <li>BREAK → {@code "Break: M:SS remaining"}</li>
     * </ul>
     */
    public static String formatRemaining(State state, int seconds) {
        if (state == State.IDLE)
            return "Idle";
        int m = seconds / 60;
        int s = seconds % 60;
        String phase = (state == State.WORK) ? "Work" : "Break";
        return String.format("%s: %d:%02d remaining", phase, m, s);
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    void tick() {
        // Freeze countdown while the screen is locked
        if (!ScreenLockDetector.isLocked()) {
            remainingSeconds = Math.max(0, remainingSeconds - 1);
            if (remainingSeconds == 0)
                onBlockComplete();
        }
        notifyTick();
    }

    /**
     * Sets session state directly without starting the scheduler.
     * Package-private — for unit tests only.
     */
    void initStateForTest(State state, int seconds) {
        currentState = state;
        remainingSeconds = seconds;
    }

    private void onBlockComplete() {
        if (currentState == State.WORK) {
            blocksCompleted++;
            blocksDate = LocalDate.now().toString();
            PlatformServicesFactory.get().showNotification(
                    "VisionGuard \u2014 Break Time!",
                    "Great work! Take a " + breakMinutes + "-minute break.");
            currentState = State.BREAK;
            remainingSeconds = breakMinutes * 60;
            // Restore stand-up during the break
            restoreStandUp();
        } else if (currentState == State.BREAK) {
            PlatformServicesFactory.get().showNotification(
                    "VisionGuard \u2014 Back to Work!",
                    "Break's over. Start your next " + workMinutes + "-minute focus block.");
            currentState = State.WORK;
            remainingSeconds = workMinutes * 60;
            // Suppress stand-up again for the new work block
            StandUpReminder su = EyeReminderApp.getStandUpReminder();
            if (su != null)
                su.stop();
        }
    }

    private void restoreStandUp() {
        StandUpReminder su = EyeReminderApp.getStandUpReminder();
        if (su != null && su.isEnabled())
            su.start();
    }

    private void notifyTick() {
        if (tickCallback != null)
            Platform.runLater(tickCallback);
    }

    private void shutdown() {
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdown();
            scheduler = null;
        }
    }
}
