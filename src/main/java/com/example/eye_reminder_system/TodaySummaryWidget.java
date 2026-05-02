package com.example.eye_reminder_system;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/**
 * Compact "Today's Summary" sidebar widget.
 *
 * <p>
 * Displays a 24-hour mini activity graph and four key daily metrics.
 * Instantiated via FXML; call {@link #refresh(TodaySummaryData)} to push
 * updated data. Must be called on the JavaFX Application Thread.
 *
 * <p>
 * CSS style classes used:
 * <ul>
 * <li>{@code .summary-widget} — the outer VBox (applied by FXML)</li>
 * <li>{@code .summary-title}</li>
 * <li>{@code .summary-metric-icon}</li>
 * <li>{@code .summary-metric-label}</li>
 * <li>{@code .summary-metric-value}</li>
 * <li>{@code .summary-view-details}</li>
 * </ul>
 */
public class TodaySummaryWidget extends VBox {

    // ── Graph constants ──────────────────────────────────────────────────────
    private static final double GRAPH_H = 44.0;
    private static final Color ACCENT = Color.web("#00D4FF");
    private static final Color BASELINE = Color.web("#FFFFFF", 0.07);
    private static final Color DOT_COLOUR = Color.web("#00D4FF");

    // ── Value labels ─────────────────────────────────────────────────────────
    private final Label breaksValue = new Label("\u2014");
    private final Label standupsValue = new Label("\u2014");
    private final Label focusValue = new Label("\u2014");
    private final Label nextBreakValue = new Label("\u2014");

    // ── Graph ────────────────────────────────────────────────────────────────
    private final Canvas graphCanvas = new Canvas();
    private final Pane graphPane = new Pane(graphCanvas);

    private int[] lastHourly = new int[24];

    /**
     * Called when the user clicks "View details". Wired by the controller after
     * FXML injection.
     */
    private Runnable onViewDetails;

    public void setOnViewDetails(Runnable handler) {
        this.onViewDetails = handler;
    }

    // ── Constructor (called by FXML) ─────────────────────────────────────────
    public TodaySummaryWidget() {
        buildUI();
        setMaxWidth(Double.MAX_VALUE);
        // 16px top margin so widget breathes below the spacer
        VBox.setMargin(this, new Insets(16, 0, 8, 0));
        // Resize canvas whenever widget width changes
        widthProperty().addListener((obs, old, w) -> {
            graphCanvas.setWidth(w.doubleValue() - 24); // account for widget padding (12+12)
            redrawGraph();
        });
    }

    // ── Public API ───────────────────────────────────────────────────────────

    /**
     * Pushes fresh data into the widget and redraws. Call on the FX thread.
     *
     * @param data non-null snapshot built by {@code StatusMenuController}
     */
    public void refresh(TodaySummaryData data) {
        lastHourly = data.hourlyActivity.clone();
        breaksValue.setText(data.breaksCompleted + " / " + data.breaksGoal);
        standupsValue.setText(data.standupsCompleted + " / " + data.standupsGoal);
        focusValue.setText(formatMinutes(data.focusMinutesToday));
        nextBreakValue.setText(formatMs(data.nextBreakMs));
        redrawGraph();
    }

    // ── Build UI ─────────────────────────────────────────────────────────────

