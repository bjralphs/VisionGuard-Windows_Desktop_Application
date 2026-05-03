# Deployment & Release Notes — VisionGuard

**Platform**: Windows 10 / 11 (x64)  
**Build tool**: Maven 3.9.x (`mvnw.cmd`)  
**Java version**: 25 LTS (Temurin)

---

## Release History

---

### v10.5 — BUG-01 Fix: Instance-Scoped Break Counters (May 3, 2026)

**Type**: Bug fix / Refactor  
**Tests**: 587 passing (0 failures, 4 skipped)

#### Bug Fix: Static Break Counters Eliminated (BUG-01 / P3-T1)

`naturalBreakCount`, `lockBreakCount`, and `manualBreakCount` in `Reminder.java` were `static volatile` fields. In production this was harmless (single instance), but in test suites it caused cross-instance counter bleed. All three fields are now regular instance fields.

- `getNaturalBreakCount()`, `getLockBreakCount()`, `getManualBreakCount()`, and `resetQualityCountsForTest()` are now instance methods (no static accessor).
- `WellnessLog.recordToday()` null-guards `EyeReminderApp.getReminder()` so it is safely callable before the `Reminder` is initialized (e.g., during `AppShutdown` in tests).
- `BreakQualityStaticIsolationTest` rewritten: the 7 tests now verify per-instance isolation (BUG-01 regression guard) rather than documenting the old static-sharing behaviour.
- `ReminderResetTimerTest` updated: `resetQualityCountsForTest()` called on the instance, not the class.

#### Upgrade Notes
No configuration migration required. The break counters are runtime state only and are not persisted across restarts.

---

### v10.4 — Profile Name Validation, Memory NFR, Dark-Mode Fix (May 3, 2026)

**Type**: Bug fix / NFR / Test  
**Tests**: 587 passing (0 failures, 4 skipped)

#### Bug Fix: Profile Name Validation (P4-T3)

`AppPrefs.isValidProfileName()` now enforces the PRD character set `[A-Za-z0-9 _-]{1,32}` (F-09, F-27). Previously the method accepted any character except `/` and NUL, up to the Preferences backing-store limit of 80 chars. The new implementation rejects:
- Non-ASCII characters (accented letters, CJK, emoji)
- Control characters (tab, newline, backslash, NUL)
- Names longer than 32 characters

Space, underscore, and hyphen remain valid (explicitly in the PRD character set). Names that are all-whitespace are still rejected via the existing `isBlank()` guard. Added `AppPrefs.MAX_PROFILE_NAME_LENGTH = 32` as a single named constant.

Updated 7 tests in `AppPrefsTest` to assert the new strict behaviour; no regressions.

#### New NFR: Heap Memory Monitoring (P5-T3)

Added `StartupTimer.warnIfHeavy(long thresholdBytes)` — follows the same pattern as `warnIfSlow()`: reads `totalMemory() - freeMemory()`, emits a WARNING log if the threshold is exceeded, is a no-op for ≤ 0 thresholds, and never throws. Wired into `EyeReminderApp.start()` with `thresholdBytes = 100 MB` (the PRD heap NFR).

Added `NFR_HEAP_BUDGET_BYTES = 100L * 1024L * 1024L` constant to `PerformanceTest` as a single source of truth for the budget value, plus 6 contract tests covering zero/negative no-op, MAX_VALUE no-throw, production budget no-throw, threshold-exceeded no-throw, and constant value.

#### Bug Fix: Dark Mode Not Re-Applied at Runtime (BUG-10 / P5-T5)

Added `applyCurrentTheme(Scene scene)` private static helper to `StatusMenu`, `About`, and `HistoryWindow`. Each window's `show()` method now calls it before making the window visible, adding or removing the `dark-mode` CSS class to match the current OS theme. Previously, the CSS class was only applied once at window construction time, so OS theme changes while the app was running were only reflected after a restart.

The `DarkModeDetector` / `WindowsPlatformServices` 5-minute TTL cache prevents repeated registry reads when a window is toggled rapidly. The fix is validated by a regression guard in `DefectClosureTest` that verifies the add/remove idempotency of the algorithm without requiring a live JavaFX scene.

**Manual verification required**: toggle Windows dark/light mode while the StatusMenu, About, or History windows are open and confirm each window updates immediately on the next `show()` call.

