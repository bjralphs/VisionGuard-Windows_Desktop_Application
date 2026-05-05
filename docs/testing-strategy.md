# Testing Strategy — VisionGuard

**Version**: 10.15  
**Date**: May 2026  
**Test count**: 768 passing | 0 failures | 4 skipped  
**Test classes**: 51 (all carry dual `@Tag` annotations per C-03 taxonomy)  
**Coverage tool**: JaCoCo 0.8.14 (Java 25 class-file support)  
**Framework**: JUnit 5.9.2 (Jupiter)

---

## 1. Strategy Overview

VisionGuard is a Windows desktop application that depends heavily on OS APIs (Win32, AWT SystemTray, JavaFX), hardware state (screen lock, foreground window, display monitors), and wall-clock time. A naive integration-only approach would require a live Windows session and a running JavaFX runtime for every test — making tests slow, order-dependent, and unreliable in CI.

The chosen strategy is **headless-first unit testing** with a **minimal integration surface**:

1. All domain and service-layer logic is designed for headless testability.
2. OS/platform calls are hidden behind interfaces (`PlatformServices`) or thin adaptor classes so tests can inject fakes.
3. JavaFX-dependent code (controllers, UI rendering) is explicitly excluded from the test suite and flagged as technical debt (TD-01, TD-02).
4. A JaCoCo gate enforces ≥ 70% instruction coverage, preventing uncovered code from accumulating silently.

---

## 2. Test Taxonomy

### 2.1 Unit Tests (dominant — ~95% of suite)

Pure Java tests with no JavaFX runtime, no Win32 calls, and no file system dependencies. Each test class covers a single production class or a tightly coupled pair.

**Pattern**: instantiate the class under test directly, inject fakes/stubs for dependencies, call methods, assert on output or state.

```
Example: ReminderCountdownTest
  → instantiates Reminder(mockPrefs, mockLog)
  → sets notifyHook (captures whether notification fired)
  → calls tick() N times
  → asserts remainingMs, notifyHook call count, snooze self-heal
```

### 2.2 Boundary / Edge-Case Tests

Systematic coverage of domain boundaries: interval extremes (1 ms, `Long.MAX_VALUE`), empty collections, null-safe paths, profile name character classes, time-order validation, version string parsing with pre-release qualifiers.

### 2.3 State Machine Tests

`FocusSessionStateMachineTest` and `FocusSessionSchedulerTest` model all valid and invalid state transitions (IDLE→WORK, WORK→BREAK, BREAK→WORK, premature stop, double-start). Each transition is exercised independently.

### 2.4 Concurrency / Thread Safety Tests

`PerformanceTest` runs 500 rapid `tick()` calls concurrently and verifies no `ConcurrentModificationException` or lost updates. `AppShutdownTest` verifies the `AtomicBoolean` one-shot guard by calling `exit()` concurrently from two threads.

### 2.5 Contract / Invariant Tests

`AppColorsTest` verifies colour-blending invariants (brightness and warmth values always produce valid `Color` instances; `Color.TRANSPARENT` is returned for zero-opacity cases). `LockStretchTest` verifies that lock credit never exceeds 2× `userIntervalMs`.

### 2.6 Skipped Tests (4; +2 conditional)

| Test | Skip Reason | Condition |
|------|-------------|-----------|
| `ReliabilityTest` — single-instance bind | Port 47247 already in use | VisionGuard running locally |
| `SingleInstanceProtocolTest` — single-instance bind | Port 47247 already in use | VisionGuard running locally |
| `SingleInstanceProtocolTest` — `notifyRunningInstance` no-listener | Port 47247 already in use | VisionGuard running locally |
| `SingleInstanceProtocolTest` — `notifyRunningInstance` signal round-trip | Port 47247 already in use | VisionGuard running locally |
| jlink image test | `target/image` not built | `mvn package` not run |
| Installer artefact test | `.msi` not built | `mvn -Prelease` not run |

All skips use `Assumptions.assumeTrue()` — skipped tests appear yellow in CI, not red.

---

## 3. Test Infrastructure

### 3.1 Fake / Stub Strategy

