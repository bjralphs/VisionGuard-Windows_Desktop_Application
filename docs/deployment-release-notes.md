# Deployment & Release Notes — VisionGuard

**Platform**: Windows 10 / 11 (x64)  
**Build tool**: Maven 3.9.x (`mvnw.cmd`)  
**Java version**: 25 LTS (Temurin)

---

## Release History

---

### v10.15 — Phase K: Crash Recovery, History Charts, JSON Export (May 5, 2026)

**Type**: New features (K-04/K-05/K-06); no production API breaks  
**Tests**: 768 passing (0 failures, 4 skipped) — +20 tests

#### K-04: PowerShell launcher loop (`scripts/launch-visionguard.ps1`)

New standalone script that wraps `VisionGuard.exe` in a restart loop. A **non-zero exit code** (crash or JVM abort) triggers a configurable delay (default 5 s) then restarts the executable. A **zero exit code** (user clicked Quit) cleanly breaks the loop. Accepts `-ExePath` and `-RestartDelaySec` parameters; validates the executable exists before launching.

**Files changed**: `scripts/launch-visionguard.ps1` (new)  
**Production code changed**: none  
**Tests added**: none (script-only, no Java test surface)

#### K-05: History Charts with Date-Range Selector

**`WellnessLog`** — added `loadDateRangeWithZeros(LocalDate from, LocalDate to)`: returns exactly `(to − from + 1)` `DayRecord`s oldest-first, with zero-filled records for days not in the prefs store. Null guards and from-after-to guard return an empty list.

**`HistoryController`** — rewritten chart section:
- **Date-range selector**: `ChoiceBox<String>` with presets "7 Days" (default) / "30 Days" / "Custom". "Custom" reveals two `DatePicker` fields (from / to); the pickers are hidden and unmanaged otherwise.
- **4 new chart rows** (replace old 3-row sparklines):
  - *Break Compliance* — bar per day coloured **green** if eyeBreaks ≥ goal, **red** otherwise. Goal is derived from active profile's break interval via `StatusMenuPresenter.computeBreaksGoal()`.
  - *Eye Breaks* — total eye-break count per day, solid cyan bars.
  - *Missed Breaks* — `max(0, goal − actual)` per day, red bars.
  - *Current Streak* — text label (colour: green ≥ 7 d, amber ≥ 3 d, muted otherwise).
  - *Break Quality* — existing stacked natural/lock/manual bar (renamed from "Eye Breaks sparkline").

**`History.fxml`** — added `ChoiceBox`, `HBox#customRangeBox`, two `DatePicker`s; added "Export JSON" button; `prefWidth` widened from 520 → 560, `prefHeight` from 575 → 660 to accommodate new controls.

**Files changed**: `WellnessLog.java`, `HistoryController.java`, `History.fxml`, `WellnessLogTest.java` (+8 tests)  
**Tests added**: `WellnessLogTest` — 8 tests for `loadDateRangeWithZeros`

#### K-06: JSON Export (`JsonExporter`)

New `JsonExporter` utility class (same design pattern as `CsvExporter`): `toJson(List<DayRecord>)` produces a flat JSON array with one object per day; `toFile(List<DayRecord>, File)` writes it. The `jsonEscape()` helper handles all RFC 8259 control characters (backslash, double-quote, `\b`, `\f`, `\n`, `\r`, `\t`, and `\uXXXX` for code points < 0x20). No external JSON library required.

The History window now has an **"Export JSON"** button alongside "Export CSV". Both export from the same `currentDays` list (last 30 days).

**Files changed**: `JsonExporter.java` (new), `HistoryController.java`, `History.fxml`  
**Tests added**: `JsonExporterTest` (new — 12 tests, `@Tag("unit") @Tag("startup")`)

---

### v10.14 — Phase L: Test Coverage Closure (May 5, 2026)

**Type**: Test-only (no production code changed)  
**Tests**: 748 passing (0 failures, 4 skipped) — +9 tests

#### L-01: `TodaySummaryDataTest` — constructor contract for `TodaySummaryData`

