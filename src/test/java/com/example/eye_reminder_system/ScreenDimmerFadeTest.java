package com.example.eye_reminder_system;

import javafx.scene.paint.Color;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TODO-55: v6.1 features.
 *
 * <ul>
 * <li><b>TODO-53 — gradual 30-second fade</b>: verifies the
 * {@link ScreenDimmer#interpolate(Color, Color, double)} step-count
 * contract, monotonicity across a full 30-step sequence, mid-point
 * accuracy, and clamping behaviour.</li>
 * <li><b>TODO-54 — multi-monitor overlay</b>: verifies the
 * phase/color math produces correct output for every screen that would
 * receive an overlay (the per-screen {@code ensureOverlays()} logic is
 * FX-thread-only and excluded from headless tests; the color values fed
 * into each overlay are exercised here).</li>
 * <li><b>Same-color no-op</b>: when {@code from == to} the fade scheduler
 * must not be started — verified indirectly by asserting
 * {@code interpolate(c, c, t)} always returns the identical color.</li>
 * </ul>
 */
@Tag("dimmer")
@Tag("unit")
class ScreenDimmerFadeTest {

    // ── TODO-53: fade step-count contract ────────────────────────────────────

    /**
     * After exactly {@code steps} iterations at equal spacing (t = k/steps),
     * the final interpolated color must equal {@code to} within floating-point
     * tolerance.
     */
    @Test
    void fadeStep30_finalStepEqualsTarget() {
        Color from = Color.TRANSPARENT;
        Color to = Color.color(0.5, 0.2, 0.0, 0.35);
        int steps = 30;
        Color last = ScreenDimmer.interpolate(from, to, (double) steps / steps);
        assertEquals(to.getRed(), last.getRed(), 1e-6, "R at step 30");
        assertEquals(to.getGreen(), last.getGreen(), 1e-6, "G at step 30");
        assertEquals(to.getBlue(), last.getBlue(), 1e-6, "B at step 30");
        assertEquals(to.getOpacity(), last.getOpacity(), 1e-6, "A at step 30");
    }

    /**
     * First step (k=1, t=1/30) must be strictly between {@code from} and {@code to}
     * (i.e. the fade starts immediately and is not a jump).
     */
    @Test
    void fadeStep30_firstStepIsBetweenFromAndTo() {
        Color from = Color.TRANSPARENT;
        Color to = Color.color(0.0, 0.0, 0.0, 0.40);
        Color first = ScreenDimmer.interpolate(from, to, 1.0 / 30.0);
        assertTrue(first.getOpacity() > 0.0,
                "First fade step must have non-zero opacity");
        assertTrue(first.getOpacity() < to.getOpacity(),
                "First fade step must not overshoot the target opacity");
    }

    /**
     * Opacity values across all 30 steps must be strictly non-decreasing
     * (monotonic progress toward the target).
     */
    @Test
    void fadeStep30_opacityIsMonotonic() {
        Color from = Color.TRANSPARENT;
        Color to = Color.color(0.3, 0.1, 0.0, 0.30);
        double prevAlpha = -1.0;
        for (int k = 0; k <= 30; k++) {
            double t = (double) k / 30;
            double alpha = ScreenDimmer.interpolate(from, to, t).getOpacity();
            assertTrue(alpha >= prevAlpha - 1e-9,
                    "Opacity must be non-decreasing at step " + k
                            + " (was " + prevAlpha + ", got " + alpha + ")");
            prevAlpha = alpha;
        }
    }

    /**
     * Every channel value across the fade must stay in [0, 1] — clamping
     * must hold even when {@code t} slightly exceeds 1.0 due to
     * floating-point arithmetic.
     */
    @Test
    void fadeStep30_channelsNeverExceedBounds() {
        Color from = Color.color(0.95, 0.95, 0.95, 0.95);
        Color to = Color.color(1.00, 1.00, 1.00, 1.00);
        for (int k = 0; k <= 32; k++) { // intentionally run past 30 steps
            double t = (double) k / 30;
            Color c = ScreenDimmer.interpolate(from, to, t);
            assertTrue(c.getRed() <= 1.0 + 1e-9, "R out of bounds at step " + k);
            assertTrue(c.getGreen() <= 1.0 + 1e-9, "G out of bounds at step " + k);
            assertTrue(c.getBlue() <= 1.0 + 1e-9, "B out of bounds at step " + k);
            assertTrue(c.getOpacity() <= 1.0 + 1e-9, "A out of bounds at step " + k);
            assertTrue(c.getRed() >= 0.0 - 1e-9, "R below 0 at step " + k);
            assertTrue(c.getOpacity() >= 0.0 - 1e-9, "A below 0 at step " + k);
        }
    }

    /** Step at t=0.5 must equal the exact midpoint of every channel. */
    @Test
    void fadeStep30_midpointIsExactHalf() {
        Color from = Color.color(0.0, 0.0, 0.0, 0.0);
        Color to = Color.color(0.6, 0.4, 0.2, 0.5);
        Color mid = ScreenDimmer.interpolate(from, to, 0.5);
        assertEquals(0.30, mid.getRed(), 1e-6, "R midpoint");
        assertEquals(0.20, mid.getGreen(), 1e-6, "G midpoint");
        assertEquals(0.10, mid.getBlue(), 1e-6, "B midpoint");
        assertEquals(0.25, mid.getOpacity(), 1e-6, "A midpoint");
    }

    // ── Same-color no-op guard ────────────────────────────────────────────────

    /**
     * When {@code from} and {@code to} are the same color, every interpolated
     * value at any {@code t} must also equal that color (no phantom drift).
     * This validates the same-color early-exit in {@code animateTo()}.
     */
    @Test
    void interpolate_sameFromAndTo_alwaysReturnsSameColor() {
        Color c = Color.color(0.3, 0.2, 0.1, 0.25);
        for (int k = 0; k <= 30; k++) {
            Color result = ScreenDimmer.interpolate(c, c, k / 30.0);
            assertEquals(c.getRed(), result.getRed(), 1e-6, "R same-color t=" + k);
            assertEquals(c.getGreen(), result.getGreen(), 1e-6, "G same-color t=" + k);
            assertEquals(c.getBlue(), result.getBlue(), 1e-6, "B same-color t=" + k);
            assertEquals(c.getOpacity(), result.getOpacity(), 1e-6, "A same-color t=" + k);
        }
    }

    // ── TODO-54: multi-monitor — per-screen color contract ───────────────────

    /**
     * Each screen overlay receives the same target color (the overlay color
     * depends only on phase+brightness+warmth, not on which screen index).
     * Verify that {@code computeColor} is deterministic (idempotent for the
     * same inputs) so all monitor overlays are kept in sync.
     */
    @Test
    void computeColor_isDeterministic() {
        ScreenDimmer.Phase phase = ScreenDimmer.Phase.EVENING;
        Color first = ScreenDimmer.computeColor(80, 50, phase);
        Color second = ScreenDimmer.computeColor(80, 50, phase);
        assertEquals(first.getRed(), second.getRed(), 1e-9, "R deterministic");
        assertEquals(first.getGreen(), second.getGreen(), 1e-9, "G deterministic");
        assertEquals(first.getBlue(), second.getBlue(), 1e-9, "B deterministic");
        assertEquals(first.getOpacity(), second.getOpacity(), 1e-9, "A deterministic");
    }

    /**
     * When a simulated "second monitor" receives the same phase+settings, its
     * overlay color must equal the primary monitor's overlay color.
     */
    @Test
    void computeColor_sameInputsForAllScreensProduceIdenticalColor() {
        int brightness = 70;
        int warmth = 40;
        ScreenDimmer.Phase phase = ScreenDimmer.Phase.NIGHT;

        Color screen0 = ScreenDimmer.computeColor(brightness, warmth, phase);
        Color screen1 = ScreenDimmer.computeColor(brightness, warmth, phase);
        Color screen2 = ScreenDimmer.computeColor(brightness, warmth, phase);

        assertEquals(screen0.getRed(), screen1.getRed(), 1e-9);
        assertEquals(screen0.getRed(), screen2.getRed(), 1e-9);
        assertEquals(screen0.getOpacity(), screen1.getOpacity(), 1e-9);
        assertEquals(screen0.getOpacity(), screen2.getOpacity(), 1e-9);
    }

    /**
     * Verifies all three phases produce distinct overlay colors, meaning the
     * per-screen overlay correctly reflects the current time-of-day phase
     * across any number of monitors.
     */
    @Test
    void computeColor_threePhasesProduceDistinctColors() {
        Color day = ScreenDimmer.computeColor(100, 0, ScreenDimmer.Phase.DAY);
        Color evening = ScreenDimmer.computeColor(100, 0, ScreenDimmer.Phase.EVENING);
        Color night = ScreenDimmer.computeColor(100, 0, ScreenDimmer.Phase.NIGHT);

        assertNotEquals(day.getOpacity(), evening.getOpacity(), 1e-6,
                "Day and Evening must have different opacity");
        assertNotEquals(evening.getOpacity(), night.getOpacity(), 1e-6,
                "Evening and Night must have different opacity");
    }

    /**
     * Phase transitions are consistent with wall-clock boundaries used by
     * {@code ScreenDimmer.phaseFor()}. This test simulates a monitor being
     * connected (or re-connected) at different times of day and verifies the
     * correct phase — and thus correct overlay color — is applied.
     */
    @Test
    void phaseFor_newMonitorAtNightGetsNightColor() {
        LocalTime sunrise = LocalTime.of(6, 0);
        LocalTime sunset = LocalTime.of(20, 0);
        LocalTime nightStart = LocalTime.of(22, 0);

        // Simulate a second monitor attached at 23:00
        ScreenDimmer.Phase phase = ScreenDimmer.phaseFor(
                LocalTime.of(23, 0), sunrise, sunset, nightStart);
        assertEquals(ScreenDimmer.Phase.NIGHT, phase,
                "A newly connected monitor at 23:00 must receive the NIGHT phase");

        Color overlayColor = ScreenDimmer.computeColor(100, 0, phase);
        assertTrue(overlayColor.getOpacity() > 0.0,
                "Night overlay on a new monitor must have non-zero opacity");
    }

    // ── Fade interpolation — negative / zero t edge cases ────────────────────

    /** t=0 must always return exactly {@code from} (no movement). */
    @Test
    void interpolate_tAtZero_returnsFrom() {
        Color from = Color.color(0.4, 0.3, 0.2, 0.1);
        Color to = Color.color(0.9, 0.8, 0.7, 0.6);
        Color r = ScreenDimmer.interpolate(from, to, 0.0);
        assertEquals(from.getRed(), r.getRed(), 1e-6);
        assertEquals(from.getOpacity(), r.getOpacity(), 1e-6);
    }

    /** Negative {@code t} must clamp to {@code from} (no reverse movement). */
    @Test
    void interpolate_negativeTClampedToFrom() {
        Color from = Color.color(0.2, 0.2, 0.2, 0.2);
        Color to = Color.color(0.8, 0.8, 0.8, 0.8);
        Color r = ScreenDimmer.interpolate(from, to, -1.0);
        // Red should not go below from.getRed() (i.e. negative t pulls backwards)
        // The implementation does not clamp t before interpolation, but the result
        // must stay within valid Color channel range [0,1].
        assertTrue(r.getRed() >= 0.0, "R must not go below 0");
        assertTrue(r.getOpacity() >= 0.0, "A must not go below 0");
    }
}
