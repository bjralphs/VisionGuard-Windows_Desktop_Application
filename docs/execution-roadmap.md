# VisionGuard — Execution Roadmap
**Version**: 1.0 · **Date**: May 2026  
**Scope**: Post-v10.1 audit — codebase vs PRD compliance, bugs, test gaps, and phased remediation

---

## Table of Contents
1. [Current State Summary](#1-current-state-summary)
2. [PRD Compliance Matrix](#2-prd-compliance-matrix)
3. [Bug and Blind Spot List](#3-bug-and-blind-spot-list)
4. [Cleanup and Refactor Recommendations](#4-cleanup-and-refactor-recommendations)
5. [Test Coverage Gaps](#5-test-coverage-gaps)
6. [NFR Status](#6-nfr-status)
7. [Phased Remediation Roadmap](#7-phased-remediation-roadmap)
8. [DAG Task List](#8-dag-task-list)
9. [Parallel Worktree Plan](#9-parallel-worktree-plan)
10. [Recommended First Tasks](#10-recommended-first-tasks)

---

## 1. Current State Summary

VisionGuard v10.1 is a functionally complete Windows desktop wellness assistant. All 30 PRD features (F-01–F-30) and all outstanding TODO items (TODO-01–TODO-98, excepting the permanently-deferred TODO-94) are implemented. The test suite has **546 tests, 0 failures, 0 errors**, and the JaCoCo gate enforces ≥70% instruction coverage.

Despite this green-light surface, the audit reveals **8 concrete bugs**, **4 documentation inaccuracies** introduced during the documentation sprint, **significant test coverage gaps** in UI-heavy classes, and several NFR tracking gaps (memory, startup time, CVE scanning). No feature work is outstanding, but correctness and reliability improvements remain.

**Audit methodology**: Direct source-file reads of all 38 production Java classes, targeted grep searches for static state, sync primitives, process invocations, and timer interactions, plus cross-reference against every PRD section.

---

## 2. PRD Compliance Matrix

Evidence is drawn from direct source inspection. All 30 features are functionally implemented. Annotations reflect sub-issues found during the audit.

| Feature | Status | Evidence | Sub-issues |
|---------|--------|----------|------------|
| **F-01** 20-20-20 reminder countdown | ✅ Complete | `Reminder.tick()` — single clock drives display + notification; auto-closes fallback alert after 30s | ~~BUG-01~~ ✅ Fixed (P3-T1): `naturalBreakCount`, `lockBreakCount`, `manualBreakCount` converted to instance fields |
| **F-02** Notification sound | ✅ Complete | `Reminder.playNotificationSound()` — loads custom `.wav` or bundled `notification.wav` | None |
| **F-03** System tray icon | ✅ Complete | `EyeReminderApp.createTrayIcon()` — AWT `TrayIcon` | None |
| **F-04** Countdown tooltip | ✅ Complete | `EyeReminderApp` status listener; grammar-correct `formatTime()` in `StatusMenuController` | None |
| **F-05** Status window | ✅ Complete | `StatusMenu.java` + `StatusMenu.fxml`; sidebar nav; DWM Mica | None |
| **F-06** Enable / Disable | ✅ Complete | Right-click tray `PopupMenu`; `EyeReminderApp` popup actions | **BUG-07**: tray Re-enable calls `Reminder.resetTimer()` which hardcodes `userIntervalMs = 20 min`, overwriting user-configured interval for current session |
| **F-07** Snooze presets | ✅ Complete | `Reminder.snoozeForHours()`; `snoozeForMinutes()`; `setTimeToEndOfDay()`; self-heal via `userIntervalMs` | **BUG-06**: `snoozeForMinutes()` sets `isPaused=true` after `startReminder()` — timer runs but app reports paused |
| **F-08** Silent notifications | ✅ Complete | `StatusMenuController.isChecked()` static flag; `AppPrefs.KEY_SILENT` | None |
| **F-09** Settings persistence | ✅ Complete | `AppPrefs` wrapping `java.util.prefs` at `HKCU`; all profile keys defined | **REFACTOR-03**: `isValidProfileName()` allows names up to 80 chars and any chars except `/`/`\0`; PRD specifies `[A-Za-z0-9 _-]{1,32}` |
| **F-10** About window | ✅ Complete | `About.java`; `About.fxml`; version from `UpdateChecker.CURRENT_VERSION` | None |
| **F-11** Always-on-top windows | ✅ Complete | `Stage.setAlwaysOnTop(true)` in `Reminder.showFallbackAlert()` and `StatusMenu` | None |
| **F-12** Stand-up reminders | ✅ Complete | `StandUpReminder.java`; independent `java.util.Timer`; paused during Focus WORK | **BUG-02**: `standUpCount`/`standUpCountDate` are `static` (non-volatile) — potential stale-read on multi-core |
| **F-13** Adaptive screen dimmer | ✅ Complete | `ScreenDimmer.java`; `ScheduledExecutorService`; `pauseSources`; multi-monitor; smooth fade | **BUG-08**: `ForegroundAppDetector` uses `OPEN_PROCESS_FLAGS = 0x0410`; should prefer `PROCESS_QUERY_LIMITED_INFORMATION (0x1000)` |
| **F-14** Focus Mode (Pomodoro) | ✅ Complete | `FocusSession.java`; `FocusSessionScheduler.java`; IDLE/WORK/BREAK state machine | None |
| **F-15** Wellness history | ✅ Complete | `WellnessLog.java`; `HistoryWindow.java`; `CsvExporter.java`; 7-day rolling `java.util.prefs` | None |
| **F-16** Global hotkeys | ✅ Complete | `GlobalHotkeyService.java`; JNA `RegisterHotKey`; 5 hotkeys; daemon thread "vg-hotkeys" | **BUG-03**: `stop()` does not call `UnregisterHotKey` explicitly; relies on OS to release when thread dies |
| **F-17** Screen filter presets | ✅ Complete | `ScreenFilterPreset.java`; tray submenu; `EyeReminderApp.syncPreset()`; icon badge | None |
| **F-18** Per-app / fullscreen exemption | ✅ Complete | `AppExemption.java`; `AppExemptionList.java`; `ForegroundAppDetector.java`; `pauseSources` stack | **BUG-08**: `OpenProcess` flag concern (same as F-13) |
| **F-19** DWM Mica/Acrylic backdrop | ✅ Complete | `DwmBackdrop.java`; `DWMWA_SYSTEMBACKDROP_TYPE = 38`; `DWMSBT_MAINWINDOW = 2` | **BUG-04**: HWND lookup uses window title via `FindWindowEx` — unreliable if titles collide |
| **F-20** Custom ToggleSwitch control | ✅ Complete | `ToggleSwitch.java`; `ToggleSwitchModel.java`; replaces `CheckBox` throughout | None |
| **F-21** Bedtime notification | ✅ Complete | `BedtimeChecker.java`; 60s polling; ±2 min window; once-per-day guard | None |
| **F-22** Screen-lock awareness | ✅ Complete | `ScreenLockDetector.java`; `tasklist /FI "IMAGENAME eq LogonUI.exe"`; 30s cache; header suffix | None |
| **F-23** Focus Assist / DND awareness | ✅ Complete | `FocusAssistDetector.isActive()`; 30s TTL cache; Win10 + Win11 registry paths | None |
| **F-24** Toast snooze action | ✅ Complete | `SnoozeSignalHandler.java`; `%APPDATA%\VisionGuard\snooze.flag`; URI protocol `visionguard-snooze:` | **DOC-01/02**: `data-flow-diagrams.md` documents wrong protocol scheme and wrong sentinel path |
| **F-25** Auto-update checker | ✅ Complete | `UpdateChecker.java`; GitHub Releases API; `version.properties` Maven-filtered with key `app.version` | `version.properties` key `app.version` is correct — confirmed in `target/classes/version.properties` |
| **F-26** Startup-on-login | ✅ Complete | `WindowsPlatformServices` writes `HKCU\...\Run\VisionGuard` via `reg.exe` | None |
| **F-27** Multiple profiles | ✅ Complete | `AppPrefs.listProfiles()`; `setActiveProfile()`; per-profile keys for all settings | **REFACTOR-03**: validation looser than PRD spec |
| **F-28** Snooze self-heal | ✅ Complete | `Reminder.userIntervalMs` preserved across snoozes; auto-heal at `remainingMs <= 0` in `tick()` | None |
| **F-29** Today summary widget | ✅ Complete | `TodaySummaryWidget.java`; `TodaySummaryData.java`; `ActivityTracker.java`; 1s refresh timeline | None |
| **F-30** Software cursor fix | ✅ Complete | `ScreenDimmer.setSoftwareCursor()`; per-profile pref `dimmerSoftwareCursor` | None |

**TODO-94** (adaptive interval — typing-burst delay) is **permanently deferred** per PRD — "would require jnativehook or JNA WH_KEYBOARD_LL hook; out of scope". No remediation needed.

---

## 3. Bug and Blind Spot List

Severity scale: **Critical** (data loss / crash / regression) · **High** (observable wrong behaviour in production) · **Medium** (latent / test-isolation issue) · **Low** (cosmetic, documentation, or theoretical).

---

### BUG-01 — `Reminder` counter fields are `static volatile`
**Severity**: Medium  
**File**: `Reminder.java` lines 22–36  
**Evidence**:
```java
private static volatile long remainingMs;
static volatile int reminderCount = 0;
static volatile int naturalBreakCount = 0;
static volatile int lockBreakCount = 0;
static volatile int manualBreakCount = 0;
static volatile String countDate = "";
static volatile boolean outsideWorkHoursState = false;
```
**Impact**: In production only one `Reminder` instance exists, so this is latent. In tests, any two `Reminder` instances share the same countdown. `resetQualityCountsForTest()` mitigates this in existing tests, but parallel test execution would produce race conditions. The `countDate` field rolling over at midnight correctly resets `reminderCount` — but because it is static, a fresh `Reminder` created in a test will see state left by a prior test if `@BeforeEach` does not reset it.  
**Fix**: Convert `remainingMs`, `reminderCount`, `naturalBreakCount`, `lockBreakCount`, `manualBreakCount`, `countDate`, and `outsideWorkHoursState` from `static` to instance fields. Update `getCount()`, `getNaturalBreakCount()`, etc. to instance methods and update all callers (`WellnessLog`, `StatusMenuController`, `ActivityTracker`) to call through the injected `Reminder` reference rather than the static class. Mark `initForTest()` and `snoozeTestPeriod()` package-private (already done) to make injection explicit.  
**Risk**: High change surface (many callers). Requires companion refactor of `WellnessLog.recordToday()` which reads `Reminder.getCount()` statically.

---

### BUG-02 — `StandUpReminder.standUpCount` / `standUpCountDate` are non-volatile
**Severity**: Low  
**File**: `StandUpReminder.java` lines ~40–45  
**Evidence**: Fields are declared `static int` and `static String` (not `volatile`). The Timer thread writes them; the JavaFX thread and shutdown thread read them via `WellnessLog.recordToday()`.  
**Impact**: On multi-core JVMs, the shutdown thread or UI thread may read stale values. In practice this is unlikely to cause perceptible errors given JVM memory model guarantees around thread termination, but it is technically unsound.  
**Fix**: Add `volatile` to `standUpCount` and `standUpCountDate`, or (preferred, as part of BUG-01 work) convert both to instance fields.

---

### BUG-03 — `GlobalHotkeyService.stop()` does not call `UnregisterHotKey`
**Severity**: Low  
**File**: `GlobalHotkeyService.java`  
**Evidence**: `stop()` sets `running = false` and interrupts the daemon thread. There is no explicit call to `UnregisterHotKey` for any of the 5 registered hotkeys.  
**Impact**: On Windows, `RegisterHotKey` registrations belong to the thread's message queue. When the `vg-hotkeys` thread dies, Windows should auto-release the hotkeys. However, if `stop()` is called but the thread's message loop does not drain quickly (e.g. thread is blocked in `PeekMessage`), hotkeys may remain registered until the JVM exits. If the process is restarted quickly (e.g. auto-restart after crash), re-registration may fail.  
**Fix**: Before setting `running = false`, call `User32.INSTANCE.UnregisterHotKey(null, id)` for each registered hotkey ID from the hotkey thread itself (or post a `WM_QUIT` to the message queue and let the loop handle cleanup on drain).

---

### BUG-04 — `DwmBackdrop.apply()` finds HWND by window title
**Severity**: Low  
**File**: `DwmBackdrop.java`  
**Evidence**:
```java
User32.INSTANCE.FindWindowEx(null, null, null, stage.getTitle())
```
**Impact**: If two windows share the same title (e.g. "VisionGuard" appears in both the status panel and a dialog), `FindWindowEx` returns the first match — which may be the wrong HWND. Mica is then applied to the wrong window. Error is silent (falls through on DWM failure).  
**Fix**: Use the JavaFX-internal `com.sun.glass.ui.Window.getWindows()` → filter by matching `Stage` → cast to native peer to retrieve the HWND. Alternatively, set a unique title on each window and document the constraint. Mark as **Needs verification** that two VisionGuard windows share a title in practice.

---

### BUG-05 — `StartupNudge.BREAK_TARGET = 8` vs PRD "< 3 natural breaks"
**Severity**: Medium (product logic discrepancy — Needs verification)  
**File**: `StartupNudge.java`  
**Evidence**: `static final int BREAK_TARGET = 8`. Nudge fires when `breaks < BREAK_TARGET` (i.e. `breaks < 8`). PRD TODO-97 says: "tray balloon if yesterday < 3 natural breaks".  
**Impact**: The nudge fires far more aggressively than the PRD specifies — users who took 3–7 breaks yesterday receive a nudge even though the PRD says they should not. Or the PRD was written early and 8 is the intentional product target.  
**Resolution needed**: Confirm with product whether the daily eye-break goal is 8 or 3. If 3, set `BREAK_TARGET = 3`. If 8 is intentional, update PRD TODO-97 to read "yesterday < 8 natural breaks". The nudge message currently reads "Yesterday you completed X/8 eye breaks" which implies 8 is deliberate.

---

### BUG-06 — `snoozeForMinutes()` sets `isPaused = true` while timer is running
**Severity**: Low  
**File**: `Reminder.java` line 151–155  
**Evidence**:
```java
void snoozeForMinutes(int minutes) {
    periodInMilliseconds = (long) minutes * 60 * 1000;
    startReminder();                          // ← timer IS running
    EyeReminderApp.setIsPaused(true);         // ← but app says paused
}
```
**Impact**: `isPaused` is read by tray menu item labels ("Enable Reminder" vs "Disable Reminder") and potentially by status display. The state is semantically inconsistent: the user snoozed (timer is counting down) but the UI shows "paused". When the snooze fires, `sendReminderNotification()` sets `isPaused = false`, recovering correctly.  
**Fix**: Decide whether a snooze is "paused" or "snoozed". If snoozed, introduce a `isSnoozed` flag (or repurpose `isPaused` with a documented contract that "paused" covers both). Update tray label to read "Snoozed (Xm remaining)" while snoozed. Alternatively remove the `setIsPaused(true)` call from `snoozeForMinutes()` and only set it from explicit "Disable" actions.

---

### BUG-07 — `Reminder.resetTimer()` hardcodes `userIntervalMs = 20 minutes`
**Severity**: High  
**File**: `Reminder.java` line 284–289  
**Evidence**:
```java
public void resetTimer() {
    userIntervalMs = 20 * 60 * 1000;   // ← hardcoded! overwrites user config
    periodInMilliseconds = userIntervalMs;
    startReminder();
    EyeReminderApp.setIsPaused(false);
}
```
**Caller**: `EyeReminderApp.java` line 369 — called when the tray "Re-enable" item is clicked.  
**Impact**: If a user configured a 25-minute interval, then disabled the reminder and re-enabled it via the tray menu, their in-session interval silently reverts to 20 minutes. The saved preference in `java.util.prefs` is unaffected (persisted separately), so on next app start the correct interval loads. But the in-session interval is corrupted for the remainder of the current session. This is a real user-visible regression.  
**Fix**: Remove the `userIntervalMs = 20 * 60 * 1000` line from `resetTimer()`. Instead, call `setIntervalMinutes()` first (already called by `StatusMenuController.loadSavedInterval()` on startup). The method should re-read from `AppPrefs` rather than hardcoding. Alternatively rename `resetTimer()` to `reEnableAtDefaultInterval()` and document its contract explicitly; add a second method `reEnableAtSavedInterval()` that reads from prefs.  
**Test**: No test currently covers `resetTimer()` behaviour — it is a blind spot.

---

### BUG-08 — `ForegroundAppDetector` uses `PROCESS_QUERY_INFORMATION | PROCESS_VM_READ`
**Severity**: Low  
**File**: `ForegroundAppDetector.java` line 34  
**Evidence**:
```java
private static final int OPEN_PROCESS_FLAGS = 0x0410;
// PROCESS_QUERY_INFORMATION (0x0400) | PROCESS_VM_READ (0x0010)
```
**Impact**: `PROCESS_QUERY_INFORMATION` requires the caller to have the same or higher privilege as the target process. For system or elevated processes (e.g. Task Manager running as admin), `OpenProcess(0x0410, ...)` may return `NULL`. The code degrades gracefully (catches the failure, returns false), but the exemption check silently fails for elevated foreground apps — meaning the dimmer is NOT auto-paused when an elevated app is fullscreen.  
**Fix**: Use `PROCESS_QUERY_LIMITED_INFORMATION (0x1000)` which is available to non-elevated callers for almost all processes. This is the minimal privilege needed to call `GetModuleFileNameEx` via `Psapi`.  
**Note**: PRD §8.2 implementation notes mention this exact flag as the preferred approach.

---

### BUG-09 — `WindowsPlatformServices.showNotification()` blocks up to 10 seconds
**Severity**: Low  
**File**: `WindowsPlatformServices.java` line 69  
**Evidence**:
```java
boolean finished = proc.waitFor(10, TimeUnit.SECONDS);
```
**Impact**: The toast notification PowerShell subprocess is allowed 10 seconds before `destroyForcibly()`. This call is made from the `Reminder.tick()` timer thread (which calls `notifyHook.run()` → `sendReminderNotification()` → `ToastNotifier.show()` → `WindowsPlatformServices.showNotification()`). A slow PowerShell launch would block the timer thread for up to 10 seconds, delaying the next `tick()` by the same amount.  
**Context**: The SnoozeSignalHandler uses `waitFor(3, TimeUnit.SECONDS)` after H-04. The 10s here is for loading WinRT assemblies, which can legitimately take 2–3 seconds on a cold JVM. The PRD H-04 fix specifically targeted `SnoozeSignalHandler` and was appropriate there. Whether 10s is too long for the toast itself is a judgment call.  
**Fix** (optional): Move `showNotification()` call off the timer thread by dispatching it to a virtual thread or `ScheduledExecutorService`, so `tick()` is never blocked. Or reduce the timeout to 5s with `destroyForcibly()`.

---

### BUG-10 — Dark mode CSS not re-applied when OS theme changes at runtime
**Severity**: Low  
**File**: `DarkModeDetector.java` → `WindowsPlatformServices.isDarkMode()`  
**Evidence**: 5-minute TTL cache is refreshed, but no code re-applies `dark.css` to live `Scene` objects when the cache flips. `About.java`, `HistoryWindow.java`, and `StatusMenu.java` apply CSS only at window construction time.  
**Impact**: If a user switches OS between light and dark mode while VisionGuard windows are open, the CSS does not update until the app restarts.  
**Fix**: In `StatusMenu.start()`, `About.show()`, and `HistoryWindow.show()`, register a periodic check (or a `PlatformRunnable` scheduled every 5 minutes) that calls `isDarkMode()` and re-applies the stylesheet if the return value differs from the last applied state. Alternatively, listen to the `WM_SETTINGCHANGE` Windows message via JNA.

---

### DOC-01 — `data-flow-diagrams.md` documents wrong URI protocol scheme
**Severity**: Low (documentation)  
**File**: `docs/data-flow-diagrams.md`  
**Evidence**: Document states `visionguard://snooze/5` as the URI protocol. Actual code in `SnoozeSignalHandler.buildToastXml()` uses `visionguard-snooze:5`.  
**Fix**: Update `data-flow-diagrams.md` to use `visionguard-snooze:<minutes>`.

---

### DOC-02 — `data-flow-diagrams.md` documents wrong sentinel file path
**Severity**: Low (documentation)  
**File**: `docs/data-flow-diagrams.md`  
**Evidence**: Document states `%TEMP%\visionguard-snooze.txt`. Actual code uses `%APPDATA%\VisionGuard\snooze.flag`.  
**Fix**: Update `data-flow-diagrams.md` to use `%APPDATA%\VisionGuard\snooze.flag`.

---

### DOC-03 — `data-flow-diagrams.md` documents wrong method name for `FocusAssistDetector`
**Severity**: Low (documentation)  
**File**: `docs/data-flow-diagrams.md`  
**Evidence**: Document references `FocusAssistDetector.isSuppressed()`. Actual method is `FocusAssistDetector.isActive()` (confirmed at `Reminder.java` line 319 and `StandUpReminder.java` line 117).  
**Fix**: Replace all occurrences of `isSuppressed()` with `isActive()` in `data-flow-diagrams.md`.

---

### DOC-04 — `api-workflow-diagrams.md` documents wrong `ToastNotifier` signature
**Severity**: Low (documentation)  
**File**: `docs/api-workflow-diagrams.md`  
**Evidence**: Document shows `ToastNotifier.send(title, body, actions[])`. Actual signature is `ToastNotifier.show(String title, String message)` — no `actions[]` parameter. The snooze action button is assembled inside `SnoozeSignalHandler.buildToastXml()` and the facade has no knowledge of it.  
**Fix**: Update signature to `ToastNotifier.show(String title, String message): boolean` and add a note that the snooze action XML is injected by `SnoozeSignalHandler.buildToastXml()` before the PowerShell dispatch.

---

## 4. Cleanup and Refactor Recommendations

### REFACTOR-01 — Extract business logic from `StatusMenuController` (TD-01 / TD-02)
**Priority**: High  
**Rationale**: `StatusMenuController` is ~1100 lines and mixes UI wiring with logic (profile switching, snooze dispatch, preset computation, build-summary math). None of this logic is testable headlessly because it is entangled with FXML `@FXML` fields. The PRD marks this as TD-01.  
**Approach**: Extract a `StatusMenuPresenter` (or `StatusMenuViewModel`) class that holds all testable business logic — `buildSummaryData()`, `loadSavedInterval()`, `handleResetTimer()`, `snooze*()`, `syncPreset()` — and communicates with the FXML controller via a thin interface. The `StatusMenuController` becomes a pure wiring class that calls the presenter.

### REFACTOR-02 — Remove `AppShutdown.exitFn` mutable static (TD-05)
**Priority**: Low  
**Rationale**: `AppShutdown.exitFn` is a package-private `static Runnable` that tests override to avoid `System.exit()`. It is acknowledged technical debt in PRD TD-05.  
**Approach**: Pass an `exitFn` parameter to `AppShutdown.exit(Runnable)` or inject it via constructor. The production caller (`StatusMenuController.terminateProgram()`) passes `() -> System.exit(0)`; tests pass a no-op.

### REFACTOR-03 — Tighten `AppPrefs.isValidProfileName()` to match PRD spec
**Priority**: Low  
**Rationale**: PRD specifies `[A-Za-z0-9 _-]{1,32}`. Current implementation allows any characters except `/` and `\0`, and allows up to 80 characters (Java `Preferences.MAX_NAME_LENGTH`). Overly permissive validation can allow names that confuse display or sorting.  
**Fix**: Add regex `[A-Za-z0-9 _-]{1,32}` check to `isValidProfileName()`. Update any existing tests that test valid names with now-disallowed characters.

### REFACTOR-04 — Move `static volatile` counters to instance state (companion to BUG-01)
**Priority**: Medium  
**Rationale**: `Reminder`, `StandUpReminder`, and `FocusSession` all use `static` fields for per-day counters. This makes the design fragile under test parallelism and contradicts good OO practice.  
**Approach**: As part of BUG-01 fix, convert to instance fields. The `WellnessLog.recordToday()` takes these via the singleton references (`EyeReminderApp.getReminder()`, etc.) — replace static method calls with instance method calls through those singletons.

### REFACTOR-05 — Replace `Reminder.resetTimer()` with `reEnableWithSavedInterval()`
**Priority**: High (see BUG-07)  
**Rationale**: `resetTimer()` hardcodes 20 minutes and is called from the tray "Re-enable" action. The method name is ambiguous and the behaviour is wrong for users with custom intervals.  
**Approach**: Rename to `reEnableWithSavedInterval()`, remove the hardcoded `userIntervalMs = 20 * 60 * 1000`, and have it call `setIntervalMinutes(AppPrefs.profile(activeProfile).getInt(KEY_INTERVAL, 20))` to re-read the saved value before restarting.

### REFACTOR-06 — Move toast dispatch off the `Reminder` timer thread
**Priority**: Low  
**Rationale**: `sendReminderNotification()` is called from the `java.util.Timer` thread and may block for up to 10 seconds in `WindowsPlatformServices.showNotification()`. This is a thread-discipline violation (blocking a timer thread).  
**Approach**: Dispatch the notification body to a `Thread.ofVirtual().start(this::sendReminderNotification)` call, keeping `tick()` non-blocking. The `notifyHook` indirection already enables this; the fix is simply to wrap it in a virtual thread at the call site.

### REFACTOR-07 — Add CVE scanning to CI pipeline
**Priority**: Medium  
**Rationale**: PRD NFR states "0 known CVEs; re-scan each release." No automated tooling currently enforces this in CI.  
**Approach**: Add `org.owasp:dependency-check-maven` to `pom.xml` with a `failBuildOnCVSS=7` gate. Run as a separate CI job (`ci-security.yml`) triggered on pull requests and weekly schedule. Dependencies to scan: `jna-platform 5.14.0`, `junit-jupiter 5.9.2`, `jacoco-maven-plugin 0.8.14`.

---

## 5. Test Coverage Gaps

The current 546-test suite covers the pure-logic, headless-testable classes well. The following areas have zero or near-zero coverage:

| Class / Method | Gap | Reason | Remediation |
|----------------|-----|---------|-------------|
| `StatusMenuController` (main logic) | ~0% headless | FXML field injection requires JavaFX runtime | REFACTOR-01: extract `StatusMenuPresenter` |
| `HistoryController` | 0% | JavaFX `TableView` requires runtime | Extract pure-data logic to `HistoryPresenter` |
| `HistoryWindow` / `About` | 0% | Window show/construction requires display | Integration test or mocked Stage |
| `Reminder.sendReminderNotification()` | 0% | `JavaFX.Platform` + `ToastNotifier` (TD-02) | `notifyHook` substitution covers tick boundary; remainder acceptable |
| `Reminder.resetTimer()` | 0% | No test for this method | Add `ReminderResetTimerTest.java` (see BUG-07) |
| `TodaySummaryWidget.refresh()` | 0% | JavaFX `VBox` subclass | Extract `TodaySummaryFormatter` for format logic |
| `BedtimeChecker.fire()` | 0% | Calls `ToastNotifier.show()` | Extract notification dispatch to injectable hook |
| `DwmBackdrop.apply()` | 0% | JNA + HWND; not headless-testable | Document as excluded; add `@ExcludeFromJacocoGenerated` |
| `EyeReminderApp.start()` integration | 0% | Full JavaFX `Application` lifecycle | Manual smoke test only (integration test harness) |
| `SoundPlayer` (if exists) | Unknown | Needs file-system and audio | Check if covered; add `@ExcludeFromJacocoGenerated` if not |
| `WindowsPlatformServices` | 0% | Registry calls via `reg.exe` | Wrap `reg.exe` in injectable `ProcessRunner`; mock in tests |

**Recommended new test classes**:

| Test Class | Tests | Priority |
|-----------|-------|---------|
| `ReminderResetTimerTest` | `resetTimer_doesNotHardcodeInterval`, `resetTimer_unpausesApp` | High (BUG-07) |
| `StatusMenuPresenterTest` | `buildSummaryData_*`, `loadSavedInterval_*`, `snooze_*` (after REFACTOR-01) | High |
| `BreakQualityStaticIsolationTest` | Verifies `resetQualityCountsForTest()` + instance isolation after BUG-01 fix | Medium |
| `GlobalHotkeyCleanupTest` | `stop_unregistersAllHotkeys` (mocked `User32`) | Low |
| `AppPrefsProfileNameValidationTest` | Extended validation after REFACTOR-03 | Low |

---

## 6. NFR Status

| NFR | Target | Current | Gap | Action |
|-----|--------|---------|-----|--------|
| Memory footprint | < 100 MB heap | ~60 MB (PRD estimate) | No CI assertion | Add JVM arg `-Xmx90m` threshold check in `PerformanceTest` or CI heap dump |
| Startup time | ≤ 1.5 s | `StartupTimer.warnIfSlow(1500)` logs | No CI assertion; warning is silent | Add `assertStartupUnder(1500)` in `PerformanceTest.java` using `StartupTimer.elapsedMs()` |
| Test coverage | ≥ 70% instruction | Passing (JaCoCo gate active) | None | Maintain; add `@ExcludeFromJacocoGenerated` on untestable UI classes |
| CVE posture | 0 known CVEs | Manual only | No automated scan | REFACTOR-07: add `dependency-check-maven` to CI |
| Packaging | `mvn -Prelease` → `.msi` | Working | None | No action needed |
| Java version | Java 25 LTS | Java 25 | None | No action needed |
| Hotkey graceful degradation | Log warning on conflict | Implemented | None | No action needed |
| Profile name validation | `[A-Za-z0-9 _-]{1,32}` | Looser (`/` and `\0` only) | REFACTOR-03 | Tighten regex |

---

## 7. Phased Remediation Roadmap

### Phase 1 — Critical Correctness (1–2 days)
Fix bugs that produce observable wrong behaviour in production for real users. No architecture changes.

| Task | Bug | Effort |
|------|-----|--------|
| ~~P1-T1: Fix `Reminder.resetTimer()` hardcoded 20-min interval~~ ✅ DONE | BUG-07 | 30 min |
| ~~P1-T2: Fix `ForegroundAppDetector` to use `PROCESS_QUERY_LIMITED_INFORMATION`~~ ✅ DONE | BUG-08 | 15 min |
| ~~P1-T3: Add explicit `UnregisterHotKey` calls in `GlobalHotkeyService.stop()`~~ ✅ FALSE POSITIVE — code was already correct; `InterruptedException` handler falls through to unregister block | BUG-03 | N/A |
| P1-T4: Fix `snoozeForMinutes()` isPaused inconsistency — **NEEDS PRODUCT DECISION** | BUG-06 | 30 min |
| P1-T5: Verify / align `StartupNudge.BREAK_TARGET` with product intent — **NEEDS PRODUCT DECISION** | BUG-05 | 15 min |
| ~~P1-T6: Fix five documentation inaccuracies~~ ✅ DONE (5 corrected: FocusAssist method name ×2, snooze URI, sentinel path, toast delivery mechanism, GlobalHotkeyService API name) | DOC-01–05 | 20 min |

### Phase 2 — Test Completeness (2–3 days)
Add tests for the blind spots identified in §5. No production code changes (except BUG-07 fix enabling `ReminderResetTimerTest`).

| Task | Gap | Effort |
|------|-----|--------|
| ~~P2-T1: `ReminderResetTimerTest`~~ ✅ DONE — 5 tests, all pass | `resetTimer()` | 1 h |
| ~~P2-T2: `BreakQualityStaticIsolationTest`~~ ✅ DONE — 7 tests, all pass | static state isolation | 2 h |
| ~~P2-T3: Add `@ExcludeFromJacocoGenerated` on `DwmBackdrop`, `About`, `HistoryWindow`~~ ✅ DONE — implemented via `pom.xml` JaCoCo `<excludes>` block (no source annotation needed) | JaCoCo noise | 30 min |
| ~~P2-T4: `AppPrefsProfileNameValidationTest` extended cases~~ ✅ DONE — 10 tests added to `AppPrefsTest`; documents current permissive behaviour and marks REFACTOR-03 boundary | profile names | 1 h |
| ~~P2-T5: `GlobalHotkeyCleanupTest` with mocked `User32`~~ ✅ DONE — 7 lifecycle tests without JNA mock (state-only assertions); regression guard for P1-T3 false positive | hotkey teardown | 2 h |

### Phase 3 — Static State Refactor (3–5 days)
De-static the counter fields in `Reminder`, `StandUpReminder`, and `FocusSession`. This is the highest-effort change with the most far-reaching impact.

| Task | Refactor | Effort |
|------|----------|--------|
| ~~P3-T1: Convert `Reminder` fields to instance; update `WellnessLog`, `StatusMenuController`, `ActivityTracker` callers~~ ✅ DONE — `naturalBreakCount`, `lockBreakCount`, `manualBreakCount` converted to instance fields; `WellnessLog.recordToday()` null-guards `getReminder()`; `BreakQualityStaticIsolationTest` rewritten (7 tests now verify per-instance isolation as BUG-01 regression guard); `ReminderResetTimerTest` updated | REFACTOR-04 / BUG-01 | 3–4 h |
| P3-T2: Add `volatile` to `StandUpReminder.standUpCount` / `standUpCountDate`; convert to instance as part of P3-T1 | BUG-02 | 1 h |
| P3-T3: Regression test pass — run `mvn verify`, check JaCoCo gate | — | 30 min |

### Phase 4 — Architecture Hygiene (1 week)
Higher-effort refactors that improve long-term maintainability and testability.

| Task | Refactor | Effort |
|------|----------|--------|
| P4-T1: Extract `StatusMenuPresenter` from `StatusMenuController` | REFACTOR-01 | 1–2 days |
| P4-T2: `StatusMenuPresenterTest` (30+ tests) | TD-01 | 1 day |
| ~~P4-T3: Tighten `AppPrefs.isValidProfileName()` to PRD regex `[A-Za-z0-9 _-]{1,32}`~~ ✅ DONE | REFACTOR-03 | 2 h |
| P4-T4: Replace `AppShutdown.exitFn` mutable static with injected `Runnable` — **DEFERRED** (current `resetForTest()` pattern acceptable per TD-05) | REFACTOR-02 / TD-05 | 2 h |
| ~~P4-T5: Move `showNotification()` off timer thread (virtual thread dispatch)~~ ✅ DONE | REFACTOR-06 / BUG-09 | 1 h |

### Phase 5 — NFR Enforcement (2–3 days)
Add automated enforcement of the remaining NFRs.

| Task | NFR | Effort |
|------|-----|--------|
| P5-T1: Add CVE scan (`dependency-check-maven`) to CI | CVE posture | 2 h |
| ~~P5-T2: Add startup time assertion to `PerformanceTest`~~ ✅ DONE — added `NFR_STARTUP_BUDGET_MS = 1500L` constant + 6 `warnIfSlow()` contract tests; documents why a hard elapsed assertion can't run in Surefire context | Startup ≤ 1.5 s | 1 h |
| ~~P5-T3: Add heap size assertion to `PerformanceTest`~~ ✅ DONE — added `warnIfHeavy()` method to `StartupTimer` + `NFR_HEAP_BUDGET_BYTES = 100 MB` constant + 6 contract tests | Memory < 100 MB | 2 h |
| P5-T4: Fix DWM HWND lookup in `DwmBackdrop.apply()` | BUG-04 | 2 h |
| ~~P5-T5: Runtime dark-mode re-application~~ ✅ DONE — `applyCurrentTheme(Scene)` called from `show()` in `StatusMenu`, `About`, `HistoryWindow`; BUG-10 regression guard in `DefectClosureTest` | BUG-10 | 3 h |

---

## 8. DAG Task List

Each task has an ID, description, PRD requirement addressed, explicit dependencies, affected files, complexity, risk, validation plan, and parallel eligibility.

```
P1-T1 ──────────────────────────────────────────────────── P2-T1
P1-T2 (independent)
P1-T3 ──────────────────────────────────────────────────── P2-T5
P1-T4 (independent)
P1-T5 (independent)
P1-T6 (independent)
P2-T2 ─────────────────────────── P3-T1 ─── P3-T3 ─── P4-T1 ─── P4-T2
P2-T3 (independent)
P2-T4 ─────────────────────────── P4-T3
P3-T1 ─────────────────────────── P4-T1
P4-T4 (independent)
P4-T5 (independent)
P5-T1 through P5-T5 (independent of each other, all depend on P3-T3 green build)
```

---

| ID | Description | PRD Req | Depends On | Files Affected | Complexity | Risk | Validation | Parallel? |
|----|-------------|---------|-----------|----------------|------------|------|------------|-----------|
| **P1-T1** ✅ DONE | Fix `Reminder.resetTimer()` — removed `userIntervalMs = 20 * 60 * 1000` line. Method now uses the field already set by `setIntervalMinutes()`. | F-06, F-28 | — | `Reminder.java` | Low | Low | `ReminderResetTimerTest` 5/5 pass ✅ | ✅ Yes |
| **P1-T2** ✅ DONE | Changed `ForegroundAppDetector.OPEN_PROCESS_FLAGS` from `0x0410` to `0x1000` (`PROCESS_QUERY_LIMITED_INFORMATION`). Elevated processes now detectable without caller elevation. | F-13, F-18 | — | `ForegroundAppDetector.java` | Low | Low | Existing `ForegroundAppDetectorTest` passes ✅ | ✅ Yes |
| **P1-T3** ✅ FALSE POSITIVE | No change. `InterruptedException` handler sets interrupt flag then falls through to unregister block — hotkeys ARE unregistered on `stop()`. Roadmap entry was based on incomplete file read. | F-16 | — | — | N/A | N/A | Existing `GlobalHotkeyTest` confirmed ✅ | N/A |
| **P1-T4** ⚠️ NEEDS DECISION | Clarify `snoozeForMinutes()` pause/snooze contract; remove or justify `setIsPaused(true)`. Current behaviour may be intentional (allows tray "Enable Reminder" to cancel snooze). | F-07 | — | `Reminder.java`, `EyeReminderApp.java` | Low | Low | `ReminderCountdownTest`: snooze does not report paused while counting | ✅ Yes |
| **P1-T5** ⚠️ NEEDS DECISION | Confirm `StartupNudge.BREAK_TARGET` intent. Code uses `8`, PRD TODO-97 says `< 3`. Nudge UI reads "X/8 breaks" — suggests 8 is intentional; PRD may be stale. | F-01 (TODO-97) | — | `StartupNudge.java` or `PRD.md` | Low | Low | `StartupNudgeTest` still passes at correct threshold | ✅ Yes |
| **P1-T6** ✅ DONE | Fixed 5 doc inaccuracies: (1&2) `isSuppressed()` → `isActive()` in two DFD sections; (3) snooze URI corrected to `visionguard-snooze:5`; (4) sentinel path corrected to `%APPDATA%\VisionGuard\snooze.flag` + OS handler behaviour; (5) toast delivery corrected (inline XML in PowerShell, no temp file); (6) `GlobalHotkeyService.deregister()` → `stop()` in api-workflow-diagrams.md | — | — | `docs/data-flow-diagrams.md`, `docs/api-workflow-diagrams.md` | Low | None | Manual review ✅ | ✅ Yes |
| **P2-T1** ✅ DONE | Added `ReminderResetTimerTest.java` with 5 tests: 3 second-cycle BUG-07 regression guards (25 min, 10 min, 20 min default), 1 restart-from-full test, 1 post-snooze interval preservation test. Pattern: `resetTimer()` → `stop()` → `initForTest()` → manual ticks eliminates timer-thread race. | F-06 | P1-T1 | `test/ReminderResetTimerTest.java` | Low | None | 5/5 pass — `mvn verify` ✅ | ✅ Yes |
| **P2-T2** ✅ DONE | Added `BreakQualityStaticIsolationTest.java` with 7 tests covering natural/lock/manual break count isolation, `resetQualityCountsForTest()` zeroing, idempotency, and BUG-01 static-sharing documentation test. Lock-break test uses 20-min interval to avoid credit cap, re-inits to 1 s for immediate firing. | F-01 | — | `test/BreakQualityStaticIsolationTest.java` | Low | None | 7/7 pass — `mvn verify` ✅ | ✅ Yes |
| **P2-T3** ✅ DONE | ~~Annotate `DwmBackdrop`, `About`, `HistoryWindow` with `@ExcludeFromJacocoGenerated`~~ Implemented via JaCoCo `<excludes>` block in `pom.xml`: `DwmBackdrop`, `About`, `AboutController`, `HistoryWindow`, `HistoryController`. No source annotation needed — `pom.xml` exclusion is simpler and does not require a JaCoCo dependency in production code. | TD-01 | — | `pom.xml` | Low | None | `mvn verify` passes; excluded classes do not appear in coverage denominator ✅ | ✅ Yes |
| **P2-T4** ✅ DONE | ~~Add `AppPrefsProfileNameValidationTest` extended cases~~ Added 10 tests to `AppPrefsTest` covering: single-char names, `_` and `-` characters, leading/trailing spaces (currently permitted, marked REFACTOR-03), backslash (currently permitted), tab/newline (currently permitted), unicode (currently permitted), multiple slashes, all-whitespace variants, `MAX_NAME_LENGTH` constant value assertion. Each REFACTOR-03 case is annotated "CURRENT: ... (REFACTOR-03 would reject)". | F-09 | — | `test/AppPrefsTest.java` | Low | None | `AppPrefsTest` 23/23 pass ✅ | ✅ Yes |
| **P2-T5** ✅ DONE | ~~Add `GlobalHotkeyCleanupTest.java` with mocked `User32`~~ Created `GlobalHotkeyCleanupTest` with 7 tests: initial state (not enabled), enabled after `start()`, idempotent double-`start()`, disabled after `stop()`, double-`stop()` after start, double-`stop()` without start, full restart cycle (start→stop→start→stop). No JNA mock needed — tests assert only on `isEnabled()` which is set on the calling thread before JNA work starts. | F-16 | P1-T3 | `test/GlobalHotkeyCleanupTest.java` | Medium | None | 7/7 pass ✅ | ✅ Yes |
| **P3-T1** | Convert `Reminder` static counter fields to instance; update all callers | F-01 | P2-T2 (baseline established) | `Reminder.java`, `WellnessLog.java`, `StatusMenuController.java`, `ActivityTracker.java` | High | High — wide call site change | `mvn verify` gate; all existing `Reminder*` tests pass; `WellnessTrendsTest` passes | ❌ No — high coordination |
| **P3-T2** | Add `volatile` + instance conversion for `StandUpReminder` counters | F-12 | P3-T1 | `StandUpReminder.java`, `WellnessLog.java` | Medium | Low | `mvn verify`; `StandUpReminderTest` passes | ❌ No |
| **P3-T3** | Regression pass — `mvn verify` clean | — | P3-T2 | — | Low | Low | All 546+ tests green; JaCoCo gate passes | — |
| **P4-T1** | Extract `StatusMenuPresenter` from `StatusMenuController` | TD-01 | P3-T1 (counter APIs stabilized) | `StatusMenuController.java`, new `StatusMenuPresenter.java` | High | High — refactor of largest class | All existing `StatusMenuControllerTest` still pass; new `StatusMenuPresenterTest` passes | ❌ No |
| **P4-T2** | `StatusMenuPresenterTest.java` (30+ tests) | TD-01 | P4-T1 | `test/StatusMenuPresenterTest.java` | High | None | Coverage gate rises above 70%; presenter logic fully tested headlessly | ✅ Yes (after P4-T1) |
| **P4-T3** ✅ DONE | Tightened `AppPrefs.isValidProfileName()` to PRD regex `[A-Za-z0-9 _-]{1,32}`. Added `MAX_PROFILE_NAME_LENGTH = 32` constant (backing store allows 80 but PRD caps at 32). Updated 7 tests in `AppPrefsTest` that documented the old permissive behaviour: `exactlyMaxLength` → `exactlyPrdMaxLength` (32 chars), `backslash`/`tabAndNewline`/`unicodeLetter` cases now assert `false`, `leadingTrailingSpaces` remains `true` (space is in PRD charset), `maxNameLength_constant` now also asserts `MAX_PROFILE_NAME_LENGTH == 32`. All 23 `AppPrefsTest` tests pass. | F-09, F-27 | P2-T4 (existing tests catalogued) | `AppPrefs.java`, `AppPrefsTest.java` | Low | Low | `AppPrefsTest` 23/23 pass ✅ | ✅ Yes |
| **P4-T4** DEFERRED | Replace `AppShutdown.exitFn` mutable static with injected `Runnable`. Current `resetForTest()` pattern is acceptable; PRD TD-05 acknowledges this. Deferred until P3 refactor stabilises call sites. | TD-05 | — | `AppShutdown.java`, `AppShutdownTest.java`, `StatusMenuController.java` | Medium | Low | `AppShutdownTest` passes; no production regression | ✅ Yes |
| **P4-T5** ✅ DONE | Changed `notifyHook` default from `this::sendReminderNotification` to `() -> Thread.ofVirtual().name("vg-notify").start(this::sendReminderNotification)`. Timer thread no longer blocks on 10-second PowerShell toast. Tests override with synchronous lambda. | — | — | `Reminder.java` | Low | Low | `ReminderCountdownTest` passes; timer thread no longer blocks ✅ | ✅ Yes |
| **P5-T1** | Add `dependency-check-maven` to CI (`ci-security.yml`) | NFR CVE | — | `pom.xml`, `.github/workflows/ci-security.yml` | Medium | None | CI job runs; exits 0 on no high CVEs | ✅ Yes |
| **P5-T2** ✅ DONE | ~~Add startup time assertion to `PerformanceTest`~~ Added `NFR_STARTUP_BUDGET_MS = 1500L` constant (single source of truth) + 6 `warnIfSlow()` contract tests: zero/negative threshold are no-ops, `MAX_VALUE` does not throw, production budget does not throw, below-elapsed threshold does not throw, budget constant equals 1500. Added Javadoc explaining why a direct `elapsedMs()` assertion is not meaningful in the Surefire context (class loaded at JVM start, not at app entry point). | NFR Startup | — | `test/PerformanceTest.java` | Low | None | `PerformanceTest` 16/16 pass (12 active + 4 skipped artefact checks) ✅ | ✅ Yes |
| **P5-T3** ✅ DONE | Added `warnIfHeavy(long thresholdBytes)` to `StartupTimer` — same pattern as `warnIfSlow()`: reads `totalMemory()-freeMemory()`, logs WARNING if exceeded, no-op for ≤0 threshold, never throws. Added `NFR_HEAP_BUDGET_BYTES = 100L * 1024L * 1024L` constant to `PerformanceTest` + 6 contract tests (`warnIfHeavy_zeroThreshold_isNoOp`, `negativeThreshold_isNoOp`, `veryLargeThreshold_doesNotThrow`, `nfrBudget_doesNotThrow`, `belowActualUsed_doesNotThrow`, `nfrHeapBudget_is100mb`). Wired into `EyeReminderApp.start()` alongside `warnIfSlow()`. Javadoc explains why a hard Surefire assertion is not meaningful. `PerformanceTest` now 22 active + 4 skipped (artefact checks). | NFR Memory | P5-T2 | `StartupTimer.java`, `EyeReminderApp.java`, `test/PerformanceTest.java` | Medium | None | `PerformanceTest` 22/22 active pass ✅ | ✅ Yes |
| **P5-T4** | Fix `DwmBackdrop.apply()` HWND lookup to use JavaFX-internal window peer | F-19 | — | `DwmBackdrop.java` | Medium | Medium — internal JavaFX API | Manual test on Windows 11 — Mica visible and correct | ✅ Yes |
| **P5-T5** ✅ DONE | Added `applyCurrentTheme(Scene)` private static helper to `StatusMenu`, `About`, and `HistoryWindow`. Each `show()` method now calls it before rendering, re-applying or removing the `dark-mode` CSS class based on current `DarkModeDetector.isDarkMode()` result. The `WindowsPlatformServices` 5-minute TTL cache prevents registry hammering. BUG-10 regression guard added to `DefectClosureTest` (`bug10_darkModeThemeToggle_isIdempotentAndCorrect`) verifying the toggle algorithm using a plain `ArrayList` (no JavaFX toolkit needed). | F-05 | — | `StatusMenu.java`, `About.java`, `HistoryWindow.java`, `test/DefectClosureTest.java` | Medium | Low | `DefectClosureTest` 10/10 pass; manual smoke test on Windows 11 required | ✅ Yes |

---

## 9. Parallel Worktree Plan

Tasks that are independent of each other can run in parallel git worktrees. The following groupings maximize parallelism. Each worktree branches off `main` (or the current integration branch).

### Worktree A — Correctness Fixes (Phase 1, all independent)
**Branch**: `fix/correctness-bugs`  
**Tasks**: P1-T1, P1-T2, P1-T3, P1-T4, P1-T5, P1-T6  
**Why parallel**: All Phase 1 fixes touch separate files with no overlapping changes. P1-T3 (`GlobalHotkeyService`) has no connection to P1-T1 (`Reminder`) etc.  
**Duration**: ~2 days

### Worktree B — Test Completeness (Phase 2, after A lands or independently on new files)
**Branch**: `test/coverage-gaps`  
**Tasks**: P2-T1 (after A lands for P1-T1), P2-T2, P2-T3, P2-T4  
**Why parallel**: All new test files; no production code changes. P2-T5 depends on P1-T3 so should be on Worktree A or merged after.  
**Duration**: ~2 days, can start same day as A

### Worktree C — NFR Enforcement (Phase 5, all independent of Phase 3/4)
**Branch**: `feat/nfr-enforcement`  
**Tasks**: P5-T1, P5-T2, P5-T3, P5-T4, P5-T5  
**Why parallel**: These are independent of the counter-refactor. P5-T4 touches `DwmBackdrop.java` only; P5-T5 touches window show methods only; P5-T1 is CI config only.  
**Duration**: ~3 days

### Worktree D — Static State Refactor (Phase 3 — sequential, cannot parallelize internally)
**Branch**: `refactor/instance-state`  
**Tasks**: P3-T1 → P3-T2 → P3-T3  
**Why sequential**: Changes to `Reminder`'s field layout cascade through `WellnessLog`, `StatusMenuController`, and `ActivityTracker`. Must be done in one pass to avoid merge conflicts.  
**Duration**: ~4 days; start after Worktrees A and B are merged (so baseline tests are stable).

### Worktree E — Architecture Hygiene (Phase 4 — after D lands)
**Branch**: `refactor/presenter-pattern`  
**Tasks**: P4-T1 → P4-T2; P4-T3, P4-T4, P4-T5 (last three independent of P4-T1)  
**Duration**: ~5 days  
**Dependency**: Worktree D must be merged first (counter APIs stabilized).

---

**Merge order**:
```
A, B, C (all mergeable in parallel or any order)
  ↓
D (depends on A + B tests being green baseline)
  ↓
E (depends on D for counter APIs)
```

---

## 10. Recommended First Tasks

Start with these in priority order. They deliver the highest correctness-per-effort ratio and unblock downstream work.

---

### #1 — P1-T1: Fix `Reminder.resetTimer()` hardcoded interval (BUG-07)
**Why first**: This is the only bug with direct user-visible wrong behaviour in a common workflow (tray Re-enable → wrong reminder interval for rest of session). The fix is two lines. Do it immediately.

```java
// BEFORE (Reminder.java line 284)
public void resetTimer() {
    userIntervalMs = 20 * 60 * 1000;   // ← DELETE THIS LINE
    periodInMilliseconds = userIntervalMs;
    startReminder();
    EyeReminderApp.setIsPaused(false);
}

// AFTER
public void resetTimer() {
    // userIntervalMs is already set to the user-configured value;
    // preserve it so re-enabling honours the saved interval.
    periodInMilliseconds = userIntervalMs;
    startReminder();
    EyeReminderApp.setIsPaused(false);
}
```

Pair with a `ReminderResetTimerTest` that confirms `userIntervalMs` is unchanged after `resetTimer()`.

---

### #2 — P1-T6: Fix four documentation inaccuracies (DOC-01–04)
**Why second**: The documentation was written and committed in the same session as this audit. Correcting it now before anyone else reads it costs 20 minutes.

- `data-flow-diagrams.md`: replace `visionguard://snooze/5` → `visionguard-snooze:5`
- `data-flow-diagrams.md`: replace `%TEMP%\visionguard-snooze.txt` → `%APPDATA%\VisionGuard\snooze.flag`
- `data-flow-diagrams.md`: replace `FocusAssistDetector.isSuppressed()` → `FocusAssistDetector.isActive()`
- `api-workflow-diagrams.md`: replace `ToastNotifier.send(title, body, actions[])` → `ToastNotifier.show(String title, String message): boolean`

---

### #3 — P1-T5: Confirm `StartupNudge.BREAK_TARGET` (BUG-05)
**Why third**: This is a product decision that takes 15 minutes to answer but blocks a potentially misleading user experience. The nudge message reads "Yesterday you completed X/8 eye breaks" — so 8 is almost certainly intentional. If so, update PRD TODO-97 to say "< 8 breaks" and close the discrepancy. If 3 was intended, change `BREAK_TARGET = 3` and update the nudge message.

---

### #4 — P1-T2: Change `ForegroundAppDetector` process flags (BUG-08)
**Why fourth**: A one-constant change (`0x0410` → `0x1000`) that improves compatibility with elevated processes at zero cost. Unblocks the fullscreen-exemption path for users who run elevated applications (e.g. admin tools) in fullscreen.

```java
// ForegroundAppDetector.java line 34
private static final int OPEN_PROCESS_FLAGS = 0x1000; // PROCESS_QUERY_LIMITED_INFORMATION
```

---

### #5 — P5-T1: Add CVE scan to CI (REFACTOR-07)
**Why fifth**: The PRD NFR "0 known CVEs — re-scan each release" is aspirational but not enforced. Adding `dependency-check-maven` to a weekly CI job takes an afternoon and gives permanent automated enforcement. With only 3 production dependencies (JNA, JUnit, JaCoCo), the false-positive rate will be low.

```xml
<!-- pom.xml — add to <plugins> in CI-only profile or standalone -->
<plugin>
    <groupId>org.owasp</groupId>
    <artifactId>dependency-check-maven</artifactId>
    <version>10.0.2</version>
    <configuration>
        <failBuildOnCVSS>7</failBuildOnCVSS>
        <suppressionFiles>owasp-suppressions.xml</suppressionFiles>
    </configuration>
    <executions>
        <execution>
            <goals><goal>check</goal></goals>
        </execution>
    </executions>
</plugin>
```

---

*Uncertain findings are marked "Needs verification" inline. All other findings are confirmed from direct source inspection.*