New test class `TodaySummaryDataTest` (9 tests, `@Tag("startup") @Tag("unit")`) closes the last unaddressed coverage gap for a production class with testable headless logic.

**`TodaySummaryData`** is the immutable snapshot record passed from `ActivityTracker` / `StatusMenuController` to `TodaySummaryWidget`. Its key correctness guarantee is a **defensive array copy** of `hourlyActivity` and a **null guard** that produces a 24-element zero array instead of propagating `null`.

Tests added:
- `constructor_storesBreaksCompletedAndGoal` — scalar fields stored as-is
- `constructor_storesStandupsCompletedAndGoal`
- `constructor_storesFocusMinutesToday`
- `constructor_storesNextBreakMs_positive` — positive `nextBreakMs` stored unchanged
- `constructor_storesNextBreakMs_negative` — negative value (overdue) stored unchanged
- `constructor_nullHourlyActivity_producesZeroArray` — null → 24 zeros, no NPE
- `constructor_hourlyActivity_isDefensivelyCopied` — source mutation after construction doesn't affect stored state
- `constructor_hourlyActivity_hasExactly24Elements` — length invariant
- `constructor_hourlyActivity_valuesPreserved` — spot checks hours 0, 12, 23

**Files changed**: `src/test/java/…/TodaySummaryDataTest.java` (new — 9 tests)  
**Production files changed**: none

---

### v10.13 — Phase J: Shutdown Hardening, Preset Persistence, Exemption Staleness (May 5, 2026)

**Type**: Bug fixes + refactor (no user-visible behavior change for correct setups; fixes preset-name regression on restart)  
**Tests**: 739 passing (0 failures, 4 skipped) — +7 tests

#### J-01: `BedtimeChecker` stopped in ordered shutdown (`AppShutdown.java`)

`AppShutdown.exit()` now calls `BedtimeChecker.stop()` after `focusSession.stop()` and before `WellnessLog.recordToday()`. The `BedtimeChecker` uses a daemon `java.util.Timer`; not stopping it was architecturally inconsistent with the v10.0 ordered-teardown design. The `stop()` call is `synchronized` and safe to invoke even when not started.

- **New test**: `AppShutdownTest.exitStopsBedtimeCheckerWithoutThrowing` (10 → 11 tests in class).

#### J-02: `StatusMenuController.initialize()` now reads prefs via adapter (`StatusMenuController.java`)

`initialize()` previously read ~22 profile-level prefs keys directly via `AppPrefs.profile(AppPrefs.activeProfileName()).get*()`. It now uses:
```java
StatusMenuPrefsAdapter.ProfileSnapshot snap = StatusMenuPrefsAdapter.loadProfile(activeName);
```
All 22 reads replaced with `snap.*()` accessors. This eliminates the dual-path gap between first-open and profile-switch reads — default-value changes in the adapter now apply consistently at both times.

#### J-03: Tray quick-adjust items persist `KEY_ACTIVE_PRESET` (`EyeReminderApp.java`)

The four tray quick-adjust items (Warmer, Cooler, Brighter, Dimmer) now write `AppPrefs.KEY_ACTIVE_PRESET = "Custom"` to prefs in addition to the warmth/brightness value. Previously, a user who used the tray to adjust warmth or brightness would see a stale preset name (e.g., "Night") in the status panel on next restart instead of "Custom".

- **New test**: `ScreenFilterPresetTest.quickAdjust_persistsActivePresetAsCustom` (21 → 22 tests in class).

#### J-04: `GlobalHotkeyService.applyAdjustment()` persists `KEY_ACTIVE_PRESET` (`GlobalHotkeyService.java`)

Same root cause as J-03 for the global hotkey path. `applyAdjustment()` now writes `KEY_ACTIVE_PRESET = "Custom"` for brightness and warmth hotkey IDs (`HK_BRIGHTNESS_UP/DOWN`, `HK_WARMTH_UP/DOWN`). The toggle hotkey (`HK_TOGGLE`) deliberately does NOT change the preset name.

- **New tests** (+3): `GlobalHotkeyTest.brightnessHotkey_persistsActivePresetAsCustom`, `warmthHotkey_persistsActivePresetAsCustom`, `toggleHotkey_doesNotChangeActivePreset` (17 → 20 tests in class).

