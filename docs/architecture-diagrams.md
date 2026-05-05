# Architecture Diagrams — VisionGuard

**Version**: 10.7  
**Date**: May 2026  
**Platform**: Windows Desktop (Java 25 · JavaFX 18.0.2)

---

## 1. High-Level System Architecture

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                          VisionGuard Process (JVM)                              │
│                                                                                 │
│  ┌─────────────────────────────────────────────────────────────────────────┐   │
│  │                      EyeReminderApp (JavaFX Application)                │   │
│  │                      ─────────────────────────────────                  │   │
│  │  • Application lifecycle owner                                          │   │
│  │  • Wires all subsystems on start()                                      │   │
│  │  • Delegates ordered teardown to AppShutdown                            │   │
│  └───────────────────────────────┬─────────────────────────────────────────┘   │
│                                  │ owns / wires                                 │
│          ┌───────────────────────┼──────────────────────────────────┐           │
│          │                       │                                   │           │
│  ┌───────▼──────────┐   ┌────────▼────────┐   ┌────────────────────▼────────┐  │
│  │   SystemTray     │   │   Reminder       │   │      ScreenDimmer           │  │
│  │   (AWT)          │   │   (Timer, 1 s)   │   │  (ScheduledExecutorService) │  │
│  │                  │   │                  │   │                             │  │
│  │ • TrayIcon       │   │ • tick() loop    │   │ • animateTo() fade          │  │
│  │ • PopupMenu      │   │ • Countdown mgmt │   │ • pollSmartDisable() 2 s    │  │
│  │ • Preset badges  │   │ • Break dispatch │   │ • pauseSources stack        │  │
│  └───────┬──────────┘   └────────┬─────────┘   └────────────────────┬────────┘  │
│          │                       │                                   │           │
│  ┌───────▼──────────┐   ┌────────▼─────────┐   ┌───────────────────▼────────┐  │
│  │  StatusMenu      │   │ StandUpReminder   │   │  GlobalHotkeyService       │  │
│  │  (JavaFX window) │   │ (Timer, indep.)   │   │  (daemon thread, JNA)      │  │
│  │                  │   │                   │   │                            │  │
│  │ • Sidebar nav    │   │ • Pause on WORK   │   │ • RegisterHotKey (5 keys)  │  │
│  │ • DWM Mica/      │   │ • FocusAssist     │   │ • Alt+PgUp/PgDn brightness │  │
│  │   Acrylic        │   │   suppression     │   │ • Alt+End toggle           │  │
│  └───────┬──────────┘   └───────────────────┘   └────────────────────────────┘  │
│          │                                                                       │
│  ┌───────▼──────────┐   ┌──────────────────┐   ┌────────────────────────────┐  │
│  │  FocusSession    │   │  BedtimeChecker  │   │  UpdateChecker             │  │
│  │  (Scheduled-     │   │  (Timer, 60 s)   │   │  (background thread)       │  │
│  │   Executor)      │   │                  │   │                            │  │
│  │ IDLE→WORK→BREAK  │   │ • Once-per-day   │   │ • GitHub Releases API      │  │
│  │ state machine    │   │   toast           │   │ • version.properties       │  │
│  └───────┬──────────┘   └──────────────────┘   └────────────────────────────┘  │
│          │                                                                       │
│  ┌───────▼──────────┐   ┌──────────────────┐   ┌────────────────────────────┐  │
│  │  WellnessLog     │   │  ScreenLock-     │   │  SnoozeSignalHandler       │  │
│  │  (java.util.     │   │  Detector (JNA)  │   │  (sentinel file watcher)   │  │
│  │   prefs)         │   │                  │   │                            │  │
│  │ • 7-day rolling  │   │ • WM_WTSSESSION  │   │ • URI protocol handler     │  │
│  │ • Break quality  │   │   CHANGE         │   │ • waitFor(3s) timeout      │  │
│  └──────────────────┘   └──────────────────┘   └────────────────────────────┘  │
└─────────────────────────────────────────────────────────────────────────────────┘

External Surfaces:
  Windows Registry (HKCU)  ←──── AppPrefs (java.util.prefs)
  Windows Notification Centre ←── ToastNotifier
  Windows Focus Assist API  ────► FocusAssistDetector
  Windows Session Events    ────► ScreenLockDetector
  GitHub Releases API       ────► UpdateChecker
