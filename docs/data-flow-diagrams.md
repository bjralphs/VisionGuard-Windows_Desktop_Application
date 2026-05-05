# Data Flow Diagrams — VisionGuard

**Version**: 10.7  
**Date**: May 2026

---

## 1. End-to-End Reminder Cycle

```
  ┌─────────────────────────────────────────────────────────────────────┐
  │  User boots PC / launches VisionGuard                               │
  └────────────────────────────┬────────────────────────────────────────┘
                               │
                               ▼
  ┌─────────────────────────────────────────────────────────────────────┐
  │  EyeReminderApp.main()                                              │
  │    1. Bind ServerSocket(127.0.0.1:47247)  → single-instance guard   │
  │    2. Register JVM shutdown hook → AppShutdown.exit()               │
  │    3. JavaFX launch(args)                                           │
  └────────────────────────────┬────────────────────────────────────────┘
                               │
                               ▼
  ┌─────────────────────────────────────────────────────────────────────┐
  │  AppPrefs.loadAll()                                                 │
  │    Reads from HKCU\Software\JavaSoft\Prefs\com\example\...         │
  │    • userIntervalMs, soundEnabled, profileName                      │
  │    • dimmerBrightness, dimmerWarmth, dimmerSchedule                 │
  │    • focusWorkMin, focusBreakMin, hotkeysEnabled                    │
  │    • bedtimeEnabled, bedtimeTime, workHoursStart/End               │
  └────────────────────────────┬────────────────────────────────────────┘
                               │ prefs loaded into memory
                               ▼
  ┌──────────────────────────────────────────────────────────────────────────────┐
  │  Reminder.tick()  (every 1 000 ms on Timer thread)                           │
  │                                                                              │
  │  [ScreenLockDetector.isLocked()?]──YES──► freeze remainingMs, set           │
  │          │                                screenLocked=true                  │
  │          NO                                                                  │
  │          │                                                                   │
  │  [Outside work hours?]─────YES──► show "Outside work hours" label,          │
  │          │                        skip tick                                  │
  │          NO                                                                  │
  │          │                                                                   │
  │  remainingMs -= 1 000                                                        │
  │          │                                                                   │
  │  [remainingMs <= 0?]────────YES──► sendReminderNotification()                │
  │          │                        remainingMs = userIntervalMs (self-heal)   │
  │          NO                                                                  │
  │          │                                                                   │
  │  Platform.runLater() → StatusMenuController.setRemainingTime(remainingMs)    │
  │          │             → trayIcon.setToolTip("Next break in Xm Ys")          │
  └──────────────────────────────────────────────────────────────────────────────┘
```

---

## 2. Reminder Notification Dispatch

```
  Reminder.sendReminderNotification()         ← dispatched on a virtual thread
           │
           ├──► [FocusAssistDetector.isActive()?]
           │          YES → skip toast + sound; return
           │
           ├──► [soundEnabled && !silent?]
           │          YES → SoundPlayer.play(customWavPath or "notification.wav")
           │
           ├──► ToastNotifier.show(title, message): boolean
           │          │
           │          └──► Windows Action Centre notification
           │               ┌─────────────────────────────────────────┐
           │               │  VisionGuard - Eye Break                │
           │               │  Look at something 20 ft away for 20 s  │
           │               │  [Snooze 5 min]  [Dismiss]              │
           │               └─────────────────────────────────────────┘
           │
           └──► (break counted in Reminder.reminderCount and quality counters;
                 WellnessLog.recordToday() persists on shutdown)
```

---

## 3. Toast Snooze Action Data Flow

```
  User clicks [Snooze 5 min] in Windows Action Centre
           │
           ▼
  Windows invokes URI protocol: visionguard-snooze:5
  (registered in HKCU\Software\Classes\visionguard-snooze by SnoozeSignalHandler.registerProtocol())
           │
           ▼
  Windows executes the registered handler (a PowerShell command stored in the registry):
    powershell.exe -WindowStyle Hidden ... -Command
      "$m=('visionguard-snooze:5' -replace '[^0-9]',''); Set-Content snooze.flag $m"
           │
           └──► writes sentinel file:
                %APPDATA%\VisionGuard\snooze.flag  (content: "5")

  ════════════════════════════════════════════════════════

  Reminder.tick() (running on 1-second Timer in primary process)
           │ calls SnoozeSignalHandler.pollSnoozeMins() on every tick
           ▼
  [sentinel file found?]
           YES
           │
           ├──► read minutes from file (digits only, clamped 1–120; default 5 if malformed)
           ├──► delete sentinel file
           └──► Reminder.snoozeForMinutes(minutes)
                    → remainingMs = minutes * 60_000
                    → userIntervalMs unchanged (self-heal)
```

---

## 4. Screen Dimmer Smart-Disable Data Flow

```
  ScreenDimmer.pollSmartDisable()  (every 2 000 ms on executor)
           │
           ▼
  ForegroundAppDetector.isFullscreen()
           │          (JNA: GetForegroundWindow → GetWindowRect vs monitor rect)
           │
           ├── YES → pauseSources.add("fullscreen")
           │         applySmartDisable() → hide all overlay stages
           │
           └── NO  → pauseSources.remove("fullscreen")

  ForegroundAppDetector.getForegroundExe()
           │          (JNA: GetWindowThreadProcessId → OpenProcess → QueryFullName)
           │
           ├── matches AppExemptionList entry?
           │      YES → pauseSources.add("app:<exe>")
           │            applySmartDisable()
           │
           └── NO      → pauseSources.remove("app:<exe>")

  [pauseSources.isEmpty()?]
           YES → re-show overlays at current brightness/warmth
           NO  → overlays remain hidden
```