#### J-05: Exemption list staleness fix (`EyeReminderApp.java`, `StatusMenuController.java`)

**Problem**: Three `AppExemptionList` instances all backed by the same prefs node — one in `start()`, one in `createTrayIcon()` (`aelForTray`), one in `StatusMenuController`. When the user added an app via the tray menu, `aelForTray` was updated and the backing store was written, but the panel's `ListView` was stale until restart.

**Fix**: Added `public static void refreshExemptionListFromPrefs()` to `StatusMenuController`. It calls `refreshExemptionList()` on the live instance (if any). `EyeReminderApp.rebuildAppExemptTrayMenu()` now calls this via `Platform.runLater()` at the end of each rebuild. `AppExemptionList.getAll()` reads from the backing store on every call (no in-memory cache), so the panel instance correctly reflects tray-side mutations.

- **New tests** (+2): `AppExemptionListTest.twoInstances_sameNode_mutationsVisibleAcrossInstances`, `twoInstances_sameNode_removeByOneVisibleToOther` (13 → 15 tests in class).

#### J-06: Consolidated profile reads in `EyeReminderApp.start()` (`EyeReminderApp.java`)

Three redundant `AppPrefs.profile(AppPrefs.activeProfileName())` calls (`dimProf`, `focProf`, `hkProf`) were eliminated — all replaced with the single existing `prof` variable. No behavior change; purely cosmetic.

---

### v10.12 — DarkMode Test Coverage + Second-Launch Bring-to-Front (I-02 / I-06) (May 5, 2026)

**Type**: Feature (I-06) + test coverage (I-02)  
**Tests**: 732 passing (0 failures, 4 skipped at baseline; 2 new port-guarded tests added) — +4 tests

#### I-02: `DarkModeDetectorTest` (V5-GAP-04)

New test class `DarkModeDetectorTest` (2 tests, `@Tag("unit") @Tag("platform")`):

- `isDarkMode_doesNotThrow` — verifies `DarkModeDetector.isDarkMode()` returns without throwing on any Windows registry state.
- `isDarkMode_returnsConsistentResultOnRepeatedCalls` — verifies two back-to-back calls return the same value (caching contract).

Closes gap V5-GAP-04 (no test existed for the `DarkModeDetector` facade before this release).

#### I-06: Second-launch bring-to-front

When a second VisionGuard process is launched while one is already running, the new
instance now signals the running instance to bring its status window to the front
instead of silently exiting.

**Server side (running instance)**:

`EyeReminderApp.startBringToFrontListener()` (new private static method) — starts a
daemon thread `vg-instance-listener` immediately after `start()` completes. The thread
loops on `instanceLock.accept()` (the same `ServerSocket` that guards single-instance).
When a connection arrives with signal byte `1`, it calls
`Platform.runLater(() -> StatusMenu.getInstance().show())`. The thread exits cleanly
when the socket is closed on shutdown (`SocketException`).

**Client side (second instance)**:

`EyeReminderApp.notifyRunningInstance()` (new package-private static method) — opens a
`Socket` to loopback:INSTANCE_PORT with a 500 ms connect timeout, writes byte `1`,
and closes. On any failure (running instance shutting down, timeout), the failure is
logged at INFO and the method returns normally. Called from `main()` in the
`BindException` catch block before `System.exit(0)`.

**Tests added to `SingleInstanceProtocolTest`** (both guarded with
`assumeTrue(isPortAvailable(INSTANCE_PORT))`):

- `notifyRunningInstance_whenNoListenerRunning_doesNotThrow` — verifies no exception is thrown when the port is free (connect refused path).
- `notifyRunningInstance_sendsShowSignalToListener` — binds a real `ServerSocket`, calls `notifyRunningInstance()`, verifies received byte equals `1` within 2 s.

---

### v10.11 — Adapter Completion + Hardening (H-01 / H-02 / H-03) (May 5, 2026)

**Type**: Refactor (no behavior change) + doc update  
**Tests**: 728 passing (0 failures, 4 skipped) — +3 tests

#### H-01: `applyProfileToUI()` migrated to adapter load path

