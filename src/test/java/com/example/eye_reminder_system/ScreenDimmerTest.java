package com.example.eye_reminder_system;

import javafx.scene.paint.Color;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

@Tag("dimmer")
@Tag("unit")
class ScreenDimmerTest {

    private static final LocalTime SUNRISE = LocalTime.of(6, 0);
    private static final LocalTime SUNSET = LocalTime.of(20, 0);
    private static final LocalTime NIGHT_START = LocalTime.of(22, 0);

    // ── phaseFor() ────────────────────────────────────────────────────────────

    @Test
    void phaseFor_midday_isDay() {
        assertEquals(ScreenDimmer.Phase.DAY,
                ScreenDimmer.phaseFor(LocalTime.of(12, 0), SUNRISE, SUNSET, NIGHT_START));
    }

    @Test
    void phaseFor_atSunrise_isDay() {
        assertEquals(ScreenDimmer.Phase.DAY,
                ScreenDimmer.phaseFor(SUNRISE, SUNRISE, SUNSET, NIGHT_START));
    }

    @Test
    void phaseFor_beforeSunrise_isNight() {
        assertEquals(ScreenDimmer.Phase.NIGHT,
                ScreenDimmer.phaseFor(LocalTime.of(4, 0), SUNRISE, SUNSET, NIGHT_START));
    }

    @Test
    void phaseFor_evening_isEvening() {
        assertEquals(ScreenDimmer.Phase.EVENING,
                ScreenDimmer.phaseFor(LocalTime.of(21, 0), SUNRISE, SUNSET, NIGHT_START));
    }

    @Test
    void phaseFor_atSunset_isEvening() {
        assertEquals(ScreenDimmer.Phase.EVENING,
                ScreenDimmer.phaseFor(SUNSET, SUNRISE, SUNSET, NIGHT_START));
    }

    @Test
    void phaseFor_midnight_isNight() {
        assertEquals(ScreenDimmer.Phase.NIGHT,
                ScreenDimmer.phaseFor(LocalTime.MIDNIGHT, SUNRISE, SUNSET, NIGHT_START));
    }

    // ── computeColor() ────────────────────────────────────────────────────────

    @Test
    void computeColor_dayFullBrightness_isTransparent() {
        Color c = ScreenDimmer.computeColor(100, 0, ScreenDimmer.Phase.DAY);
        assertEquals(0.0, c.getOpacity(), 1e-6, "Day + 100% brightness = fully transparent overlay");
    }

    @Test
    void computeColor_nightAddsOpacity() {
        Color c = ScreenDimmer.computeColor(100, 0, ScreenDimmer.Phase.NIGHT);
        assertTrue(c.getOpacity() > 0.0, "Night phase must add some dimming even at 100% brightness");
    }

    @Test
    void computeColor_warmthAddsRedChannel() {
        Color noWarmth = ScreenDimmer.computeColor(100, 0, ScreenDimmer.Phase.DAY);
        Color withWarmth = ScreenDimmer.computeColor(100, 100, ScreenDimmer.Phase.DAY);
        assertTrue(withWarmth.getRed() > noWarmth.getRed(),
                "Higher warmth must increase the red (amber) channel");
    }

    @Test
    void computeColor_lowBrightnessIncreasesOpacity() {
        Color full = ScreenDimmer.computeColor(100, 0, ScreenDimmer.Phase.DAY);
        Color dim = ScreenDimmer.computeColor(0, 0, ScreenDimmer.Phase.DAY);
        assertTrue(dim.getOpacity() > full.getOpacity(),
                "Lower brightness must raise overlay opacity");
    }

    @Test
    void computeColor_opacityNeverExceedsHalf() {
        Color worst = ScreenDimmer.computeColor(0, 100, ScreenDimmer.Phase.NIGHT);
        assertTrue(worst.getOpacity() <= 0.50 + 1e-6,
                "Maximum overlay opacity must not exceed 50%");
    }

    @Test
    void computeColor_eveningHasIntermediateOpacity() {
        Color day = ScreenDimmer.computeColor(100, 0, ScreenDimmer.Phase.DAY);
        Color evening = ScreenDimmer.computeColor(100, 0, ScreenDimmer.Phase.EVENING);
        Color night = ScreenDimmer.computeColor(100, 0, ScreenDimmer.Phase.NIGHT);
        assertTrue(evening.getOpacity() > day.getOpacity(),
                "Evening must be darker than day");
        assertTrue(night.getOpacity() > evening.getOpacity(),
                "Night must be darker than evening");
    }

    // ── parseTime() ───────────────────────────────────────────────────────────

    @Test
    void parseTime_validInput() {
        assertEquals(LocalTime.of(6, 30),
                ScreenDimmer.parseTime("06:30", LocalTime.MIDNIGHT));
    }

    @Test
    void parseTime_invalidInput_returnsFallback() {
        LocalTime fallback = LocalTime.of(6, 0);
        assertEquals(fallback, ScreenDimmer.parseTime("not-a-time", fallback));
    }

    @Test
    void parseTime_nullInput_returnsFallback() {
        LocalTime fallback = LocalTime.MIDNIGHT;
        assertEquals(fallback, ScreenDimmer.parseTime(null, fallback));
    }

    // ── interpolate() ─────────────────────────────────────────────────────────

    @Test
    void interpolate_atZero_returnsFrom() {
        Color from = Color.color(0.2, 0.3, 0.1, 0.1);
        Color to = Color.color(0.8, 0.6, 0.4, 0.4);
        Color r = ScreenDimmer.interpolate(from, to, 0.0);
        assertEquals(from.getRed(), r.getRed(), 1e-6);
        assertEquals(from.getGreen(), r.getGreen(), 1e-6);
        assertEquals(from.getBlue(), r.getBlue(), 1e-6);
        assertEquals(from.getOpacity(), r.getOpacity(), 1e-6);
    }

