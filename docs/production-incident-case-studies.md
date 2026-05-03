# Production Incident Case Studies — VisionGuard

**Version**: 10.1  
**Date**: May 2026

---

## Overview

This document captures real production defects discovered through development, testing, and hardening sprints. Each incident is presented with timeline, root-cause analysis, impact, and remediation so future contributors understand why specific design decisions were made.

---

## Incident 1 — Phase Drift in Dual-Timer Design

**ID**: B-1  
**Severity**: High  
**Version introduced**: v1.x–v8.x  
**Fixed in**: v8.3 (Codebase Hardening)

### Symptom

Users reported that the reminder countdown displayed in the status panel and the actual notification fired at inconsistent intervals. A user configured a 20-minute interval but would receive a notification after 19 minutes 42 seconds, or the countdown would show "0:00" for several seconds before the notification fired.

### Timeline

| Time | Event |
|------|-------|
| T+0 | User launches VisionGuard; `Reminder.start()` arms two independent `java.util.Timer` tasks |
| T+0 | Timer A: drives the countdown display (tick every 1 s, decrements `remainingMs`) |
| T+0 | Timer B: fires the actual notification (scheduled at `periodInMilliseconds`) |
| T+0 to T+20m | Both timers drift independently; JVM scheduling jitter accumulates |
| T+19m42s | Timer B fires notification early |
| T+20m00s | Timer A reaches zero — countdown display shows "0:00" even though notification already fired |
| T+20m00s | Timer A schedules next notification independently; desync continues |

### Root Cause

Two `java.util.Timer` instances managed the display and notification independently. `java.util.Timer` uses a single background thread and is subject to JVM scheduling jitter. Over a 20-minute interval, per-tick drift of ±5 ms accumulated to 300+ ms desync. Additionally, `periodInMilliseconds` was a `static` field on `Reminder`, causing all instances (including test instances) to share the same state — a latent mutation bug that surfaced when tests ran concurrently.

### Impact

- Notifications fired up to 30 seconds before or after the user-configured interval.
- The countdown display became untrustworthy as a "time until break" indicator.
- Snooze self-heal was broken: after a snooze, `periodInMilliseconds` reset to the original value but `remainingMs` in the display timer was out of sync.

### Remediation

**Single tick() clock**: A single `java.util.Timer` now fires every 1 000 ms. `tick()` both decrements `remainingMs` and fires the notification when `remainingMs ≤ 0`. The display and the notification are driven by exactly the same counter — phase drift is impossible.

**Instance field**: `periodInMilliseconds` was converted to an instance field `userIntervalMs`, eliminating the static mutation race.

**Snooze self-heal**: `snoozeForMinutes(n)` sets `remainingMs` only; `userIntervalMs` is never touched. When the snooze countdown reaches zero, `remainingMs` resets to `userIntervalMs` automatically.

```java
// Before (broken)
static long periodInMilliseconds = 20 * 60_000;  // shared across instances
Timer countdownTimer = new Timer();               // drives display
Timer notifyTimer    = new Timer();               // fires notification
// Drift: countdownTimer and notifyTimer desync over time

// After (fixed)
long userIntervalMs;                              // instance field
void tick() {                                     // single Timer fires every 1 s
    remainingMs -= 1_000;
    if (remainingMs <= 0) {
        sendReminderNotification();
        remainingMs = userIntervalMs;             // self-heal on same path
    }
    Platform.runLater(() -> remainingTimeProperty.set(remainingMs));
}
```

### Tests Added

`ReminderCountdownTest` — 11 headless tests using `tick()` injection and `notifyHook` to verify countdown accuracy, snooze self-heal, and boundary conditions.

---

## Incident 2 — Instance Lock Socket Never Closed

**ID**: C-01  
**Severity**: Medium  
**Version introduced**: v1.x  
**Fixed in**: v10.0 (Production Hardening)

### Symptom

On Windows, killing VisionGuard via Task Manager and immediately relaunching it would sometimes fail with the single-instance guard (port 47247 still showing as bound), forcing users to wait ~30 seconds for the OS to reclaim the port. In rare cases, the ghost socket prevented a new instance from starting until a system reboot.

### Root Cause

`instanceLock` (`ServerSocket` bound to `127.0.0.1:47247`) was opened in `main()` and held for the process lifetime. No shutdown hook or `finally` block closed it. On a clean `System.exit()` call the JVM garbage collector would eventually close it, but `TIME_WAIT` state on the loopback could hold the port for up to 60 seconds. On a hard kill (Task Manager), the OS holds the socket in `CLOSE_WAIT` until the ephemeral timeout.

### Impact

- Users who terminated VisionGuard via Task Manager could not relaunch for up to 60 seconds.
- Automated test runs that launched and terminated VisionGuard as part of integration testing would intermittently fail the `BindException` detection path.

### Remediation

A JVM shutdown hook now closes `instanceLock` as the very first action in `AppShutdown.exit()`:

```java
// In main():
Runtime.getRuntime().addShutdownHook(new Thread(() -> {
    try { if (instanceLock != null) instanceLock.close(); }
    catch (IOException ignored) {}
}));

// AppShutdown.exit() (step 9):
if (instanceLock != null && !instanceLock.isClosed()) {
    instanceLock.close();
}
```

The shutdown hook fires on SIGTERM, clean exit, and uncaught exception — covering all exit paths including Task Manager termination on Windows (which sends `WM_CLOSE` → graceful JVM shutdown).