`StatusMenuController.applyProfileToUI(String name)` previously read all profile
settings via 20+ direct `AppPrefs.profile(name).get*()` calls. It now delegates to
`StatusMenuPrefsAdapter.loadProfile(name)`, which returns an immutable `ProfileSnapshot`
record with all 26 fields already clamped.

- **Before**: `Preferences prof = AppPrefs.profile(name); boolean silent = prof.getBoolean(KEY_SILENT, false); …`
- **After**: `ProfileSnapshot snap = StatusMenuPrefsAdapter.loadProfile(name); … snap.silent() …`

Zero direct `AppPrefs.profile()` calls remain in `applyProfileToUI()`.

A **null guard** was added at the top of `applyProfileToUI()`:
```java
if (EyeReminderApp.getReminder() == null) return;
```
This prevents an NPE if the method is somehow invoked during early initialization before `start()` completes.

#### H-02: `saveActiveProfile()` migrated to adapter save path

`StatusMenuController.saveActiveProfile()` previously wrote 11 preference key-value
pairs directly (`prof.putBoolean(KEY_SILENT, …)`, etc.). It now delegates to the three
adapter methods that were already available:

- `StatusMenuPrefsAdapter.saveEyeBreak(profileName, silent, interval, count, date, soundPath)`
- `StatusMenuPrefsAdapter.saveStandUp(profileName, enabled, interval, count, date, soundPath)`
- `StatusMenuPrefsAdapter.saveWorkHours(profileName, enabled, start, end)`

`saveDimmerPrefs()`, `saveBedtimePrefs()`, and `saveFocusPrefs()` already delegated to
the adapter (C-01); `saveActiveProfile()` now completes the full delegation.

#### H-03: Doc corrections + `loadSavedInterval()` visibility

- `docs/PRD.md` §3.4: N-BUG-03, N-BUG-04, N-BUG-05, N-BUG-06 marked ✅ Resolved (G-01 confirmed in source). V5-BUG-01/02/03 added and marked resolved.
- `StatusMenuController.loadSavedInterval()`: visibility changed from package-private (`static`) to `public static`, consistent with the other public-facing headless-safe static methods.

#### New tests in `StatusMenuPrefsAdapterTest` (+3)

Three new direct-prefs round-trip tests validate the H-01 `applyProfileToUI()` adapter read path independently of the `save*()` methods:
- `loadProfile_customWorkHoursStart_roundTrip` — writes `KEY_WORK_HOURS_START` directly; asserts `snap.workHoursStart()` returns it
- `loadProfile_customSilentFlag_roundTrip` — writes `KEY_SILENT` directly; asserts `snap.silent()`
- `loadProfile_customActivePreset_roundTrip` — writes `KEY_ACTIVE_PRESET = "Night"`; asserts `snap.activePreset()`

#### Upgrade Notes

No API or behavior change. The `java.util.prefs.Preferences` import remains in `StatusMenuController` (used in `initialize()` and the XML import handler).

---

### v10.10 — AppShutdown Encapsulation (D-01) (May 4, 2026)

**Type**: Refactor (encapsulation only — no behavior change)  
**Tests**: 737 passing (0 failures, 4 skipped) — count unchanged

#### `AppShutdown.exitFn` encapsulated (D-01 / TD-05)

The mutable package-private field `static Runnable exitFn` has been made `private`. A new explicit package-private accessor `setExitFunctionForTesting(Runnable fn)` replaces direct field mutation in tests.

| Before | After |
|--------|-------|
| `AppShutdown.exitFn = () -> {}` (direct field access) | `AppShutdown.setExitFunctionForTesting(() -> {})` |
| Field was `package-private` — any class in the package could mutate it | Field is `private` — mutation only via the named test accessor |

`AppShutdown.resetForTest()` continues to restore `exitFn` to the default `System.exit(0)` lambda (it accesses the field from within the same class, so private is valid).

#### Production impact

None. `exitFn` is never accessed outside `AppShutdown.java` in production code. All shutdown paths (`EyeReminderApp`, `StatusMenuController`) call `AppShutdown.exit()`, which was unchanged.

