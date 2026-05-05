# API & Workflow Diagrams — VisionGuard

**Version**: 10.15  
**Date**: May 2026

---

## 1. Internal Java API Surface

### 1.1 Reminder (Core Eye-Break Engine)

```java
// Package: com.example.eye_reminder_system

public class Reminder {

    // Construction
    Reminder(AppPrefs prefs, WellnessLog log)

    // Lifecycle
    void start()                            // arms the 1-s Timer
    void stop()                             // cancels the Timer (no restart)

    // Pause / snooze (transient — self-heal to userIntervalMs on next fire)
    void pause()                            // indefinite pause (isPaused flag)
    void resume()                           // clears isPaused
    void snoozeForHours(int hours)          // remainingMs = hours * 3_600_000
    void snoozeForMinutes(int minutes)      // remainingMs = minutes * 60_000

    // Manual break reset
    void resetTimerToUserInterval()         // remainingMs = userIntervalMs

    // Interval management
    void setUserInterval(long ms)           // updates live; persists to prefs
    long getUserIntervalMs()

    // Lock-stretch credit
    void applyLockCredit(long creditMs)     // adds credit, caps at 2× interval

    // Test injection hook
    void setNotifyHook(Runnable hook)       // called instead of real notification

    // Properties (observe from StatusMenuController)
    LongProperty remainingTimeProperty()
    BooleanProperty screenLockedProperty()
}
```

### 1.2 ScreenDimmer

```java
public class ScreenDimmer {

    // Lifecycle
    void start()
    void stop()

    // Brightness / warmth  [0–100]
    void setBrightness(int pct)
    void setWarmth(int pct)
    int  getBrightness()
    int  getWarmth()

    // Preset application
    void applyPreset(ScreenFilterPreset preset)

    // Animated transition
    void animateTo(Color target, int steps)   // steps=0 → instant

    // Manual pause (stacks with fullscreen/app pause)
    void addPauseSource(String key)
    void removePauseSource(String key)
    boolean isPaused()

    // Smart-disable polling
    void pollSmartDisable()                    // called by executor every 2 s

    // Software cursor
    void setSoftwareCursor(boolean enabled)
}
```

### 1.3 AppPrefs

```java
public class AppPrefs {

    // Profile management
    List<String> listProfiles()
    void         setActiveProfile(String name)     // validates via isValidProfileName()
    String       getActiveProfile()

    // Validated profile name rule: [A-Za-z0-9 _-]{1,32}
    static boolean isValidProfileName(String name)

    // Per-profile get/set (routed to active profile node)
    long    getLong(String key, long def)
    void    putLong(String key, long value)
    boolean getBoolean(String key, boolean def)
    void    putBoolean(String key, boolean value)
    String  getString(String key, String def)
    void    putString(String key, String value)

    // Global (cross-profile) keys
    boolean getGlobalBoolean(String key, boolean def)
    void    putGlobalBoolean(String key, boolean value)

    // Time validation helper
    static boolean isValidTimeOrder(LocalTime start, LocalTime end)

    // Atomic time setter (uses isValidTimeOrder internally)
    void setTimes(String startKey, String endKey, LocalTime start, LocalTime end)
}
```

### 1.4 WellnessLog

```java
public class WellnessLog {

    // Write events
    void recordNaturalBreak()
    void recordLockBreak()
    void recordManualBreak()
    void recordStandUp()
    void recordFocusSession()
    void flush()                    // explicit persist (called on shutdown)

    // Read
    List<DayRecord> loadRecentDaysWithZeros(int days)              // fills gaps with zeros
    List<DayRecord> loadDateRangeWithZeros(LocalDate from, LocalDate to)  // added K-05; fills gaps with zeros
}

// DayRecord — standalone immutable class
public final class DayRecord {
    String date;        // ISO-8601 (yyyy-MM-dd)
    int eyeBreaks;      // total eye breaks for the day
    int standUps;
    int focusBlocks;
    // Break-quality breakdown (added v10.8; zero for pre-v10.8 records)
    int naturalBreaks;  // normal countdown fires
    int lockBreaks;     // screen-lock stretch credits
    int manualBreaks;   // "I just rested" manual breaks

    // Full 7-arg constructor
    DayRecord(String date, int eyeBreaks, int standUps, int focusBlocks,
              int naturalBreaks, int lockBreaks, int manualBreaks)
    // Backward-compatible 4-arg constructor (breakdown fields default to zero)
    DayRecord(String date, int eyeBreaks, int standUps, int focusBlocks)
}
```

### 1.5 PlatformServices Interface