---

## 5. Settings Persistence Data Flow

```
  User changes setting in StatusMenu (e.g. interval slider)
           │
           ▼
  StatusMenuController (JFXA)
    listener fires on ObservableValue change
           │
           ▼
  AppPrefs.set(key, value)
    java.util.prefs.Preferences.put(key, value)
           │
           ▼
  OS writes to HKCU\Software\JavaSoft\Prefs\com\example\eye_reminder_system\
           │
           ▼
  Reminder / ScreenDimmer reads updated value on next tick
  (hot-reload: prefs read on every relevant decision point)

  ─────────────────────────────────────────
  Profile Switch:
  ─────────────────────────────────────────
  User selects new profile in ComboBox
           │
           ▼
  AppPrefs.setActiveProfile(name)
    writes "activeProfile" key to global prefs node
           │
           ▼
  StatusMenuController.applyProfileToUI(name)
    ├── StatusMenuPrefsAdapter.loadProfile(name) → ProfileSnapshot (26 fields, all clamped)
    └── All UI controls populated from snapshot; subsystems updated inline
  All subsystems (Reminder, ScreenDimmer, etc.) re-read prefs on next cycle
```

---

## 6. Wellness Log Data Flow

```
  Events that write to WellnessLog:
  ─────────────────────────────────
  Reminder.sendReminderNotification() → WellnessLog.recordNaturalBreak()
  Reminder.tick() [lock stretch credit] → WellnessLog.recordLockBreak()
  StatusMenuController "I just took a break" button → WellnessLog.recordManualBreak()
  StandUpReminder.fire() → WellnessLog.recordStandUp()
  FocusSession.endWork()  → WellnessLog.recordFocusSession()
  AppShutdown.exit()      → WellnessLog.flush()  (final flush)

  WellnessLog.recordToday() — counter access (BUG-02/BUG-11 fix):
  ─────────────────────────────────
  WellnessLog.recordToday()
           │
           ├──► StandUpReminder su = EyeReminderApp.getStandUpReminder()
           │      if (su != null) su.resetCountIfNewDay()   // null-guard
           │      int standUps = su != null ? su.getCount() : 0
           │      (standUpCount is a volatile INSTANCE field — not static)
           │
           └──► FocusSession fs = EyeReminderApp.getFocusSession()
                  if (fs != null) fs.resetCountIfNewDay()   // null-guard
                  int blocks = fs != null ? fs.getBlocksCompleted() : 0
                  (blocksCompleted is a volatile INSTANCE field — not static)

  Storage format (java.util.prefs):
  ─────────────────────────────────
  Node: /com/example/eye_reminder_system/wellness/
  Key pattern: YYYY-MM-DD
  Value: JSON-like string
    {"natural":4,"lock":1,"manual":0,"standUps":3,"focusSessions":2}

  Read path:
  ─────────────────────────────────
  HistoryWindow opens
           │
           ▼
  WellnessLog.loadRecentDaysWithZeros(7)
    → reads last 7 ISO date keys
    → fills gaps with zero-records
    → returns List<DayRecord>
           │
           ▼
  HistoryController populates TableView<DayRecord>
  SparklineHelper.draw() renders stacked bar chart on Canvas
           │
           ▼
  [User clicks Export CSV]
           │
           ▼
  CsvExporter.export(List<DayRecord>, File)
    → writes header + rows to UTF-8 CSV
    → Header (v10.8+): Date, Eye Breaks, Natural Breaks, Lock Breaks, Manual Breaks, Stand-Ups, Focus Blocks
    → 7 columns per row; break-quality columns are 0 for records predating v10.1
    → date field RFC 4180-quoted if it contains comma, double-quote, or newline
```

---

## 7. Auto-Update Check Data Flow

```
  EyeReminderApp.start()
    [autoUpdateEnabled == true?]
           YES
           │
           ▼
  UpdateChecker.checkAsync()  (background thread)
           │
           ▼
  HTTP GET https://api.github.com/repos/<owner>/VisionGuard/releases/latest
  (connect timeout: 5 s, read timeout: 5 s)
           │
           ├── IOException / timeout → log WARN, exit silently
           │
           └── 200 OK → parse JSON "tag_name"
                    → compareVersions(latestTag, CURRENT_VERSION)
                         (strips -qualifier suffix: "v1.0.0-beta" → "1.0.0")
                    │
                    ├── latestTag > CURRENT_VERSION
                    │         → Platform.runLater()
                    │           → tray balloon: "VisionGuard X.Y.Z available"
                    │
                    └── latestTag <= CURRENT_VERSION → no action
```

---

## 8. Focus Assist Suppression Data Flow

```
  Reminder.tick() / StandUpReminder.tick()
           │
           ▼
  FocusAssistDetector.isActive()
    reads Windows registry (30-second TTL cache):
    Windows 11: HKCU\...\Notifications\Settings\DoNotDisturb  value 0x1 → DND ACTIVE
    Windows 10: HKCU\...\CloudStore\...\quiethourssettings key exists → Focus Assist ACTIVE
           │
           ├── ACTIVE → skip notification dispatch; return
           │
           └── INACTIVE → proceed with toast + sound
```
