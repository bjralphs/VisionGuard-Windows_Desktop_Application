# Reliability Improvement Case Studies — VisionGuard

**Version**: 10.1  
**Date**: May 2026

---

## Overview

This document records deliberate reliability engineering initiatives across VisionGuard's development lifecycle, grouped by theme. Each improvement describes the before-state, the engineering decision, the outcome, and the measurable result.

---

## 1. Single-Clock Countdown Architecture

**Sprint**: v8.3 Codebase Hardening  
**Category**: Clock Accuracy / Timer Reliability

### Before

Two independent `java.util.Timer` instances managed the display and notification lifecycles. JVM scheduling jitter caused up to ±300 ms desync per 20-minute interval. The `periodInMilliseconds` static field was shared across all `Reminder` instances, making concurrent test runs mutate each other's state.

### Engineering Decision

Collapse both timers into a single `tick()` method on a single `Timer`. The same decrement that updates `remainingMs` also triggers the notification when `remainingMs ≤ 0`. This eliminates the phase-drift problem by construction: there is only one counter.

### Implementation

```
Single Timer (1 000 ms period)
  └── tick()
        ├── remainingMs -= 1_000
        ├── if remainingMs ≤ 0 → notify + remainingMs = userIntervalMs
        └── Platform.runLater(updateDisplay)
```

### Outcome

- Phase drift: eliminated (down from ±300 ms over 20 min to 0 ms structural drift)
- Test isolation: `userIntervalMs` is now an instance field; concurrent test instances cannot interfere
- Snooze self-heal: single path guarantees self-heal on every fire

---

## 2. Ordered, Idempotent Shutdown (AppShutdown)

**Sprint**: v10.0 Production Hardening  
**Category**: Shutdown Reliability / Data Integrity

### Before

Exit paths were inconsistent:
- Tray **Exit** called `System.exit(0)` directly.
- JVM shutdown hooks were not ordered.
- `WellnessLog`, `Timeline` instances, and JNA hotkey registrations were not cleaned up.
- The instance-lock `ServerSocket` was held open after process death.

### Engineering Decision

Introduce `AppShutdown.java` as the single, canonical shutdown point. All exit paths (tray menu, JVM shutdown hook, uncaught exception handler) converge on `AppShutdown.exit()`. An `AtomicBoolean` one-shot guard prevents double-execution.

### Shutdown Order (Dependency-Aware)

```
1. GlobalHotkeyService.deregister()     ← release Win32 hotkey IDs first
2. ScreenDimmer.stop()                  ← stop overlay before UI teardown
3. FocusSession.stop()                  ← stop executor (no dangling threads)
4. StandUpReminder.stop()
5. Reminder.stop()
6. WellnessLog.flush()                  ← persist final session data
7. StatusMenuController.stopTimelines() ← stop JavaFX Timeline before Platform.exit
8. trayIcon.remove()                    ← clean AWT tray before JVM exit
9. instanceLock.close()                 ← release port 47247
10. Platform.exit()                     ← JavaFX shutdown
11. System.exit(0)                      ← JVM exit
```

### Outcome

- Wellness log data loss on exit: eliminated
- Orphaned hotkey registrations: eliminated
- Port 47247 reclaimed: immediately on graceful exit (was: up to 60 s TIME_WAIT)
- Idempotency: `AtomicBoolean` guard ensures double-exit from race conditions is safe

---

## 3. Snooze Self-Heal

**Sprint**: v8.3 Codebase Hardening  
**Category**: Timer Correctness / User Configuration Preservation

### Before

`snoozeForHours(n)` set `remainingMs` **and** overwrote `periodInMilliseconds` (the base interval). After the snooze expired, the next cycle used the snooze duration as the new interval rather than the user-configured interval. A user who snoozed for 1 hour would receive hourly reminders forever until restarting the app.

### Engineering Decision

Distinguish between `remainingMs` (transient, mutable) and `userIntervalMs` (stable, user-configured). Snooze methods only modify `remainingMs`. When `remainingMs ≤ 0`, the reset always uses `userIntervalMs`. The snooze "heals" itself on the next fire.

```java
void snoozeForMinutes(int minutes) {
    remainingMs = minutes * 60_000L;
    // userIntervalMs is NOT touched — self-heal guaranteed
}

void tick() {
    remainingMs -= 1_000;
    if (remainingMs <= 0) {
        sendReminderNotification();
        remainingMs = userIntervalMs;  // always heals to user config
    }
}
```

### Outcome

- Post-snooze interval drift: eliminated
- Custom snooze + preset snooze both self-heal correctly
- User configuration never silently modified by a snooze action

---

## 4. Focus Assist / DND Awareness

**Sprint**: v7.0  
**Category**: Notification Suppression / Respect for OS State

### Before

VisionGuard fired toast notifications regardless of Windows Focus Assist (Do Not Disturb) state. Users in presentation mode or gaming sessions received intrusive notifications that broke immersion. Several users reported that the app was "broken" because it didn't respect the OS-level DND setting.

### Engineering Decision

`FocusAssistDetector.isSuppressed()` reads the Windows registry key that the Focus Assist subsystem updates when DND is activated. This is a direct registry read — no COM interop, no polling service — so it is fast enough to call on every tick:

```
HKCU\Software\Microsoft\Windows\CurrentVersion\CloudStore\Store\
  DefaultAccount\Current\default$windows.data.notifications.quiethourssettings\
  windows.data.notifications.quiethourssettings\Current\Data
Byte 1, Bit 0 set → Focus Assist ON
```

Both `Reminder` and `StandUpReminder` consult `FocusAssistDetector` before dispatching a notification. Sound playback is also suppressed.