| Dependency | Test Approach |
|-----------|--------------|
| `AppPrefs` | `MockAppPrefs` backed by `HashMap` (no registry writes) |
| `WellnessLog` | `MockWellnessLog` that counts method calls |
| `PlatformServices` | `MockPlatformServices` via `PlatformServicesFactory` override |
| `ScreenLockDetector` | Boolean flag setter injected in `Reminder` |
| `FocusAssistDetector` | `dndSupplier` / `focusAssistSupplier` static fields (same pattern as `ScreenLockDetector.lockQuerySupplier`); `resetCache()` called in `@BeforeEach` / `@AfterEach` |
| `AppExemptionList` | Package-private `AppExemptionList(Preferences node)` constructor; tests inject a temporary `Preferences.userRoot().node(...)` node so no production registry keys are touched |
| `ToastNotifier` | Not tested directly (PowerShell dependency); XML generation tested via `NotificationActionTest` |
| JavaFX `Platform.runLater` | `Platform.startup()` called once in `@BeforeAll` where needed; otherwise, callbacks are synchronous in headless mode |

### 3.2 Notification Hook (`notifyHook` injection)

`Reminder` exposes a package-private `notifyHook` field (`Runnable`) used exclusively by tests. In production, the default value dispatches `sendReminderNotification()` on a virtual thread (`Thread.ofVirtual().name("vg-notify").start(...)`) so the Timer thread is never blocked by the 10-second PowerShell toast subprocess. Tests set `notifyHook` to a synchronous lambda so assertions are visible immediately after `tick()` returns, without needing to wait for virtual threads.

```java
// Test usage — synchronous capture:
AtomicInteger fireCount = new AtomicInteger(0);
reminder.notifyHook = () -> fireCount.incrementAndGet();
for (int i = 0; i < 1200; i++) reminder.tick();  // 20 minutes of ticks
assertEquals(1, fireCount.get());
```

### 3.3 `resetTimer()` / background timer discipline

`Reminder.resetTimer()` (and `startReminder()`) spawn a real `java.util.Timer` thread. Tests that call `resetTimer()` must immediately call `reminder.stop()` afterwards to kill the background timer, then re-initialise via `initForTest(long ms)` before driving ticks manually. This pattern eliminates races between the background timer thread and the test thread.

```java
// Correct pattern:
reminder.setIntervalMinutes(25);
reminder.resetTimer();     // starts background timer
reminder.stop();           // stop it immediately
reminder.initForTest(25 * 60 * 1000L);  // reset for manual ticking
for (int i = 0; i < 25 * 60; i++) reminder.tick();
assertEquals(1, fireCount.get());
```

### 3.4 Instance-isolation pattern (BUG-01 / BUG-02 / BUG-11 regression guard)

`Reminder`, `StandUpReminder`, and `FocusSession` previously held counter fields as `static` (or `static volatile`) fields. This caused cross-instance counter contamination: a `fire()` call in one test was visible to another test's fresh instance. All three classes now use **instance fields** for their counters.

The isolation guarantee is verified in two ways:

**1. Direct instance isolation test** — create two instances, mutate one, assert the other is unaffected:

```java
// StandUpReminderTest — BUG-02 regression guard
@Test
void getCount_twoInstances_areIndependent() {
    StandUpReminder r1 = new StandUpReminder();
    StandUpReminder r2 = new StandUpReminder();

    // Set r1's counter directly (no JavaFX runtime needed)
    var f = StandUpReminder.class.getDeclaredField("standUpCount");
    f.setAccessible(true);
    f.setInt(r1, 5);

    assertEquals(5, r1.getCount());
    assertEquals(0, r2.getCount(), "r2 must be unaffected by r1's counter");
}
```

> **Why reflection?** `StandUpReminder.fire()` dispatches a toast (PowerShell) when the screen is unlocked — it requires the JavaFX toolkit for `Platform.runLater`. Using reflection to set the counter directly avoids that dependency. Alternatively, call `fire()` with the screen locked (`ScreenLockDetector.lockQuerySupplier = () -> true`) to skip the notification path entirely.

