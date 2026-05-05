package com.example.eye_reminder_system;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;
import java.awt.MenuItem;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.BindException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.LocalTime;
import java.util.logging.Level;
import java.util.logging.Logger;

public class EyeReminderApp extends Application {

    private static final Logger LOG = Logger.getLogger(EyeReminderApp.class.getName());

    private static final String ICON_PATH = "icon-16.png";

    /**
     * Loopback port used as a single-instance lock.
     * If this port is already bound when {@link #main} is invoked, another
     * VisionGuard process is running and this instance exits immediately.
     */
    static final int INSTANCE_PORT = 47247;

    /** Holds the lock socket open for the lifetime of the process. */
    private static ServerSocket instanceLock;

    private static TrayIcon trayIcon;

    private static GlobalHotkeyService hotkeyService;

    private static volatile boolean isPaused = false;

    private static Reminder remind;
    private static StandUpReminder standUpRemind;
    private static ScreenDimmer screenDimmer;
    private static FocusSession focusSession;

    /** Tray icon image variants for the state badge. */
    private static java.awt.Image normalIcon;
    private static java.awt.Image warmIcon;
    private static java.awt.Image offIcon;

    /**
     * Preset menu items inside the Screen Filter submenu (one per built-in preset).
     */
    private static MenuItem[] presetTrayItems;

    /** App-exemption submenu — rebuilt whenever the list changes. */
    private static PopupMenu appExemptMenu;
    /** App-exemption list shared between the tray and the ScreenDimmer. */
    private static AppExemptionList aelForTray;

    // Setter method to alter the value of isPaused
    public static void setIsPaused(boolean value) {
        isPaused = value;
    }

    // Getter method to retrieve the value of isPaused (optional)
    public static boolean isPaused() {
        return isPaused;
    }

    public static Reminder getReminder() {
        return remind;
    }

    public static StandUpReminder getStandUpReminder() {
        return standUpRemind;
    }

    public static ScreenDimmer getScreenDimmer() {
        return screenDimmer;
    }

    public static TrayIcon getTrayIcon() {
        return trayIcon;
    }

    public static GlobalHotkeyService getHotkeyService() {
        return hotkeyService;
    }

    public static FocusSession getFocusSession() {
        return focusSession;
    }

    // ── Screen-filter preset / badge helpers ──────────────────────────────────

    /**
     * Rebuilds the "Disable When Using\u2026" tray submenu from the current
     * {@link AppExemptionList}. Safe to call from any thread.
     */
    public static void rebuildAppExemptTrayMenu() {
        if (appExemptMenu == null || aelForTray == null)
            return;
        while (appExemptMenu.getItemCount() > 0)
            appExemptMenu.remove(0);
        String activeApp = screenDimmer != null ? screenDimmer.getActivePauseApp() : null;
        for (AppExemption ex : aelForTray.getAll()) {
            boolean active = ex.exe().equals(activeApp);
            MenuItem exItem = new MenuItem(active ? "\u2713 " + ex.label() : ex.label());
            exItem.addActionListener(_ -> {
                aelForTray.remove(ex.exe());
                if (screenDimmer != null)
                    screenDimmer.resumeFromApp();
                rebuildAppExemptTrayMenu();
            });
            appExemptMenu.add(exItem);
        }
        appExemptMenu.add(new MenuItem("-"));
        MenuItem addCurItem = new MenuItem("Add current app\u2026");
        addCurItem.addActionListener(_ -> {
            String exe = ForegroundAppDetector.getForegroundExeName();
            if (exe != null && !exe.isBlank()) {
                String label = exe.replaceAll("(?i)\\.exe$", "");
                aelForTray.add(exe, label.isBlank() ? exe : label);
                if (screenDimmer != null)
                    screenDimmer.setExemptionList(aelForTray);
                rebuildAppExemptTrayMenu();
            }
        });
        appExemptMenu.add(addCurItem);
        // Keep the status-panel exemption ListView in sync with tray-side mutations.
        // AppExemptionList.getAll() reads from the prefs backing store on every call,
        // so refreshing the controller's view is sufficient regardless of which
        // AppExemptionList instance last wrote the change.
        javafx.application.Platform.runLater(StatusMenuController::refreshExemptionListFromPrefs);
    }

