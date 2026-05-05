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
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.prefs.Preferences;

public class StatusMenuController {

    private static final Logger LOG = Logger.getLogger(StatusMenuController.class.getName());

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
            LOG.log(Level.WARNING, "Error opening the GitHub link in browser", e);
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
    private ComboBox<String> presetComboBox;
    private boolean settingPreset = false;
    private boolean suppressPresetListener = false;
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

    private static final SimpleLongProperty remainingTime = new SimpleLongProperty();
    /**
     * Tracks screen-lock state for the header countdown label. Updated every second
     * by the reminder task.
     */
    private static final javafx.beans.property.SimpleBooleanProperty screenLocked = new javafx.beans.property.SimpleBooleanProperty(
            false);
    /** Tracks outside-work-hours state for the header countdown label. */
    private static final javafx.beans.property.SimpleBooleanProperty outsideWorkHours = new javafx.beans.property.SimpleBooleanProperty(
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

        // Load active profile settings via the shared adapter (same read path as
        // applyProfileToUI).
        // All profile-scoped prefs reads go through
        // StatusMenuPrefsAdapter.loadProfile() so
        // that default-value changes in the adapter propagate consistently at both
        // startup
        // and profile-switch time (fixes J-BUG-02 dual-path gap).
        String activeName = AppPrefs.activeProfileName();
        StatusMenuPrefsAdapter.ProfileSnapshot snap = StatusMenuPrefsAdapter.loadProfile(activeName);
        // Read actual OS state so the checkbox never drifts from reality
        boolean startup = PlatformServicesFactory.get().isStartupOnLogin();
        AppPrefs.root().putBoolean(AppPrefs.KEY_STARTUP, startup); // keep pref in sync

        silentNotificationsCheckBox.setSelected(snap.silent());
        isChecked = snap.silent();
        intervalSpinner.getValueFactory().setValue(snap.interval());
        startupCheckBox.setSelected(startup);
        autoUpdateCheckBox.setSelected(AppPrefs.root().getBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true));

        // ── Bedtime controls ──────────────────────────────────────────────────
        bedtimeEnabledCheckBox.setSelected(snap.bedtimeEnabled());
        bedtimeField.setDisable(!snap.bedtimeEnabled());
        bedtimeField.setText(snap.bedtimeTime());
        BedtimeChecker.setEnabled(snap.bedtimeEnabled());
        BedtimeChecker.setBedtimeString(snap.bedtimeTime());

        // ── Work hours gate ─────────────────────────────────────────────────
        workHoursEnabledCheckBox.setSelected(snap.workHoursEnabled());
        workHoursStartField.setText(snap.workHoursStart());
        workHoursEndField.setText(snap.workHoursEnd());
        workHoursStartField.setDisable(!snap.workHoursEnabled());
        workHoursEndField.setDisable(!snap.workHoursEnabled());
        applyWorkHoursToReminder();

        // Populate profile ComboBox
        refreshProfileList();
        profileComboBox.setValue(activeName);

        // Restore saved sound path
        soundPathField.setText(snap.soundPath());