#### Upgrade Notes

`AppShutdownTest` updated to use `setExitFunctionForTesting()`. No production configuration or API change.

---

### v10.9 — StatusMenuPrefsAdapter Extraction (C-01 / C-02) (May 4, 2026)

**Type**: Refactor / Test  
**Tests**: 737 passing (0 failures, 4 skipped) — up from 705 (+32 tests, +1 new class)

#### New Class: `StatusMenuPrefsAdapter` (C-01)

Extracted all preference I/O from `StatusMenuController` into a new package-private pure-Java class `StatusMenuPrefsAdapter`. No JavaFX classes are imported; all methods are static.

**API surface:**

| Method | Description |
|--------|-------------|
| `loadProfile(String name)` | Returns `ProfileSnapshot` record with all 25 profile-level fields (clamped ranges) |
| `loadRoot()` | Returns `RootSnapshot` record with 3 root-level fields |
| `saveEyeBreak(...)` | Persists silent, interval, count, countDate, soundPath (removes key when path empty) |
| `saveStandUp(...)` | Persists enabled, interval, count, countDate, sound (removes key when path empty) |
| `saveWorkHours(...)` | Persists enabled, start, end (skips empty strings) |
| `saveDimmer(...)` | Persists all 10 dimmer fields |
| `saveBedtime(...)` | Persists enabled + time (skips empty time) |
| `saveFocus(...)` | Persists work/break minutes, blocks count, blocks date |
| `saveStartup(bool)` | Root-level startup flag |
| `saveAutoUpdate(bool)` | Root-level auto-update flag |
| `saveActiveSection(str)` | Root-level navigation section |

`StatusMenuController.saveDimmerPrefs()`, `saveFocusPrefs()`, and `saveBedtimePrefs()` now delegate to the adapter, reducing the controller's direct `Preferences` call count. At the time of this release, `saveActiveProfile()` and `applyProfileToUI()` still used direct `Preferences` calls — completed in v10.11 (H-01 / H-02).

#### New Test Class: `StatusMenuPrefsAdapterTest` (C-02)

32 tests at v10.9 (expanded to 35 in v10.11 — see H-01 above); covering:
- `loadProfile()` defaults for every field type (boolean, int, String)
- Interval and stand-up interval clamping (below min, above max)
- Save round-trips for all 6 section groups
- Conditional-write semantics: empty soundPath removes key; empty start/end/time skips write
- Root-level save/restore for `saveStartup()`, `saveAutoUpdate()`, `saveActiveSection()`

#### Upgrade Notes

No configuration or behavior change. The refactor is internal to the controller. All existing preference keys and default values are identical.

---

**Type**: Bug fix / Test / Cleanup  
**Tests**: 705 passing (0 failures, 4 skipped) — up from 641 (+64 tests, +4 new classes, all 47 classes tagged)

#### Bug Fix: `CsvExporter` Missing Break-Quality Columns (N-BUG-01)

`CsvExporter.toCsv()` was exporting only 4 columns (`Date, Eye Breaks, Stand-Ups, Focus Blocks`), silently dropping the three break-quality columns (`naturalBreaks`, `lockBreaks`, `manualBreaks`) that were added to `DayRecord` in v10.1.

**Fixed**: header is now `Date, Eye Breaks, Natural Breaks, Lock Breaks, Manual Breaks, Stand-Ups, Focus Blocks` (7 columns). Column order for the original 4 fields is preserved for backward-compat; the three new columns are inserted between `Eye Breaks` and `Stand-Ups`.

**Files changed**: `CsvExporter.java`  
**Tests added**: 8 new assertions in `WellnessTrendsTest` — 7-column header, per-row break-quality data, column-count assertion, and newline-in-date RFC 4180 escaping.

#### Cleanup: `AppPrefs` Exception Handling Standardized

`AppPrefs.deleteProfile()` used `System.err.println` to report `BackingStoreException`; `setActiveProfile()` swallowed the exception silently. Both now use `java.util.logging.Logger.warning(...)` consistent with the rest of the codebase (`BedtimeChecker`, `GlobalHotkeyService`).