    /**
     * Synchronises the active preset name: updates tray menu checkmarks and
     * refreshes the tray icon badge to reflect the new state.
     * Safe to call from any thread (all AWT operations are thread-safe).
     *
     * @param activeName preset display name, e.g. "Night" or "Custom"
     */
    public static void syncPreset(String activeName) {
        updatePresetCheckmarks(activeName);
        updateTrayIconBadge();
        Platform.runLater(() -> StatusMenuController.setActivePreset(activeName));
    }

    /**
     * Updates the tray icon to one of three variants:
     * <ul>
     * <li><b>off icon</b> — dimmer disabled or null</li>
     * <li><b>warm icon</b> — dimmer enabled and warmth &gt; 40</li>
     * <li><b>normal icon</b> — dimmer enabled, warmth ≤ 40</li>
     * </ul>
     * Safe to call from any thread.
     */
    public static void updateTrayIconBadge() {
        if (trayIcon == null)
            return;
        java.awt.Image icon;
        if (screenDimmer == null || !screenDimmer.isEnabled()) {
            icon = (offIcon != null) ? offIcon : normalIcon;
        } else if (screenDimmer.getWarmth() > 40) {
            icon = (warmIcon != null) ? warmIcon : normalIcon;
        } else {
            icon = normalIcon;
        }
        if (icon != null)
            trayIcon.setImage(icon);
    }

    /**
     * Returns the number of minutes from {@code now} until the next
     * occurrence of {@code sunrise} (wraps to the following day if sunrise
     * has already passed today).
     *
     * <p>
     * Package-private for unit testing.
     */
    static long minutesUntilSunrise(LocalTime now, LocalTime sunrise) {
        long minutes = java.time.Duration.between(now, sunrise).toMinutes();
        if (minutes <= 0)
            minutes += 24L * 60;
        return minutes;
    }

    /** Updates the checkmark prefix on each preset tray item. */
    private static void updatePresetCheckmarks(String activeName) {
        if (presetTrayItems == null)
            return;
        for (MenuItem item : presetTrayItems) {
            String base = item.getLabel();
            if (base.startsWith("\u2713 "))
                base = base.substring(2);
            updateCheckMark(item, base.equals(activeName));
        }
    }

