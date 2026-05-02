package com.example.eye_reminder_system;

import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Adaptive screen dimmer — similar to f.lux.
 *
 * <p>
 * A full-screen transparent JavaFX overlay stage is placed on top of all
 * windows, tinting and dimming the display based on the time of day (or
 * manual slider values). The overlay uses {@code mouseTransparent=true} on
 * the scene root so JavaFX does not consume pointer events within its scene
 * graph. A {@link ScheduledExecutorService} ticks once per minute and
 * recomputes the overlay color.
 *
 * <p>
 * <b>Note</b>: True OS-level click-through on Windows requires setting
 * {@code WS_EX_TRANSPARENT} on the native HWND (via JNA). Without JNA the
 * overlay window will absorb clicks in the rare cases where it is the
 * front-most OS window. The Pause function mitigates this for activities such
 * as gaming or video playback.
 */
public final class ScreenDimmer {

    // ── Phase enum ────────────────────────────────────────────────────────────

    /** The three automatic time-of-day phases. */
    public enum Phase {
        DAY, EVENING, NIGHT
    }

    // ── Default schedule ──────────────────────────────────────────────────────

    private static final LocalTime DEFAULT_SUNRISE = LocalTime.of(6, 0);
    private static final LocalTime DEFAULT_SUNSET = LocalTime.of(20, 0);
    private static final LocalTime DEFAULT_NIGHT_START = LocalTime.of(22, 0);

    // ── Configurable state ────────────────────────────────────────────────────

    private LocalTime sunrise = DEFAULT_SUNRISE;
    private LocalTime sunset = DEFAULT_SUNSET;
    private LocalTime nightStart = DEFAULT_NIGHT_START;

    /** 0 = fully dimmed, 100 = no dimming (full brightness). */
    private int brightnessPercent = 100;

    /** 0 = neutral (no warm tint), 100 = maximum amber warmth. */
    private int warmthPercent = 30;

    /**
     * Number of one-second steps for the fade animation.
     * 0 = instant (no animation), 5 = fast, 30 = natural (default), 60 = slow.
     */
    private int transitionSteps = 30;

    private boolean enabled = false;

    private volatile boolean softwareCursor = false;

    // ── JavaFX overlay (one stage per connected screen) ───────────────────────

    /** One overlay stage per screen; created lazily on the FX thread. */
    private final List<Stage> overlayStages = new ArrayList<>();
    /**
     * Parallel list of overlay rectangles — same index as {@link #overlayStages}.
     */
    private final List<Rectangle> overlayRects = new ArrayList<>();

    // ── Fade state ────────────────────────────────────────────────────────────

    /** The color currently displayed on the overlay (start of the next fade). */
    private Color currentColor = Color.TRANSPARENT;
    /** Non-null while a fade animation is in progress. */
    private volatile ScheduledFuture<?> fadeFuture;

    // ── Scheduler ─────────────────────────────────────────────────────────────

    private ScheduledExecutorService scheduler;
    private volatile ScheduledFuture<?> pauseResumeFuture;
    private ScheduledFuture<?> pollFuture;

    // ── v8.2 Smart-Disable state ───────────────────────────────────────────────

    /**
     * When {@code true}, the overlay is automatically paused while a fullscreen
     * application is detected in the foreground.
     */
    private boolean disableForFullscreen = false;

    /**
     * App-exemption list injected at startup; may be {@code null} if not
     * configured.
     */
    private AppExemptionList exemptionList;

    /**
     * Most-recent foreground EXE seen by the poll task; written by scheduler
     * thread.
     */
    private volatile String lastForegroundExe;

    /**
     * Active pause sources — the overlay is hidden whenever this set is non-empty.
     * Sources: {@code "manual"} (timed), {@code "fullscreen"},
     * {@code "app:<exeName>"}.
     */
    private final Set<String> pauseSources = new CopyOnWriteArraySet<>();