`AppExemptionList.saveAll()` had the same `System.err.println` pattern — also converted to `Logger.warning(...)`.

**Files changed**: `AppPrefs.java`, `AppExemptionList.java`  
**Tests added**: 4 behavioral contract tests in `AppPrefsTest` — `setActiveProfile()` does not throw, round-trip fidelity, `listProfiles()` never returns empty, `deleteProfile()` on non-existent profile is no-op.

#### Cleanup: Stale TODO Reference Numbers Removed

Inline `(TODO-83)`, `(TODO-88)` references in `EyeReminderApp.java` field Javadoc and inline comments referred to completed work items. Removed. `(TODO-82)` was already absent.

**Files changed**: `EyeReminderApp.java`

#### New Test Class: `AppExemptionListTest` (B-01)

First isolated unit test for `AppExemptionList`. Previous coverage was only through `ScreenDimmer` integration paths.

17 tests covering: empty list, add/contains (with case-insensitive normalisation), duplicate add no-op, insertion-order preservation, remove (from any position, case-insensitive), 20-entry FIFO cap, and persistence round-trip.

**Files added**: `AppExemptionListTest.java`

#### Expanded Tests: `SnoozeSignalPathTest` (B-02)

Added 16 tests for `SnoozeSignalHandler.pollSnoozeMins(File)` covering: absent file → 0, valid range [1, 120], URI-like content extraction, whitespace handling, out-of-range values → default 5, empty/alphabetic/special-char content → default 5, sentinel deleted after read, second poll → 0.

#### New Injectable Suppliers + Tests: `FocusAssistDetector` / `FocusAssistDetectorTest` (B-03)

`FocusAssistDetector` now exposes package-private `dndSupplier` and `focusAssistSupplier` (`BooleanSupplier`) static fields and a `resetCache()` method — the same injection pattern used by `ScreenLockDetector.lockQuerySupplier`.

`FocusAssistDetectorTest` expanded with 9 new tests: Win11 DND branch active/inactive, Win10 Focus Assist branch active, short-circuit when DND is true (FA supplier not called), TTL cache prevents duplicate calls, `resetCache()` forces re-query. Existing G-1 through G-4 tests retained.

**Files changed**: `FocusAssistDetector.java`, `FocusAssistDetectorTest.java`

#### New Test Class: `ToggleSwitchModelTest` (B-04)

15 tests for `ToggleSwitchModel`: initial state (`selected=false`, `text=""`), `setSelected(true/false)`, idempotency, property listener notification, `setText` round-trip, `setText(null)` forwarded to underlying property, two-instance independence.

**Files added**: `ToggleSwitchModelTest.java`

#### Expanded Tests: `UpdateCheckerTest` (B-05)

Added 6 tests for two-component vs three-component version string comparison: `1.0` == `1.0.0`, `1.1` > `1.0.0`, `1.0` < `1.1.0`, single-component `2` == `2.0.0`, `3` > `2.9.9`.

#### Upgrade Notes

No configuration migration required. CSV exports from earlier versions will have fewer columns; the new exports are additive. All preference keys are unchanged.

#### Test Infrastructure: Tag Taxonomy (C-03)

All 47 test classes now carry two `@Tag` annotations — a domain tag (e.g. `reminder`, `wellness`, `platform`) and an integration-tier tag (`unit` or `integration`).

**Fast path enabled**: `mvn test -Dgroups="unit"` runs 670 tests in ~5 s, skipping the 3 integration classes that bind OS resources (`ReliabilityTest`, `SingleInstanceProtocolTest`, `PerformanceTest`). CI continues to run `mvn verify` for the full 705-test suite.

**Integration tests** (`@Tag("integration")`):
- `ReliabilityTest` — `ServerSocket` port 47247 binding + registry writes
- `SingleInstanceProtocolTest` — `ServerSocket` port 47247 binding
- `PerformanceTest` — jlink image / installer artifact filesystem checks

Three files that previously had no domain `@Tag` received one: `AppColorsTest` → `ui`, `BreakQualityTest` → `wellness`, `LockStretchTest` → `reminder`.

---

### v10.7 — StatusMenuPresenter Extraction + BUG-02/BUG-04 Fixes (May 4, 2026)

