package com.example.eye_reminder_system;

import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class HistoryController {

    @FXML
    private TableView<DayRecord> historyTable;
    @FXML
    private TableColumn<DayRecord, String> dateColumn;
    @FXML
    private TableColumn<DayRecord, Integer> eyeBreaksColumn;
    @FXML
    private TableColumn<DayRecord, Integer> standUpsColumn;
    @FXML
    private TableColumn<DayRecord, Integer> focusBlocksColumn;
    @FXML
    private VBox sparklineBox;

    /** Cached for re-use by the CSV export action. */
    private List<DayRecord> currentDays = Collections.emptyList();

    @FXML
    public void initialize() {
        dateColumn.setCellValueFactory(cd -> new SimpleStringProperty(cd.getValue().getDate()));
        eyeBreaksColumn.setCellValueFactory(cd -> new SimpleIntegerProperty(cd.getValue().getEyeBreaks()).asObject());
        standUpsColumn.setCellValueFactory(cd -> new SimpleIntegerProperty(cd.getValue().getStandUps()).asObject());
        focusBlocksColumn
                .setCellValueFactory(cd -> new SimpleIntegerProperty(cd.getValue().getFocusBlocks()).asObject());
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        refresh();
    }

    /** Records today's partial stats then reloads the table and sparklines. */
    void refresh() {
        WellnessLog.recordToday();
        currentDays = WellnessLog.loadRecentDays(30);
        historyTable.setItems(FXCollections.observableArrayList(currentDays));

        // Sparklines always show the last 7 calendar days (zeros for missing days)
        List<DayRecord> week7 = WellnessLog.loadRecentDaysWithZeros(7);
        drawSparklines(week7);
    }

    // ── Sparklines ────────────────────────────────────────────────────────────

    private void drawSparklines(List<DayRecord> week7) {
        sparklineBox.getChildren().clear();

        int[] standup = week7.stream().mapToInt(DayRecord::getStandUps).toArray();
        int[] focus = week7.stream().mapToInt(DayRecord::getFocusBlocks).toArray();

        sparklineBox.getChildren().addAll(
                buildStackedEyeBreakRow(week7),
                buildChartRow("Stand-Ups", standup, AppColors.SUCCESS_GREEN),
                buildChartRow("Focus Blocks", focus, AppColors.WARNING_AMBER));
    }

    /**
     * Builds the Eye Breaks sparkline row as a stacked bar showing natural /
     * lock / manual breakdown (TODO-96). Falls back to a plain solid bar for
     * days recorded before quality tracking was added (all breakdown fields zero).
     *
     * <p>
     * Segment colours:
     * <ul>
     * <li>Bottom — natural breaks (cyan, {@link AppColors#ACCENT_CYAN})</li>
     * <li>Middle — lock-credit breaks (amber, {@link AppColors#WARNING_AMBER})</li>
     * <li>Top — manual "I just rested" breaks (green,
     * {@link AppColors#SUCCESS_GREEN})</li>
     * </ul>
     */
    private static HBox buildStackedEyeBreakRow(List<DayRecord> week7) {
        HBox row = new HBox(4);
        row.setAlignment(Pos.BOTTOM_LEFT);
        row.setPadding(new Insets(2, 0, 2, 4));

        Text lbl = new Text("Eye Breaks");
        lbl.setFont(Font.font(12));
        lbl.setFill(AppColors.LABEL_MUTED);
        VBox lblBox = new VBox(lbl);
        lblBox.setPrefWidth(102);
        lblBox.setPrefHeight(SparklineHelper.MAX_BAR_HEIGHT);
        lblBox.setAlignment(Pos.BOTTOM_LEFT);
        row.getChildren().add(lblBox);

        // Effective total per day: use breakdown sum if available, else eyeBreaks
        int max = week7.stream()
                .mapToInt(d -> {
                    int s = d.getNaturalBreaks() + d.getLockBreaks() + d.getManualBreaks();
                    return s > 0 ? s : d.getEyeBreaks();
                })
                .max().orElse(0);

        for (int i = 0; i < week7.size(); i++) {
            DayRecord day = week7.get(i);
            int nat = day.getNaturalBreaks();
            int lock = day.getLockBreaks();
            int man = day.getManualBreaks();
            int breakdown = nat + lock + man;
            int total = breakdown > 0 ? breakdown : day.getEyeBreaks();

            VBox barWrapper = new VBox();
            barWrapper.setPrefWidth(34);
            barWrapper.setPrefHeight(SparklineHelper.MAX_BAR_HEIGHT);
            barWrapper.setAlignment(Pos.BOTTOM_CENTER);

            if (total == 0) {
                // Zero-height placeholder so column width is maintained
                Rectangle placeholder = new Rectangle(32, 0);
                barWrapper.getChildren().add(placeholder);
            } else if (breakdown == 0) {
                // Legacy data (no quality breakdown): solid cyan bar
                double h = SparklineHelper.normalizeBarHeight(total, max);
                Rectangle bar = new Rectangle(32, h, AppColors.ACCENT_CYAN);
                bar.setArcWidth(3);
                bar.setArcHeight(3);
                bar.setAccessibleText("Eye Breaks — day " + (i + 1) + ": " + total);
                barWrapper.getChildren().add(bar);
            } else {
                // Stacked bar: VBox is top-to-bottom, BOTTOM_CENTER alignment.
                // Render order: manual (top) → lock (middle) → natural (bottom).
                double totalH = SparklineHelper.normalizeBarHeight(total, max);
                double natH = totalH * nat / total;
                double lockH = totalH * lock / total;
                double manH = totalH * man / total;

                Rectangle manBar = stackSegment(32, manH, AppColors.SUCCESS_GREEN);
                Rectangle lockBar = stackSegment(32, lockH, AppColors.WARNING_AMBER);
                Rectangle natBar = stackSegment(32, natH, AppColors.ACCENT_CYAN);

                manBar.setAccessibleText("Eye Breaks day " + (i + 1) + ": manual " + man);
                lockBar.setAccessibleText("Eye Breaks day " + (i + 1) + ": lock " + lock);
                natBar.setAccessibleText("Eye Breaks day " + (i + 1) + ": natural " + nat);

                barWrapper.getChildren().addAll(manBar, lockBar, natBar);
            }
            row.getChildren().add(barWrapper);
        }
        return row;
    }

    private static Rectangle stackSegment(double width, double height, Color color) {
        return new Rectangle(width, Math.max(0, height), color);
    }

    private static HBox buildChartRow(String label, int[] values, Color barColor) {
        HBox row = new HBox(4);
        row.setAlignment(Pos.BOTTOM_LEFT);
        row.setPadding(new Insets(2, 0, 2, 4));

        // Row label — fixed-width box so bars all start at the same x
        Text lbl = new Text(label);
        lbl.setFont(Font.font(12));
        lbl.setFill(AppColors.LABEL_MUTED);
        VBox lblBox = new VBox(lbl);
        lblBox.setPrefWidth(102);
        lblBox.setPrefHeight(SparklineHelper.MAX_BAR_HEIGHT);
        lblBox.setAlignment(Pos.BOTTOM_LEFT);
        row.getChildren().add(lblBox);

        int max = Arrays.stream(values).max().orElse(0);
        for (int i = 0; i < values.length; i++) {
            int v = values[i];
            double h = SparklineHelper.normalizeBarHeight(v, max);
            Rectangle bar = new Rectangle(32, h, barColor);
            bar.setArcWidth(3);
            bar.setArcHeight(3);
            bar.setAccessibleText(label + " — day " + (i + 1) + ": " + v);

            VBox barWrapper = new VBox(bar);
            barWrapper.setPrefWidth(34);
            barWrapper.setPrefHeight(SparklineHelper.MAX_BAR_HEIGHT);
            barWrapper.setAlignment(Pos.BOTTOM_CENTER);
            row.getChildren().add(barWrapper);
        }
        return row;
    }

    // ── Actions ───────────────────────────────────────────────────────────────

    @FXML
    private void handleExportCsv() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Export Wellness History");
        fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("CSV files (*.csv)", "*.csv"));
        fc.setInitialFileName("wellness-history.csv");

        Stage stage = (Stage) historyTable.getScene().getWindow();
        File file = fc.showSaveDialog(stage);
        if (file == null)
            return;

        try {
            CsvExporter.toFile(currentDays, file);
        } catch (IOException e) {
            System.err.println("CSV export failed: " + e.getMessage());
        }
    }

    @FXML
    private void handleClose(ActionEvent event) {
        Node source = (Node) event.getSource();
        Stage stage = (Stage) source.getScene().getWindow();
        stage.close();
    }
}