    @Test
    void interpolate_atOne_returnsTo() {
        Color from = Color.color(0.1, 0.1, 0.1, 0.1);
        Color to = Color.color(0.7, 0.5, 0.3, 0.3);
        Color r = ScreenDimmer.interpolate(from, to, 1.0);
        assertEquals(to.getRed(), r.getRed(), 1e-6);
        assertEquals(to.getGreen(), r.getGreen(), 1e-6);
        assertEquals(to.getBlue(), r.getBlue(), 1e-6);
        assertEquals(to.getOpacity(), r.getOpacity(), 1e-6);
    }

    @Test
    void interpolate_atHalf_isMidpoint() {
        Color from = Color.color(0.0, 0.0, 0.0, 0.0);
        Color to = Color.color(1.0, 0.5, 0.2, 0.4);
        Color r = ScreenDimmer.interpolate(from, to, 0.5);
        assertEquals(0.5, r.getRed(), 1e-6);
        assertEquals(0.25, r.getGreen(), 1e-6);
        assertEquals(0.1, r.getBlue(), 1e-6);
        assertEquals(0.2, r.getOpacity(), 1e-6);
    }

    @Test
    void interpolate_resultChannelsClamped() {
        // t > 1.0 should not blow past channel bounds
        Color from = Color.color(0.9, 0.9, 0.9, 0.9);
        Color to = Color.color(1.0, 1.0, 1.0, 1.0);
        Color r = ScreenDimmer.interpolate(from, to, 2.0);
        assertTrue(r.getRed() <= 1.0 + 1e-6);
        assertTrue(r.getGreen() <= 1.0 + 1e-6);
        assertTrue(r.getBlue() <= 1.0 + 1e-6);
        assertTrue(r.getOpacity() <= 1.0 + 1e-6);
    }

    @Test
    void interpolate_transparentToOpaque_progressesMonotonically() {
        Color from = Color.TRANSPARENT;
        Color to = Color.color(0.5, 0.2, 0.0, 0.4);
        double prevAlpha = -1.0;
        for (int step = 0; step <= 30; step++) {
            double t = step / 30.0;
            Color c = ScreenDimmer.interpolate(from, to, t);
            assertTrue(c.getOpacity() >= prevAlpha - 1e-9,
                    "Opacity must be non-decreasing across interpolation steps");
            prevAlpha = c.getOpacity();
        }
    }

    // ── isValidTimeOrder (L-01) ─────────────────────────────────────────────────

    private static final java.time.LocalTime T06 = java.time.LocalTime.of(6, 0);
    private static final java.time.LocalTime T20 = java.time.LocalTime.of(20, 0);
    private static final java.time.LocalTime T22 = java.time.LocalTime.of(22, 0);

    @Test
    void isValidTimeOrder_validDefaults_returnsTrue() {
        assertTrue(ScreenDimmer.isValidTimeOrder(T06, T20, T22),
                "Default times 06:00 < 20:00 < 22:00 must be valid");
    }

    @Test
    void isValidTimeOrder_sunriseAfterSunset_returnsFalse() {
        assertFalse(ScreenDimmer.isValidTimeOrder(T20, T06, T22),
                "sunrise > sunset must be invalid");
    }

    @Test
    void isValidTimeOrder_sunsetAfterNightStart_returnsFalse() {
        assertFalse(ScreenDimmer.isValidTimeOrder(T06, T22, T20),
                "sunset > nightStart must be invalid");
    }

    @Test
    void isValidTimeOrder_sunriseEqualsSunset_returnsFalse() {
        assertFalse(ScreenDimmer.isValidTimeOrder(T06, T06, T22),
                "sunrise == sunset must be invalid");
    }

    @Test
    void isValidTimeOrder_nullSunrise_returnsFalse() {
        assertFalse(ScreenDimmer.isValidTimeOrder(null, T20, T22));
    }

    @Test
    void isValidTimeOrder_nullSunset_returnsFalse() {
        assertFalse(ScreenDimmer.isValidTimeOrder(T06, null, T22));
    }

    @Test
    void isValidTimeOrder_nullNightStart_returnsFalse() {
        assertFalse(ScreenDimmer.isValidTimeOrder(T06, T20, null));
    }

    // ── setTimes (L-01) ─────────────────────────────────────────────────────

    @Test
    void setTimes_validOrder_appliesValues() {
        ScreenDimmer d = new ScreenDimmer();
        d.setTimes(T06, T20, T22);
        assertEquals(T06, d.getSunrise());
        assertEquals(T20, d.getSunset());
        assertEquals(T22, d.getNightStart());
    }

    @Test
    void setTimes_invalidOrder_fallsBackToDefaults() {
        ScreenDimmer d = new ScreenDimmer();
        // First set valid times so we know a change must occur
        d.setTimes(T06, T20, T22);
        // Now set invalid (sunrise after sunset)
        d.setTimes(T20, T06, T22);
        // Must revert to defaults, not keep the bad values
        assertEquals(java.time.LocalTime.of(6, 0), d.getSunrise(),
                "Invalid order must reset sunrise to default");
        assertEquals(java.time.LocalTime.of(20, 0), d.getSunset(),
                "Invalid order must reset sunset to default");
        assertEquals(java.time.LocalTime.of(22, 0), d.getNightStart(),
                "Invalid order must reset nightStart to default");
    }

    @Test
    void setTimes_nullValue_fallsBackToDefaults() {
        ScreenDimmer d = new ScreenDimmer();
        d.setTimes(null, T20, T22); // null sunrise
        assertEquals(java.time.LocalTime.of(6, 0), d.getSunrise(),
                "Null argument must reset to default");
    }
}