```

---

## 2. Layered Architecture

```
┌──────────────────────────────────────────────────────────┐
│                  PRESENTATION LAYER                       │
│                                                           │
│   StatusMenu.fxml / StatusMenuController                 │
│   StatusMenuPresenter   — pure computation (no JavaFX)   │
│   About.fxml / AboutController                           │
│   HistoryWindow + HistoryController                      │
│   ToggleSwitch (custom control)                          │
│   SparklineHelper (Canvas renderer)                      │
└───────────────────────────┬──────────────────────────────┘
                            │ JavaFX properties / bindings
┌───────────────────────────▼──────────────────────────────┐
│                  APPLICATION LAYER                        │
│                                                           │
│   EyeReminderApp        — lifecycle orchestrator         │
│   AppShutdown           — ordered teardown; exitFn private; test injection via setExitFunctionForTesting() │
│   FocusSession          — Pomodoro state machine         │
│   FocusSessionScheduler — timer management               │
│   ActivityTracker       — today-session aggregation      │
│   TodaySummaryWidget    — live widget data               │
│   BedtimeChecker        — once-daily bedtime alert       │
│   StartupNudge          — morning break streak check     │
│   StartupTimer          — cold-start instrumentation     │
└───────────────────────────┬──────────────────────────────┘
                            │ method calls
┌───────────────────────────▼──────────────────────────────┐
│                  DOMAIN / SERVICE LAYER                   │
│                                                           │
│   Reminder              — 20-20-20 core engine           │
│   StandUpReminder       — posture reminder engine        │
│   ScreenDimmer          — overlay brightness/warmth      │
│   GlobalHotkeyService   — hotkey registration + pump     │
│   SnoozeSignalHandler   — toast action mediator          │
│   WellnessLog           — 7-day health telemetry         │
│   CsvExporter           — wellness data export           │
│   UpdateChecker         — GitHub release comparator      │
└───────────────────────────┬──────────────────────────────┘
                            │ platform calls
┌───────────────────────────▼──────────────────────────────┐
│                  PLATFORM / INFRA LAYER                   │
│                                                           │
│   PlatformServices      — interface (startup, tray)      │
│   WindowsPlatformServices — Win32 via JNA                │
│   PlatformServicesFactory — runtime selector             │
│   DwmBackdrop           — DWM Mica/Acrylic API           │
│                           (HWND via EnumWindows+PID; BUG-04 fix) │
│   ForegroundAppDetector — GetForegroundWindow (JNA)      │
│   ScreenLockDetector    — WTS session events (JNA)       │
│   FocusAssistDetector   — Focus Assist registry query    │
│                           (injectable dndSupplier/focusAssistSupplier; TTL cache 30s) │
│   ToastNotifier         — Windows Toast XML dispatcher   │
│   SoundPlayer           — javax.sound.sampled WAV        │
│   AppExemption          — per-app dimmer pause rule      │
│   AppExemptionList      — ordered 20-cap FIFO exemption set │
│   AppPrefs              — java.util.prefs wrapper (Logger-based exception handling) ││   StatusMenuPrefsAdapter — pure-Java prefs I/O adapter for StatusMenuController — no JavaFX |└──────────────────────────────────────────────────────────┘
```

---

## 3. Concurrency Model

```
Thread / Executor                  Responsibilities
─────────────────────────────────  ──────────────────────────────────────────
JavaFX Application Thread (JFXA)   • All UI mutations (StatusMenu, overlays)
                                   • Stage show/hide
                                   • Property bindings update

java.util.Timer — Reminder         • tick() every 1 000 ms
                                   • Calls Platform.runLater() for UI updates
                                   • Calls AppPrefs on timer thread (prefs are
                                     thread-safe read; writes are serialised)

java.util.Timer — StandUpReminder  • Independent 1 000 ms tick
                                   • standUpCount is a volatile instance field
                                     (not static) — BUG-02 fix
                                   • Same Platform.runLater() pattern

ScheduledExecutorService           • FocusSession phase transitions
  (FocusSession)                   • Single-threaded executor
                                   • blocksCompleted is a volatile instance
                                     field (not static) — BUG-11 fix

ScheduledExecutorService           • animateTo() step every configurable ms
  (ScreenDimmer)                   • pollSmartDisable() every 2 000 ms
                                   • CopyOnWriteArraySet for pauseSources
                                     (lock-free reads on hot path)

java.util.Timer — BedtimeChecker   • 60 s polling
                                   • Reads LocalTime; posts toast if window

Daemon thread                      • JNA message pump (GetMessage loop)
  (GlobalHotkeyService)            • Dispatches WM_HOTKEY → Platform.runLater

Background thread                  • UpdateChecker: single HTTP GET on startup
  (UpdateChecker)