**2. `@BeforeEach` is a no-op** — counter fields require no global reset between tests because each test creates a fresh instance. The old `@BeforeEach` that called `FocusSession.setBlocksCompleted(0, ...)` has been removed from `FocusSessionStateMachineTest` and `FocusSessionSchedulerTest`.

**Production singleton access**: `EyeReminderApp` holds the single live instance of each service. Callers that need the current count (e.g. `WellnessLog.recordToday()`, `StatusMenuController`) always go through `EyeReminderApp.getStandUpReminder()` and `EyeReminderApp.getFocusSession()` with null-guards, never through a static field on the class itself.

### 3.5 Test Tag Taxonomy (added v10.8 / C-03)

All 51 test classes carry two `@Tag` annotations:

| Tag level | Values | Purpose |
|-----------|--------|---------|
| **Domain tag** (mandatory) | `reminder`, `focus`, `wellness`, `prefs`, `dimmer`, `screen-filter`, `platform`, `ui`, `startup`, `update`, `shutdown`, `hotkey` | Groups tests by feature area; enables `mvn test -Dgroups="reminder"` etc. |
| **Integration tier** (mandatory) | `unit` or `integration` | Partition fast vs. slow tests |

**`@Tag("unit")`** — 48 classes, pure headless tests (no port binding, no real timer assertions, no installer artifacts). Run with:
```
mvn test -Dgroups="unit"   # ~5 s on a modern dev machine; ~731 tests
```

**`@Tag("integration")`** — 3 classes that bind real OS resources:

| Class | Resource | Skip condition |
|-------|----------|----------------|
| `ReliabilityTest` | `ServerSocket` port binding + registry writes | Port 47247 in use |
| `SingleInstanceProtocolTest` | `ServerSocket` port binding | Port 47247 in use |
| `PerformanceTest` | jlink image + installer artifacts on filesystem | `target/image` / `.msi` absent |

### 3.6 JaCoCo Configuration

JaCoCo 0.8.14 is required for Java 25 class-file instrumentation (`class file version 69`). Earlier versions (≤ 0.8.12) cannot instrument Java 25 class files and silently skip coverage, producing falsely low numbers.

Five JavaFX-only classes are excluded from instrumentation via the `<excludes>` block in `pom.xml` (P2-T3). These classes depend on a live JavaFX/DWM runtime and cannot be exercised headlessly; including them in the coverage denominator artificially lowers the ratio:

- `DwmBackdrop` — JNA DWM calls require a live Windows DWM session  
- `About` / `AboutController` — JavaFX FXML window  
- `HistoryWindow` / `HistoryController` — JavaFX TableView  

```xml
<!-- pom.xml excerpt — jacoco-maven-plugin configuration -->
<configuration>
    <excludes>
        <exclude>com/example/eye_reminder_system/DwmBackdrop.class</exclude>
        <exclude>com/example/eye_reminder_system/About.class</exclude>
        <exclude>com/example/eye_reminder_system/AboutController.class</exclude>
        <exclude>com/example/eye_reminder_system/HistoryWindow.class</exclude>
        <exclude>com/example/eye_reminder_system/HistoryController.class</exclude>
    </excludes>
</configuration>
```

Coverage report: `target/site/jacoco/index.html` (generated by `mvn verify`).

---

## 4. Test Class Index