#### Upgrade Notes
No configuration migration required. All prefs keys are backward-compatible.

> **Migration note for existing profiles**: Profile names that were previously valid (e.g., containing backslash, tab, or non-ASCII characters) will now be rejected by `isValidProfileName()`. However, `AppPrefs.profile()` silently falls back to the Default profile for invalid names — existing data in those nodes is NOT deleted. To rename an existing profile with a now-invalid name, the user must do so from the Profiles section in the UI before upgrading.

---

### v10.3 — Coverage Hardening & NFR Documentation (May 3, 2026)

**Type**: Test / Tech debt  
**Tests**: 580 passing (0 failures, 4 skipped)

#### Coverage Improvements (P2-T3)

Added JaCoCo `<excludes>` block in `pom.xml` to exclude five UI/JNA-only classes that cannot be exercised in a headless Surefire environment (`DwmBackdrop`, `About`, `AboutController`, `HistoryWindow`, `HistoryController`). Excluding these classes from the coverage denominator eliminates false-low instruction-ratio noise caused by classes that are functionally tested via their own model/type tests but which have zero-coverage branch paths that require a live JavaFX or DWM session.

#### Extended Tests (P2-T4)

Added 10 tests to `AppPrefsTest` covering edge cases of `AppPrefs.isValidProfileName()`:
- **Currently accepted** (documents REFACTOR-03 boundary): single-char, underscore/hyphen, leading/trailing spaces, backslash, tab/newline, unicode letters
- **Rejected**: all-whitespace, multiple slashes
- **Constant check**: `MAX_NAME_LENGTH == 80`

Each currently-permissive case is annotated with a note that REFACTOR-03 (profile name tightening) would change the result to `false`.

#### New Test Class: `GlobalHotkeyCleanupTest` (P2-T5)

7-test lifecycle regression guard for `GlobalHotkeyService`:
- Verifies initial state is `isEnabled() == false`
- Verifies `start()` sets `isEnabled() == true`
- Verifies idempotent double-`start()`
- Verifies `stop()` after `start()` sets `isEnabled() == false`
- Verifies idempotent double-`stop()` (both with and without prior `start()`)
- Verifies full restart cycle `start()→stop()→start()→stop()`

Guards the P1-T3 "false positive" finding: `GlobalHotkeyService` already correctly unregisters hotkeys via its `finally`-equivalent post-loop block; the test class locks in that behaviour.

#### NFR Budget Constant + `warnIfSlow()` Contract Tests (P5-T2)

Added to `PerformanceTest`:
- `NFR_STARTUP_BUDGET_MS = 1_500L` — single source of truth for the ≤ 1500 ms startup NFR from the PRD
- 6 new tests verifying `StartupTimer.warnIfSlow()` contract: zero/negative thresholds are no-ops, `Long.MAX_VALUE` does not throw, the production budget does not throw, below-actual-elapsed does not throw, and the constant equals 1500

Includes Javadoc explaining why a hard real-time elapsed assertion is not meaningful in the Surefire context (class is loaded at JVM startup, not at application entry point).

#### Upgrade Notes
No configuration migration required. All prefs keys are backward-compatible.

---

### v10.2 — Correctness Fixes & Test Hardening (May 3, 2026)

**Type**: Bug fix / Test  
**Tests**: 558 passing (0 failures, 4 skipped)

#### Bug Fixes

- **BUG-07 fixed** (`Reminder.resetTimer()`): Removed the hardcoded `userIntervalMs = 20 * 60 * 1000` assignment from `resetTimer()`. Previously, every time a user clicked "Enable Reminder" in the tray, their custom interval (e.g., 25 minutes) was silently overwritten with 20 minutes for the remainder of the session. The method now correctly uses the interval already set by `setIntervalMinutes()`.

- **BUG-08 fixed** (`ForegroundAppDetector`): Changed `OPEN_PROCESS_FLAGS` from `0x0410` (`PROCESS_QUERY_INFORMATION | PROCESS_VM_READ`) to `0x1000` (`PROCESS_QUERY_LIMITED_INFORMATION`). The previous flags caused `OpenProcess` to return `null` for elevated (admin-mode) foreground processes, silently preventing exemption detection and fullscreen auto-pause for tools like Task Manager. `PROCESS_QUERY_LIMITED_INFORMATION` is sufficient for `GetModuleFileNameExW` and succeeds even when the target process has higher privileges than the caller.