---

## Incident 3 — System.exit() Bypassing Cleanup in Tray Exit

**ID**: C-02  
**Severity**: Medium  
**Version introduced**: v2.x  
**Fixed in**: v10.0

### Symptom

When a user clicked **Exit** from the system tray right-click menu, the process terminated immediately but:
- The `WellnessLog` final entry for the session was not persisted (today's break count dropped by 1–2 breaks).
- JavaFX `Timeline` instances (`widgetTimeline`, `focusPulse`) were not stopped, causing JavaFX to log `Thread 'JavaFX Application Thread' is not alive` warnings in the process's stderr on some machines.
- The global hotkeys registered via `RegisterHotKey` were not explicitly unregistered, leaving orphaned registrations in the Windows message queue until the next login.

### Root Cause

The tray **Exit** menu item's `ActionListener` called `System.exit(0)` directly. `System.exit()` triggers JVM shutdown hooks but skips any explicit teardown logic inside the application. The `AppShutdown` class existed but was never wired to the tray exit path.

### Impact

- Up to 2 breaks per day could be lost from the wellness history.
- On machines with strict hotkey conflict detection, orphaned `RegisterHotKey` IDs prevented re-registration on the next launch.

### Remediation

The tray **Exit** item's listener was changed to call `AppShutdown.exit()` instead of `System.exit(0)`. `AppShutdown.exit()` uses an `AtomicBoolean` one-shot guard to prevent re-entrant calls (e.g., if both the tray handler and the JVM shutdown hook fire concurrently):

```java
// Before (broken)
exitItem.addActionListener(e -> System.exit(0));

// After (fixed)
exitItem.addActionListener(e -> AppShutdown.exit());

// AppShutdown.exit() — ordered, idempotent teardown
private static final AtomicBoolean exited = new AtomicBoolean(false);

public static void exit() {
    if (!exited.compareAndSet(false, true)) return;  // one-shot guard
    GlobalHotkeyService.deregister();
    ScreenDimmer.stop();
    FocusSession.stop();
    StandUpReminder.stop();
    Reminder.stop();
    WellnessLog.flush();
    StatusMenuController.stopTimelines();
    trayIcon.remove();
    instanceLock.close();
    Platform.exit();
    System.exit(0);
}
```

---

## Incident 4 — Hardcoded Version String in UpdateChecker

**ID**: M-02  
**Severity**: Low  
**Version introduced**: v7.0  
**Fixed in**: v10.0

### Symptom

Despite `version.properties` being correctly Maven-filtered to inject `${project.version}` at build time, `UpdateChecker` compared the GitHub latest release against the hardcoded string `"1.0"` instead of the built version. Users on release builds always saw an "update available" tray balloon even when running the current version.

### Root Cause

`UpdateChecker.CURRENT_VERSION` was initialised as a literal string constant `"1.0"` in the source code. The `version.properties` Maven filtering pipeline (which replaces `${project.version}` in the resource file at build time) was never wired to `UpdateChecker`.

### Impact

- Every user on every launch saw a false "VisionGuard update available" tray notification.
- Users who disabled auto-update to silence the spurious balloon lost the genuine update notification when a real new release shipped.

### Remediation

`UpdateChecker.CURRENT_VERSION` now reads `version.properties` at class load time:

```java
public static final String CURRENT_VERSION;
static {
    try (InputStream is = UpdateChecker.class
             .getResourceAsStream("/version.properties")) {
        Properties p = new Properties();
        p.load(is);
        CURRENT_VERSION = p.getProperty("version", "0.0.0");
    } catch (IOException e) {
        CURRENT_VERSION = "0.0.0";
    }
}
```

`version.properties` in `src/main/resources/`:
```properties
version=${project.version}
```

Maven `pom.xml` resource filtering ensures `${project.version}` is substituted with `1.0.0` (from `<version>` tag) at `mvn compile` time.

---

## Incident 5 — SnoozeSignalHandler Process Hung Indefinitely

**ID**: H-04  
**Severity**: Medium  
**Version introduced**: v8.1  
**Fixed in**: v10.0

### Symptom

On slow machines or when Windows PowerShell took unusually long to start, the `SnoozeSignalHandler` dispatched a PowerShell subprocess to send the toast XML but never applied a timeout. If PowerShell hung (e.g., due to a Windows Defender scan of the spawned process), the VisionGuard process accumulated zombie threads — one per unresolved snooze action — leading to thread pool exhaustion after several hours.

### Root Cause

`Process.waitFor()` was called without a timeout argument. On the slow-path, this blocks the calling thread indefinitely.

### Impact

- On affected machines, VisionGuard's thread count grew by 1 per snooze action.
- After ~50 snooze actions (typically 5–10 hours of usage with frequent snoozing), thread-pool exhaustion caused new `Timer` tasks to be silently dropped, meaning reminder notifications stopped firing without any visible error to the user.

### Remediation

```java
// Before (broken)
process.waitFor();

// After (fixed)
boolean finished = process.waitFor(3, TimeUnit.SECONDS);
if (!finished) {
    process.destroyForcibly();
    logger.warning("Toast PowerShell process timed out — killed");
}
```

The 3-second timeout was chosen to be well above the p99 PowerShell startup latency on supported hardware (measured at ~800 ms on HDD-based systems) while being short enough to prevent thread accumulation under pathological conditions.
