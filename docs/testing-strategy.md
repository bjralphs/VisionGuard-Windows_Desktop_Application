# Testing Strategy — VisionGuard

**Version**: 10.5  
**Date**: May 2026  
**Test count**: 587 passing | 0 failures | 4 skipped  
**Test classes**: 44  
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

### 2.6 Skipped Tests (4)

| Test | Skip Reason | Condition |
|------|-------------|-----------|
| `ReliabilityTest` — single-instance bind | Port 47247 already in use | VisionGuard running locally |
| `SingleInstanceProtocolTest` — bind | Port 47247 already in use | VisionGuard running locally |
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
| `FocusAssistDetector` | Subclass override / reflective field injection |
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

### 3.3 JaCoCo Configuration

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
| `AppExemptionTest` | `AppExemption` | Exemption rule creation, equality, serialisation |
| `AppPrefsTest` | `AppPrefs` | Profile CRUD, name validation, time-order, key round-trips |
| `AppShutdownTest` | `AppShutdown` | One-shot guard, ordered teardown, concurrent safety |
| `AutoUpdateToggleTest` | `UpdateChecker` + `AppPrefs` | Toggle flag gates `checkAsync()` call |
| `BreakQualityTest` | `WellnessLog` + `DayRecord` | natural/lock/manual break counters, sparkline data |
| `BreakQualityStaticIsolationTest` | `Reminder` | Static counter isolation per instance; `resetQualityCountsForTest()` zeroing; BUG-01 documentation |
| `DefectClosureTest` | Multiple | Cross-cutting regression: all v8.3–v10.0 defect IDs |
| `DwmBackdropToggleSwitchTest` | `DwmBackdrop`, `ToggleSwitchModel` | Backdrop type enum, toggle state transitions |
| `FocusAssistDetectorTest` | `FocusAssistDetector` | Suppression flag reads, registry key mapping |
| `FocusSessionSchedulerTest` | `FocusSessionScheduler` | Schedule setup, cancellation, block counter |
| `FocusSessionStateMachineTest` | `FocusSession` | All IDLE/WORK/BREAK transitions, edge cases |
| `FocusSessionTest` | `FocusSession` | Phase durations, stop/restart semantics |
| `FullscreenAutoPauseTest` | `ForegroundAppDetector` | Fullscreen detection, mock JNA injection |
| `GlobalHotkeyTest` | `GlobalHotkeyService` | Registration, deregistration, conflict fallback |
| `GlobalHotkeyCleanupTest` | `GlobalHotkeyService` | Lifecycle regression guard: start/stop/restart state transitions, idempotency (P1-T3 false-positive regression guard) |
| `LockStretchTest` | `Reminder` | Credit accumulation, cap at 2× interval, reset |
| `NotificationActionTest` | `ToastNotifier` | Toast XML structure, snooze action URI, escaping |
| `PerformanceTest` | `StartupTimer` | `warnIfSlow()` + `warnIfHeavy()` contract, NFR budget constants (startup 1500 ms, heap 100 MB), jlink artefact presence (P5-T2, P5-T3) |
| `PlatformServicesFactoryTest` | `PlatformServicesFactory` | Runtime selector, mock override |
| `ReminderCountdownTest` | `Reminder` | Countdown accuracy, self-heal, snooze, lock freeze |
| `ReminderResetTimerTest` | `Reminder` | BUG-07 regression: `resetTimer()` preserves user-configured interval across all cycle transitions |
| `ScreenFilterPreset*Test` | `ScreenFilterPreset` | Preset values, tray badge mapping |
| `TodaySummaryWidgetFormatTest` | `TodaySummaryWidget` | `formatMs()` — singular/plural, hour/minute/second |
| `UpdateCheckerTest` | `UpdateChecker` | Version comparison, qualifier stripping, HTTP mock |
| `WellnessLogTest` | `WellnessLog` | Read/write round-trips, 7-day fill, gap zeros |
| *(+ 16 more classes)* | Various | See `target/surefire-reports/` |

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
| `StatusMenuController` (full UI) | Requires JavaFX runtime + FXML load; not injectable headlessly | No (not excluded — covered by functional path via `StatusMenuControllerTest`) | Manual smoke test on each release |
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