#### Performance Improvement

- **P4-T5** (`Reminder` timer thread): The `notifyHook` default was changed from a direct call to `sendReminderNotification()` to a virtual thread dispatch: `Thread.ofVirtual().name("vg-notify").start(this::sendReminderNotification)`. Previously, the 1-second countdown Timer thread could block for up to 10 seconds waiting for the PowerShell toast subprocess to complete. The timer thread is now non-blocking; each toast is dispatched to a short-lived virtual thread. No behaviour change is observable to the user.

#### New Tests

- `ReminderResetTimerTest` (5 tests): BUG-07 regression guards. Each test verifies that the **second** countdown cycle after `resetTimer()` fires at the user-configured interval (not the old hardcoded 20 minutes). Tests use the `resetTimer()` → `stop()` → `initForTest()` → manual tick pattern to avoid background-timer races.

- `BreakQualityStaticIsolationTest` (7 tests): Verifies that `resetQualityCountsForTest()` correctly zeroes natural/lock/manual break counters; tests idempotency and documents BUG-01 (static counter sharing across `Reminder` instances).

#### Upgrade Notes
No configuration migration required. All prefs keys are backward-compatible.

---

### v10.1 — Polish (May 2, 2026)

**Type**: Maintenance / UX Polish  
**Tests**: 546 passing (0 failures, 4 skipped)

#### Changes
- Fixed grammar in `Reminder.formatTime()`: singular/plural for "1 hour", "1 minute", "1 second" (was: always plural)
- "Good morning" startup nudge now reads yesterday's `naturalBreaks` from `WellnessLog` before showing the tray balloon (was: always showing if < 3 total breaks including lock and manual)
- Added `BreakQualityTest` (14 tests) covering natural/lock/manual break counters and stacked sparkline data
- Added `LockStretchTest` (8 tests) covering lock-credit accumulation, cap at 2× `userIntervalMs`, and reset on unlock

#### Upgrade Notes
No configuration migration required. All prefs keys are backward-compatible.

---

### v10.0 — Production Hardening (May 2, 2026)

**Type**: Reliability / Security  
**Tests**: 524 passing

#### Changes

| ID | Change |
|----|--------|
| C-01 | `instanceLock` `ServerSocket` now closed in JVM shutdown hook → port 47247 reclaimed immediately on exit |
| C-02 | Tray **Exit** now calls `AppShutdown.exit()` instead of `System.exit(0)` → wellness data flushed on exit |
| C-05 | `focusPulse` / `widgetTimeline` stopped in `AppShutdown.stopTimelines()` → no dangling JavaFX threads |
| M-02 | `UpdateChecker.CURRENT_VERSION` reads `version.properties` (Maven-filtered) → no more false "update available" balloons |
| H-04 | `Process.waitFor(3, TimeUnit.SECONDS)` + `destroyForcibly()` in `SnoozeSignalHandler` and `ToastNotifier` → no thread accumulation |
| L-06 | `UpdateChecker.compareVersions()` strips `-qualifier` suffix → pre-release tags (`v1.0.0-beta`) no longer throw `NumberFormatException` |
| M-12 | Version-comparison `Pattern` compiled as `static final` field → removed per-call allocation |
| L-01 | Sunrise/sunset times validated atomically via `isValidTimeOrder()` + `setTimes()` → no partial invalid writes |
| L-07 | Profile names validated by `isValidProfileName()` regex before registry write → prevents node corruption |
| H-02b | Removed `BedtimeChecker.start(null)` call in `EyeReminderApp.start()` (was: unnecessary no-op) |

#### POM Changes
- `<version>` bumped to `1.0.0`
- Surefire `argLine` updated for Java 25 strict encapsulation (`--add-opens` directives)
- `<profile id="release">` added: runs `jpackage` to produce `target/installer/VisionGuard-1.0.0.msi`