```java
public interface PlatformServices {

    // Startup on login
    void registerStartup(String appName, String exePath)
    void deregisterStartup(String appName)
    boolean isRegisteredAtStartup(String appName)

    // Runtime selector
    // PlatformServicesFactory.get() → WindowsPlatformServices (production)
    //                               → MockPlatformServices (test)
}
```

### 1.6 JsonExporter

Added in K-06.

```java
public final class JsonExporter {

    // Serialise DayRecord list to a JSON array string
    static String toJson(List<DayRecord> days)

    // Write JSON array to file
    static void toFile(List<DayRecord> days, File file) throws IOException

    // Output schema (one object per day, ordered by caller’s list order):
    // [
    //   {
    //     "date": "2026-01-15",
    //     "eyeBreaks": 8,
    //     "naturalBreaks": 5,
    //     "lockBreaks": 2,
    //     "manualBreaks": 1,
    //     "standUps": 4,
    //     "focusBlocks": 3
    //   }, ...
    // ]
    //
    // Days recorded before v10.8 have naturalBreaks/lockBreaks/manualBreaks = 0.
    // jsonEscape() handles all RFC 8259 control characters (\n, \t, \\, ", U+0000–U+001F).
}
```

---

## 2. Global Hotkey API

| Hotkey | Action | Implementation |
|--------|--------|----------------|
| `Alt + PgUp` | Brightness +5% | `ScreenDimmer.setBrightness(current + 5)` |
| `Alt + PgDn` | Brightness -5% | `ScreenDimmer.setBrightness(current - 5)` |
| `Alt + Shift + PgUp` | Warmth +5% | `ScreenDimmer.setWarmth(current + 5)` |
| `Alt + Shift + PgDn` | Warmth -5% | `ScreenDimmer.setWarmth(current - 5)` |
| `Alt + End` | Toggle dimmer on/off | `ScreenDimmer.addPauseSource("manual")` / `removePauseSource` |

Registration sequence:
```
GlobalHotkeyService.register()
  │
  ├── for each hotkey:
  │     User32.INSTANCE.RegisterHotKey(null, id, MOD_ALT | ..., VK_...)
  │         → returns false if key already claimed by another app
  │         → logs WARN, tray balloon "Hotkey conflict detected"
  │
  └── message pump loop (daemon thread):
        User32.INSTANCE.GetMessage(msg, null, WM_HOTKEY, WM_HOTKEY)
        → dispatch to registered Runnable handler
        → Platform.runLater() for any UI update
```

Deregistration (on exit via `AppShutdown.exit()` → `GlobalHotkeyService.stop()`):
```
GlobalHotkeyService.stop()
  ├── running = false; enabled = false
  ├── listenerThread.interrupt()
  └── runLoop() exits while-loop → UnregisterHotKey called for each of the 5 IDs
        (inside runLoop's post-loop cleanup block, reached on both normal + interrupted exit)
```

---

## 3. Toast Notification Workflow

```
  ToastNotifier.show(String title, String message): boolean
           │
           ▼                                     (facade — delegates to PlatformServicesFactory.get())
  WindowsPlatformServices.showNotification(title, message)
           │
           ├── escapes XML special chars (& < > ") in title and message
           ├── SnoozeSignalHandler.buildToastXml(title, message, includeSnoozeAction=true)
           │     → inlines toast XML with snooze action:
           │       <toast duration="short">
           │         <visual><binding template="ToastGeneric">
           │           <text>{title}</text>
           │           <text>{message}</text>
           │         </binding></visual>
           │         <actions>
           │           <action content="Snooze 5 min"
           │                   activationType="protocol"
           │                   arguments="visionguard-snooze:5"/>
           │         </actions>
           │       </toast>
           │
           ├── embeds XML string directly into PowerShell command (no temp file)
           │
           ▼
  new ProcessBuilder("powershell.exe", "-NonInteractive", "-NoProfile", "-Command", ps)
    proc.waitFor(10, TimeUnit.SECONDS)
    if timeout → proc.destroyForcibly(); return false
           │
           └── returns true if PowerShell exit code == 0, false otherwise

  If ToastNotifier.show() returns false:
    → Platform.runLater(Reminder::showFallbackAlert)  — JavaFX Alert on FX thread
    → alert auto-closes after 30 s via PauseTransition
```

---

## 4. Screen Filter Preset Workflow

```
  User selects preset from tray submenu  (or GlobalHotkeyService)
           │
           ▼
  EyeReminderApp.syncPreset(ScreenFilterPreset preset)
           │
           ├── ScreenDimmer.applyPreset(preset)
           │     → reads preset.brightness, preset.warmth
           │     → animateTo(blendedColor, transitionSteps)
           │
           ├── Updates tray icon badge:
           │     DAYTIME → normalIcon
           │     EVENING / NIGHT → warmIcon
           │     OFF     → offIcon
           │
           ├── Updates checkmarks on preset menu items
           │     (all items unchecked, then active item checked)
           │
           └── AppPrefs.putString("activePreset", preset.name())
```