| Test Class | Production Class | Focus |
|-----------|-----------------|-------|
| `ActivityTrackerTest` | `ActivityTracker` | Session aggregation, goal calculations |
| `AppColorsTest` | `AppColors` | Colour blending invariants, TRANSPARENT edge cases |
| `AppExemptionListTest` | `AppExemptionList` | **New (v10.8)**: add/remove/contains, 20-entry cap, FIFO eviction, case-insensitive normalisation, persistence round-trip. **v10.13 (J-05)**: +2 cross-instance visibility tests (J-BUG-04 regression) |
| `AppExemptionTest` | `AppExemption` | Exemption rule creation, equality, serialisation |
| `AppPrefsTest` | `AppPrefs` | Profile CRUD, name validation, time-order, key round-trips, exception-path behavioral contracts |
| `AppShutdownTest` | `AppShutdown` | One-shot guard, ordered teardown, concurrent safety; `setExitFunctionForTesting()` replaces direct field mutation (v10.10). **v10.13 (J-01)**: +1 test verifying `BedtimeChecker.stop()` is called on exit |
| `AutoUpdateToggleTest` | `UpdateChecker` + `AppPrefs` | Toggle flag gates `checkAsync()` call |
| `BreakQualityStaticIsolationTest` | `Reminder` | Static counter isolation per instance; `resetQualityCountsForTest()` zeroing; BUG-01 documentation |
| `BreakQualityTest` | `WellnessLog` + `DayRecord` | natural/lock/manual break counters, sparkline data |
| `DarkModeDetectorTest` | `DarkModeDetector` | **New (I-02)**: `isDarkMode_doesNotThrow`; `isDarkMode_returnsConsistentResultOnRepeatedCalls` — covers V5-GAP-04 |
| `DefectClosureTest` | Multiple | Cross-cutting regression: all v8.3–v10.0 defect IDs |
| `DwmBackdropToggleSwitchTest` | `DwmBackdrop`, `ToggleSwitchModel` | Backdrop type enum, toggle state transitions |
| `FocusAssistDetectorTest` | `FocusAssistDetector` | **Expanded (v10.8)**: Win11 DND branch, Win10 Focus Assist branch, short-circuit, TTL cache, `resetCache()`, safe on non-Windows |
| `FocusSessionSchedulerTest` | `FocusSessionScheduler` | Schedule setup, cancellation, block counter |
| `FocusSessionStateMachineTest` | `FocusSession` | All IDLE/WORK/BREAK transitions, edge cases |
| `FocusSessionTest` | `FocusSession` | Phase durations, stop/restart semantics |
| `FullscreenAutoPauseTest` | `ForegroundAppDetector` | Fullscreen detection, mock JNA injection |
| `GlobalHotkeyCleanupTest` | `GlobalHotkeyService` | Lifecycle regression guard: start/stop/restart state transitions, idempotency (P1-T3 false-positive regression guard) |
| `GlobalHotkeyTest` | `GlobalHotkeyService` | Registration, deregistration, conflict fallback. **v10.13 (J-04)**: +3 tests verifying `applyAdjustment()` persists `KEY_ACTIVE_PRESET = "Custom"` for brightness/warmth hotkeys; toggle does not reset preset |
| `JsonExporterTest` | `JsonExporter` | **New (K-06)**: empty list → `[\n]`; single record contains all 7 fields; two records comma-separated; starts/ends with brackets; legacy record has zero breakdown fields; `jsonEscape` for ASCII, double-quote, backslash, newline, tab, and control chars; `toFile()` writes readable JSON |
| `LockStretchTest` | `Reminder` | Credit accumulation, cap at 2× interval, reset |
| `NotificationActionTest` | `ToastNotifier` | Toast XML structure, snooze action URI, escaping |
| `PerformanceTest` | `StartupTimer` | `warnIfSlow()` + `warnIfHeavy()` contract, NFR budget constants (startup 1500 ms, heap 100 MB), jlink artefact presence (P5-T2, P5-T3) |
| `PlatformServicesFactoryTest` | `PlatformServicesFactory` | Runtime selector, mock override |
| `ReliabilityTest` | `EyeReminderApp` + `PlatformServices` | `isStartupOnLogin()` no-throw; single-instance `ServerSocket` port guard (integration) |
| `ReminderAlertTest` | `Reminder` + `WindowsPlatformServices` | Dark-mode TTL cache stability; `closeAnyOpenAlert()` no-op and idempotency |
| `ReminderCountdownTest` | `Reminder` | Countdown accuracy, self-heal, snooze, lock freeze |
| `ReminderResetTimerTest` | `Reminder` | BUG-07 regression: `resetTimer()` preserves user-configured interval across all cycle transitions |
| `ScreenDimmerFadeTest` | `ScreenDimmer` | `interpolate()` step-count contract, monotonicity, mid-point accuracy, clamping; multi-monitor colour math (TODO-53/54) |
| `ScreenDimmerSpeedSelectorTest` | `ScreenDimmer` + `AppPrefs` | Transition step-count get/set/default/clamp; `KEY_DIMMER_TRANSITION_STEPS` round-trip; `labelToSteps`/`stepsToLabel` for all 4 speed options (TODO-59) |
| `ScreenDimmerTest` | `ScreenDimmer` | `phaseFor()` day/evening/night classification, `computeColor()` contract |
| `ScreenFilterPreset*Test` | `ScreenFilterPreset` | Preset values, tray badge mapping. **v10.13 (J-03)**: +1 regression test verifying tray quick-adjust writes `KEY_ACTIVE_PRESET = "Custom"` to prefs (J-BUG-03 regression) |
| `ScreenLockDetectorTest` | `ScreenLockDetector` | `lockQuerySupplier` injection; lock state propagation; TTL cache behaviour |
| `SectionStateBedtimeTest` | `BedtimeChecker` + `AppPrefs` | Bedtime pref round-trips (default "22:30"); `BedtimeChecker.shouldNotify()` pure logic; software-cursor pref round-trip |
| `SingleInstanceProtocolTest` | `EyeReminderApp` | Port binding, logger name, and — **new (I-06)** — `notifyRunningInstance_whenNoListenerRunning_doesNotThrow`, `notifyRunningInstance_sendsShowSignalToListener` (round-trip byte-1 signal) |
| `SmartDisableEdgeCasesTest` | `ScreenDimmer` + `AppExemptionList` + `ForegroundAppDetector` | Manual pause source, resume idempotency, null/empty foreground, blank-name validation, geometry boundary cases (v8.2) |
| `SnoozeSignalPathTest` | `SnoozeSignalHandler` | **Expanded (v10.8)**: `pollSnoozeMins()` range [1–120], defaults on malformed/empty/out-of-range, sentinel-file deletion after read |
| `StandUpReminderTest` | `StandUpReminder` | Default interval (60 min), instance isolation via reflection, fire suppression when screen locked |
| `StartupMonitorTest` | `StartupTimer` + `DayRecord` + `WellnessLog` | NFR budget constants; `DayRecord` field coverage; `loadRecentDaysWithZeros` gap-fill |
| `StartupNudgeTest` | `StartupNudge` | Nudge trigger logic with injected clock and record suppliers; null-record and nudge-window boundary cases |
| `StatusMenuControllerTest` | `StatusMenuController` | Public static methods and prefs-key constants (no FX runtime needed) |
| `StatusMenuPrefsAdapterTest` | `StatusMenuPrefsAdapter` | **New (v10.9)**: `loadProfile()` defaults + clamping, `loadRoot()` defaults, all 6 section `save*()` round-trips, conditional-write semantics (empty strings), root prefs save/restore. **Expanded (H-01)**: 3 direct-prefs round-trip tests (`workHoursStart`, `silent`, `activePreset`) validating the `applyProfileToUI()` read path. |
| `StatusMenuPresenterTest` | `StatusMenuPresenter` | 52 tests: `formatTime`, `computeBreaksGoal`, `computeStandUpGoal`, `computeFocusMinutes`, `labelToSteps`, `stepsToLabel`, `clamp`; all pure functions, no JavaFX (P4-T1 / P4-T2) |
| `TodaySummaryDataTest` | `TodaySummaryData` | **New (L-01)**: all 6 scalar fields stored correctly; `hourlyActivity` defensively cloned (source mutation doesn’t affect stored copy); `null` input → 24-element zero array (no NPE); stored array always has exactly 24 elements |
| `TodaySummaryWidgetFormatTest` | `TodaySummaryWidget` | `formatMs()` — singular/plural, hour/minute/second |
| `ToggleSwitchModelTest` | `ToggleSwitchModel` | **New (v10.8)**: initial state, `setSelected`/`isSelected` round-trip, property listener wiring, independence of instances |
| `UpdateCheckerTest` | `UpdateChecker` | **Expanded (v10.8)**: version comparison, qualifier stripping, two-vs-three component equality, single-component versions |
| `UpdateVersionTest` | `UpdateChecker` + `DarkModeDetector` | Maven-filtered version token absent from `CURRENT_VERSION`; dark-mode TTL re-queries after expiry (G-3/G-4) |
| `WellnessLogTest` | `WellnessLog` | Read/write round-trips, 7-day fill, gap zeros. **Expanded (K-05)**: 8 tests for `loadDateRangeWithZeros()` — null guards, from-after-to, single day, exact count, oldest-first order, missing day returns zeros, stored day returns actual values |
| `WellnessTrendsTest` | `CsvExporter` + `SparklineHelper` + `WellnessLog` | **Expanded (v10.8)**: 7-column CSV with break-quality data, RFC 4180 escaping for comma/double-quote/newline, column-count assertion |
| `WorkHoursGateTest` | `Reminder` | Work-hours gate on `tick()` (TODO-92); manual reset via `resetTimerToUserInterval()` (TODO-95) |