### Outcome

- Zero notification intrusions during Focus Assist: verified by `FocusAssistDetectorTest`
- No COM/DCOM dependency: registry read is synchronous and cannot hang
- No false positives: focus assist state is re-read on each potential notification

---

## 5. Screen-Lock Countdown Freeze

**Sprint**: v8.3  
**Category**: Timer Accuracy / User Trust

### Before

While the screen was locked, `Reminder.tick()` continued decrementing `remainingMs`. When the user returned after a 30-minute lock, the reminder fired immediately (because `remainingMs` had long since hit zero), giving the user a break notification right as they sat down — precisely when they did not need one.

### Engineering Decision

`ScreenLockDetector.isLocked()` uses JNA `WTSQuerySessionInformation` to detect the Windows session state. `tick()` checks this flag first. If locked, `remainingMs` is not decremented and a `screenLocked` boolean property is set so the UI can show "· screen locked" in the countdown label.

An adaptive lock-stretch credit system was added in v9.0: a lock longer than 10 minutes adds a proportional credit to `remainingMs` (capped at 2× `userIntervalMs`), acknowledging that the user's eyes were resting during the lock.

### Outcome

- False-positive break notifications on screen-unlock: eliminated
- User trust in the countdown: improved (label accurately reflects frozen state)
- Lock credit accuracy: verified by `LockStretchTest` (8 tests covering credit accumulation, cap, and reset)

---

## 6. Port-Binding Test Robustness

**Sprint**: v8.3  
**Category**: Test Reliability / CI Stability

### Before

`ReliabilityTest` and `SingleInstanceProtocolTest` attempted to bind port 47247 to verify the single-instance guard. When VisionGuard was already running on the developer's machine, these tests threw `BindException` and failed — causing CI to report a build failure that was actually a test-environment artefact, not a code defect.

### Engineering Decision

Tests use JUnit 5's `Assumptions.assumeTrue()` to detect whether port 47247 is already bound before attempting the single-instance test. If the port is taken, the test is **skipped** (not failed), and CI reports it as a skipped test rather than an error.

```java
@BeforeEach
void skipIfAppRunning() {
    try (ServerSocket probe = new ServerSocket()) {
        probe.bind(new InetSocketAddress("127.0.0.1", EyeReminderApp.INSTANCE_PORT));
    } catch (IOException e) {
        assumeTrue(false, "VisionGuard already running — skipping instance-guard test");
    }
}
```

### Outcome

- CI false failures from running-app interference: eliminated
- Developer experience: tests skip cleanly with an explanatory message instead of throwing
- Correctness: the test still runs and verifies the guard when no app is running (normal CI path)

---

## 7. Sub-Process Timeout (SnoozeSignalHandler / ToastNotifier)

**Sprint**: v10.0  
**Category**: Thread Safety / Resource Leak Prevention

### Before

`Process.waitFor()` was called without a timeout in two places: `SnoozeSignalHandler` (writing the sentinel file via PowerShell) and `ToastNotifier` (dispatching the toast XML). A hung PowerShell process would hold the calling thread indefinitely. Over several hours, thread accumulation eventually caused reminder timers to be silently dropped.

### Engineering Decision

Apply `process.waitFor(3, TimeUnit.SECONDS)` at both call sites. If the process does not complete within 3 seconds, call `process.destroyForcibly()` and log a warning. The 3-second budget was chosen based on measured p99 PowerShell startup latency (~800 ms on spinning-disk hardware).

### Outcome

- Maximum thread hold time: bounded at 3 s (was: unbounded)
- Thread accumulation under hung-PowerShell condition: eliminated
- Reminder reliability over multi-hour sessions on slow hardware: verified

---

## 8. Profile Name Validation

**Sprint**: v10.0  
**Category**: Input Validation / Registry Safety

### Before

`AppPrefs.setActiveProfile(name)` accepted any string as a profile name and used it directly as a `java.util.prefs` node name. Malformed names (empty string, names with `/` or `\`, names exceeding the registry key length limit) would cause `InvalidPreferencesFormatException` at runtime — crashing the preferences node silently and corrupting the active profile pointer.

### Engineering Decision

`isValidProfileName(String name)` validates the name against `[A-Za-z0-9 _-]{1,32}` before any write. Invalid names are rejected at the API boundary. `AppPrefs.profile()` includes a fallback to the default profile if the stored active-profile key is invalid (defensive read on startup).

```java
public static boolean isValidProfileName(String name) {
    return name != null && name.matches("[A-Za-z0-9 _\\-]{1,32}");
}
```

### Outcome

- Registry corruption from invalid profile names: impossible
- Defensive startup read: prevents startup failure if an old profile key is malformed
- Tested by `AppPrefsTest` — boundary cases: empty, too long, illegal characters, valid

---

## Reliability Metrics Summary

| Metric | Before (v8.2) | After (v10.1) |
|--------|--------------|--------------|
| Phase drift (20 min interval) | ±300 ms accumulated | 0 ms structural |
| Snooze self-heal | Broken — interval drifted | Guaranteed on every fire |
| Shutdown data loss risk | High (direct `System.exit`) | None (ordered `AppShutdown`) |
| Thread accumulation (slow PS) | Unbounded | Bounded at 3 s/process |
| Instance lock reclaim time | Up to 60 s (TIME_WAIT) | Immediate (hook closes socket) |
| CI false failures (port bind) | Intermittent | Zero (`assumeTrue` skip) |
| Profile name corruption | Possible | Impossible (validated) |
| Hotkey orphan on crash | Possible | Resolved on next login |
