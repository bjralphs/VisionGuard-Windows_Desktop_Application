package com.example.eye_reminder_system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the package-private {@link TodaySummaryWidget#formatMs(long)}
 * utility.
 *
 * <p>
 * {@code formatMs} is a pure static function \u2014 no JavaFX or system calls
 * \u2014
 * so it can be exercised directly without a running FX toolkit.
 */
@Tag("wellness")
@Tag("unit")
class TodaySummaryWidgetFormatTest {

    @Test
    void formatMs_zero_returnsNow() {
        assertEquals("Now", TodaySummaryWidget.formatMs(0),
                "0 ms must display as \u2018Now\u2019");
    }

    @Test
    void formatMs_negative_returnsNow() {
        assertEquals("Now", TodaySummaryWidget.formatMs(-1),
                "Negative ms must display as \u2018Now\u2019 (already overdue)");
    }

    @Test
    void formatMs_belowOneMinute_returnsLessThan1m() {
        assertEquals("<1m", TodaySummaryWidget.formatMs(30_000),
                "30 s must display as \u2018<1m\u2019");
    }

    @Test
    void formatMs_59seconds_returnsLessThan1m() {
        assertEquals("<1m", TodaySummaryWidget.formatMs(59_999),
                "59 999 ms (just under 1 min) must display as \u2018<1m\u2019");
    }

    @Test
    void formatMs_exactlyOneMinute_returns1m() {
        assertEquals("1m", TodaySummaryWidget.formatMs(60_000),
                "60 000 ms must display as \u20181m\u2019");
    }

    @Test
    void formatMs_defaultInterval_returns20m() {
        assertEquals("20m", TodaySummaryWidget.formatMs(20L * 60 * 1000),
                "Default 20-minute interval must display as \u201820m\u2019");
    }

    @Test
    void formatMs_largeValue_displaysMinutesOnly() {
        // 2 hours = 120 minutes
        assertEquals("120m", TodaySummaryWidget.formatMs(120L * 60 * 1000),
                "2 hours must display as \u2018120m\u2019 (no hours subdivision)");
    }

    @Test
    void formatMs_oneMillisecond_returnsLessThan1m() {
        assertEquals("<1m", TodaySummaryWidget.formatMs(1),
                "1 ms must display as \u2018<1m\u2019");
    }
}