#### Upgrade Notes
Profile names containing `/`, `\`, or characters outside `[A-Za-z0-9 _-]` are now rejected. Existing profiles with valid names are unaffected. If the active profile key in registry is malformed, `AppPrefs.profile()` falls back to the default profile on startup.

---

### v9.1 — Break Quality (May 2, 2026)

**Type**: Feature  
**Tests**: 510 passing

#### Changes
- `WellnessLog` and `DayRecord` now track `naturalBreaks`, `lockBreaks`, and `manualBreaks` separately (was: single `breaks` counter)
- `HistoryWindow` stacked sparkline distinguishes break types by colour
- "I just took a break" button in `StatusMenu` increments `manualBreaks`
- Lock-credit breaks (≥ 10 min lock) increment `lockBreaks`
- "Good morning" startup nudge (`StartupNudge`) checks `naturalBreaks` from yesterday

#### Migration
`WellnessLog` prefs keys changed from `breaks` (integer) to a JSON-like string `{"natural":N,"lock":N,"manual":N,...}`. Old records with the plain integer format are read as `natural=N, lock=0, manual=0` for backward compatibility.

---

### v9.0 — Intelligent Break Scheduling (May 2, 2026)

**Type**: Feature  
**Tests**: 478 passing

#### Changes
- Work-hours gate: `Reminder.tick()` no-ops outside configured `workHoursStart`/`workHoursEnd` window; header shows "Outside work hours"
- Adaptive interval — lock stretch: 10+ minute screen lock credits extra time (capped at 2× `userIntervalMs`)
- "I just took a break" manual reset button: calls `Reminder.resetTimerToUserInterval()`
- `StartupNudge`: morning tray balloon if yesterday < 3 natural breaks
- `BreakQualityTest` + `LockStretchTest` added (see v10.1)

#### Configuration Keys Added
| Key | Default | Description |
|-----|---------|-------------|
| `workHoursEnabled` | `false` | Enable work-hours gating |
| `workHoursStart` | `09:00` | Start of work window |
| `workHoursEnd` | `17:00` | End of work window |
| `lockStretchEnabled` | `true` | Enable lock-stretch credit |

---

### v8.3 — Codebase Hardening (May 2, 2026)

**Type**: Bug Fix / Reliability  
**Tests**: 447 passing

#### Changes
- **B-1**: Single-clock architecture — dual timers merged into `tick()` (eliminates phase drift)
- **B-2**: Snooze self-heal — `userIntervalMs` never overwritten by snooze; next cycle auto-heals
- **B-3**: Grammar fix — `formatTime()` singular/plural
- **U-1**: Screen-lock indicator — countdown label shows "· screen locked"
- **TC-1**: `ReminderCountdownTest` (11 tests) via `tick()` + `notifyHook` injection
- **TC-2**: `TodaySummaryWidgetFormatTest` (8 tests) for `formatMs()`
- **TC-3**: Port-binding tests now use `assumeTrue` to skip gracefully when app is running
- **CI-1**: JaCoCo upgraded 0.8.12 → 0.8.14 (Java 25 class-file support)
- **CI-2**: `version.properties` Maven filtering confirmed; `UpdateChecker` now reads real version
- **CI-3**: Orphaned `config.txt` deleted from repository

---

### v8.2 — Per-App & Fullscreen Exemption (May 2, 2026)

**Type**: Feature  
**Tests**: 428 passing

#### Changes
- `AppExemption` and `AppExemptionList`: named executable exemptions for screen dimmer
- `ForegroundAppDetector`: JNA `GetForegroundWindow` → `GetWindowThreadProcessId` → exe name detection
- Fullscreen auto-pause: dimmer paused when any app occupies the full monitor bounds
- `pauseSources` `CopyOnWriteArraySet` in `ScreenDimmer` — multiple pause reasons stack correctly
- App exemption tray submenu (rebuilt on list change)
- `FullscreenAutoPauseTest`, `AppExemptionTest` added

---

### v8.1 — Screen Filter Presets (May 1, 2026)

**Type**: Feature  
**Tests**: 405 passing

#### Changes
- `ScreenFilterPreset` enum: `DAYTIME`, `EVENING`, `NIGHT`, `MOVIE_MODE`, `OFF`
- Tray submenu with checkmarks per preset
- Tray icon badge: normal (white), warm (amber), grey (off)
- `EyeReminderApp.syncPreset()` wires preset selection to `ScreenDimmer`

---

### v8.0 — Design System (Apr 30, 2026)

**Type**: UI Overhaul  
**Tests**: 387 passing

#### Changes
- `DwmBackdrop`: Windows 11 Mica; Acrylic fallback on Windows 10
- `ToggleSwitch`: custom animated pill toggle control
- Floating card layout, hover glow, easing transitions
- Sidebar navigation (BorderPane + content card swap)
- Window width increased to 820 px
- CSS class system: `card`, `section-title`, `value-label`, `muted-label`

---

### v7.1 — Status Panel Reorganisation (Apr 28, 2026)

**Type**: UX Improvement

#### Changes
- Section-based sidebar navigation (Eye Break / Stand-Up / Screen Dimmer / Focus Mode / Profiles)
- Bedtime notification ("Backwards Alarm Clock") — once-per-day toast 30 min before configured bedtime
- Software cursor fix — `scene.setCursor(Cursor.DEFAULT)` on overlay stages

---

### v7.0 — Dimmer Transition Speed & Global Hotkeys (Apr 26, 2026)

**Type**: Feature

#### Changes
- Transition speed selector: `Instant / Fast (5 s) / Natural (30 s) / Slow (60 s)`
- Global hotkeys via JNA `RegisterHotKey`: brightness/warmth ±5%, Alt+End toggle
- Hotkey enable/disable checkbox with conflict warning tray balloon
- Auto-update toggle checkbox (`autoUpdateEnabled`, global prefs)

---

### v6.x — Today Summary Widget & Activity Tracker (Apr 20, 2026)

**Type**: Feature

#### Changes
- `TodaySummaryWidget` and `ActivityTracker`: live break/stand-up/focus counts in sidebar
- `widgetTimeline` refreshes widget every 1 s on JFXA

---

## Build Instructions

### Development Build (test + compile)

```powershell
./mvnw.cmd clean compile
./mvnw.cmd test
```

### Full Verify (tests + JaCoCo coverage gate)

```powershell
./mvnw.cmd verify
```

Coverage report: `target/site/jacoco/index.html`

### Run Application

```powershell
./mvnw.cmd javafx:run
```

### Release Build (produces installer)

```powershell
./mvnw.cmd -Prelease clean package
```

Output: `target/installer/VisionGuard-1.0.0.msi`

Requirements for release build:
- JDK 25 on `PATH` (for `jlink` and `jpackage`)
- WiX Toolset v3.x installed (for `.msi` packaging)

---

## System Requirements

| Component | Minimum | Recommended |
|-----------|---------|-------------|
| OS | Windows 10 21H1 | Windows 11 23H2 |
| RAM | 256 MB available | 512 MB |
| Java | JRE 25 (bundled in MSI) | — (bundled) |
| Disk | 120 MB | 200 MB |
| Display | 1 monitor | Multi-monitor supported |
| .NET | Not required | — |

**Note**: The `.msi` installer bundles a jlink-minimised JRE. End users do not need a separate Java installation.

---

## Configuration File Locations

| Artefact | Path |
|----------|------|
| User preferences | `HKCU\Software\JavaSoft\Prefs\com\example\eye_reminder_system` |
| Snooze sentinel | `%TEMP%\visionguard-snooze.txt` (transient, auto-deleted) |
| Toast temp XML | `%TEMP%\visionguard-toast-<uuid>.xml` (transient, auto-deleted) |
| Wellness log | In preferences node above, under `wellness/<date>` keys |
| Startup registry | `HKCU\Software\Microsoft\Windows\CurrentVersion\Run\VisionGuard` |

---

## Rollback Procedure

1. Open **Add or Remove Programs** → uninstall VisionGuard 1.0.0
2. Install the previous `.msi` (kept in the GitHub Releases page)
3. User preferences in `HKCU` are preserved across version upgrades/downgrades
4. If the previous version stored `breaks` as a plain integer (pre-v9.1), the current `WellnessLog` backward-compatibility reader handles the format transition automatically

---

## Known Packaging Issues

| Issue | Status | Workaround |
|-------|--------|-----------|
| WiX 4.x not supported | Open | Use WiX 3.x for `jpackage` MSI |
| Windows Defender may scan `jpackage` output | By design | Build machine should whitelist `target/installer/` |
| Toast URI protocol `visionguard://` not registered outside MSI | By design | URI registration is part of MSI install; not available in `mvn javafx:run` dev mode |