JavaFX background thread           • widgetTimeline Timeline (1 s) — JFXA-safe
  (StatusMenuController)
```

---

## 4. Module Dependency Graph (module-info.java)

```
module com.example.eye_reminder_system {

    requires javafx.controls;      ──→ JavaFX Controls
    requires javafx.fxml;          ──→ JavaFX FXML
    requires java.desktop;         ──→ AWT SystemTray, javax.sound
    requires java.prefs;           ──→ java.util.prefs (HKCU registry)
    requires java.logging;         ──→ java.util.logging
    requires com.sun.jna;          ──→ JNA core
    requires com.sun.jna.platform; ──→ JNA Platform (Win32, WinUser)

    opens com.example.eye_reminder_system to javafx.fxml;
    exports com.example.eye_reminder_system;
}
```

---

## 5. State Machine — FocusSession

```
               ┌───────────────────────────────────────────┐
               │             IDLE                          │
               │  • Stand-up timer: running                │
               │  • Eye-break: running                     │
               │  • No countdown visible in Focus widget   │
               └────────────────┬──────────────────────────┘
                                │ startFocus() called
                                ▼
               ┌───────────────────────────────────────────┐
               │             WORK                          │
               │  • Pomodoro countdown (user-configured)   │
               │  • Stand-up timer: PAUSED                 │
               │  • Eye-break: still running               │
               │  • Focus badge shown in status panel      │
               └────────────────┬──────────────────────────┘
                                │ workDuration elapsed
                                ▼
               ┌───────────────────────────────────────────┐
               │             BREAK                         │
               │  • Break countdown (user-configured)      │
               │  • Stand-up timer: resumes                │
               │  • Block counter incremented              │
               │  • Toast: "Focus break — look 20 ft away" │
               └────────────────┬──────────────────────────┘
                                │ breakDuration elapsed  OR  stopFocus()
                                ▼
                            back to WORK (looping)  or  IDLE (if stopped)
```

---

## 6. Screen Dimmer — Overlay Architecture (Multi-Monitor)

```
  Physical monitors (Screen.getScreens())

  ┌──────────────────┐   ┌──────────────────┐   ┌──────────────────┐
  │   Monitor 0      │   │   Monitor 1      │   │   Monitor N      │
  │                  │   │                  │   │                  │
  │  ┌────────────┐  │   │  ┌────────────┐  │   │  ┌────────────┐  │
  │  │ JavaFX     │  │   │  │ JavaFX     │  │   │  │ JavaFX     │  │
  │  │ Stage      │  │   │  │ Stage      │  │   │  │ Stage      │  │
  │  │ (overlay)  │  │   │  │ (overlay)  │  │   │  │ (overlay)  │  │
  │  │ UNDECORAT. │  │   │  │ UNDECORAT. │  │   │  │ UNDECORAT. │  │
  │  │ TRANS.     │  │   │  │ TRANS.     │  │   │  │ TRANS.     │  │
  │  │ AlwaysTop  │  │   │  │ AlwaysTop  │  │   │  │ AlwaysTop  │  │
  │  │ Mouse-     │  │   │  │ Mouse-     │  │   │  │ Mouse-     │  │
  │  │ Transparent│  │   │  │ Transparent│  │   │  │ Transparent│  │
  │  └─────┬──────┘  │   │  └─────┬──────┘  │   │  └─────┬──────┘  │
  │        │ Canvas  │   │        │ Canvas  │   │        │ Canvas  │
  │        │ (rect)  │   │        │ (rect)  │   │        │ (rect)  │
  └────────┼─────────┘   └────────┼─────────┘   └────────┼─────────┘
           │                      │                       │
           └──────────────────────┼───────────────────────┘
                                  │ all rects share same Color
                                  ▼
                         ScreenDimmer.currentColor
                         (brightness + warmth blended)

  pauseSources  (CopyOnWriteArraySet<String>)
    "manual"      ← user toggles dimmer off
    "fullscreen"  ← ForegroundAppDetector detected fullscreen app
    "app:<exe>"   ← named app in AppExemptionList is in foreground
  If pauseSources is non-empty → overlay hidden (opacity=0 or stage hidden)
```

---

## 7. Single-Instance Guard

```
  Process A (already running)            Process B (new launch attempt)
  ────────────────────────────           ──────────────────────────────
  main()                                 main()
    ServerSocket.bind(127.0.0.1:47247)     ServerSocket.bind(127.0.0.1:47247)
    → success, socket held open            → throws BindException
    launch(args) → start()               catch(BindException)
                                           System.exit(0)  ← silently exits
```