    private void buildUI() {
        setSpacing(0);

        // Title
        Label title = new Label("Today's Summary");
        title.getStyleClass().add("summary-title");
        title.setMaxWidth(Double.MAX_VALUE);

        // Graph container — Pane stretches, canvas tracks via width listener
        graphCanvas.setHeight(GRAPH_H);
        graphPane.setPrefHeight(GRAPH_H);
        graphPane.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(graphPane, new Insets(8, 0, 0, 0));

        // Metric rows
        VBox metricsBox = new VBox(4);
        metricsBox.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(metricsBox, new Insets(10, 0, 0, 0));
        metricsBox.getChildren().addAll(
                metricRow("\u25CF", "Breaks", breaksValue), // ●
                metricRow("\u25B3", "Stand-ups", standupsValue), // △
                metricRow("\u25F7", "Focus", focusValue), // ◷
                metricRow("\u231A", "Next break", nextBreakValue) // ⌚
        );

        // "View details" row — opens the Wellness History window when clicked
        Label viewDetails = new Label("View details  \u203A");
        viewDetails.getStyleClass().add("summary-view-details");
        viewDetails.setMaxWidth(Double.MAX_VALUE);
        viewDetails.setCursor(javafx.scene.Cursor.HAND);
        viewDetails.setOnMouseClicked(e -> {
            if (onViewDetails != null)
                onViewDetails.run();
        });
        VBox.setMargin(viewDetails, new Insets(8, 0, 0, 0));

        getChildren().addAll(title, graphPane, metricsBox, viewDetails);
    }

    /** Builds a single metric HBox: [icon] [name ──grow──] [value] */
    private HBox metricRow(String icon, String name, Label valueLabel) {
        Label iconLbl = new Label(icon);
        iconLbl.getStyleClass().add("summary-metric-icon");
        iconLbl.setMinWidth(14);

        Label nameLbl = new Label(name);
        nameLbl.getStyleClass().add("summary-metric-label");
        nameLbl.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(nameLbl, Priority.ALWAYS);

        valueLabel.getStyleClass().add("summary-metric-value");

        HBox row = new HBox(5, iconLbl, nameLbl, valueLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMaxWidth(Double.MAX_VALUE);
        return row;
    }

    // ── Graph rendering ──────────────────────────────────────────────────────

    private void redrawGraph() {
        double w = graphCanvas.getWidth();
        double h = graphCanvas.getHeight();
        if (w <= 0 || h <= 0)
            return;

        GraphicsContext gc = graphCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        // Baseline
        gc.setStroke(BASELINE);
        gc.setLineWidth(1.0);
        gc.strokeLine(0, h - 1, w, h - 1);

        // Normalise: use max value (at least 1) so a flat-zero chart stays at baseline
        int max = 1;
        for (int v : lastHourly) {
            if (v > max)
                max = v;
        }

        double[] xs = new double[24];
        double[] ys = new double[24];
        double topPad = 4.0;
        double bottomPad = 6.0;
        double drawH = h - topPad - bottomPad;

        for (int i = 0; i < 24; i++) {
            xs[i] = i * (w / 23.0);
            double norm = lastHourly[i] / (double) max;
            ys[i] = (h - bottomPad) - norm * drawH;
        }

        // Polyline
        gc.setStroke(ACCENT);
        gc.setLineWidth(1.8);
        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineJoin(StrokeLineJoin.ROUND);
        gc.beginPath();
        gc.moveTo(xs[0], ys[0]);
        for (int i = 1; i < 24; i++) {
            gc.lineTo(xs[i], ys[i]);
        }
        gc.stroke();

        // Dot on the most-recent non-zero hour (or hour-23 as fallback)
        int lastNonZero = 23;
        int currentHour = java.time.LocalTime.now().getHour();
        for (int i = currentHour; i >= 0; i--) {
            if (lastHourly[i] > 0) {
                lastNonZero = i;
                break;
            }
        }
        double dotR = 3.0;
        gc.setFill(DOT_COLOUR);
        gc.fillOval(xs[lastNonZero] - dotR, ys[lastNonZero] - dotR, dotR * 2, dotR * 2);
    }

    // ── Formatting helpers ───────────────────────────────────────────────────

    private static String formatMinutes(int totalMinutes) {
        if (totalMinutes <= 0)
            return "0m";
        int h = totalMinutes / 60;
        int m = totalMinutes % 60;
        if (h == 0)
            return m + "m";
        if (m == 0)
            return h + "h";
        return h + "h " + m + "m";
    }

    static String formatMs(long ms) {
        if (ms <= 0)
            return "Now";
        long minutes = ms / 60_000L;
        if (minutes == 0)
            return "<1m";
        return minutes + "m";
    }
}