Preset definitions:
| Preset | Brightness | Warmth | Icon badge |
|--------|-----------|--------|------------|
| DAYTIME | 100% | 0% | normal (white) |
| EVENING | 85% | 40% | warm (amber) |
| NIGHT | 70% | 70% | warm (amber) |
| MOVIE_MODE | 60% | 20% | warm (amber) |
| OFF | — | — | grey |

---

## 5. Focus Session Workflow

```
  ┌─────────────────────────────────────────────────────────────┐
  │  User clicks "Start Focus" in StatusMenu                    │
  └────────────────────────────┬────────────────────────────────┘
                               │
                               ▼
  FocusSessionScheduler.start(workMin, breakMin)
    │
    ├── state = WORK
    ├── StandUpReminder.pause()
    ├── scheduleAtFixedRate(workMin → transitionToBreak)
    └── notifies StatusMenuController (property update)

  ──── workDuration elapses ────

  transitionToBreak()
    ├── state = BREAK
    ├── StandUpReminder.resume()
    ├── WellnessLog.recordFocusSession()
    ├── ToastNotifier.show("Focus Break", "Look 20 ft away for 20 s")
    └── scheduleAtFixedRate(breakMin → transitionToWork)

  ──── breakDuration elapses ────

  transitionToWork()
    ├── state = WORK
    ├── blockCounter++
    ├── StandUpReminder.pause()
    └── loop continues until stopFocus() called

  User clicks "Stop Focus"
    └── FocusSessionScheduler.stop()
          state = IDLE
          StandUpReminder.resume()
```

---

## 6. Startup Workflow

```
  java -jar visionguard.jar  (or jlink image launcher)
           │
           ▼
  ┌── main() ──────────────────────────────────────────────────────┐
  │  1. ServerSocket.bind(127.0.0.1:47247)                        │
  │       BindException → System.exit(0)  (already running)       │
  │  2. Runtime.addShutdownHook(AppShutdown::exit)                 │
  │  3. Application.launch(EyeReminderApp.class, args)            │
  └────────────────────────────────────────────────────────────────┘
           │
           ▼
  ┌── start(Stage primaryStage) ───────────────────────────────────┐
  │  1. AppPrefs.loadAll()                                         │
  │  2. WellnessLog.init()                                         │
  │  3. Platform.setImplicitExit(false)  ← keep JVM alive          │
  │  4. createTrayIcon()                                            │
  │  5. Reminder.start()                                           │
  │  6. StandUpReminder.start()                                    │
  │  7. ScreenDimmer.start()                                       │
  │  8. GlobalHotkeyService.register()  (if enabled)              │
  │  9. BedtimeChecker.start()                                     │
  │  10. UpdateChecker.checkAsync()     (if autoUpdateEnabled)     │
  │  11. StartupNudge.maybeShow()       (yesterday < 3 breaks?)    │
  │  12. StartupTimer.log()             (cold-start ms)            │
  └────────────────────────────────────────────────────────────────┘
```

---

## 7. Shutdown Workflow (AppShutdown)

```
  AppShutdown.exit()  [AtomicBoolean one-shot guard]
           │
           ▼
  1. GlobalHotkeyService.deregister()
  2. ScreenDimmer.stop()
  3. FocusSession.stop()
  4. StandUpReminder.stop()
  5. Reminder.stop()
  6. WellnessLog.flush()
  7. StatusMenuController.stopTimelines()   (widgetTimeline, focusPulse)
  8. trayIcon.remove()
  9. instanceLock.close()                   (releases port 47247)
  10. Platform.exit()                        (JavaFX shutdown)
  11. System.exit(0)
```

---

## 8. AppExemption Workflow

```
  User types "chrome.exe" in exemption list → clicks Add
           │
           ▼
  AppExemptionList.add("chrome.exe")
    → validates: non-empty, max 260 chars, no path separators
    → adds to CopyOnWriteArrayList
    → AppPrefs.putString("appExemptions", serialised list)

  ─── 2 seconds later ───

  ScreenDimmer.pollSmartDisable()
    │
    ▼
  ForegroundAppDetector.getForegroundExe()
    → returns "chrome.exe"
    │
    ▼
  AppExemptionList.contains("chrome.exe") → true
    → ScreenDimmer.addPauseSource("app:chrome.exe")
    → overlays hidden

  User switches to "notepad.exe"
    → getForegroundExe() → "notepad.exe"
    → AppExemptionList.contains("notepad.exe") → false
    → ScreenDimmer.removePauseSource("app:chrome.exe")
    → pauseSources now empty → overlays restored
```
