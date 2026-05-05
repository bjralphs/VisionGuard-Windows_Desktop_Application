package com.example.eye_reminder_system;

import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinUser;

import java.awt.TrayIcon;
import java.util.logging.Logger;

/**
 * Registers system-wide (global) hotkeys via the Windows {@code RegisterHotKey}
 * API
 * (JNA {@link User32}) and dispatches them to the {@link ScreenDimmer}.
 *
 * <p>
 * Hotkeys registered:
 * <ul>
 * <li>{@code Alt+PgUp} — brightness +5 %</li>
 * <li>{@code Alt+PgDn} — brightness −5 %</li>
 * <li>{@code Alt+Shift+PgUp} — warmth +5 %</li>
 * <li>{@code Alt+Shift+PgDn} — warmth −5 %</li>
 * <li>{@code Alt+End} — toggle dimmer on/off</li>
 * </ul>
 *
 * <p>
 * The registration and {@code PeekMessage} loop run on a dedicated daemon
 * thread ({@code vg-hotkeys}) so the JVM message queue is polled correctly on
 * the same OS thread that called {@code RegisterHotKey}.
 */
public final class GlobalHotkeyService {

    private static final Logger LOG = Logger.getLogger(GlobalHotkeyService.class.getName());

    // ── Hotkey IDs (unique application-local integers) ────────────────────────
    static final int HK_BRIGHTNESS_UP = 1;
    static final int HK_BRIGHTNESS_DOWN = 2;
    static final int HK_WARMTH_UP = 3;
    static final int HK_WARMTH_DOWN = 4;
    static final int HK_TOGGLE = 5;

    // ── Windows constants ─────────────────────────────────────────────────────
    private static final int MOD_ALT = 0x0001;
    private static final int MOD_SHIFT = 0x0004;
    /** Prevents auto-repeat messages while a key is held. */
    private static final int MOD_NOREPEAT = 0x4000;

    private static final int VK_PRIOR = 0x21; // Page Up
    private static final int VK_NEXT = 0x22; // Page Down
    private static final int VK_END = 0x23;

    private static final int WM_HOTKEY = 0x0312;
    private static final int PM_REMOVE = 1;

    // ── State ─────────────────────────────────────────────────────────────────
    private volatile boolean running = false;
    private volatile boolean enabled = false;
    private Thread listenerThread;

    // ── Public API ────────────────────────────────────────────────────────────

    /** Returns {@code true} if the hotkey listener is currently active. */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Starts the hotkey listener thread. No-op if already running.
     * If JNA or {@code RegisterHotKey} fails, logs a WARNING and returns silently
     * so the rest of the application is unaffected.
     */
    public void start() {
        if (running)
            return;
        enabled = true;
        running = true;
        listenerThread = new Thread(this::runLoop, "vg-hotkeys");
        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    /**
     * Stops the listener thread and unregisters all hotkeys.
     * Safe to call even if the service was never started.
     */
    public void stop() {
        running = false;
        enabled = false;
        if (listenerThread != null) {
            listenerThread.interrupt();
            listenerThread = null;
        }
    }

    // ── Private implementation ────────────────────────────────────────────────

    private void runLoop() {
        try {
            User32 u32 = User32.INSTANCE;
            boolean ok = u32.RegisterHotKey(null, HK_BRIGHTNESS_UP, MOD_ALT | MOD_NOREPEAT, VK_PRIOR);
            ok &= u32.RegisterHotKey(null, HK_BRIGHTNESS_DOWN, MOD_ALT | MOD_NOREPEAT, VK_NEXT);
            ok &= u32.RegisterHotKey(null, HK_WARMTH_UP, MOD_ALT | MOD_SHIFT | MOD_NOREPEAT, VK_PRIOR);
            ok &= u32.RegisterHotKey(null, HK_WARMTH_DOWN, MOD_ALT | MOD_SHIFT | MOD_NOREPEAT, VK_NEXT);
            ok &= u32.RegisterHotKey(null, HK_TOGGLE, MOD_ALT | MOD_NOREPEAT, VK_END);

            if (!ok) {
                LOG.warning("VisionGuard: one or more hotkeys could not be registered "
                        + "(key already claimed by another application). "
                        + "Disable another app's hotkeys and restart VisionGuard.");
            }

            WinUser.MSG msg = new WinUser.MSG();
            while (running && !Thread.currentThread().isInterrupted()) {
                if (User32.INSTANCE.PeekMessage(msg, null, WM_HOTKEY, WM_HOTKEY, PM_REMOVE)) {
                    dispatch(msg.wParam.intValue());
                }
                Thread.sleep(50);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            LOG.warning("VisionGuard: global hotkey service error — " + e.getMessage()
                    + ". Hotkeys will be unavailable.");
            running = false;
            enabled = false;
            return;
        }

        // Unregister on clean exit
        try {
            User32 u32 = User32.INSTANCE;
            u32.UnregisterHotKey(null, HK_BRIGHTNESS_UP);
            u32.UnregisterHotKey(null, HK_BRIGHTNESS_DOWN);
            u32.UnregisterHotKey(null, HK_WARMTH_UP);
            u32.UnregisterHotKey(null, HK_WARMTH_DOWN);
            u32.UnregisterHotKey(null, HK_TOGGLE);
        } catch (Exception e) {
            LOG.warning("VisionGuard: error unregistering hotkeys — " + e.getMessage());
        }
    }

    private void dispatch(int id) {
        ScreenDimmer d = EyeReminderApp.getScreenDimmer();
        if (d == null)
            return;
        applyAdjustment(id, d);
        if (id == HK_TOGGLE) {
            // Toggle was already applied by applyAdjustment; start or stop accordingly
            if (d.isEnabled()) {
                d.start();
            } else {
                d.stop();
            }
            // Tray balloon so the user knows the current state
            TrayIcon ti = EyeReminderApp.getTrayIcon();
            if (ti != null) {
                ti.displayMessage("VisionGuard",
                        d.isEnabled() ? "Screen dimmer enabled" : "Screen dimmer disabled",
                        TrayIcon.MessageType.INFO);
            }
        } else {
            d.applyNow();
        }
    }

    /**
     * Applies the state-only part of a hotkey action to the given dimmer.
     * Package-private so tests can call it without needing a live JavaFX
     * environment.
     */
    static void applyAdjustment(int id, ScreenDimmer d) {
        switch (id) {
            case HK_BRIGHTNESS_UP -> d.setBrightness(d.getBrightness() + 5);
            case HK_BRIGHTNESS_DOWN -> d.setBrightness(d.getBrightness() - 5);
            case HK_WARMTH_UP -> d.setWarmth(d.getWarmth() + 5);
            case HK_WARMTH_DOWN -> d.setWarmth(d.getWarmth() - 5);
            case HK_TOGGLE -> d.setEnabled(!d.isEnabled());
        }
        java.util.prefs.Preferences prof = AppPrefs.profile(AppPrefs.activeProfileName());
        prof.putInt(AppPrefs.KEY_DIMMER_BRIGHTNESS, d.getBrightness());
        prof.putInt(AppPrefs.KEY_DIMMER_WARMTH, d.getWarmth());
        prof.putBoolean(AppPrefs.KEY_DIMMER_ENABLED, d.isEnabled());
        // Brightness/warmth hotkeys override the current preset; persist the name
        // so the status panel shows "Custom" (not the stale built-in name) after
        // restart.
        if (id != HK_TOGGLE) {
            prof.put(AppPrefs.KEY_ACTIVE_PRESET, ScreenFilterPreset.CUSTOM.getName());
        }
    }
}
