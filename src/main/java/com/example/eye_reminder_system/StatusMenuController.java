package com.example.eye_reminder_system;

import javafx.application.Platform;
import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleLongProperty;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import java.awt.Desktop;
import java.io.*;
import java.net.URI;
import java.time.LocalTime;
import java.util.List;
import java.util.prefs.Preferences;

public class StatusMenuController {

    @FXML
    private Hyperlink githubLink;

    @FXML
    private Pane statusDotPane;

    @FXML
    private Label eyeBreakStatusPill;

    @FXML
    private void openLink() {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(githubLink.getEllipsisString()));
            }
        } catch (Exception e) {
            System.err.println("Error opening the GitHub link in browser: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @FXML
    private Text toggleText;

    @FXML
    private Text timeText;

    @FXML
    private ToggleSwitch silentNotificationsCheckBox;

    @FXML
    private Spinner<Integer> intervalSpinner;
    @FXML
    private TextField customSnoozeField;
    @FXML
    private ToggleSwitch startupCheckBox;
    @FXML
    private ToggleSwitch autoUpdateCheckBox;

    // ── Bedtime reminder controls ─────────────────────────────────────────────
    @FXML
    private ToggleSwitch bedtimeEnabledCheckBox;
    @FXML
    private TextField bedtimeField;

    // ── Work hours gate controls ──────────────────────────────────────────────
    @FXML
    private ToggleSwitch workHoursEnabledCheckBox;
    @FXML
    private TextField workHoursStartField;
    @FXML
    private TextField workHoursEndField;

    // ── Sidebar nav buttons ───────────────────────────────────────────────
    @FXML
    private Button navEyeBreak;
    @FXML
    private Button navStandUp;
    @FXML
    private Button navBedtime;
    @FXML
    private Button navScreenDimmer;
    @FXML
    private Button navFocusMode;
    @FXML
    private Button navAppSettings;

    // ── Content cards ────────────────────────────────────────────────────
    @FXML
    private ScrollPane eyeBreakCard;
    @FXML
    private ScrollPane standUpCard;
    @FXML
    private ScrollPane bedtimeCard;
    @FXML
    private ScrollPane screenDimmerCard;
    @FXML
    private ScrollPane focusModeCard;
    @FXML
    private ScrollPane appSettingsCard;

    private List<Button> navButtons;
    private List<ScrollPane> contentCards;
    @FXML
    private Label reminderCountText;
    @FXML
    private Label headerVersionLabel;
    @FXML
    private ComboBox<String> profileComboBox;
    @FXML
    private TextField newProfileNameField;
    @FXML
    private TextField soundPathField;

    // ── Stand-up reminder controls ────────────────────────────────────────────
    @FXML
    private ToggleSwitch standUpEnabledCheckBox;
    @FXML
    private Spinner<Integer> standUpIntervalSpinner;
    @FXML
    private Label standUpCountText;
    @FXML
    private TextField standUpSoundPathField;

    // ── Screen dimmer controls ────────────────────────────────────────────────
    @FXML
    private ToggleSwitch dimmerEnabledCheckBox;
    @FXML
    private Slider brightnessSlider;
    @FXML
    private Slider warmthSlider;
    @FXML
    private TextField dimmerSunriseField;
    @FXML
    private TextField dimmerSunsetField;
    @FXML
    private TextField dimmerNightStartField;
    @FXML
    private ComboBox<String> transitionSpeedComboBox;
    @FXML
    private CheckBox dimmerHotkeysCheckBox;
    @FXML
    private CheckBox dimmerSoftwareCursorCheckBox;
    @FXML
    private CheckBox dimmerDisableFullscreenCheckBox;
    @FXML
    private ListView<String> exemptionListView;

    private final AppExemptionList appExemptionList = new AppExemptionList();

    // ── Focus session controls ────────────────────────────────────────────────
    @FXML
    private Text focusStateText;
    @FXML
    private Spinner<Integer> focusWorkSpinner;
    @FXML
    private Spinner<Integer> focusBreakSpinner;
    @FXML
    private Label focusBlocksText;
    @FXML
    private Button focusToggleButton;

    @FXML
    private VBox focusCardInner;

    @FXML
    private TodaySummaryWidget todaySummaryWidget;

    private Timeline focusPulse;
    private Timeline widgetTimeline;

    private static volatile boolean isChecked = false;

    /**
     * Static reference set during initialize() so EyeReminderApp can call
     * navigateToSection().
     */
    private static StatusMenuController instance;

    public static void navigateToSection(String section) {
        if (instance != null) {
            javafx.application.Platform.runLater(() -> instance.navigateTo(section));
        }
    }

    // ── Sidebar navigation
    // ──────────────────────────────────────────────────────────

    private void navigateTo(String section) {
        // Resolve target card
        ScrollPane target = switch (section) {
            case "standUp" -> standUpCard;
            case "bedtime" -> bedtimeCard;
            case "screenDimmer" -> screenDimmerCard;
            case "focusMode" -> focusModeCard;
            case "appSettings" -> appSettingsCard;
            default -> eyeBreakCard;
        };

        // Update nav active state + opacity
        for (Button btn : navButtons) {
            btn.getStyleClass().remove("active");
            if (!btn.isHover())
                btn.setOpacity(0.72);
        }
        Button active = switch (section) {
            case "standUp" -> navStandUp;
            case "bedtime" -> navBedtime;
            case "screenDimmer" -> navScreenDimmer;
            case "focusMode" -> navFocusMode;
            case "appSettings" -> navAppSettings;
            default -> navEyeBreak;
        };
        if (!active.getStyleClass().contains("active"))
            active.getStyleClass().add("active");
        active.setOpacity(1.0);
        AppPrefs.root().put(AppPrefs.KEY_ACTIVE_SECTION, section);

        // Find currently visible card
        ScrollPane current = null;
        for (ScrollPane card : contentCards) {
            if (card.isVisible()) {
                current = card;
                break;
            }
        }

        if (current == null || current == target) {
            // First load or same card — show directly
            contentCards.forEach(c -> c.setVisible(false));
            target.setOpacity(1.0);
            target.setVisible(true);
            return;
        }

        // Fade out old (80ms) → fade in new (100ms)
        final ScrollPane prev = current;
        FadeTransition out = new FadeTransition(Duration.millis(80), prev);
        out.setFromValue(1.0);
        out.setToValue(0.0);
        out.setOnFinished(_ -> {
            prev.setVisible(false);
            prev.setOpacity(1.0); // reset for next show
            target.setOpacity(0.0);
            target.setVisible(true);
            FadeTransition in = new FadeTransition(Duration.millis(100), target);
            in.setFromValue(0.0);
            in.setToValue(1.0);
            in.play();
        });
        out.play();
    }

    @FXML
    private void navToEyeBreak() {
        navigateTo("eyeBreak");
    }

    @FXML
    private void navToStandUp() {
        navigateTo("standUp");
    }

    @FXML
    private void navToBedtime() {
        navigateTo("bedtime");
    }

    @FXML
    private void navToScreenDimmer() {
        navigateTo("screenDimmer");
    }

    @FXML
    private void navToFocusMode() {
        navigateTo("focusMode");
    }

    @FXML
    private void navToAppSettings() {
        navigateTo("appSettings");
    }

    /** Smooth opacity fade on nav-button hover (120 ms). */
    private void attachHoverFade(Button btn) {
        btn.setOnMouseEntered(_ -> {
            FadeTransition ft = new FadeTransition(Duration.millis(120), btn);
            ft.setToValue(1.0);
            ft.play();
        });
        btn.setOnMouseExited(_ -> {
            if (!btn.getStyleClass().contains("active")) {
                FadeTransition ft = new FadeTransition(Duration.millis(120), btn);
                ft.setToValue(0.72);
                ft.play();
            }
        });
    }

    /** Subtle scale-down on press (80 ms) for tactile button feedback. */
    private void attachPressPulse(Node node) {
        ScaleTransition down = new ScaleTransition(Duration.millis(80), node);
        down.setToX(0.96);
        down.setToY(0.96);
        ScaleTransition up = new ScaleTransition(Duration.millis(80), node);
        up.setToX(1.0);
        up.setToY(1.0);
        node.setOnMousePressed(_ -> {
            down.stop();
            up.stop();
            down.play();
        });
        node.setOnMouseReleased(_ -> {
            down.stop();
            up.play();
        });
    }

    private double dragOffsetX;
    private double dragOffsetY;

    @FXML
    private void headerMousePressed(MouseEvent e) {
        dragOffsetX = e.getScreenX() - ((Stage) ((Node) e.getSource()).getScene().getWindow()).getX();
        dragOffsetY = e.getScreenY() - ((Stage) ((Node) e.getSource()).getScene().getWindow()).getY();
    }

    @FXML
    private void headerMouseDragged(MouseEvent e) {
        Stage stage = (Stage) ((Node) e.getSource()).getScene().getWindow();
        stage.setX(e.getScreenX() - dragOffsetX);
        stage.setY(e.getScreenY() - dragOffsetY);
    }

    @FXML
    private void hideWindow() {
        Stage stage = (Stage) toggleText.getScene().getWindow();
        stage.hide();
    }

    @FXML
    private void handleCloseButtonAction(ActionEvent event) {
        Node source = (Node) event.getSource();
        Stage stage = (Stage) source.getScene().getWindow();
        stage.close();
    }

    public void terminateProgram() {
        AppShutdown.exit();
    }

    /**
     * Stops JavaFX Timelines owned by this controller. Registered with
     * {@link AppShutdown}.
     */
    private void stopTimelines() {
        if (widgetTimeline != null)
            widgetTimeline.stop();
        if (focusPulse != null)
            focusPulse.stop();
    }

    @FXML
    public void handleViewHistory() {
        HistoryWindow.getInstance().show();
    }

    public static SimpleLongProperty remainingTime = new SimpleLongProperty();
    /**
     * Tracks screen-lock state for the header countdown label. Updated every second
     * by the reminder task.
     */
    static final javafx.beans.property.SimpleBooleanProperty screenLocked = new javafx.beans.property.SimpleBooleanProperty(
            false);
    /** Tracks outside-work-hours state for the header countdown label. */
    static final javafx.beans.property.SimpleBooleanProperty outsideWorkHours = new javafx.beans.property.SimpleBooleanProperty(
            false);

    public static void setRemainingTime() {
        long val = EyeReminderApp.getReminder().getRemainder();
        boolean locked = ScreenLockDetector.isLocked();
        boolean outside = EyeReminderApp.getReminder().isOutsideWorkHours();
        if (Platform.isFxApplicationThread()) {
            remainingTime.set(val);
            screenLocked.set(locked);
            outsideWorkHours.set(outside);
        } else {
            Platform.runLater(() -> {
                remainingTime.set(val);
                screenLocked.set(locked);
                outsideWorkHours.set(outside);
            });
        }
    }

    public static SimpleLongProperty statusProperty() {
        return remainingTime;
    }

    // Initialize your controller (similar to a constructor for JavaFX)
    @FXML
    public void initialize() {
        instance = this;
        AppShutdown.registerOnExit(this::stopTimelines);
        headerVersionLabel.setText("v" + AppPrefs.VERSION);
        // Interval spinner (5–120 min)
        intervalSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(5, 120, 20));
        intervalSpinner.setEditable(true);

        // Load active profile settings
        Preferences activeProf = AppPrefs.profile(AppPrefs.activeProfileName());
        boolean silent = activeProf.getBoolean(AppPrefs.KEY_SILENT, false);
        int interval = clamp(activeProf.getInt(AppPrefs.KEY_INTERVAL, 20), 5, 120);
        // Read actual OS state so the checkbox never drifts from reality
        boolean startup = PlatformServicesFactory.get().isStartupOnLogin();
        AppPrefs.root().putBoolean(AppPrefs.KEY_STARTUP, startup); // keep pref in sync

        silentNotificationsCheckBox.setSelected(silent);
        isChecked = silent;
        intervalSpinner.getValueFactory().setValue(interval);
        startupCheckBox.setSelected(startup);
        autoUpdateCheckBox.setSelected(AppPrefs.root().getBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true));

        // ── Bedtime controls ──────────────────────────────────────────────────
        boolean bedtimeEnabled = activeProf.getBoolean(AppPrefs.KEY_BEDTIME_ENABLED, false);
        String bedtimeTime = activeProf.get(AppPrefs.KEY_BEDTIME_TIME, "22:30");
        bedtimeEnabledCheckBox.setSelected(bedtimeEnabled);
        bedtimeField.setDisable(!bedtimeEnabled);
        bedtimeField.setText(bedtimeTime);
        BedtimeChecker.setEnabled(bedtimeEnabled);
        BedtimeChecker.setBedtimeString(bedtimeTime);

        // ── Work hours gate ─────────────────────────────────────────────────
        boolean whEnabled = activeProf.getBoolean(AppPrefs.KEY_WORK_HOURS_ENABLED, false);
        workHoursEnabledCheckBox.setSelected(whEnabled);
        workHoursStartField.setText(activeProf.get(AppPrefs.KEY_WORK_HOURS_START, "09:00"));
        workHoursEndField.setText(activeProf.get(AppPrefs.KEY_WORK_HOURS_END, "18:00"));
        workHoursStartField.setDisable(!whEnabled);
        workHoursEndField.setDisable(!whEnabled);
        applyWorkHoursToReminder();

        // Populate profile ComboBox
        refreshProfileList();
        profileComboBox.setValue(AppPrefs.activeProfileName());

        // Restore saved sound path
        soundPathField.setText(
                AppPrefs.profile(AppPrefs.activeProfileName())
                        .get(AppPrefs.KEY_SOUND_PATH, ""));

        // ── Stand-up controls ─────────────────────────────────────────────────
        standUpIntervalSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(15, 120, 60));
        standUpIntervalSpinner.setEditable(true);
        boolean standUpEnabled = activeProf.getBoolean(AppPrefs.KEY_STANDUP_ENABLED, true);
        int standUpInterval = clamp(activeProf.getInt(AppPrefs.KEY_STANDUP_INTERVAL, 60), 15, 120);
        standUpEnabledCheckBox.setSelected(standUpEnabled);
        standUpIntervalSpinner.getValueFactory().setValue(standUpInterval);
        standUpSoundPathField.setText(activeProf.get(AppPrefs.KEY_STANDUP_SOUND, ""));
        standUpIntervalSpinner.setDisable(!standUpEnabled);
        standUpSoundPathField.setDisable(!standUpEnabled);

        // ── Screen dimmer controls ────────────────────────────────────────────
        boolean dimEnabled = activeProf.getBoolean(AppPrefs.KEY_DIMMER_ENABLED, false);
        int dimBrightness = activeProf.getInt(AppPrefs.KEY_DIMMER_BRIGHTNESS, 100);
        int dimWarmth = activeProf.getInt(AppPrefs.KEY_DIMMER_WARMTH, 30);
        int dimSteps = activeProf.getInt(AppPrefs.KEY_DIMMER_TRANSITION_STEPS, 30);
        dimmerEnabledCheckBox.setSelected(dimEnabled);
        brightnessSlider.setValue(dimBrightness);
        warmthSlider.setValue(dimWarmth);
        dimmerSunriseField.setText(activeProf.get(AppPrefs.KEY_DIMMER_SUNRISE, "06:00"));
        dimmerSunsetField.setText(activeProf.get(AppPrefs.KEY_DIMMER_SUNSET, "20:00"));
        dimmerNightStartField.setText(activeProf.get(AppPrefs.KEY_DIMMER_NIGHT_START, "22:00"));
        transitionSpeedComboBox.setItems(FXCollections.observableArrayList(
                "Instant", "Fast (5 s)", "Natural (30 s)", "Slow (60 s)"));
        transitionSpeedComboBox.setValue(stepsToLabel(dimSteps));
        setDimmerControlsDisabled(!dimEnabled);
        boolean hotkeysEnabled = activeProf.getBoolean(AppPrefs.KEY_DIMMER_HOTKEYS_ENABLED, true);
        boolean softCursor = activeProf.getBoolean(AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR, false);
        dimmerHotkeysCheckBox.setSelected(hotkeysEnabled);
        dimmerSoftwareCursorCheckBox.setSelected(softCursor);
        boolean disableFullscreen = activeProf.getBoolean(AppPrefs.KEY_DIMMER_DISABLE_FULLSCREEN, false);
        dimmerDisableFullscreenCheckBox.setSelected(disableFullscreen);
        ScreenDimmer initDimmer = EyeReminderApp.getScreenDimmer();
        if (initDimmer != null) {
            initDimmer.setTransitionSteps(dimSteps);
            initDimmer.setSoftwareCursor(softCursor);
            initDimmer.setDisableForFullscreen(disableFullscreen);
            initDimmer.setExemptionList(appExemptionList);
        }
        refreshExemptionList();
        // Apply hotkey enabled flag to the live service
        GlobalHotkeyService hk = EyeReminderApp.getHotkeyService();
        if (hk != null) {
            if (hotkeysEnabled && !hk.isEnabled())
                hk.start();
            else if (!hotkeysEnabled && hk.isEnabled())
                hk.stop();
        }

        // ── Focus session controls ────────────────────────────────────────────
        int focusWork = activeProf.getInt(AppPrefs.KEY_FOCUS_WORK_MINUTES, 25);
        int focusBreak = activeProf.getInt(AppPrefs.KEY_FOCUS_BREAK_MINUTES, 5);
        focusWorkSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(5, 90, focusWork));
        focusBreakSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 30, focusBreak));
        focusWorkSpinner.setEditable(true);
        focusBreakSpinner.setEditable(true);
        FocusSession.resetCountIfNewDay();
        EyeReminderApp.getFocusSession().setTickCallback(this::updateFocusDisplay);
        updateFocusDisplay();
        // Listeners — save to active profile on every change
        silentNotificationsCheckBox.selectedProperty().addListener((_, _, newVal) -> {
            isChecked = newVal;
            saveActiveProfile();
        });
        intervalSpinner.valueProperty().addListener((_, _, newVal) -> {
            if (newVal != null) {
                EyeReminderApp.getReminder().setIntervalMinutes(newVal);
                EyeReminderApp.getReminder().startReminder();
                saveActiveProfile();
            }
        });
        startupCheckBox.selectedProperty().addListener((_, _, newVal) -> {
            setStartupOnLogin(newVal);
            AppPrefs.root().putBoolean(AppPrefs.KEY_STARTUP, newVal);
        });
        autoUpdateCheckBox.selectedProperty()
                .addListener((_, _, newVal) -> AppPrefs.root().putBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, newVal));
        bedtimeEnabledCheckBox.selectedProperty().addListener((_, _, newVal) -> {
            bedtimeField.setDisable(!newVal);
            BedtimeChecker.setEnabled(newVal);
            saveBedtimePrefs();
        });
        bedtimeField.focusedProperty().addListener((_, _, focused) -> {
            if (!focused) {
                BedtimeChecker.setBedtimeString(bedtimeField.getText().trim());
                saveBedtimePrefs();
            }
        });
        workHoursEnabledCheckBox.selectedProperty().addListener((_, _, newVal) -> {
            workHoursStartField.setDisable(!newVal);
            workHoursEndField.setDisable(!newVal);
            applyWorkHoursToReminder();
            saveActiveProfile();
        });
        workHoursStartField.focusedProperty().addListener((_, _, focused) -> {
            if (!focused) {
                applyWorkHoursToReminder();
                saveActiveProfile();
            }
        });
        workHoursEndField.focusedProperty().addListener((_, _, focused) -> {
            if (!focused) {
                applyWorkHoursToReminder();
                saveActiveProfile();
            }
        });
        standUpEnabledCheckBox.selectedProperty().addListener((_, _, newVal) -> {
            standUpIntervalSpinner.setDisable(!newVal);
            standUpSoundPathField.setDisable(!newVal);
            EyeReminderApp.getStandUpReminder().setEnabled(newVal);
            if (newVal)
                EyeReminderApp.getStandUpReminder().start();
            else
                EyeReminderApp.getStandUpReminder().stop();
            saveActiveProfile();
        });
        standUpIntervalSpinner.valueProperty().addListener((_, _, newVal) -> {
            if (newVal != null) {
                EyeReminderApp.getStandUpReminder().setIntervalMinutes(newVal);
                EyeReminderApp.getStandUpReminder().start();
                saveActiveProfile();
            }
        });
        // ── Dimmer listeners ──────────────────────────────────────────────────
        dimmerEnabledCheckBox.selectedProperty().addListener((_, _, newVal) -> {
            setDimmerControlsDisabled(!newVal);
            ScreenDimmer d = EyeReminderApp.getScreenDimmer();
            if (d != null) {
                d.setEnabled(newVal);
                if (newVal)
                    d.start();
                else
                    d.stop();
            }
            saveDimmerPrefs();
        });
        brightnessSlider.valueProperty().addListener((_, _, newVal) -> {
            ScreenDimmer d = EyeReminderApp.getScreenDimmer();
            if (d != null) {
                d.setBrightness(newVal.intValue());
                d.applyNow();
            }
            saveDimmerPrefs();
        });
        warmthSlider.valueProperty().addListener((_, _, newVal) -> {
            ScreenDimmer d = EyeReminderApp.getScreenDimmer();
            if (d != null) {
                d.setWarmth(newVal.intValue());
                d.applyNow();
            }
            saveDimmerPrefs();
        });
        dimmerSunriseField.focusedProperty().addListener((_, _, f) -> {
            if (!f)
                applyDimmerSchedule();
        });
        dimmerSunsetField.focusedProperty().addListener((_, _, f) -> {
            if (!f)
                applyDimmerSchedule();
        });
        dimmerNightStartField.focusedProperty().addListener((_, _, f) -> {
            if (!f)
                applyDimmerSchedule();
        });
        transitionSpeedComboBox.setOnAction(_ -> {
            int steps = labelToSteps(transitionSpeedComboBox.getValue());
            ScreenDimmer d = EyeReminderApp.getScreenDimmer();
            if (d != null)
                d.setTransitionSteps(steps);
            saveDimmerPrefs();
        });
        dimmerHotkeysCheckBox.selectedProperty().addListener((_, _, newVal) -> {
            GlobalHotkeyService svc = EyeReminderApp.getHotkeyService();
            if (svc != null) {
                if (newVal)
                    svc.start();
                else
                    svc.stop();
            }
            saveDimmerPrefs();
        });
        dimmerSoftwareCursorCheckBox.selectedProperty().addListener((_, _, newVal) -> {
            ScreenDimmer sdd = EyeReminderApp.getScreenDimmer();
            if (sdd != null)
                sdd.setSoftwareCursor(newVal);
            saveDimmerPrefs();
        });
        dimmerDisableFullscreenCheckBox.selectedProperty().addListener((_, _, newVal) -> {
            ScreenDimmer d = EyeReminderApp.getScreenDimmer();
            if (d != null)
                d.setDisableForFullscreen(newVal);
            saveDimmerPrefs();
        });
        // ── Focus listeners ───────────────────────────────────────────────────
        focusWorkSpinner.valueProperty().addListener((_, _, newVal) -> {
            if (newVal != null) {
                EyeReminderApp.getFocusSession().setWorkMinutes(newVal);
                saveFocusPrefs();
            }
        });
        focusBreakSpinner.valueProperty().addListener((_, _, newVal) -> {
            if (newVal != null) {
                EyeReminderApp.getFocusSession().setBreakMinutes(newVal);
                saveFocusPrefs();
            }
        });
        profileComboBox.setOnAction(_ -> handleProfileSwitch());

        // ── Sidebar navigation setup ──────────────────────────────────────────
        navButtons = List.of(navEyeBreak, navStandUp, navBedtime, navScreenDimmer, navFocusMode, navAppSettings);
        contentCards = List.of(eyeBreakCard, standUpCard, bedtimeCard, screenDimmerCard, focusModeCard,
                appSettingsCard);
        // Attach micro-interaction handlers before initial navigation
        navButtons.forEach(b -> {
            b.setOpacity(0.72);
            attachHoverFade(b);
            attachPressPulse(b);
        });
        navigateTo(AppPrefs.root().get(AppPrefs.KEY_ACTIVE_SECTION, "eyeBreak"));

        // Wire "View details" in the summary widget → Wellness History window
        if (todaySummaryWidget != null) {
            todaySummaryWidget.setOnViewDetails(() -> HistoryWindow.getInstance().show());
        }

        // 1-second timeline: keeps "Next Break" countdown and all widget metrics live
        if (todaySummaryWidget != null) {
            widgetTimeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
                FocusSession.resetCountIfNewDay();
                ActivityTracker.snapshotHour(EyeReminderApp.getReminder().getCount(), StandUpReminder.getCount(),
                        FocusSession.getBlocksCompleted());
                todaySummaryWidget.refresh(buildSummaryData());
            }));
            widgetTimeline.setCycleCount(Timeline.INDEFINITE);
            widgetTimeline.play();
        }

        timeText.textProperty().bind(
                Bindings.createStringBinding(
                        () -> {
                            if (screenLocked.get())
                                return formatTime(remainingTime.get()) + " · screen locked";
                            if (outsideWorkHours.get())
                                return "Outside work hours";
                            return formatTime(remainingTime.get());
                        },
                        remainingTime, screenLocked, outsideWorkHours));

        // Initial update
        updateStatusText();
    }

    public static boolean isChecked() {

        return isChecked;
    }

    public void refreshStatus() {
        updateStatusText();
    }

    private void updateStatusText() {
        String status = EyeReminderApp.isPaused() ? "Paused" : "Active";
        toggleText.setText(status);
        remainingTime.set(EyeReminderApp.getReminder().getRemainder());
        updateTextColorBasedOnStatus();
        refreshCount();
    }

    private void refreshCount() {
        EyeReminderApp.getReminder().resetCountIfNewDay();
        reminderCountText.setText(String.valueOf(EyeReminderApp.getReminder().getCount()));
        StandUpReminder.resetCountIfNewDay();
        standUpCountText.setText(String.valueOf(StandUpReminder.getCount()));
        updateFocusDisplay();
        // Immediately refresh the widget when a reminder fires (instant metric jump).
        // The widgetTimeline also refreshes every second, so this is a harmless
        // double-update.
        if (todaySummaryWidget != null)
            todaySummaryWidget.refresh(buildSummaryData());
    }

    private TodaySummaryData buildSummaryData() {
        int breakInterval = intervalSpinner.getValue() != null ? intervalSpinner.getValue() : 20;
        int suInterval = standUpIntervalSpinner.getValue() != null ? standUpIntervalSpinner.getValue() : 60;
        int breaksGoal = Math.max(1, (8 * 60) / breakInterval);
        int suGoal = standUpEnabledCheckBox.isSelected()
                ? Math.max(1, (8 * 60) / suInterval)
                : 0;
        FocusSession fs = EyeReminderApp.getFocusSession();
        int partialMin = (fs.getState() == FocusSession.State.WORK)
                ? Math.max(0, fs.getWorkMinutes() - fs.getRemainingSeconds() / 60)
                : 0;
        int focusMin = FocusSession.getBlocksCompleted() * fs.getWorkMinutes() + partialMin;
        long nextMs = EyeReminderApp.getReminder().getRemainder();
        return new TodaySummaryData(
                EyeReminderApp.getReminder().getCount(), breaksGoal,
                StandUpReminder.getCount(), suGoal,
                focusMin, nextMs,
                ActivityTracker.getSnapshot());
    }

    private void updateTextColorBasedOnStatus() {
        boolean active = !EyeReminderApp.isPaused();
        Color fill = active ? AppColors.ACCENT_CYAN : AppColors.DANGER_RED;
        toggleText.setFill(fill);
        if (statusDotPane != null) {
            if (active) {
                statusDotPane.getStyleClass().remove("paused");
            } else {
                if (!statusDotPane.getStyleClass().contains("paused"))
                    statusDotPane.getStyleClass().add("paused");
            }
        }
        if (eyeBreakStatusPill != null) {
            eyeBreakStatusPill.setText(active ? "Active" : "Paused");
            if (active) {
                eyeBreakStatusPill.getStyleClass().remove("paused");
            } else {
                if (!eyeBreakStatusPill.getStyleClass().contains("paused"))
                    eyeBreakStatusPill.getStyleClass().add("paused");
            }
        }
    }

    @FXML
    private void handleResetTimer() {
        EyeReminderApp.getReminder().resetTimerToUserInterval();
        updateStatusText();
    }

    private void applyWorkHoursToReminder() {
        boolean enabled = workHoursEnabledCheckBox.isSelected();
        LocalTime start = ScreenDimmer.parseTime(workHoursStartField.getText(), LocalTime.of(9, 0));
        LocalTime end = ScreenDimmer.parseTime(workHoursEndField.getText(), LocalTime.of(18, 0));
        EyeReminderApp.getReminder().setWorkHours(enabled, start, end);
    }

    @FXML
    private void handleCustomSnooze() {
        try {
            int minutes = Integer.parseInt(customSnoozeField.getText().trim());
            if (minutes > 0) {
                // snoozeForMinutes() sets only the transient period — the user’s saved
                // interval is preserved and resumes automatically after this snooze fires.
                EyeReminderApp.getReminder().snoozeForMinutes(minutes);
                customSnoozeField.clear();
                updateStatusText();
            }
        } catch (NumberFormatException e) {
            customSnoozeField.clear();
        }
    }

    public static String formatTime(long millis) {
        long totalSeconds = millis / 1000;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        var sb = new StringBuilder();
        if (hours > 0)
            sb.append(hours).append(hours == 1 ? " hour " : " hours ");
        if (hours > 0 || minutes > 0)
            sb.append(minutes).append(minutes == 1 ? " minute " : " minutes ");
        sb.append(seconds).append(seconds == 1 ? " second" : " seconds");

        return sb.toString().trim();
    }

    // ── Config persistence (java.util.prefs) ──────────────────────────────────

    /** Saves current UI settings into the active profile node. */
    private void saveActiveProfile() {
        Preferences prof = AppPrefs.profile(AppPrefs.activeProfileName());
        prof.putBoolean(AppPrefs.KEY_SILENT, silentNotificationsCheckBox.isSelected());
        prof.putInt(AppPrefs.KEY_INTERVAL, intervalSpinner.getValue());
        prof.putInt(AppPrefs.KEY_COUNT, EyeReminderApp.getReminder().getCount());
        prof.put(AppPrefs.KEY_COUNT_DATE, java.time.LocalDate.now().toString());
        prof.putBoolean(AppPrefs.KEY_STANDUP_ENABLED, standUpEnabledCheckBox.isSelected());
        prof.putInt(AppPrefs.KEY_STANDUP_INTERVAL, standUpIntervalSpinner.getValue());
        prof.putInt(AppPrefs.KEY_STANDUP_COUNT, StandUpReminder.getCount());
        prof.put(AppPrefs.KEY_STANDUP_COUNT_DATE, java.time.LocalDate.now().toString());
        prof.putBoolean(AppPrefs.KEY_WORK_HOURS_ENABLED, workHoursEnabledCheckBox.isSelected());
        String whStart = workHoursStartField.getText().trim();
        String whEnd = workHoursEndField.getText().trim();
        if (!whStart.isEmpty())
            prof.put(AppPrefs.KEY_WORK_HOURS_START, whStart);
        if (!whEnd.isEmpty())
            prof.put(AppPrefs.KEY_WORK_HOURS_END, whEnd);
        saveDimmerPrefs();
        saveBedtimePrefs();
        saveFocusPrefs();
    }

    @FXML
    private void handleFocusToggle(ActionEvent event) {
        FocusSession fs = EyeReminderApp.getFocusSession();
        if (fs.isActive())
            fs.stop();
        else
            fs.start();
        updateFocusDisplay();
        saveFocusPrefs();
    }

    private void updateFocusDisplay() {
        FocusSession fs = EyeReminderApp.getFocusSession();
        focusStateText.setText(FocusSession.formatRemaining(fs.getState(), fs.getRemainingSeconds()));
        focusBlocksText.setText(String.valueOf(FocusSession.getBlocksCompleted()));
        focusToggleButton.setText(fs.isActive() ? "Stop Focus Session" : "Start Focus Session");

        if (fs.isActive()) {
            // Active tint on card
            if (!focusCardInner.getStyleClass().contains("focus-active"))
                focusCardInner.getStyleClass().add("focus-active");
            // Pulse on timer text — opacity 1.0 → 0.5 → 1.0, 2.4 s cycle
            if (focusPulse == null) {
                focusPulse = new Timeline(
                        new KeyFrame(Duration.ZERO, new KeyValue(focusStateText.opacityProperty(), 1.0)),
                        new KeyFrame(Duration.millis(1200), new KeyValue(focusStateText.opacityProperty(), 0.45)),
                        new KeyFrame(Duration.millis(2400), new KeyValue(focusStateText.opacityProperty(), 1.0)));
                focusPulse.setCycleCount(Timeline.INDEFINITE);
                focusPulse.play();
            }
        } else {
            focusCardInner.getStyleClass().remove("focus-active");
            if (focusPulse != null) {
                focusPulse.stop();
                focusPulse = null;
                focusStateText.setOpacity(1.0);
            }
        }
    }

    private void saveFocusPrefs() {
        Preferences prof = AppPrefs.profile(AppPrefs.activeProfileName());
        prof.putInt(AppPrefs.KEY_FOCUS_WORK_MINUTES, focusWorkSpinner.getValue());
        prof.putInt(AppPrefs.KEY_FOCUS_BREAK_MINUTES, focusBreakSpinner.getValue());
        prof.putInt(AppPrefs.KEY_FOCUS_BLOCKS_COUNT, FocusSession.getBlocksCompleted());
        prof.put(AppPrefs.KEY_FOCUS_BLOCKS_DATE, java.time.LocalDate.now().toString());
    }

    private void saveDimmerPrefs() {
        Preferences prof = AppPrefs.profile(AppPrefs.activeProfileName());
        prof.putBoolean(AppPrefs.KEY_DIMMER_ENABLED, dimmerEnabledCheckBox.isSelected());
        prof.putInt(AppPrefs.KEY_DIMMER_BRIGHTNESS, (int) brightnessSlider.getValue());
        prof.putInt(AppPrefs.KEY_DIMMER_WARMTH, (int) warmthSlider.getValue());
        prof.put(AppPrefs.KEY_DIMMER_SUNRISE, dimmerSunriseField.getText().trim());
        prof.put(AppPrefs.KEY_DIMMER_SUNSET, dimmerSunsetField.getText().trim());
        prof.put(AppPrefs.KEY_DIMMER_NIGHT_START, dimmerNightStartField.getText().trim());
        prof.putInt(AppPrefs.KEY_DIMMER_TRANSITION_STEPS,
                labelToSteps(transitionSpeedComboBox.getValue()));
        prof.putBoolean(AppPrefs.KEY_DIMMER_HOTKEYS_ENABLED, dimmerHotkeysCheckBox.isSelected());
        prof.putBoolean(AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR, dimmerSoftwareCursorCheckBox.isSelected());
        prof.putBoolean(AppPrefs.KEY_DIMMER_DISABLE_FULLSCREEN, dimmerDisableFullscreenCheckBox.isSelected());
    }

    private void saveBedtimePrefs() {
        Preferences prof = AppPrefs.profile(AppPrefs.activeProfileName());
        prof.putBoolean(AppPrefs.KEY_BEDTIME_ENABLED, bedtimeEnabledCheckBox.isSelected());
        String bt = bedtimeField.getText().trim();
        if (!bt.isEmpty())
            prof.put(AppPrefs.KEY_BEDTIME_TIME, bt);
    }

    private void applyDimmerSchedule() {
        ScreenDimmer d = EyeReminderApp.getScreenDimmer();
        if (d == null)
            return;
        d.setTimes(
                ScreenDimmer.parseTime(dimmerSunriseField.getText(), java.time.LocalTime.of(6, 0)),
                ScreenDimmer.parseTime(dimmerSunsetField.getText(), java.time.LocalTime.of(20, 0)),
                ScreenDimmer.parseTime(dimmerNightStartField.getText(), java.time.LocalTime.of(22, 0)));
        d.applyNow();
        saveDimmerPrefs();
    }

    private static int labelToSteps(String label) {
        if (label == null)
            return 30;
        return switch (label) {
            case "Instant" -> 0;
            case "Fast (5 s)" -> 5;
            case "Slow (60 s)" -> 60;
            default -> 30; // "Natural (30 s)" or any unrecognised value
        };
    }

    private static String stepsToLabel(int steps) {
        return switch (steps) {
            case 0 -> "Instant";
            case 5 -> "Fast (5 s)";
            case 60 -> "Slow (60 s)";
            default -> "Natural (30 s)";
        };
    }

    private void setDimmerControlsDisabled(boolean disabled) {
        brightnessSlider.setDisable(disabled);
        warmthSlider.setDisable(disabled);
        dimmerSunriseField.setDisable(disabled);
        dimmerSunsetField.setDisable(disabled);
        dimmerNightStartField.setDisable(disabled);
        transitionSpeedComboBox.setDisable(disabled);
        dimmerSoftwareCursorCheckBox.setDisable(disabled);
        dimmerDisableFullscreenCheckBox.setDisable(disabled);
        exemptionListView.setDisable(disabled);
    }

    private void refreshExemptionList() {
        java.util.List<String> items = appExemptionList.getAll().stream()
                .map(e -> e.label() + " (" + e.exe() + ")")
                .collect(java.util.stream.Collectors.toList());
        exemptionListView.setItems(FXCollections.observableArrayList(items));
    }

    @FXML
    private void onAddCurrentApp() {
        String exe = ForegroundAppDetector.getForegroundExeName();
        if (exe == null || exe.isBlank())
            return;
        appExemptionList.add(exe, exe);
        refreshExemptionList();
        ScreenDimmer d = EyeReminderApp.getScreenDimmer();
        if (d != null)
            d.setExemptionList(appExemptionList);
        EyeReminderApp.rebuildAppExemptTrayMenu();
    }

    @FXML
    private void onRemoveExemption() {
        int idx = exemptionListView.getSelectionModel().getSelectedIndex();
        if (idx < 0)
            return;
        java.util.List<AppExemption> all = appExemptionList.getAll();
        if (idx >= all.size())
            return;
        appExemptionList.remove(all.get(idx).exe());
        refreshExemptionList();
        ScreenDimmer d = EyeReminderApp.getScreenDimmer();
        if (d != null)
            d.setExemptionList(appExemptionList);
        EyeReminderApp.rebuildAppExemptTrayMenu();
    }

    /** Reads interval from the active profile; called before FXML is shown. */
    static int loadSavedInterval() {
        return clamp(AppPrefs.profile(AppPrefs.activeProfileName())
                .getInt(AppPrefs.KEY_INTERVAL, 20), 5, 120);
    }

    /** Called from Reminder on a non-FX thread — loads the silent flag only. */
    static void loadState() {
        isChecked = AppPrefs.profile(AppPrefs.activeProfileName())
                .getBoolean(AppPrefs.KEY_SILENT, false);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    // ── Profile management ─────────────────────────────────────────────────────

    private void refreshProfileList() {
        String current = profileComboBox.getValue();
        profileComboBox.setItems(FXCollections.observableArrayList(AppPrefs.listProfiles()));
        if (current != null && profileComboBox.getItems().contains(current))
            profileComboBox.setValue(current);
        else
            profileComboBox.setValue(AppPrefs.activeProfileName());
    }

    @FXML
    private void handleProfileSwitch() {
        String selected = profileComboBox.getValue();
        if (selected == null || selected.equals(AppPrefs.activeProfileName()))
            return;
        AppPrefs.setActiveProfile(selected);
        applyProfileToUI(selected);
    }

    private void applyProfileToUI(String name) {
        Preferences prof = AppPrefs.profile(name);
        boolean silent = prof.getBoolean(AppPrefs.KEY_SILENT, false);
        int interval = clamp(prof.getInt(AppPrefs.KEY_INTERVAL, 20), 5, 120);
        boolean suEnabled = prof.getBoolean(AppPrefs.KEY_STANDUP_ENABLED, true);
        int suInterval = clamp(prof.getInt(AppPrefs.KEY_STANDUP_INTERVAL, 60), 15, 120);
        silentNotificationsCheckBox.setSelected(silent);
        isChecked = silent;
        intervalSpinner.getValueFactory().setValue(interval);
        EyeReminderApp.getReminder().setIntervalMinutes(interval);
        EyeReminderApp.getReminder().startReminder();
        standUpEnabledCheckBox.setSelected(suEnabled);
        standUpIntervalSpinner.getValueFactory().setValue(suInterval);
        standUpIntervalSpinner.setDisable(!suEnabled);
        standUpSoundPathField.setText(prof.get(AppPrefs.KEY_STANDUP_SOUND, ""));
        standUpSoundPathField.setDisable(!suEnabled);
        EyeReminderApp.getStandUpReminder().setEnabled(suEnabled);
        EyeReminderApp.getStandUpReminder().setIntervalMinutes(suInterval);
        if (suEnabled)
            EyeReminderApp.getStandUpReminder().start();
        else
            EyeReminderApp.getStandUpReminder().stop();

        // Restore dimmer settings for this profile
        boolean dimEnabled = prof.getBoolean(AppPrefs.KEY_DIMMER_ENABLED, false);
        int dimBrightness = prof.getInt(AppPrefs.KEY_DIMMER_BRIGHTNESS, 100);
        int dimWarmth = prof.getInt(AppPrefs.KEY_DIMMER_WARMTH, 30);
        int dimSteps = prof.getInt(AppPrefs.KEY_DIMMER_TRANSITION_STEPS, 30);
        dimmerEnabledCheckBox.setSelected(dimEnabled);
        brightnessSlider.setValue(dimBrightness);
        warmthSlider.setValue(dimWarmth);
        dimmerSunriseField.setText(prof.get(AppPrefs.KEY_DIMMER_SUNRISE, "06:00"));
        dimmerSunsetField.setText(prof.get(AppPrefs.KEY_DIMMER_SUNSET, "20:00"));
        dimmerNightStartField.setText(prof.get(AppPrefs.KEY_DIMMER_NIGHT_START, "22:00"));
        transitionSpeedComboBox.setValue(stepsToLabel(dimSteps));
        setDimmerControlsDisabled(!dimEnabled);
        boolean hotkeys = prof.getBoolean(AppPrefs.KEY_DIMMER_HOTKEYS_ENABLED, true);
        boolean disableFs = prof.getBoolean(AppPrefs.KEY_DIMMER_DISABLE_FULLSCREEN, false);
        dimmerHotkeysCheckBox.setSelected(hotkeys);
        dimmerDisableFullscreenCheckBox.setSelected(disableFs);
        ScreenDimmer dim = EyeReminderApp.getScreenDimmer();
        if (dim != null) {
            dim.setEnabled(dimEnabled);
            dim.setBrightness(dimBrightness);
            dim.setWarmth(dimWarmth);
            dim.setTransitionSteps(dimSteps);
            dim.setTimes(
                    ScreenDimmer.parseTime(dimmerSunriseField.getText(), java.time.LocalTime.of(6, 0)),
                    ScreenDimmer.parseTime(dimmerSunsetField.getText(), java.time.LocalTime.of(20, 0)),
                    ScreenDimmer.parseTime(dimmerNightStartField.getText(), java.time.LocalTime.of(22, 0)));
            dim.setDisableForFullscreen(disableFs);
            if (dimEnabled)
                dim.start();
            else
                dim.stop();
        }
        GlobalHotkeyService hk = EyeReminderApp.getHotkeyService();
        if (hk != null) {
            if (hotkeys && !hk.isEnabled())
                hk.start();
            else if (!hotkeys && hk.isEnabled())
                hk.stop();
        }

        // Restore bedtime settings for this profile
        boolean btEnabled = prof.getBoolean(AppPrefs.KEY_BEDTIME_ENABLED, false);
        String btTime = prof.get(AppPrefs.KEY_BEDTIME_TIME, "22:30");
        bedtimeEnabledCheckBox.setSelected(btEnabled);
        bedtimeField.setDisable(!btEnabled);
        bedtimeField.setText(btTime);
        BedtimeChecker.setEnabled(btEnabled);
        BedtimeChecker.setBedtimeString(btTime);

        // Restore software cursor for this profile
        boolean sc = prof.getBoolean(AppPrefs.KEY_DIMMER_SOFTWARE_CURSOR, false);
        dimmerSoftwareCursorCheckBox.setSelected(sc);
        ScreenDimmer sdDim = EyeReminderApp.getScreenDimmer();
        if (sdDim != null)
            sdDim.setSoftwareCursor(sc);

        // Restore focus settings for this profile
        int fWork = prof.getInt(AppPrefs.KEY_FOCUS_WORK_MINUTES, 25);
        int fBreak = prof.getInt(AppPrefs.KEY_FOCUS_BREAK_MINUTES, 5);
        focusWorkSpinner.getValueFactory().setValue(fWork);
        focusBreakSpinner.getValueFactory().setValue(fBreak);
        FocusSession.setBlocksCompleted(
                prof.getInt(AppPrefs.KEY_FOCUS_BLOCKS_COUNT, 0),
                prof.get(AppPrefs.KEY_FOCUS_BLOCKS_DATE, ""));
        FocusSession.resetCountIfNewDay();
        EyeReminderApp.getFocusSession().setWorkMinutes(fWork);
        EyeReminderApp.getFocusSession().setBreakMinutes(fBreak);
        updateFocusDisplay();
        refreshExemptionList();

        // Restore work hours gate for this profile
        boolean wh = prof.getBoolean(AppPrefs.KEY_WORK_HOURS_ENABLED, false);
        workHoursEnabledCheckBox.setSelected(wh);
        workHoursStartField.setText(prof.get(AppPrefs.KEY_WORK_HOURS_START, "09:00"));
        workHoursEndField.setText(prof.get(AppPrefs.KEY_WORK_HOURS_END, "18:00"));
        workHoursStartField.setDisable(!wh);
        workHoursEndField.setDisable(!wh);
        applyWorkHoursToReminder();
    }

    @FXML
    private void handleSaveProfile() {
        saveActiveProfile();
    }

    @FXML
    private void handleCreateProfile() {
        String name = newProfileNameField.getText().trim();
        if (name.isEmpty())
            return;
        AppPrefs.setActiveProfile(name);
        saveActiveProfile();
        newProfileNameField.clear();
        refreshProfileList();
        profileComboBox.setValue(name);
    }

    @FXML
    private void handleDeleteProfile() {
        String selected = profileComboBox.getValue();
        if (selected == null || AppPrefs.DEFAULT_PROFILE.equals(selected))
            return;
        AppPrefs.deleteProfile(selected);
        AppPrefs.setActiveProfile(AppPrefs.DEFAULT_PROFILE);
        refreshProfileList();
        handleProfileSwitch();
    }

    // ── Custom notification sound ──────────────────────────────────────────────

    @FXML
    private void handleChooseSound(ActionEvent event) {
        FileChooser fc = new FileChooser();
        fc.setTitle("Choose Notification Sound");
        fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("WAV audio files (*.wav)", "*.wav"));
        File chosen = fc.showOpenDialog(stageFrom(event));
        if (chosen == null)
            return;
        String path = chosen.getAbsolutePath();
        soundPathField.setText(path);
        AppPrefs.profile(AppPrefs.activeProfileName()).put(AppPrefs.KEY_SOUND_PATH, path);
    }

    @FXML
    private void handlePreviewSound() {
        Reminder.previewSound();
    }

    @FXML
    private void handleClearSound() {
        soundPathField.clear();
        AppPrefs.profile(AppPrefs.activeProfileName()).remove(AppPrefs.KEY_SOUND_PATH);
    }

    // ── Stand-up reminder sound ────────────────────────────────────────────────

    @FXML
    private void handleChooseStandUpSound(ActionEvent event) {
        FileChooser fc = new FileChooser();
        fc.setTitle("Choose Stand-Up Reminder Sound");
        fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("WAV audio files (*.wav)", "*.wav"));
        File chosen = fc.showOpenDialog(stageFrom(event));
        if (chosen == null)
            return;
        String path = chosen.getAbsolutePath();
        standUpSoundPathField.setText(path);
        AppPrefs.profile(AppPrefs.activeProfileName()).put(AppPrefs.KEY_STANDUP_SOUND, path);
    }

    @FXML
    private void handlePreviewStandUpSound() {
        StandUpReminder.previewSound();
    }

    @FXML
    private void handleClearStandUpSound() {
        standUpSoundPathField.clear();
        AppPrefs.profile(AppPrefs.activeProfileName()).remove(AppPrefs.KEY_STANDUP_SOUND);
    }

    // ── Export / Import ────────────────────────────────────────────────────────

    @FXML
    private void handleExportSettings(ActionEvent event) {
        Stage owner = stageFrom(event);
        FileChooser fc = new FileChooser();
        fc.setTitle("Export VisionGuard Settings");
        fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("VisionGuard backup (*.xml)", "*.xml"));
        fc.setInitialFileName("visionguard-settings.xml");
        File dest = fc.showSaveDialog(owner);
        if (dest == null)
            return;
        try (OutputStream out = new FileOutputStream(dest)) {
            AppPrefs.root().exportSubtree(out);
        } catch (Exception e) {
            System.err.println("Export failed: " + e.getMessage());
        }
    }

    @FXML
    private void handleImportSettings(ActionEvent event) {
        Stage owner = stageFrom(event);
        FileChooser fc = new FileChooser();
        fc.setTitle("Import VisionGuard Settings");
        fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("VisionGuard backup (*.xml)", "*.xml"));
        File src = fc.showOpenDialog(owner);
        if (src == null)
            return;
        try (InputStream in = new FileInputStream(src)) {
            Preferences.importPreferences(in);
        } catch (Exception e) {
            System.err.println("Import failed: " + e.getMessage());
            return;
        }
        // Reload UI to reflect imported data
        refreshProfileList();
        applyProfileToUI(AppPrefs.activeProfileName());
        startupCheckBox.setSelected(
                AppPrefs.root().getBoolean(AppPrefs.KEY_STARTUP, false));
    }

    private static Stage stageFrom(ActionEvent event) {
        return (Stage) ((Node) event.getSource()).getScene().getWindow();
    }

    // ── Startup-on-login ───────────────────────────────────────────────────────

    private void setStartupOnLogin(boolean enable) {
        PlatformServicesFactory.get().setStartupOnLogin(enable);
    }

}