**Type**: Bug fix / Refactor / Test  
**Tests**: 641 passing (0 failures, 4 skipped)

#### New Class: `StatusMenuPresenter` (P4-T1 / P4-T2)

Extracted seven pure-computation methods from `StatusMenuController` into a new package-private class `StatusMenuPresenter`. All methods are stateless, have zero JavaFX or JNA dependencies, and are safely callable from any thread.

**Extracted / added methods:**

| Method | Description |
|--------|-------------|
| `formatTime(long millis)` | Formats ms duration → human-readable string |
| `computeBreaksGoal(int breakIntervalMin)` | Daily eye-break goal (8-hour workday) |
| `computeStandUpGoal(boolean enabled, int intervalMin)` | Daily stand-up goal, 0 if disabled |
| `computeFocusMinutes(int blocks, int workMin, int remainSec, State)` | Focus-session minutes incl. partial block credit |
| `labelToSteps(String label)` | Transition-speed label → ScreenDimmer step count |
| `stepsToLabel(int steps)` | ScreenDimmer step count → display label |
| `clamp(int v, int min, int max)` | Clamped integer |

`StatusMenuController` retains its existing public API (e.g. `formatTime()`) as thin one-line delegates, so `EyeReminderApp` and `StatusMenuControllerTest` callers are unaffected.

Added `StatusMenuPresenterTest.java` with **52 tests** covering every method, all edge cases (zero/negative inputs, round-trips, boundary values), and the `WORKDAY_MINUTES = 480` constant.

#### Bug Fix: StandUpReminder + FocusSession Static Counters (BUG-02 / BUG-11 / P3-T2)

`StandUpReminder.standUpCount` was `static int` (data race: written by Timer thread, read by FX and shutdown threads with no synchronization). `FocusSession.blocksCompleted` was `static volatile` (volatile prevents torn reads but allows cross-instance contamination — each test sees every other test's counter state).

Both fields are now `volatile` instance fields. All callers updated:

- `WellnessLog.recordToday()` calls through `EyeReminderApp.getStandUpReminder()` and `EyeReminderApp.getFocusSession()` with null-guards.
- `EyeReminderApp.start()` calls `focusSession.setBlocksCompleted(...)` and `focusSession.resetCountIfNewDay()` through the local instance.
- `StatusMenuController` — 9 call sites updated to use singleton getters.
- All test files updated: `FocusSessionTest`, `FocusSessionStateMachineTest`, `FocusSessionSchedulerTest`, `DefectClosureTest`, `ScreenLockDetectorTest`, `StandUpReminderTest`.

Added two BUG-02 regression tests to `StandUpReminderTest`: instance-isolation via reflection, and `resetCountIfNewDay()` per-instance isolation.

#### Bug Fix: DwmBackdrop HWND Lookup (BUG-04 / P5-T4)

`DwmBackdrop.apply()` previously used `FindWindowEx(null, null, null, title)` to locate the native window handle. This matches the first top-level window with that title across the entire desktop, meaning another application (or a VisionGuard window with the same title) could receive the Mica backdrop instead.

Fixed by replacing `FindWindowEx` with `EnumWindows` filtered by **current process ID + window title**. A new `findHwndForStage(Stage)` private helper performs the enumeration. Added `AtomicReference` import; removed unused `BOOL`/`HANDLE` imports.

`About.java` window title changed from `"VisionGuard - Protect Your Sight"` (collision with the status-menu window) to `"VisionGuard — About"` so the two windows are unambiguously distinguishable.

#### Upgrade Notes

No configuration migration required. All changes are runtime state or presentation logic. No prefs keys were added, removed, or renamed.

---

### v10.6 — BUG-01 Fix: Instance-Scoped Break Counters (May 3, 2026)

**Type**: Bug fix / Refactor  
**Tests**: 589 passing (0 failures, 4 skipped)

> **Note**: The original v10.5 release notes below are preserved for historical continuity. This entry was renumbered v10.6 after v10.7 was retroactively inserted to cover the BUG-02/BUG-11/BUG-04 fixes that were applied in the same session.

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
