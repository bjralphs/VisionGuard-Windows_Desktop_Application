package com.example.eye_reminder_system;

import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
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
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public class HistoryController {

    private static final Logger LOG = Logger.getLogger(HistoryController.class.getName());

    private static final String RANGE_7 = "7 Days";
    private static final String RANGE_30 = "30 Days";
    private static final String RANGE_CUSTOM = "Custom";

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
    @FXML
    private ChoiceBox<String> rangeBox;
    @FXML
    private HBox customRangeBox;
    @FXML
    private DatePicker fromPicker;
    @FXML
    private DatePicker toPicker;

    private List<DayRecord> currentDays = Collections.emptyList();

    @FXML
    public void initialize() {
        dateColumn.setCellValueFactory(cd -> new SimpleStringProperty(cd.getValue().getDate()));
        eyeBreaksColumn.setCellValueFactory(cd -> new SimpleIntegerProperty(cd.getValue().getEyeBreaks()).asObject());
        standUpsColumn.setCellValueFactory(cd -> new SimpleIntegerProperty(cd.getValue().getStandUps()).asObject());
        focusBlocksColumn
                .setCellValueFactory(cd -> new SimpleIntegerProperty(cd.getValue().getFocusBlocks()).asObject());
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        rangeBox.setItems(FXCollections.observableArrayList(RANGE_7, RANGE_30, RANGE_CUSTOM));
        rangeBox.setValue(RANGE_7);
        fromPicker.setValue(LocalDate.now().minusDays(6));
        toPicker.setValue(LocalDate.now());

        rangeBox.setOnAction(e -> onRangeChanged());
        fromPicker.setOnAction(e -> refreshCharts());
        toPicker.setOnAction(e -> refreshCharts());

        refresh();
    }

    private void onRangeChanged() {
        boolean custom = RANGE_CUSTOM.equals(rangeBox.getValue());
        customRangeBox.setVisible(custom);
        customRangeBox.setManaged(custom);
        refreshCharts();
    }

    void refresh() {
        WellnessLog.recordToday();
        currentDays = WellnessLog.loadRecentDays(30);
        historyTable.setItems(FXCollections.observableArrayList(currentDays));
        refreshCharts();
    }

    private void refreshCharts() {
        List<DayRecord> days = loadForRange();
        int goalPerDay = currentBreakGoal();
        drawCharts(days, goalPerDay);
    }

    private List<DayRecord> loadForRange() {
        String range = rangeBox.getValue();
        if (RANGE_30.equals(range)) {
            return WellnessLog.loadRecentDaysWithZeros(30);
        } else if (RANGE_CUSTOM.equals(range)) {
            LocalDate from = fromPicker.getValue();
            LocalDate to = toPicker.getValue();
            if (from == null || to == null || from.isAfter(to)) {
                return Collections.emptyList();
            }
            return WellnessLog.loadDateRangeWithZeros(from, to);
        } else {
            return WellnessLog.loadRecentDaysWithZeros(7);
        }
    }

    private static int currentBreakGoal() {
        try {
            StatusMenuPrefsAdapter.ProfileSnapshot snap = StatusMenuPrefsAdapter
                    .loadProfile(AppPrefs.activeProfileName());
            return StatusMenuPresenter.computeBreaksGoal(snap.interval());
        } catch (Exception e) {
            return StatusMenuPresenter.computeBreaksGoal(20);
        }
    }

    private void drawCharts(List<DayRecord> days, int goalPerDay) {
        sparklineBox.getChildren().clear();
        if (days.isEmpty()) {
            return;
        }
        sparklineBox.getChildren().addAll(
                buildComplianceChart(days, goalPerDay),
                buildBreakCountChart(days),
                buildMissedBreaksChart(days, goalPerDay),
                buildStreakRow(days, goalPerDay),
                buildStackedEyeBreakRow(days));
    }

    private static HBox buildComplianceChart(List<DayRecord> days, int goalPerDay) {
        int[] values = days.stream().mapToInt(DayRecord::getEyeBreaks).toArray();
        int max = Math.max(goalPerDay, Arrays.stream(values).max().orElse(0));
        return buildColoredBarChart("Break Compliance", values, max, goalPerDay);
    }

    private static HBox buildBreakCountChart(List<DayRecord> days) {
        int[] values = days.stream().mapToInt(DayRecord::getEyeBreaks).toArray();
        return buildChartRow("Eye Breaks", values, AppColors.ACCENT_CYAN);
    }

    private static HBox buildMissedBreaksChart(List<DayRecord> days, int goalPerDay) {
        int[] values = days.stream()
                .mapToInt(d -> Math.max(0, goalPerDay - d.getEyeBreaks()))
                .toArray();
        return buildChartRow("Missed Breaks", values, Color.web("#E53935"));
    }

    private static HBox buildStreakRow(List<DayRecord> days, int goalPerDay) {
        int streak = 0;
        for (int i = days.size() - 1; i >= 0; i--) {
            if (days.get(i).getEyeBreaks() >= goalPerDay) {
                streak++;
            } else {
                break;
            }
        }
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(2, 0, 2, 4));

        Text lbl = new Text("Current Streak");
        lbl.setFont(Font.font(12));
        lbl.setFill(AppColors.LABEL_MUTED);
        VBox lblBox = new VBox(lbl);
        lblBox.setPrefWidth(102);
        lblBox.setAlignment(Pos.CENTER_LEFT);
        row.getChildren().add(lblBox);

        String streakText = streak + (streak == 1 ? " day" : " days");
        Color streakColor = streak >= 7 ? AppColors.SUCCESS_GREEN
                : streak >= 3 ? AppColors.WARNING_AMBER
                        : AppColors.LABEL_MUTED;
        Label streakLabel = new Label(streakText);
        streakLabel.setFont(Font.font(14));
        streakLabel.setTextFill(streakColor);
        row.getChildren().add(streakLabel);
        return row;
    }

    private static HBox buildColoredBarChart(String label, int[] values, int max, int goal) {
        HBox row = new HBox(4);
        row.setAlignment(Pos.BOTTOM_LEFT);
        row.setPadding(new Insets(2, 0, 2, 4));

        Text lbl = new Text(label);
        lbl.setFont(Font.font(12));
        lbl.setFill(AppColors.LABEL_MUTED);
        VBox lblBox = new VBox(lbl);
        lblBox.setPrefWidth(102);
        lblBox.setPrefHeight(SparklineHelper.MAX_BAR_HEIGHT);
        lblBox.setAlignment(Pos.BOTTOM_LEFT);
        row.getChildren().add(lblBox);

        for (int i = 0; i < values.length; i++) {
            int v = values[i];
            Color color = v >= goal ? AppColors.SUCCESS_GREEN : Color.web("#E53935");
            double h = SparklineHelper.normalizeBarHeight(v, max);
            Rectangle bar = new Rectangle(32, h, color);
            bar.setArcWidth(3);
            bar.setArcHeight(3);
            bar.setAccessibleText(label + " day " + (i + 1) + ": " + v + " / " + goal);

            VBox barWrapper = new VBox(bar);
            barWrapper.setPrefWidth(34);
            barWrapper.setPrefHeight(SparklineHelper.MAX_BAR_HEIGHT);
            barWrapper.setAlignment(Pos.BOTTOM_CENTER);
            row.getChildren().add(barWrapper);
        }
        return row;
    }

    private static HBox buildChartRow(String label, int[] values, Color barColor) {
        HBox row = new HBox(4);
        row.setAlignment(Pos.BOTTOM_LEFT);
        row.setPadding(new Insets(2, 0, 2, 4));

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
            bar.setAccessibleText(label + " day " + (i + 1) + ": " + v);

            VBox barWrapper = new VBox(bar);
            barWrapper.setPrefWidth(34);
            barWrapper.setPrefHeight(SparklineHelper.MAX_BAR_HEIGHT);
            barWrapper.setAlignment(Pos.BOTTOM_CENTER);
            row.getChildren().add(barWrapper);
        }
        return row;
    }

    private static HBox buildStackedEyeBreakRow(List<DayRecord> days) {
        HBox row = new HBox(4);
        row.setAlignment(Pos.BOTTOM_LEFT);
        row.setPadding(new Insets(2, 0, 2, 4));

        Text lbl = new Text("Break Quality");
        lbl.setFont(Font.font(12));
        lbl.setFill(AppColors.LABEL_MUTED);
        VBox lblBox = new VBox(lbl);
        lblBox.setPrefWidth(102);
        lblBox.setPrefHeight(SparklineHelper.MAX_BAR_HEIGHT);
        lblBox.setAlignment(Pos.BOTTOM_LEFT);
        row.getChildren().add(lblBox);

        int max = days.stream()
                .mapToInt(d -> {
                    int s = d.getNaturalBreaks() + d.getLockBreaks() + d.getManualBreaks();
                    return s > 0 ? s : d.getEyeBreaks();
                })
                .max().orElse(0);

        for (int i = 0; i < days.size(); i++) {
            DayRecord day = days.get(i);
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
                barWrapper.getChildren().add(new Rectangle(32, 0));
            } else if (breakdown == 0) {
                double h = SparklineHelper.normalizeBarHeight(total, max);
                Rectangle bar = new Rectangle(32, h, AppColors.ACCENT_CYAN);
                bar.setArcWidth(3);
                bar.setArcHeight(3);
                bar.setAccessibleText("Break Quality day " + (i + 1) + ": " + total);
                barWrapper.getChildren().add(bar);
            } else {
                double totalH = SparklineHelper.normalizeBarHeight(total, max);
                double natH = totalH * nat / total;
                double lockH = totalH * lock / total;
                double manH = totalH * man / total;

                Rectangle manBar = stackSegment(32, manH, AppColors.SUCCESS_GREEN);
                Rectangle lockBar = stackSegment(32, lockH, AppColors.WARNING_AMBER);
                Rectangle natBar = stackSegment(32, natH, AppColors.ACCENT_CYAN);

                manBar.setAccessibleText("Break Quality day " + (i + 1) + ": manual " + man);
                lockBar.setAccessibleText("Break Quality day " + (i + 1) + ": lock " + lock);
                natBar.setAccessibleText("Break Quality day " + (i + 1) + ": natural " + nat);

                barWrapper.getChildren().addAll(manBar, lockBar, natBar);
            }
            row.getChildren().add(barWrapper);
        }
        return row;
    }

    private static Rectangle stackSegment(double width, double height, Color color) {
        return new Rectangle(width, Math.max(0, height), color);
    }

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
            LOG.log(Level.WARNING, "CSV export failed", e);
        }
    }

    @FXML
    private void handleExportJson() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Export Wellness History as JSON");
        fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("JSON files (*.json)", "*.json"));
        fc.setInitialFileName("wellness-history.json");

        Stage stage = (Stage) historyTable.getScene().getWindow();
        File file = fc.showSaveDialog(stage);
        if (file == null)
            return;

        try {
            JsonExporter.toFile(currentDays, file);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "JSON export failed", e);
        }
    }

    @FXML
    private void handleClose(ActionEvent event) {
        Node source = (Node) event.getSource();
        Stage stage = (Stage) source.getScene().getWindow();
        stage.close();
    }
}