        // ── Stand-up controls ─────────────────────────────────────────────────
        standUpIntervalSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(15, 120, 60));
        standUpIntervalSpinner.setEditable(true);
        standUpEnabledCheckBox.setSelected(snap.standUpEnabled());
        standUpIntervalSpinner.getValueFactory().setValue(snap.standUpInterval());
        standUpSoundPathField.setText(snap.standUpSound());
        standUpIntervalSpinner.setDisable(!snap.standUpEnabled());
        standUpSoundPathField.setDisable(!snap.standUpEnabled());

        // ── Screen dimmer controls ────────────────────────────────────────────
        dimmerEnabledCheckBox.setSelected(snap.dimmerEnabled());
        brightnessSlider.setValue(snap.dimmerBrightness());
        warmthSlider.setValue(snap.dimmerWarmth());
        dimmerSunriseField.setText(snap.dimmerSunrise());
        dimmerSunsetField.setText(snap.dimmerSunset());
        dimmerNightStartField.setText(snap.dimmerNightStart());
        transitionSpeedComboBox.setItems(FXCollections.observableArrayList(
                "Instant", "Fast (5 s)", "Natural (30 s)", "Slow (60 s)"));
        transitionSpeedComboBox.setValue(stepsToLabel(snap.dimmerTransitionSteps()));
        presetComboBox.setItems(FXCollections.observableArrayList(
                java.util.Arrays.stream(ScreenFilterPreset.ALL)
                        .map(ScreenFilterPreset::getName)
                        .collect(java.util.stream.Collectors.toList())));
        suppressPresetListener = true;
        presetComboBox.setValue(snap.activePreset());
        suppressPresetListener = false;
        setDimmerControlsDisabled(!snap.dimmerEnabled());
        dimmerHotkeysCheckBox.setSelected(snap.dimmerHotkeysEnabled());
        dimmerSoftwareCursorCheckBox.setSelected(snap.dimmerSoftwareCursor());
        dimmerDisableFullscreenCheckBox.setSelected(snap.dimmerDisableFullscreen());
        ScreenDimmer initDimmer = EyeReminderApp.getScreenDimmer();
        if (initDimmer != null) {
            initDimmer.setTransitionSteps(snap.dimmerTransitionSteps());
            initDimmer.setSoftwareCursor(snap.dimmerSoftwareCursor());
            initDimmer.setDisableForFullscreen(snap.dimmerDisableFullscreen());
            initDimmer.setExemptionList(appExemptionList);
        }
        refreshExemptionList();
        // Apply hotkey enabled flag to the live service
        GlobalHotkeyService hk = EyeReminderApp.getHotkeyService();
        if (hk != null) {
            if (snap.dimmerHotkeysEnabled() && !hk.isEnabled())
                hk.start();
            else if (!snap.dimmerHotkeysEnabled() && hk.isEnabled())
                hk.stop();
        }

        // ── Focus session controls ────────────────────────────────────────────
        focusWorkSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(5, 90, snap.focusWorkMinutes()));
        focusBreakSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 30, snap.focusBreakMinutes()));
        focusWorkSpinner.setEditable(true);
        focusBreakSpinner.setEditable(true);
        EyeReminderApp.getFocusSession().resetCountIfNewDay();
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
            if (!settingPreset) {
                suppressPresetListener = true;
                presetComboBox.setValue(ScreenFilterPreset.CUSTOM.getName());
                suppressPresetListener = false;
            }
            saveDimmerPrefs();
        });
        warmthSlider.valueProperty().addListener((_, _, newVal) -> {
            ScreenDimmer d = EyeReminderApp.getScreenDimmer();
            if (d != null) {
                d.setWarmth(newVal.intValue());
                d.applyNow();
            }
            if (!settingPreset) {
                suppressPresetListener = true;
                presetComboBox.setValue(ScreenFilterPreset.CUSTOM.getName());
                suppressPresetListener = false;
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
        presetComboBox.setOnAction(_ -> {
            if (suppressPresetListener)
                return;
            String selected = presetComboBox.getValue();
            if (selected == null)
                return;
            ScreenFilterPreset preset = ScreenFilterPreset.byName(selected);
            if (!preset.isCustom()) {
                settingPreset = true;
                brightnessSlider.setValue(preset.getBrightness());
                warmthSlider.setValue(preset.getWarmth());
                ScreenDimmer d = EyeReminderApp.getScreenDimmer();
                if (d != null) {
                    d.setBrightness(preset.getBrightness());
                    d.setWarmth(preset.getWarmth());
                    d.applyNow();
                }
                settingPreset = false;
            }
            EyeReminderApp.syncPreset(selected);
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
                EyeReminderApp.getFocusSession().resetCountIfNewDay();
                ActivityTracker.snapshotHour(EyeReminderApp.getReminder().getCount(),
                        EyeReminderApp.getStandUpReminder().getCount(),
                        EyeReminderApp.getFocusSession().getBlocksCompleted());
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

    /**
     * Called from {@link EyeReminderApp#syncPreset(String)} via
     * {@code Platform.runLater} when a preset is selected from the tray menu.
     * Updates the panel ComboBox without triggering the action listener.
     */
    public static void setActivePreset(String name) {
        StatusMenuController ctrl = instance;
        if (ctrl != null) {
            ctrl.suppressPresetListener = true;
            ctrl.presetComboBox.setValue(name);
            ctrl.suppressPresetListener = false;
        }
    }

    /**
     * Refreshes the exemption {@link ListView} from the prefs backing store.
     * Safe to call from any thread; must be invoked on the JavaFX Application
     * Thread
     * (use {@code Platform.runLater} when calling from AWT/background threads).
     *
     * <p>
     * Needed because the tray and status panel each hold a separate
     * {@link AppExemptionList} instance over the same prefs node. When the tray
     * mutates the backing store, this method forces the panel's view to reflect
     * the updated list without requiring a full controller reload.
     */
    public static void refreshExemptionListFromPrefs() {
        StatusMenuController ctrl = instance;
        if (ctrl != null) {
            ctrl.refreshExemptionList();
        }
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
        EyeReminderApp.getStandUpReminder().resetCountIfNewDay();
        standUpCountText.setText(String.valueOf(EyeReminderApp.getStandUpReminder().getCount()));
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
        int breaksGoal = StatusMenuPresenter.computeBreaksGoal(breakInterval);
        int suGoal = StatusMenuPresenter.computeStandUpGoal(
                standUpEnabledCheckBox.isSelected(), suInterval);
        FocusSession fs = EyeReminderApp.getFocusSession();
        int focusMin = StatusMenuPresenter.computeFocusMinutes(
                fs.getBlocksCompleted(), fs.getWorkMinutes(),
                fs.getRemainingSeconds(), fs.getState());
        long nextMs = EyeReminderApp.getReminder().getRemainder();
        return new TodaySummaryData(
                EyeReminderApp.getReminder().getCount(), breaksGoal,
                EyeReminderApp.getStandUpReminder().getCount(), suGoal,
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

    /**
     * Formats a millisecond duration into a human-readable countdown string.
     * Delegates to {@link StatusMenuPresenter#formatTime}.
     */
    public static String formatTime(long millis) {
        return StatusMenuPresenter.formatTime(millis);
    }

    // ── Config persistence (java.util.prefs) ──────────────────────────────────

    /** Saves current UI settings into the active profile node. */
    private void saveActiveProfile() {
        String profileName = AppPrefs.activeProfileName();
        StatusMenuPrefsAdapter.saveEyeBreak(profileName,
                silentNotificationsCheckBox.isSelected(),
                intervalSpinner.getValue(),
                EyeReminderApp.getReminder().getCount(),
                java.time.LocalDate.now().toString(),
                soundPathField.getText().trim());
        StatusMenuPrefsAdapter.saveStandUp(profileName,
                standUpEnabledCheckBox.isSelected(),
                standUpIntervalSpinner.getValue(),
                EyeReminderApp.getStandUpReminder().getCount(),
                java.time.LocalDate.now().toString(),
                standUpSoundPathField.getText().trim());
        StatusMenuPrefsAdapter.saveWorkHours(profileName,
                workHoursEnabledCheckBox.isSelected(),
                workHoursStartField.getText().trim(),
                workHoursEndField.getText().trim());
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
        focusBlocksText.setText(String.valueOf(EyeReminderApp.getFocusSession().getBlocksCompleted()));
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
        StatusMenuPrefsAdapter.saveFocus(
                AppPrefs.activeProfileName(),
                focusWorkSpinner.getValue(),
                focusBreakSpinner.getValue(),
                EyeReminderApp.getFocusSession().getBlocksCompleted(),
                java.time.LocalDate.now().toString());
    }

    private void saveDimmerPrefs() {
        StatusMenuPrefsAdapter.saveDimmer(
                AppPrefs.activeProfileName(),
                dimmerEnabledCheckBox.isSelected(),
                (int) brightnessSlider.getValue(),
                (int) warmthSlider.getValue(),
                dimmerSunriseField.getText().trim(),
                dimmerSunsetField.getText().trim(),
                dimmerNightStartField.getText().trim(),
                labelToSteps(transitionSpeedComboBox.getValue()),
                dimmerHotkeysCheckBox.isSelected(),
                dimmerSoftwareCursorCheckBox.isSelected(),
                dimmerDisableFullscreenCheckBox.isSelected(),
                presetComboBox.getValue() != null ? presetComboBox.getValue() : ScreenFilterPreset.CUSTOM.getName());
    }

    private void saveBedtimePrefs() {
        StatusMenuPrefsAdapter.saveBedtime(
                AppPrefs.activeProfileName(),
                bedtimeEnabledCheckBox.isSelected(),
                bedtimeField.getText().trim());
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

    /** Delegates to {@link StatusMenuPresenter#labelToSteps}. */
    private static int labelToSteps(String label) {
        return StatusMenuPresenter.labelToSteps(label);
    }

    /** Delegates to {@link StatusMenuPresenter#stepsToLabel}. */
    private static String stepsToLabel(int steps) {
        return StatusMenuPresenter.stepsToLabel(steps);
    }

    private void setDimmerControlsDisabled(boolean disabled) {
        presetComboBox.setDisable(disabled);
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
    public static int loadSavedInterval() {
        return clamp(AppPrefs.profile(AppPrefs.activeProfileName())
                .getInt(AppPrefs.KEY_INTERVAL, 20), 5, 120);
    }

    /** Called from Reminder on a non-FX thread — loads the silent flag only. */
    static void loadState() {
        isChecked = AppPrefs.profile(AppPrefs.activeProfileName())
                .getBoolean(AppPrefs.KEY_SILENT, false);
    }

    /** Delegates to {@link StatusMenuPresenter#clamp}. */
    private static int clamp(int v, int min, int max) {
        return StatusMenuPresenter.clamp(v, min, max);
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
        if (EyeReminderApp.getReminder() == null)
            return; // guard: app not yet fully started
        StatusMenuPrefsAdapter.ProfileSnapshot snap = StatusMenuPrefsAdapter.loadProfile(name);
        silentNotificationsCheckBox.setSelected(snap.silent());
        isChecked = snap.silent();
        intervalSpinner.getValueFactory().setValue(snap.interval());
        EyeReminderApp.getReminder().setIntervalMinutes(snap.interval());
        EyeReminderApp.getReminder().startReminder();
        standUpEnabledCheckBox.setSelected(snap.standUpEnabled());
        standUpIntervalSpinner.getValueFactory().setValue(snap.standUpInterval());
        standUpIntervalSpinner.setDisable(!snap.standUpEnabled());
        standUpSoundPathField.setText(snap.standUpSound());
        standUpSoundPathField.setDisable(!snap.standUpEnabled());
        EyeReminderApp.getStandUpReminder().setEnabled(snap.standUpEnabled());
        EyeReminderApp.getStandUpReminder().setIntervalMinutes(snap.standUpInterval());
        if (snap.standUpEnabled())
            EyeReminderApp.getStandUpReminder().start();
        else
            EyeReminderApp.getStandUpReminder().stop();

        // Restore dimmer settings for this profile
        dimmerEnabledCheckBox.setSelected(snap.dimmerEnabled());
        brightnessSlider.setValue(snap.dimmerBrightness());
        warmthSlider.setValue(snap.dimmerWarmth());
        dimmerSunriseField.setText(snap.dimmerSunrise());
        dimmerSunsetField.setText(snap.dimmerSunset());
        dimmerNightStartField.setText(snap.dimmerNightStart());
        transitionSpeedComboBox.setValue(stepsToLabel(snap.dimmerTransitionSteps()));
        suppressPresetListener = true;
        presetComboBox.setValue(snap.activePreset());
        suppressPresetListener = false;
        setDimmerControlsDisabled(!snap.dimmerEnabled());
        dimmerHotkeysCheckBox.setSelected(snap.dimmerHotkeysEnabled());
        dimmerDisableFullscreenCheckBox.setSelected(snap.dimmerDisableFullscreen());
        ScreenDimmer dim = EyeReminderApp.getScreenDimmer();
        if (dim != null) {
            dim.setEnabled(snap.dimmerEnabled());
            dim.setBrightness(snap.dimmerBrightness());
            dim.setWarmth(snap.dimmerWarmth());
            dim.setTransitionSteps(snap.dimmerTransitionSteps());
            dim.setTimes(
                    ScreenDimmer.parseTime(dimmerSunriseField.getText(), java.time.LocalTime.of(6, 0)),
                    ScreenDimmer.parseTime(dimmerSunsetField.getText(), java.time.LocalTime.of(20, 0)),
                    ScreenDimmer.parseTime(dimmerNightStartField.getText(), java.time.LocalTime.of(22, 0)));
            dim.setDisableForFullscreen(snap.dimmerDisableFullscreen());
            if (snap.dimmerEnabled())
                dim.start();
            else
                dim.stop();
        }
        GlobalHotkeyService hk = EyeReminderApp.getHotkeyService();
        if (hk != null) {
            if (snap.dimmerHotkeysEnabled() && !hk.isEnabled())
                hk.start();
            else if (!snap.dimmerHotkeysEnabled() && hk.isEnabled())
                hk.stop();
        }

        // Restore bedtime settings for this profile
        bedtimeEnabledCheckBox.setSelected(snap.bedtimeEnabled());
        bedtimeField.setDisable(!snap.bedtimeEnabled());
        bedtimeField.setText(snap.bedtimeTime());
        BedtimeChecker.setEnabled(snap.bedtimeEnabled());
        BedtimeChecker.setBedtimeString(snap.bedtimeTime());

        // Restore software cursor for this profile
        dimmerSoftwareCursorCheckBox.setSelected(snap.dimmerSoftwareCursor());
        ScreenDimmer sdDim = EyeReminderApp.getScreenDimmer();
        if (sdDim != null)
            sdDim.setSoftwareCursor(snap.dimmerSoftwareCursor());

        // Restore focus settings for this profile
        focusWorkSpinner.getValueFactory().setValue(snap.focusWorkMinutes());
        focusBreakSpinner.getValueFactory().setValue(snap.focusBreakMinutes());
        EyeReminderApp.getFocusSession().setBlocksCompleted(
                snap.focusBlocksCount(),
                snap.focusBlocksDate());
        EyeReminderApp.getFocusSession().resetCountIfNewDay();
        EyeReminderApp.getFocusSession().setWorkMinutes(snap.focusWorkMinutes());
        EyeReminderApp.getFocusSession().setBreakMinutes(snap.focusBreakMinutes());
        updateFocusDisplay();
        refreshExemptionList();

        // Restore work hours gate for this profile
        workHoursEnabledCheckBox.setSelected(snap.workHoursEnabled());
        workHoursStartField.setText(snap.workHoursStart());
        workHoursEndField.setText(snap.workHoursEnd());
        workHoursStartField.setDisable(!snap.workHoursEnabled());
        workHoursEndField.setDisable(!snap.workHoursEnabled());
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
            LOG.log(Level.WARNING, "Settings export failed", e);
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
            LOG.log(Level.WARNING, "Settings import failed", e);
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