---

## 5. CI Pipeline

```yaml
# .github/workflows/ci.yml (excerpt)

jobs:
  build-and-test:
    runs-on: windows-latest
    steps:
      - uses: actions/checkout@v4

      - uses: actions/setup-java@v4
        with:
          java-version: '25'
          distribution: 'temurin'

      - name: Build and test
        run: ./mvnw.cmd verify

      - name: Upload JaCoCo coverage
        uses: actions/upload-artifact@v4
        with:
          name: jacoco-report
          path: target/site/jacoco/
```

`mvn verify` runs: `compile` → `test` (JUnit 5 via Surefire) → `verify` (JaCoCo ≥70% gate).

If the coverage gate fails, the build is marked red. The gate is evaluated per-bundle (whole project), not per-class, so isolated low-coverage UI classes do not block the build provided overall instruction coverage stays above 70%.

---

## 6. Explicitly Excluded Areas and Rationale

| Area | Reason Excluded | JaCoCo exclusion? | Mitigation |
|------|----------------|-------------------|------------|
| `StatusMenuController` (full UI) | Requires JavaFX runtime + FXML load; not injectable headlessly. Pure computation extracted to `StatusMenuPresenter` (P4-T1) and tested there. | No (not excluded — `StatusMenuControllerTest` covers public statics; `StatusMenuPresenterTest` covers computation) | Manual smoke test on each release |
| `HistoryController`, `HistoryWindow` | JavaFX TableView rendering | **Yes** — excluded in `pom.xml` (P2-T3) | Manual smoke test; CSS toggle logic verified in `DefectClosureTest` (BUG-10) |
| `About`, `AboutController` | JavaFX FXML window | **Yes** — excluded in `pom.xml` (P2-T3) | Manual smoke test |
| `DwmBackdrop` | JNA DWM calls require live Windows DWM session | **Yes** — excluded in `pom.xml` (P2-T3) | `DwmBackdropToggleSwitchTest` covers type enum and toggle model |
| `TodaySummaryWidget` (live refresh) | `Platform.runLater` + `Timeline` — racy in headless | No | `TodaySummaryWidgetFormatTest` covers `formatMs()` logic |
| `Reminder.sendReminderNotification()` | Dispatched on virtual thread in production; PowerShell dependency | No | `notifyHook` (synchronous lambda) covers the tick boundary; `NotificationActionTest` covers XML |
| `EyeReminderApp.start()` | Full JavaFX + AWT bootstrap; no headless path | No | Integration test on release candidate build |

---

## 7. Test Execution

```powershell
# Run all tests
./mvnw.cmd test

# Run tests + JaCoCo report + coverage gate
./mvnw.cmd verify

# Run a single test class
./mvnw.cmd test -Dtest=ReminderCountdownTest

# Run with verbose Surefire output
./mvnw.cmd test -Dsurefire.useFile=false
```

Coverage report after `mvn verify`:
```
target/site/jacoco/index.html
```

---

## 8. Test Naming Conventions

- Test classes: `<ProductionClass>Test` (e.g., `ReminderCountdownTest`)
- Test methods: `@DisplayName("given X, when Y, then Z")` + camelCase method name
- Fixtures: `@BeforeEach` sets up a fresh instance per test; no shared mutable state between tests
- Parameterised tests: `@ParameterizedTest` + `@ValueSource` / `@CsvSource` for boundary tables
- Slow/skipped: `@Tag("slow")` or `Assumptions.assumeTrue(condition, message)`