    /**
     * Creates a tinted copy of {@code base} by compositing a solid colour
     * at the given alpha over the original pixels using
     * {@link AlphaComposite#SRC_ATOP}.
     */
    private static java.awt.Image createTintedIcon(BufferedImage base,
            Color tint, float tintAlpha) {
        BufferedImage result = new BufferedImage(
                base.getWidth(), base.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = result.createGraphics();
        g.drawImage(base, 0, 0, null);
        g.setComposite(AlphaComposite.SrcAtop.derive(tintAlpha));
        g.setColor(tint);
        g.fillRect(0, 0, result.getWidth(), result.getHeight());
        g.dispose();
        return result;
    }

    private static void updateCheckMark(MenuItem parent, boolean checked) {
        String label = parent.getLabel();
        if (checked && !label.startsWith("✓ ")) {
            parent.setLabel("✓ " + label);

        } else if (!checked && label.startsWith("✓ ")) {
            parent.setLabel(label.substring(2));
        }
    }

    public static void main(String[] args) {
        // Single-instance guard: try to bind a loopback server socket.
        // BindException → another VisionGuard is already running; exit cleanly.
        // Any other exception → unexpected failure (permissions, port stolen by
        // an unrelated process); log a warning so the user can diagnose, then exit.
        try {
            instanceLock = new ServerSocket(INSTANCE_PORT, 1, InetAddress.getLoopbackAddress());
            instanceLock.setReuseAddress(false);
        } catch (BindException e) {
            Logger.getLogger(EyeReminderApp.class.getName())
                    .info("VisionGuard is already running (port " + INSTANCE_PORT
                            + " in use) — signalling running instance to come to front.");
            notifyRunningInstance();
            System.exit(0);
        } catch (Exception e) {
            Logger.getLogger(EyeReminderApp.class.getName())
                    .warning("Single-instance guard failed unexpectedly on port "
                            + INSTANCE_PORT + ": " + e.getMessage()
                            + " — this instance will exit.");
            System.exit(0);
        }
        // Safety-net: release the lock socket on unclean exits (kill signal, etc.)
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                if (instanceLock != null && !instanceLock.isClosed())
                    instanceLock.close();
            } catch (Exception ignored) {
            }
        }, "vg-shutdown"));
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) throws Exception {
        if (!SystemTray.isSupported()) {
            LOG.warning("SystemTray is not supported");
            Platform.exit();
        }
        createTrayIcon(primaryStage); // Add to Tray Icon
        Platform.setImplicitExit(false);

        // Register visionguard-snooze: URI scheme so toast action buttons work (Windows
        // only)
        SnoozeSignalHandler.registerProtocol();

        remind = new Reminder();
        remind.setIntervalMinutes(StatusMenuController.loadSavedInterval());
        remind.startReminder();

        // Stand-up reminder — load saved settings and start if enabled
        standUpRemind = new StandUpReminder();
        java.util.prefs.Preferences prof = AppPrefs.profile(AppPrefs.activeProfileName());
        boolean suEnabled = prof.getBoolean(AppPrefs.KEY_STANDUP_ENABLED, true);
        int suInterval = prof.getInt(AppPrefs.KEY_STANDUP_INTERVAL, 60);
        standUpRemind.setEnabled(suEnabled);
        standUpRemind.setIntervalMinutes(Math.max(15, Math.min(120, suInterval)));
        standUpRemind.start();

        // Screen dimmer — load saved settings and start if enabled
        screenDimmer = new ScreenDimmer();
        boolean dimEnabled = prof.getBoolean(AppPrefs.KEY_DIMMER_ENABLED, false);
        int dimBrightness = prof.getInt(AppPrefs.KEY_DIMMER_BRIGHTNESS, 100);
        int dimWarmth = prof.getInt(AppPrefs.KEY_DIMMER_WARMTH, 30);
        screenDimmer.setEnabled(dimEnabled);
        screenDimmer.setBrightness(dimBrightness);
        screenDimmer.setWarmth(dimWarmth);
        screenDimmer.setTimes(
                ScreenDimmer.parseTime(prof.get(AppPrefs.KEY_DIMMER_SUNRISE, "06:00"),
                        java.time.LocalTime.of(6, 0)),
                ScreenDimmer.parseTime(prof.get(AppPrefs.KEY_DIMMER_SUNSET, "20:00"),
                        java.time.LocalTime.of(20, 0)),
                ScreenDimmer.parseTime(prof.get(AppPrefs.KEY_DIMMER_NIGHT_START, "22:00"),
                        java.time.LocalTime.of(22, 0)));
        screenDimmer.start();

        // v8.2 Smart-Disable — wire fullscreen flag and exemption list
        boolean dimDisableFs = prof.getBoolean(AppPrefs.KEY_DIMMER_DISABLE_FULLSCREEN, false);
        screenDimmer.setDisableForFullscreen(dimDisableFs);
        screenDimmer.setExemptionList(
                new AppExemptionList(AppPrefs.root().node(AppExemptionList.NODE_NAME)));

        // Focus session — load saved durations (session state is not persisted)
        focusSession = new FocusSession();
        focusSession.setWorkMinutes(prof.getInt(AppPrefs.KEY_FOCUS_WORK_MINUTES, 25));
        focusSession.setBreakMinutes(prof.getInt(AppPrefs.KEY_FOCUS_BREAK_MINUTES, 5));
        focusSession.setBlocksCompleted(
                prof.getInt(AppPrefs.KEY_FOCUS_BLOCKS_COUNT, 0),
                prof.get(AppPrefs.KEY_FOCUS_BLOCKS_DATE, ""));
        focusSession.resetCountIfNewDay();

        // Global hotkeys — start if enabled in the active profile
        hotkeyService = new GlobalHotkeyService();
        if (prof.getBoolean(AppPrefs.KEY_DIMMER_HOTKEYS_ENABLED, true)) {
            hotkeyService.start();
        }

        // Bedtime reminder — start the background checker if enabled
        boolean btEnabled = prof.getBoolean(AppPrefs.KEY_BEDTIME_ENABLED, false);
        String btTime = prof.get(AppPrefs.KEY_BEDTIME_TIME, "22:30");
        BedtimeChecker.setEnabled(btEnabled);
        BedtimeChecker.setBedtimeString(btTime);
        // Do NOT start BedtimeChecker here — tray icon is not yet created and
        // notifications cannot be shown. createTrayIcon() calls start(trayIcon)
        // once the tray is ready.

        // Listen for signals from subsequently-launched VisionGuard processes
        // (bring-to-front on second launch).
        startBringToFrontListener();
    }

    /**
     * Signals the already-running VisionGuard instance to bring its status
     * window to the front. Called from {@link #main} when a second launch is
     * detected (i.e. {@link #INSTANCE_PORT} is already bound).
     *
     * <p>
     * Connects to the loopback server socket held by the running instance,
     * writes the one-byte {@code SHOW_SIGNAL} (value {@code 1}), then returns.
     * If the connection fails (e.g. the running instance has not yet started
     * its listener), the failure is logged at INFO level and this method
     * returns normally — the caller will still call {@link System#exit}.
     */
    static void notifyRunningInstance() {
        try (java.net.Socket sock = new java.net.Socket()) {
            sock.connect(
                    new java.net.InetSocketAddress(InetAddress.getLoopbackAddress(), INSTANCE_PORT),
                    500 /* ms timeout */);
            sock.getOutputStream().write(1);
        } catch (Exception e) {
            LOG.info("Could not signal running instance: " + e.getMessage());
        }
    }

    /**
     * Starts a daemon thread that accepts one-byte SHOW signals from
     * subsequently-launched VisionGuard processes and brings the status window
     * to the front on the JavaFX Application Thread.
     *
     * <p>
     * Must be called from {@link #start} after the JavaFX runtime is
     * initialised so that {@link StatusMenu#getInstance()} can safely create
     * the window.
     *
     * <p>
     * The thread exits cleanly when {@link #instanceLock} is closed
     * during application shutdown.
     */
    private static void startBringToFrontListener() {
        Thread t = new Thread(() -> {
            while (instanceLock != null && !instanceLock.isClosed()) {
                try {
                    try (java.net.Socket client = instanceLock.accept()) {
                        int signal = client.getInputStream().read();
                        if (signal == 1) {
                            Platform.runLater(() -> StatusMenu.getInstance().show());
                        }
                    }
                } catch (java.net.SocketException e) {
                    // Socket closed during shutdown — expected exit path
                    break;
                } catch (Exception e) {
                    LOG.warning("Bring-to-front listener error: " + e.getMessage());
                }
            }
        }, "vg-instance-listener");
        t.setDaemon(true);
        t.start();
    }

    private void createTrayIcon(final Stage stage) {
        Platform.runLater(() -> {
            stage.setIconified(true);

            final SystemTray tray = SystemTray.getSystemTray();

            Image image = Toolkit.getDefaultToolkit().getImage(getClass().getClassLoader().getResource(ICON_PATH));
            trayIcon = new TrayIcon(image);

            // Load icon variants for the state badge
            normalIcon = image;
            try (var stream = getClass().getClassLoader().getResourceAsStream(ICON_PATH)) {
                if (stream != null) {
                    BufferedImage base = javax.imageio.ImageIO.read(stream);
                    if (base != null) {
                        normalIcon = base;
                        warmIcon = createTintedIcon(base, new Color(255, 140, 30), 0.55f);
                        offIcon = createTintedIcon(base, new Color(50, 50, 50), 0.65f);
                    }
                }
            } catch (IOException ignored) {
                /* keep normalIcon = original image */ }

            StatusMenuController.statusProperty().addListener((_, _, newValue) -> {
                String formattedTime = StatusMenuController.formatTime(newValue.longValue());
                trayIcon.setToolTip("VisionGuard - " + formattedTime);
            });

            // Create the AWT popup menu and its menu items
            PopupMenu popup = new PopupMenu();
            MenuItem aboutItem = new MenuItem("About VisionGuard");
            MenuItem historyItem = new MenuItem("View Wellness History");
            historyItem.addActionListener(_ -> Platform.runLater(() -> HistoryWindow.getInstance().show()));
            MenuItem separator = new MenuItem("-");
            MenuItem enableItem = new MenuItem("Enable");
            PopupMenu disableMenu = new PopupMenu("Disable"); // Disable Menu

            enableItem.addActionListener(_ -> {
                updateCheckMark(enableItem, true);
                updateCheckMark(disableMenu, false);
                remind.resetTimer();

            });
            MenuItem oneHourItem = new MenuItem("Disable for 1 hour");
            oneHourItem.addActionListener(_ -> {
                updateCheckMark(enableItem, false);
                updateCheckMark(disableMenu, true);
                remind.snoozeForHours(1);
            });
            disableMenu.add(oneHourItem);
            MenuItem twoHourItem = new MenuItem("Disable for 2 hours");
            twoHourItem.addActionListener(_ -> {
                updateCheckMark(enableItem, false);
                updateCheckMark(disableMenu, true);
                remind.snoozeForHours(2);
            });
            disableMenu.add(twoHourItem);
            MenuItem threeHourItem = new MenuItem("Disable for 3 hours");
            threeHourItem.addActionListener(_ -> {
                updateCheckMark(enableItem, false);
                updateCheckMark(disableMenu, true);
                remind.snoozeForHours(3);
            });
            disableMenu.add(threeHourItem);
            MenuItem alldayItem = new MenuItem("Disable for rest of day");
            alldayItem.addActionListener(_ -> {
                updateCheckMark(enableItem, false);
                updateCheckMark(disableMenu, true);
                remind.setTimeToEndOfDay();
            });
            disableMenu.add(alldayItem);

            MenuItem separator1 = new MenuItem("-"); // Separator bar
            MenuItem separator2 = new MenuItem("-");
            MenuItem standUpSnoozeItem = new MenuItem("Snooze Stand-Up 15 min");
            standUpSnoozeItem.addActionListener(_ -> standUpRemind.snooze(15));
            MenuItem pauseDimmerItem = new MenuItem("Pause Dimmer 30 min");
            pauseDimmerItem.addActionListener(_ -> {
                if (screenDimmer != null)
                    screenDimmer.pauseFor(30);
            });

            // ── Screen Filter submenu ──────────────────────────────────────────────────
            PopupMenu screenFilterMenu = new PopupMenu("Screen Filter");

            // Preset items (Daytime / Evening / Night / Movie Mode)
            String[] presetNames = { "Daytime", "Evening", "Night", "Movie Mode" };
            presetTrayItems = new MenuItem[presetNames.length];
            String currentPreset = AppPrefs.profile(AppPrefs.activeProfileName())
                    .get(AppPrefs.KEY_ACTIVE_PRESET, "Custom");
            for (int i = 0; i < presetNames.length; i++) {
                String pName = presetNames[i];
                MenuItem pItem = new MenuItem(currentPreset.equals(pName) ? "\u2713 " + pName : pName);
                presetTrayItems[i] = pItem;
                pItem.addActionListener(_ -> {
                    ScreenFilterPreset p = ScreenFilterPreset.byName(pName);
                    if (screenDimmer != null) {
                        screenDimmer.setBrightness(p.getBrightness());
                        screenDimmer.setWarmth(p.getWarmth());
                        screenDimmer.applyNow();
                    }
                    AppPrefs.profile(AppPrefs.activeProfileName()).put(AppPrefs.KEY_ACTIVE_PRESET, pName);
                    syncPreset(pName);
                    StatusMenuController.navigateToSection("screenDimmer"); // keep UI in sync
                });
                screenFilterMenu.add(pItem);
            }

            screenFilterMenu.add(new MenuItem("-"));

            MenuItem warmerItem = new MenuItem("Warmer");
            warmerItem.addActionListener(_ -> {
                if (screenDimmer != null) {
                    screenDimmer.setWarmth(screenDimmer.getWarmth() + 10);
                    screenDimmer.applyNow();
                    AppPrefs.profile(AppPrefs.activeProfileName())
                            .putInt(AppPrefs.KEY_DIMMER_WARMTH, screenDimmer.getWarmth());
                    AppPrefs.profile(AppPrefs.activeProfileName())
                            .put(AppPrefs.KEY_ACTIVE_PRESET, ScreenFilterPreset.CUSTOM.getName());
                    syncPreset("Custom");
                }
            });
            MenuItem coolerItem = new MenuItem("Cooler");
            coolerItem.addActionListener(_ -> {
                if (screenDimmer != null) {
                    screenDimmer.setWarmth(screenDimmer.getWarmth() - 10);
                    screenDimmer.applyNow();
                    AppPrefs.profile(AppPrefs.activeProfileName())
                            .putInt(AppPrefs.KEY_DIMMER_WARMTH, screenDimmer.getWarmth());
                    AppPrefs.profile(AppPrefs.activeProfileName())
                            .put(AppPrefs.KEY_ACTIVE_PRESET, ScreenFilterPreset.CUSTOM.getName());
                    syncPreset("Custom");
                }
            });
            MenuItem brighterItem = new MenuItem("Brighter");
            brighterItem.addActionListener(_ -> {
                if (screenDimmer != null) {
                    screenDimmer.setBrightness(screenDimmer.getBrightness() + 10);
                    screenDimmer.applyNow();
                    AppPrefs.profile(AppPrefs.activeProfileName())
                            .putInt(AppPrefs.KEY_DIMMER_BRIGHTNESS, screenDimmer.getBrightness());
                    AppPrefs.profile(AppPrefs.activeProfileName())
                            .put(AppPrefs.KEY_ACTIVE_PRESET, ScreenFilterPreset.CUSTOM.getName());
                    syncPreset("Custom");
                }
            });
            MenuItem dimmerAdjItem = new MenuItem("Dimmer");
            dimmerAdjItem.addActionListener(_ -> {
                if (screenDimmer != null) {
                    screenDimmer.setBrightness(screenDimmer.getBrightness() - 10);
                    screenDimmer.applyNow();
                    AppPrefs.profile(AppPrefs.activeProfileName())
                            .putInt(AppPrefs.KEY_DIMMER_BRIGHTNESS, screenDimmer.getBrightness());
                    AppPrefs.profile(AppPrefs.activeProfileName())
                            .put(AppPrefs.KEY_ACTIVE_PRESET, ScreenFilterPreset.CUSTOM.getName());
                    syncPreset("Custom");
                }
            });
            screenFilterMenu.add(warmerItem);
            screenFilterMenu.add(coolerItem);
            screenFilterMenu.add(brighterItem);
            screenFilterMenu.add(dimmerAdjItem);

            screenFilterMenu.add(new MenuItem("-"));

            // "Disable Filter for…" sub-submenu
            PopupMenu disableFilterMenu = new PopupMenu("Disable Filter for\u2026");
            MenuItem df30m = new MenuItem("30 minutes");
            df30m.addActionListener(_ -> {
                if (screenDimmer != null)
                    screenDimmer.pauseFor(30);
            });
            MenuItem df1h = new MenuItem("1 hour");
            df1h.addActionListener(_ -> {
                if (screenDimmer != null)
                    screenDimmer.pauseFor(60);
            });
            MenuItem df2h = new MenuItem("2 hours");
            df2h.addActionListener(_ -> {
                if (screenDimmer != null)
                    screenDimmer.pauseFor(120);
            });
            MenuItem dfSunrise = new MenuItem("Until Sunrise");
            dfSunrise.addActionListener(_ -> {
                if (screenDimmer != null) {
                    long mins = minutesUntilSunrise(LocalTime.now(), screenDimmer.getSunrise());
                    screenDimmer.pauseFor((int) Math.max(1, mins));
                }
            });
            disableFilterMenu.add(df30m);
            disableFilterMenu.add(df1h);
            disableFilterMenu.add(df2h);
            disableFilterMenu.add(dfSunrise);
            screenFilterMenu.add(disableFilterMenu);

            // ── App-exemption submenu ──────────────────────────────────────────────────
            appExemptMenu = new PopupMenu("Disable When Using\u2026");
            aelForTray = new AppExemptionList(
                    AppPrefs.root().node(AppExemptionList.NODE_NAME));
            rebuildAppExemptTrayMenu();
            screenFilterMenu.add(appExemptMenu);

            MenuItem filterSettingsItem = new MenuItem("Screen Filter Settings\u2026");
            filterSettingsItem.addActionListener(_ -> Platform.runLater(() -> {
                StatusMenu.getInstance().show();
                StatusMenuController.navigateToSection("screenDimmer");
            }));
            screenFilterMenu.add(filterSettingsItem);

            final MenuItem focusToggleTrayItem = new MenuItem("Start Focus Session");
            focusToggleTrayItem.addActionListener(_ -> {
                if (focusSession.isActive()) {
                    focusSession.stop();
                    focusToggleTrayItem.setLabel("Start Focus Session");
                } else {
                    focusSession.start();
                    focusToggleTrayItem.setLabel("Stop Focus Session");
                }
            });
            MenuItem exitItem = new MenuItem("Exit Program"); // Exit program menu item

            // Add action listeners to the AWT menu items
            aboutItem.addActionListener(_ -> {
                Platform.runLater(() -> {
                    About.getInstance().show();
                });
            });

            // Add action listeners to the AWT EXIT
            exitItem.addActionListener(_ -> Platform.runLater(AppShutdown::exit));

            // INITIALIZE TRAY ICON
            popup.add(aboutItem);
            popup.add(historyItem);
            popup.add(separator); // Add separator
            popup.add(enableItem);
            popup.add(disableMenu);
            popup.add(separator1); // Add separator
            popup.add(standUpSnoozeItem);
            popup.add(pauseDimmerItem);
            popup.add(screenFilterMenu);
            popup.add(focusToggleTrayItem);
            popup.add(separator2);
            popup.add(exitItem);
            trayIcon.setPopupMenu(popup);

            try {
                tray.add(trayIcon);
                StartupTimer.log("tray icon added");
                StartupTimer.warnIfSlow(1500); // NFR: startup ≤ 1.5 s
                StartupTimer.warnIfHeavy(100L * 1024L * 1024L); // NFR: heap ≤ 100 MB
            } catch (AWTException e) {
                LOG.log(Level.WARNING, "Unable to setup tray icon", e);
            }

            // Create a MouseListener for the TrayIcon
            trayIcon.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (e.getButton() == MouseEvent.BUTTON1) { // Left mouse button
                        Platform.runLater(() -> {
                            StatusMenu.getInstance().show();
                        });
                    }
                }
            });

            // Check for a newer release in the background (non-blocking) — skip if user
            // disabled
            if (AppPrefs.root().getBoolean(AppPrefs.KEY_AUTO_UPDATE_ENABLED, true)) {
                UpdateChecker.checkAsync(trayIcon);
            }

            // Good-morning nudge — fires once per launch if yesterday's target was missed
            StartupNudge.checkAndNotify(trayIcon);

            // Restart bedtime checker now that the tray icon is available
            BedtimeChecker.start(trayIcon);
        });
    }
}