    // ── Accessors ─────────────────────────────────────────────────────────────

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean e) {
        this.enabled = e;
    }

    public int getBrightness() {
        return brightnessPercent;
    }

    public void setBrightness(int v) {
        this.brightnessPercent = clampI(v, 0, 100);
    }

    public int getWarmth() {
        return warmthPercent;
    }

    public void setWarmth(int v) {
        this.warmthPercent = clampI(v, 0, 100);
    }

    public void setSunrise(LocalTime t) {
        this.sunrise = t;
    }

    public void setSunset(LocalTime t) {
        this.sunset = t;
    }

    public void setNightStart(LocalTime t) {
        this.nightStart = t;
    }

    /**
     * Returns {@code true} when the three boundary times are in strictly
     * ascending order (sunrise &lt; sunset &lt; nightStart) with no null values.
     * This is the precondition for {@link #phaseFor} to compute the correct
     * phase.
     */
    public static boolean isValidTimeOrder(LocalTime sunrise, LocalTime sunset, LocalTime nightStart) {
        if (sunrise == null || sunset == null || nightStart == null)
            return false;
        return sunrise.isBefore(sunset) && sunset.isBefore(nightStart);
    }

    /**
     * Sets all three boundary times atomically. If the order constraint
     * (sunrise &lt; sunset &lt; nightStart) is violated or any value is null,
     * all three are reset to their defaults (06:00, 20:00, 22:00) so the
     * dimmer never operates with an inconsistent schedule.
     */
    public void setTimes(LocalTime sunrise, LocalTime sunset, LocalTime nightStart) {
        if (isValidTimeOrder(sunrise, sunset, nightStart)) {
            this.sunrise = sunrise;
            this.sunset = sunset;
            this.nightStart = nightStart;
        } else {
            this.sunrise = DEFAULT_SUNRISE;
            this.sunset = DEFAULT_SUNSET;
            this.nightStart = DEFAULT_NIGHT_START;
        }
    }

    public int getTransitionSteps() {
        return transitionSteps;
    }

    public void setTransitionSteps(int steps) {
        this.transitionSteps = Math.max(0, steps);
    }

    /**
     * When {@code true}, sets a {@link Cursor#DEFAULT} cursor on every overlay
     * scene so the pointer stays visible through the dimmer overlay.
     * When {@code false}, resets each scene's cursor to {@code null} (JavaFX
     * default).
     */
    public void setSoftwareCursor(boolean softwareCursor) {
        this.softwareCursor = softwareCursor;
        if (overlayStages.isEmpty())
            return; // nothing to update; skip FX thread dispatch
        Platform.runLater(() -> {
            Cursor c = softwareCursor ? Cursor.DEFAULT : null;
            for (Stage s : overlayStages) {
                if (s.getScene() != null)
                    s.getScene().setCursor(c);
            }
        });
    }

    public boolean getSoftwareCursor() {
        return softwareCursor;
    }

    public LocalTime getSunrise() {
        return sunrise;
    }

    public LocalTime getSunset() {
        return sunset;
    }

    public LocalTime getNightStart() {
        return nightStart;
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    /**
     * Starts (or restarts) the dimmer scheduler. If {@link #isEnabled()} is
     * {@code false} the dimmer shuts down and hides the overlay.
     */
    public void start() {
        shutdown();
        if (!enabled)
            return;
        Platform.runLater(this::ensureOverlays);
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "vg-screen-dimmer");
            t.setDaemon(true);
            return t;
        });
        // Fire immediately (delay=0) then every 60 s
        scheduler.scheduleAtFixedRate(this::tick, 0, 60, TimeUnit.SECONDS);
        // 2-second poll for fullscreen / app-exemption auto-disable
        pollFuture = scheduler.scheduleAtFixedRate(this::pollSmartDisable, 2, 2, TimeUnit.SECONDS);
    }

    /** Stops the scheduler and hides the overlay. */
    public void stop() {
        shutdown();
        Platform.runLater(this::hideOverlay);
    }

    /**
     * Hides the overlay for {@code minutes} minutes then re-applies.
     * Intended for "Pause Dimmer" while watching a video.
     */
    public void pauseFor(int minutes) {
        if (pauseResumeFuture != null) {
            pauseResumeFuture.cancel(false);
            pauseResumeFuture = null;
        }
        pauseSources.add("manual");
        if (!overlayStages.isEmpty()) {
            Platform.runLater(this::hideOverlay);
        }
        if (scheduler != null && !scheduler.isShutdown()) {
            pauseResumeFuture = scheduler.schedule(() -> {
                pauseSources.remove("manual");
                if (!isPaused() && enabled && scheduler != null && !scheduler.isShutdown()) {
                    scheduler.submit(this::tick);
                }
            }, minutes, TimeUnit.MINUTES);
        }
    }

    public boolean isDisableForFullscreen() {
        return disableForFullscreen;
    }

    public void setDisableForFullscreen(boolean v) {
        this.disableForFullscreen = v;
    }

    /**
     * Replaces the active {@link AppExemptionList}. The poll task will use the
     * new list on the next 2-second tick.
     */
    public void setExemptionList(AppExemptionList list) {
        this.exemptionList = list;
    }

    /**
     * Returns the most-recent foreground EXE base name observed by the
     * background poll task, or {@code null} if none has been sampled yet.
     */
    public String getLastForegroundExe() {
        return lastForegroundExe;
    }

    /** Returns {@code true} if any pause source is currently active. */
    public boolean isPaused() {
        return !pauseSources.isEmpty();
    }

    /**
     * Returns the lower-case EXE base name of the active per-app pause source,
     * or {@code null} if no app-based pause is active.
     */
    public String getActivePauseApp() {
        return pauseSources.stream()
                .filter(s -> s.startsWith("app:"))
                .map(s -> s.substring(4))
                .findFirst()
                .orElse(null);
    }

    /** Pauses the overlay while a fullscreen window is detected. */
    public void pauseWhileFullscreen() {
        pauseSources.add("fullscreen");
        if (!overlayStages.isEmpty()) {
            Platform.runLater(this::hideOverlay);
        }
    }

    /**
     * Removes the fullscreen pause source; re-applies the overlay immediately
     * if no other source is active and the dimmer is enabled.
     */
    public void resumeFromFullscreen() {
        pauseSources.remove("fullscreen");
        if (!isPaused() && enabled && scheduler != null && !scheduler.isShutdown()) {
            scheduler.submit(this::tick);
        }
    }

    /**
     * Pauses the overlay while the named application is in the foreground.
     * Only one app source may be active at a time; any previous app source
     * is replaced.
     *
     * @param exeName lower-case EXE base name, e.g. {@code "eldenring.exe"}
     */
    public void pauseForApp(String exeName) {
        pauseSources.removeIf(s -> s.startsWith("app:"));
        pauseSources.add("app:" + exeName.toLowerCase());
        if (!overlayStages.isEmpty()) {
            Platform.runLater(this::hideOverlay);
        }
    }

    /**
     * Removes the per-app pause source; re-applies the overlay immediately
     * if no other source is active and the dimmer is enabled.
     */
    public void resumeFromApp() {
        pauseSources.removeIf(s -> s.startsWith("app:"));
        if (!isPaused() && enabled && scheduler != null && !scheduler.isShutdown()) {
            scheduler.submit(this::tick);
        }
    }

    /**
     * Called every 2 s by the scheduler; queries the OS for the foreground
     * window and delegates to {@link #applySmartDisable}.
     */
    private void pollSmartDisable() {
        boolean fs = ForegroundAppDetector.isForegroundFullscreen();
        String exe = ForegroundAppDetector.getForegroundExeName();
        lastForegroundExe = exe;
        applySmartDisable(fs, exe);
    }

    /**
     * Core logic for fullscreen / per-app auto-disable. Package-private so
     * unit tests can invoke it directly without JNA.
     *
     * @param isFsFullscreen {@code true} if the foreground window is fullscreen
     * @param foregroundExe  lower-case EXE base name of the foreground process,
     *                       or {@code null} if it could not be determined
     */
    void applySmartDisable(boolean isFsFullscreen, String foregroundExe) {
        if (!enabled)
            return;
        // Per-app exemption check
        if (exemptionList != null && foregroundExe != null
                && exemptionList.contains(foregroundExe)) {
            pauseForApp(foregroundExe);
        } else {
            resumeFromApp();
        }
        // Fullscreen auto-pause
        if (disableForFullscreen && isFsFullscreen) {
            pauseWhileFullscreen();
        } else {
            resumeFromFullscreen();
        }
    }

    /**
     * Re-applies the current brightness/warmth immediately without restarting
     * the full scheduler. Safe to call from any thread.
     */
    public void applyNow() {
        if (!enabled) {
            Platform.runLater(this::hideOverlay);
            return;
        }
        if (scheduler == null || scheduler.isShutdown()) {
            start();
            return;
        }
        Platform.runLater(this::tick);
    }

    // ── Phase and color logic (static — testable without a display) ───────────

    /**
     * Determines the current {@link Phase} from wall-clock time and the three
     * configurable boundary times.
     *
     * <ul>
     * <li>DAY: [{@code sunrise}, {@code sunset})</li>
     * <li>EVENING: [{@code sunset}, {@code nightStart})</li>
     * <li>NIGHT: [{@code nightStart}, {@code sunrise}) — wraps midnight</li>
     * </ul>
     */
    public static Phase phaseFor(LocalTime now,
            LocalTime sunrise,
            LocalTime sunset,
            LocalTime nightStart) {
        if (isBetween(now, sunrise, sunset))
            return Phase.DAY;
        if (isBetween(now, sunset, nightStart))
            return Phase.EVENING;
        return Phase.NIGHT;
    }

    /**
     * Computes the overlay {@link Color} (RGBA) from brightness/warmth
     * percentages and the automatic phase contribution.
     *
     * <p>
     * Phase adds the following automatically on top of the manual sliders:
     * <ul>
     * <li>DAY: 0% extra dimming, 0% extra warmth</li>
     * <li>EVENING: 15% extra dimming, 40% extra warmth</li>
     * <li>NIGHT: 30% extra dimming, 80% extra warmth</li>
     * </ul>
     *
     * The overlay color is intended as the fill of a full-screen transparent
     * {@link Rectangle}. Alpha = 0 means fully invisible (no effect).
     * Maximum combined alpha is capped at 0.50 (50% overlay) to prevent
     * unusably dark screens.
     */
    public static Color computeColor(int brightnessPercent, int warmthPercent, Phase phase) {
        double phaseDim = switch (phase) {
            case DAY -> 0.00;
            case EVENING -> 0.15;
            case NIGHT -> 0.30;
        };
        double phaseWarm = switch (phase) {
            case DAY -> 0.00;
            case EVENING -> 0.40;
            case NIGHT -> 0.80;
        };

        double dimFactor = clampD((100 - brightnessPercent) / 100.0 + phaseDim, 0.0, 0.50);
        double warmFactor = clampD(warmthPercent / 100.0 + phaseWarm, 0.0, 1.0);

        // Amber tint: high red, moderate green, no blue
        double r = warmFactor * 0.70;
        double g = warmFactor * 0.25;
        double b = 0.0;
        double a = dimFactor;

        return Color.color(r, g, b, a);
    }

    /**
     * Parses an "HH:mm" time string, returning {@code fallback} on failure.
     * Used by the controller to safely convert user-entered text.
     */
    public static LocalTime parseTime(String text, LocalTime fallback) {
        if (text == null)
            return fallback;
        try {
            return LocalTime.parse(text.trim());
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private void tick() {
        if (isPaused() || ScreenLockDetector.isLocked()) {
            Platform.runLater(this::hideOverlay);
            return;
        }
        LocalTime now = LocalTime.now();
        Phase phase = phaseFor(now, sunrise, sunset, nightStart);
        Color target = computeColor(brightnessPercent, warmthPercent, phase);
        Platform.runLater(() -> {
            ensureOverlays();
            animateTo(target, transitionSteps);
            showOverlays();
        });
    }

    /**
     * Animates the overlay color from {@link #currentColor} to {@code target}
     * over {@code steps} seconds (one scheduler tick per step).
     * Any in-progress fade is cancelled before starting the new one.
     * Must be called on the FX thread.
     */
    private void animateTo(Color target, int steps) {
        if (fadeFuture != null) {
            fadeFuture.cancel(false);
            fadeFuture = null;
        }
        if (colorsEqual(currentColor, target))
            return;
        if (steps == 0) {
            applyColorToRects(target);
            currentColor = target;
            return;
        }

        final Color from = currentColor;
        final int[] stepCount = { 0 };
        fadeFuture = scheduler.scheduleAtFixedRate(() -> Platform.runLater(() -> {
            stepCount[0]++;
            double t = (double) stepCount[0] / steps;
            Color c = interpolate(from, target, Math.min(t, 1.0));
            applyColorToRects(c);
            if (stepCount[0] >= steps) {
                currentColor = target;
                if (fadeFuture != null) {
                    fadeFuture.cancel(false);
                    fadeFuture = null;
                }
            }
        }), 1, 1, TimeUnit.SECONDS);
    }

    /**
     * Linearly interpolates each RGBA channel between {@code a} and {@code b} at
     * position {@code t∈[0,1]}.
     */
    public static Color interpolate(Color a, Color b, double t) {
        double r = a.getRed() + (b.getRed() - a.getRed()) * t;
        double g = a.getGreen() + (b.getGreen() - a.getGreen()) * t;
        double bl = a.getBlue() + (b.getBlue() - a.getBlue()) * t;
        double al = a.getOpacity() + (b.getOpacity() - a.getOpacity()) * t;
        return Color.color(clampD(r, 0, 1), clampD(g, 0, 1), clampD(bl, 0, 1), clampD(al, 0, 1));
    }

    private static boolean colorsEqual(Color a, Color b) {
        return Math.abs(a.getRed() - b.getRed()) < 1e-6
                && Math.abs(a.getGreen() - b.getGreen()) < 1e-6
                && Math.abs(a.getBlue() - b.getBlue()) < 1e-6
                && Math.abs(a.getOpacity() - b.getOpacity()) < 1e-6;
    }

    private void applyColorToRects(Color c) {
        for (Rectangle rect : overlayRects)
            rect.setFill(c);
    }

    /** Creates one transparent overlay stage per screen (FX thread). */
    private void ensureOverlays() {
        List<Screen> screens = Screen.getScreens();
        // Remove stages for screens that have disappeared
        while (overlayStages.size() > screens.size()) {
            Stage s = overlayStages.removeLast();
            s.hide();
            overlayRects.removeLast();
        }
        // Add stages for any new screens
        for (int i = overlayStages.size(); i < screens.size(); i++) {
            Rectangle2D bounds = screens.get(i).getBounds();

            Rectangle rect = new Rectangle(bounds.getWidth(), bounds.getHeight());
            rect.setFill(Color.TRANSPARENT);
            rect.setMouseTransparent(true);

            StackPane root = new StackPane(rect);
            root.setMouseTransparent(true);
            root.setPickOnBounds(false);

            Scene scene = new Scene(root, bounds.getWidth(), bounds.getHeight());
            scene.setFill(Color.TRANSPARENT);

            Stage stage = new Stage(StageStyle.TRANSPARENT);
            stage.setScene(scene);
            stage.setAlwaysOnTop(true);
            stage.setX(bounds.getMinX());
            stage.setY(bounds.getMinY());
            stage.setWidth(bounds.getWidth());
            stage.setHeight(bounds.getHeight());
            stage.focusedProperty().addListener((_, _, focused) -> {
                if (focused)
                    stage.toBack();
            });

            overlayStages.add(stage);
            overlayRects.add(rect);
        }
    }

    private void showOverlays() {
        for (Stage s : overlayStages) {
            if (!s.isShowing())
                s.show();
        }
    }

    private void hideOverlay() {
        for (Stage s : overlayStages) {
            if (s.isShowing())
                s.hide();
        }
    }

    private void shutdown() {
        pauseSources.clear();
        if (fadeFuture != null) {
            fadeFuture.cancel(false);
            fadeFuture = null;
        }
        if (pauseResumeFuture != null) {
            pauseResumeFuture.cancel(false);
            pauseResumeFuture = null;
        }
        if (pollFuture != null) {
            pollFuture.cancel(false);
            pollFuture = null;
        }
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdown();
            scheduler = null;
        }
    }

    /**
     * Returns {@code true} if {@code t} is in [{@code from}, {@code to}), handling
     * midnight wrap.
     */
    private static boolean isBetween(LocalTime t, LocalTime from, LocalTime to) {
        if (!from.isAfter(to)) { // Normal range (e.g. 06:00–20:00)
            return !t.isBefore(from) && t.isBefore(to);
        }
        // Wraps midnight (e.g. 22:00–06:00)
        return !t.isBefore(from) || t.isBefore(to);
    }

    private static int clampI(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clampD(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
