# VisionGuard — Execution Roadmap v6.3
**Version**: 6.3 · **Date**: May 5, 2026  
**Methodology**: Full-source audit of all 45 production Java classes and 51 test classes against PRD v10.15 (TODO-01–TODO-98). Direct source reads of all major classes. Live build verification via `mvnw.cmd clean test` (768 tests, 0 failures). Grep searches for `AppShutdown`, `BedtimeChecker.stop`, `AppExemptionList`, direct `AppPrefs.profile()` reads in `initialize()`, tray quick-adjust persistence gaps, `KEY_ACTIVE_PRESET` writes, `recordDay`, `notifyRunningInstance`, `TodaySummaryData`, `JsonExporter`, `WellnessLog.loadDateRangeWithZeros`.  
**Scope**: Fresh PRD compliance audit, new bugs, test gaps, technical debt, phased remediation, DAG.  
**Supersedes**: execution-roadmap.md v6.1 (which superseded v6.0)

> **v6.1 retrospective**: Phase J fully implemented — all six tasks (J-01 through J-06) complete. BedtimeChecker shutdown, tray+hotkey preset persistence, exemption-list staleness, `initialize()` adapter migration, and `start()` consolidation are all done. Test baseline: 732 → 739 (+7 new regression tests). Phase K remains deferred pending product decisions.

> **v6.2 retrospective**: Phase L-01 added — `TodaySummaryDataTest` (9 tests) closes the coverage gap for `TodaySummaryData`'s defensive array copy and null-guard contract. Test baseline: 739 → 748 (+9 tests). No production code changed.

> **v6.3 retrospective**: Phase K partially implemented — K-04 (PowerShell launcher loop), K-05 (date-range history charts: compliance, break count, missed breaks, streak), K-06 (JSON export). New test classes: `JsonExporterTest` (12 tests); `WellnessLogTest` extended by 8 tests for `loadDateRangeWithZeros`. Test baseline: 748 → 768 (+20 tests). K-01 deferred; K-02/K-03 confirmed out of scope.

---

## Table of Contents

1. [Current State Summary](#1-current-state-summary)
2. [PRD Compliance Matrix](#2-prd-compliance-matrix)
3. [New Bug and Blind Spot List (v6.0 Audit)](#3-new-bug-and-blind-spot-list)
4. [Dead Code and Residual Findings](#4-dead-code-and-residual-findings)
5. [Cleanup and Refactor Recommendations](#5-cleanup-and-refactor-recommendations)
6. [Test Coverage Gaps](#6-test-coverage-gaps)
7. [NFR Status](#7-nfr-status)
8. [Phased Remediation Roadmap](#8-phased-remediation-roadmap)
9. [DAG Task List](#9-dag-task-list)
10. [Parallel Worktree Plan](#10-parallel-worktree-plan)
11. [Recommended First Tasks (Phase J)](#11-recommended-first-tasks)

---

## 1. Current State Summary

**VisionGuard v10.15** (as of May 5, 2026) implements all 30 PRD features (F-01–F-30). Phases A through L and K-04/K-05/K-06 are fully closed. The codebase is in good health with zero known open bugs, zero `System.err` calls, zero dead pref keys, zero CVEs, and a 768-test suite passing at BUILD SUCCESS.

**Live build results (May 5, 2026 — `mvnw.cmd clean test`, after Phase K):**

| Metric | Value |
|--------|-------|
| Production Java classes | **45** |
| Test classes | **51** |
| Total tests | **768** |
| Failures | **0** |
| Errors | **0** |
| Skipped | **4** (port-busy guards + jlink/installer artefact guards) |
| Build result | **BUILD SUCCESS** |
| `System.err` / `printStackTrace` | **0** (grep confirmed) |
| Dead pref keys | **0** (dead keys removed in G-02) |
| CVE posture | **0** known CVEs (OWASP Dependency-Check `security` profile) |
| Packaging | `mvn -Prelease` → `target/installer/VisionGuard-1.0.0.msi` |

**Phase completion as of v6.3:**

| Phase | Focus | Status |
|-------|-------|--------|
| A–G | Quick wins, test completeness, architecture, preset wiring, dead code | ✅ Complete |
| H-01/H-02/H-03 | Adapter load/save paths unified; null guard; `public static loadSavedInterval()` | ✅ Complete |
| I-02 | `DarkModeDetectorTest` (2 tests) | ✅ Complete |
| I-06 | `notifyRunningInstance()` + `startBringToFrontListener()` | ✅ Complete |
| **J-01–J-06** | Shutdown hardening, preset persistence, exemption staleness, `initialize()` migration | ✅ **Complete** |
| **L-01** | `TodaySummaryData` constructor contract tests (defensive copy + null guard) | ✅ **Complete** |
| **K-04** | PowerShell launcher loop (`scripts/launch-visionguard.ps1`) — crash recovery | ✅ **Complete** |
| **K-05** | Date-range history charts: compliance, break count, missed breaks, streak | ✅ **Complete** |
| **K-06** | JSON export (`JsonExporter`, Export JSON button in History window) | ✅ **Complete** |
| K-01 | Full presenter extraction (`StatusMenuController` refactor) | Deferred (very high effort) |
| K-02, K-03 | Calendar integration; GPS sunrise/sunset | ❌ Out of scope |

**New findings from this v6.0 audit** — see §3 for full detail:

| ID | Severity | Area | Description | Status |
|----|----------|------|-------------|--------|
| **J-BUG-01** | Low | Shutdown | `AppShutdown.exit()` never calls `BedtimeChecker.stop()` — inconsistent with ordered teardown philosophy | ✅ Fixed in J-01 |
| **J-BUG-02** | Low | Prefs | `StatusMenuController.initialize()` reads 20+ prefs keys directly (same dual-path gap as V5-BUG-01, but for the *initial* load path, not the profile-switch path) | ✅ Fixed in J-02 |
| **J-BUG-03** | Low | Prefs | Tray quick-adjust items (Warmer/Cooler/Brighter/Dimmer) persist warmth/brightness but do NOT persist `KEY_ACTIVE_PRESET = "Custom"` — active preset name will be wrong after restart | ✅ Fixed in J-03 |
| **J-BUG-04** | Low | Exemptions | Three separate `AppExemptionList` instances share one Preferences backing store; adding from tray doesn't refresh UI list (potential staleness) | ✅ Fixed in J-05 |
| **J-GAP-01** | Low | Tests | No headless test for `AppShutdown`'s interaction with `BedtimeChecker.stop()` | ✅ Added in J-01 |
| **J-GAP-02** | Low | Tests | No test verifies that tray preset actions persist `KEY_ACTIVE_PRESET` | ✅ Added in J-03 |
| **J-GAP-03** | Low | Tests | No test for `GlobalHotkeyService.applyAdjustment()` persisting `KEY_ACTIVE_PRESET = "Custom"` reset | ✅ Added in J-04 (3 tests) |
| **J-TD-01** | Trivial | Style | `EyeReminderApp.start()` reads active profile 4 times as `prof`/`dimProf`/`focProf`/`hkProf` (all same node) | ✅ Fixed in J-06 |

---

## 2. PRD Compliance Matrix

All 30 PRD features remain fully implemented. This matrix is unchanged from v5.0. Evidence is from direct source inspection.

| Feature | Status | Key Classes | Notes |
|---------|--------|-------------|-------|
| **F-01** 20-20-20 countdown | ✅ | `Reminder.tick()` | None |
| **F-02** Notification sound | ✅ | `Reminder.playNotificationSound()`, `SoundPlayer` | No headless sound test (hardware-dep) |
| **F-03** System tray icon | ✅ | `EyeReminderApp.createTrayIcon()` | JavaFX-only; smoke-tested |
| **F-04** Countdown tooltip | ✅ | status listener; `StatusMenuPresenter.formatTime()` | None |
| **F-05** Status window | ✅ | `StatusMenu`, `StatusMenuController`, `StatusMenu.fxml` | Controller 1,000+ lines (I-01 deferred) |
| **F-06** Enable / Disable | ✅ | Tray `PopupMenu`; `Reminder.resetTimer()` | None |
| **F-07** Snooze presets | ✅ | `Reminder.snoozeForHours/Minutes()`, `setTimeToEndOfDay()` | None |
| **F-08** Silent notifications | ✅ | `AppPrefs.KEY_SILENT`; `StatusMenuController.isChecked()` | None |
| **F-09** Settings persistence | ✅ | `AppPrefs` → `java.util.prefs` → HKCU | J-BUG-02/03 are dual-path / preset name gaps |
| **F-10** About window | ✅ | `About`, `AboutController` | JaCoCo-excluded |
| **F-11** Always-on-top | ✅ | `Stage.setAlwaysOnTop(true)` | None |
| **F-12** Stand-up reminders | ✅ | `StandUpReminder` | None |
| **F-13** Adaptive screen dimmer | ✅ | `ScreenDimmer`, `ForegroundAppDetector` | None |
| **F-14** Focus Mode (Pomodoro) | ✅ | `FocusSession`, `FocusSessionScheduler` | None |
| **F-15** Wellness history | ✅ | `WellnessLog`, `HistoryWindow`, `CsvExporter` | None |
| **F-16** Global hotkeys | ✅ | `GlobalHotkeyService` (JNA `RegisterHotKey`) | J-GAP-03: no test for preset-name persistence |
| **F-17** Screen filter presets | ✅ | `ScreenFilterPreset`, `EyeReminderApp.syncPreset()` | J-BUG-03: tray adjust doesn't persist preset name |
| **F-18** Per-app / fullscreen exemption | ✅ | `AppExemption`, `AppExemptionList`, `ForegroundAppDetector` | J-BUG-04: 3 instances, potential UI staleness |
| **F-19** DWM Mica/Acrylic | ✅ | `DwmBackdrop` | JaCoCo-excluded |
| **F-20** Custom ToggleSwitch | ✅ | `ToggleSwitch`, `ToggleSwitchModel` | None |
| **F-21** Bedtime notification | ✅ | `BedtimeChecker` | J-BUG-01: not stopped in AppShutdown |
| **F-22** Screen-lock awareness | ✅ | `ScreenLockDetector` | None |
| **F-23** Focus Assist / DND | ✅ | `FocusAssistDetector` | None |
| **F-24** Toast snooze action | ✅ | `SnoozeSignalHandler` | None |
| **F-25** Auto-update checker | ✅ | `UpdateChecker` | None |
| **F-26** Startup-on-login | ✅ | `WindowsPlatformServices` | None |
| **F-27** Multiple profiles | ✅ | `AppPrefs.listProfiles()` | None |
| **F-28** Snooze self-heal | ✅ | `Reminder.userIntervalMs` | None |
| **F-29** Today summary widget | ✅ | `TodaySummaryWidget`, `ActivityTracker` | No headless test (Canvas rendering) |
| **F-30** Software cursor fix | ✅ | `ScreenDimmer.setSoftwareCursor()` | None |

**TODO-94** (typing-burst delay) permanently deferred per PRD §16.

---

## 3. New Bug and Blind Spot List (v6.0 Audit)

All previously documented bugs (through V5-BUG-03, V5-BLIND-02) are resolved. New findings follow.

---

### J-BUG-01 — `BedtimeChecker` not stopped during ordered shutdown *(Low — Medium effort)*

**Evidence**: `AppShutdown.exit()` (lines 97–117) calls `remind.stop()`, `su.stop()`, `sd.stop()`, `hk.stop()`, `fs.stop()` — but never `BedtimeChecker.stop()`. The `BedtimeChecker` static Timer is a daemon thread (`new Timer("vg-bedtime", true)`), so it won't block JVM exit, but the explicit `stop()` method exists and the v10.0 design intent was full ordered teardown.  
**File**: `AppShutdown.java` (lines 97–117), `BedtimeChecker.java` (line 67 — `static synchronized void stop()`)  
**Impact**: No crash or hang. Architecturally inconsistent with the C-01/C-02/C-05 ordered teardown from v10.0. Any future BedtimeChecker state that needs flushing (e.g., `lastNotifyDate` persistence) would be missed.  
**Fix**: Add `BedtimeChecker.stop()` call to `AppShutdown.exit()` after `fs.stop()` and before `WellnessLog.recordToday()`.  
**Effort**: 5 min source + 10 min test  
**Risk**: None — `stop()` is already `synchronized` and safe to call when not running.  
**Test**: Extend `AppShutdownTest` — add `bedtimeChecker_stopCalledOnExit` (check `BedtimeChecker` timer is null after `AppShutdown.exit()`).

---

### J-BUG-02 — `StatusMenuController.initialize()` reads prefs directly (initial load path not migrated) *(Low)*

**Evidence**: `StatusMenuController.initialize()` (lines ~440–580) reads the active profile via `AppPrefs.profile(AppPrefs.activeProfileName())` directly and extracts ~22 keys (`KEY_SILENT`, `KEY_INTERVAL`, `KEY_BEDTIME_ENABLED`, `KEY_BEDTIME_TIME`, `KEY_WORK_HOURS_ENABLED`, `KEY_WORK_HOURS_START`, `KEY_WORK_HOURS_END`, `KEY_STANDUP_ENABLED`, `KEY_STANDUP_INTERVAL`, `KEY_STANDUP_SOUND`, `KEY_DIMMER_ENABLED`, `KEY_DIMMER_BRIGHTNESS`, `KEY_DIMMER_WARMTH`, `KEY_DIMMER_TRANSITION_STEPS`, `KEY_DIMMER_SUNRISE`, `KEY_DIMMER_SUNSET`, `KEY_DIMMER_NIGHT_START`, `KEY_ACTIVE_PRESET`, `KEY_DIMMER_HOTKEYS_ENABLED`, `KEY_DIMMER_SOFTWARE_CURSOR`, `KEY_DIMMER_DISABLE_FULLSCREEN`, `KEY_FOCUS_WORK_MINUTES`, `KEY_FOCUS_BREAK_MINUTES`).  
**Context**: H-01 migrated `applyProfileToUI()` (the profile-*switch* path) to use `StatusMenuPrefsAdapter.loadProfile()`. H-01 did **not** migrate `initialize()` (the *initial* load path at startup). There are now two read paths with different default-value guarantees.  
**Impact**: If a default value changes in `ProfileSnapshot`, it applies on profile switch but not on first startup. Low probability but architecturally fragile.  
**Fix**: Replace the ~22 direct reads in `initialize()` with `ProfileSnapshot snap = StatusMenuPrefsAdapter.loadProfile(AppPrefs.activeProfileName())` and read `snap.*`. Mirror the structure of `applyProfileToUI()`.  
**Effort**: 60–90 min  
**Risk**: Low — pure refactor; same defaults, same keys, no behavior change.  
**Test**: `mvn test` green; grep `AppPrefs.profile(AppPrefs.activeProfileName())` in `initialize()` → 0 direct calls (except the call already present for reading root-level prefs like `KEY_STARTUP` — those remain).

---

### J-BUG-03 — Tray quick-adjust items don't persist `KEY_ACTIVE_PRESET` *(Low)*

**Evidence**: `EyeReminderApp.createTrayIcon()` — the four tray quick-adjust items (Warmer/Cooler/Brighter/Dimmer, lines ~510–545) each call `AppPrefs.profile(...).putInt(KEY_DIMMER_WARMTH, ...)` / `putInt(KEY_DIMMER_BRIGHTNESS, ...)` and then `syncPreset("Custom")`. But `syncPreset()` updates the tray checkmarks and panel combo box via `setActivePreset("Custom")` — it does **not** write `KEY_ACTIVE_PRESET = "Custom"` to prefs. On next restart, `KEY_ACTIVE_PRESET` will still hold the old preset name (e.g., "Night"), so the panel combo and tray checkmark will show the stale preset instead of "Custom".  
**Contrast**: When a preset is selected from the tray preset items (Daytime/Evening/Night/Movie Mode), the code calls `AppPrefs.profile(...).put(AppPrefs.KEY_ACTIVE_PRESET, pName)` before `syncPreset(pName)`. This path persists correctly. Only the *adjustment* path is broken.  
**Fix**: In each of the four quick-adjust action listeners, after `syncPreset("Custom")`, add `AppPrefs.profile(AppPrefs.activeProfileName()).put(AppPrefs.KEY_ACTIVE_PRESET, ScreenFilterPreset.CUSTOM.getName())`.  
**Effort**: 10 min  
**Risk**: None — adding one `put()` call per listener.  
**Test**: New test in `ScreenFilterPresetTest` or `StatusMenuPrefsAdapterTest` — write `KEY_ACTIVE_PRESET = "Night"` then simulate an adjust by writing `KEY_DIMMER_WARMTH` + `KEY_ACTIVE_PRESET = "Custom"` and verify the read-back.

---

### J-BUG-04 — Three `AppExemptionList` instances from one prefs node; tray additions don't refresh UI *(Low)*

**Evidence**: Three separate in-memory `AppExemptionList` instances all read from the same `AppPrefs.root().node("dimmerExemptions")` backing store:
1. `EyeReminderApp.start()` line ~305 → `new AppExemptionList(node)` passed to `screenDimmer.setExemptionList()`  
2. `EyeReminderApp.createTrayIcon()` line ~584 → `aelForTray = new AppExemptionList(node)`  
3. `StatusMenuController` field → `private final AppExemptionList appExemptionList = new AppExemptionList()`  

When the user adds an app via the tray "Add current app…" action (`rebuildAppExemptTrayMenu()`), `aelForTray.add(...)` writes to the backing store and `screenDimmer.setExemptionList(aelForTray)` updates the dimmer. But `StatusMenuController.appExemptionList` is a different in-memory instance — its cache is stale. If the user then opens the status panel, the exemption `ListView` will not show the tray-added entry until the app restarts (because `refreshExemptionList()` reads from `this.appExemptionList` which didn't call `add()`).  
**Impact**: UI shows stale exemption list after tray-side mutation. Not data corruption (backing store is always correct); cosmetic/UX inconsistency.  
**Fix** (option A — minimal): Call `StatusMenuController.refreshExemptionListStatic()` from `rebuildAppExemptTrayMenu()` via `Platform.runLater()` after a tray-side add. Add `public static void refreshExemptionListStatic()` to `StatusMenuController`.  
**Fix** (option B — clean): Consolidate to a single `AppExemptionList` singleton held in `EyeReminderApp`; inject it everywhere. High refactor — recommend option A for now.  
**Effort**: 15 min (option A)  
**Risk**: Low — additive only.

---

### J-GAP-01 — No test verifying `BedtimeChecker.stop()` is called on exit *(Low)*

**Covered by J-BUG-01 fix**: after adding `BedtimeChecker.stop()` to `AppShutdown.exit()`, add a corresponding test case.

---

### J-GAP-02 — No test verifying tray preset actions persist `KEY_ACTIVE_PRESET` *(Low)*

The tray preset action code path (`EyeReminderApp.createTrayIcon()` — preset items) writes `AppPrefs.profile(...).put(AppPrefs.KEY_ACTIVE_PRESET, pName)` correctly for built-in presets, but the quick-adjust path does not (J-BUG-03). A regression test would catch this.  
**Proposed test**: In a new or extended `ScreenFilterPresetTest`, write `KEY_DIMMER_WARMTH` and `KEY_ACTIVE_PRESET` to a temp profile, read back via `StatusMenuPrefsAdapter.loadProfile()`, assert `snap.activePreset().equals("Custom")`.  
**Effort**: 10 min  
**Complexity**: Trivial

---

### J-GAP-03 — `GlobalHotkeyService.applyAdjustment()` persists brightness/warmth but not `KEY_ACTIVE_PRESET` *(Low)*

**Evidence**: `GlobalHotkeyService.applyAdjustment()` (lines 176–180) writes `KEY_DIMMER_BRIGHTNESS`, `KEY_DIMMER_WARMTH`, `KEY_DIMMER_ENABLED` directly to prefs after a hotkey fires. It does **not** write `KEY_ACTIVE_PRESET = "Custom"`. On restart, the combo will show the stale preset name despite the user having overridden the values via hotkeys.  
**Same root cause as J-BUG-03** — the preset name is not written as a side-effect of value changes from hotkeys.  
**Fix**: Add `prof.put(AppPrefs.KEY_ACTIVE_PRESET, ScreenFilterPreset.CUSTOM.getName())` to `applyAdjustment()` for the HK_BRIGHTNESS_UP/DOWN and HK_WARMTH_UP/DOWN cases.  
**Effort**: 5 min  
**Risk**: None.  
**Test**: Extend `GlobalHotkeyTest` — assert that after `applyAdjustment(HK_BRIGHTNESS_UP, dimmer)` the pref `KEY_ACTIVE_PRESET` equals `"Custom"`.

---

### J-TD-01 — `EyeReminderApp.start()` reads the active profile node 4 times *(Trivial)*

**Evidence**: Lines ~285, ~296, ~307, ~317 in `EyeReminderApp.start()` assign `prof`, `dimProf`, `focProf`, `hkProf` — all via `AppPrefs.profile(AppPrefs.activeProfileName())`, all resolving to the same `Preferences` node. This is not a bug (it works correctly) but reads the profile name and node reference redundantly.  
**Fix**: Assign `Preferences prof = AppPrefs.profile(AppPrefs.activeProfileName())` once at the top of `start()` and use `prof` everywhere. Or migrate all of `start()`'s profile reads to a single `StatusMenuPrefsAdapter.loadProfile()` call.  
**Effort**: 15 min  
**Risk**: None.

---

## 4. Dead Code and Residual Findings

| Finding | Disposition |
|---------|-------------|
| `KEY_PRESET_CUSTOM_BRIGHTNESS` / `KEY_PRESET_CUSTOM_WARMTH` | ✅ Removed in G-02 — 0 uses in `src/main/java` |
| `KEY_SECTION_*_OPEN` (6 keys) | ✅ Removed in G-02 — 0 uses in `src/main/java` |
| `initForTest()` / `resetForTest()` / `resetQualityCountsForTest()` | Intentional test-injection API; package-private; not dead |
| `ToggleSwitchModel.java` | In active use — not dead |
| `AppColors.java` | In active use by controller and history — not dead |
| `TodaySummaryData.java` | In active use by `TodaySummaryWidget` — not dead |
| `StatusMenuPresenter.java` | In active use; all pure functions; fully covered by 52-test suite — not dead |
| `WellnessLog.recordDay(4-arg overload)` | Backward-compatible; retained for callers that don't have break-quality data — acceptable |

---

## 5. Cleanup and Refactor Recommendations

| ID | File | Recommendation | Effort | Risk | Status |
|----|------|----------------|--------|------|--------|
| R-01 through R-14 | Various | Phases A–G cleanup | — | — | ✅ Complete |
| **R-15** | `StatusMenuController.java` | Migrate `applyProfileToUI()` to adapter | 60 min | Low | ✅ Done H-01 |
| **R-16** | `StatusMenuController.java` | Migrate `saveActiveProfile()` to adapter | 30 min | Low | ✅ Done H-02 |
| **R-17** | Docs + SMC | Doc count; null guard; `loadSavedInterval()` public | 20 min | None | ✅ Done H-03 |
| **R-18** | `AppShutdown.java` | Add `BedtimeChecker.stop()` — J-BUG-01 | 5 min | None | ✅ Done J-01 |
| **R-19** | `StatusMenuController.java` | Migrate `initialize()` prefs reads to adapter — J-BUG-02 | 60–90 min | Low | ✅ Done J-02 |
| **R-20** | `EyeReminderApp.java` | Add `KEY_ACTIVE_PRESET` write to tray quick-adjust — J-BUG-03 | 10 min | None | ✅ Done J-03 |
| **R-21** | `GlobalHotkeyService.java` | Add `KEY_ACTIVE_PRESET` write to `applyAdjustment()` — J-GAP-03 | 5 min | None | ✅ Done J-04 |
| **R-22** | `EyeReminderApp.java` | Add `refreshExemptionListFromPrefs()` after tray-side add — J-BUG-04 | 15 min | None | ✅ Done J-05 |
| **R-23** | `EyeReminderApp.java` | Consolidate 4 prof reads to 1 in `start()` — J-TD-01 | 15 min | None | ✅ Done J-06 |
| **R-24** | `StatusMenuController.java` | Full presenter/listener extraction — I-01 | 2–3 days | High | Deferred (K-01) |

---

## 6. Test Coverage Gaps

### Closed in Phases A–H, I-02, I-06

| Gap | Resolution |
|-----|-----------|
| N-GAP-01–11 | Closed in Phases A–F |
| V5-GAP-01 | `StatusMenuPrefsAdapterTest` expanded in H-01 |
| V5-GAP-04 | `DarkModeDetectorTest` created in I-02 |

### Closed gaps from v6.0 audit (Phase J)

| Gap ID | Area | Test Added | Status |
|--------|------|-----------|--------|
| **J-GAP-01** | `AppShutdown` + `BedtimeChecker` | `AppShutdownTest.exitStopsBedtimeCheckerWithoutThrowing` | ✅ Closed J-01 |
| **J-GAP-02** | Tray preset persistence | `ScreenFilterPresetTest.quickAdjust_persistsActivePresetAsCustom` | ✅ Closed J-03 |
| **J-GAP-03** | `GlobalHotkeyService` preset persistence | `GlobalHotkeyTest.brightnessHotkey/warmthHotkey/toggleHotkey` (+3 tests) | ✅ Closed J-04 |
| **J-GAP-04** | Exemption list cross-instance visibility | `AppExemptionListTest.twoInstances_sameNode_*` (+2 tests) | ✅ Closed J-05 |
| **J-GAP-05** (carried) | `StatusMenuController.initialize()` | No headless test for the startup load path (JavaFX req.) | Excluded until K-01 |

### Closed in Phase L (v6.2)

| Gap ID | Area | Test Added | Status |
|--------|------|-----------|--------|
| **L-GAP-01** | `TodaySummaryData` constructor contract | `TodaySummaryDataTest` (9 tests): scalar fields, defensive array copy, null → 24-zero array | ✅ Closed L-01 |

### Production classes without any direct test class (22 of 45)

> Reduced by 3 from the v6.0 audit baseline: `DarkModeDetector` (tested in I-02), `TodaySummaryData` (tested in L-01), `StartupNudge` (tested alongside initial implementation). `JsonExporter` was added in K-06 with a simultaneous direct test class and never entered this list.

`About`, `AboutController`, `BedtimeChecker`, `CsvExporter`, ~~`DarkModeDetector`~~ *(now tested by `DarkModeDetectorTest`)*, `DayRecord`, `DwmBackdrop`, `EyeReminderApp`, `ForegroundAppDetector`, `GlobalHotkeyService`, `HistoryController`, `HistoryWindow`, `PlatformServices`, `Reminder`, `SnoozeSignalHandler`, `SoundPlayer`, `SparklineHelper`, `StartupTimer`, `StatusMenu`, `ToastNotifier`, ~~`TodaySummaryData`~~ *(now tested by `TodaySummaryDataTest`)*, `TodaySummaryWidget`, `ToggleSwitch`, `WindowsPlatformServices`

---

## 7. NFR Status

All NFRs pass unchanged from v5.0.

| NFR | Target | Status |
|-----|--------|--------|
| Memory footprint | < 100 MB heap | ✅ Pass (~70–75 MB) |
| Startup time | ≤ 1.5 s (jlink image) | ✅ Pass (~800 ms) |
| Config reliability | `java.util.prefs` (HKCU) | ✅ Pass |
| Test coverage | ≥ 70% instruction (JaCoCo) | ✅ Pass |
| CVE posture | 0 known CVEs | ✅ Pass |
| Java version | 25 LTS | ✅ Pass |
| Overlay input passthrough | `mouseTransparent=true` | ✅ Pass |
| Global hotkeys | JNA `RegisterHotKey` + graceful degradation | ✅ Pass |
| Installer | `mvn -Prelease` → `.msi` | ✅ Pass |

---

## 8. Phased Remediation Roadmap

All phases (A through J, L, and K-04/K-05/K-06) are complete. K-01 (full presenter extraction) remains deferred.

---

### Phases A–I (Prior Work) ✅ COMPLETE

See Appendix A for the full phase summary.

---

### Phase J — Shutdown Hardening, Preset Persistence, Exemption List Staleness ✅ COMPLETE

All six Phase J tasks were implemented on May 5, 2026. Test count increased from 732 → 739.

| Task | ID | Description | PRD Req | Files Affected | Status |
|------|----|-------------|---------|----------------|--------|
| BedtimeChecker shutdown | **J-01** | Added `BedtimeChecker.stop()` to `AppShutdown.exit()` after `fs.stop()`. +1 test in `AppShutdownTest`. | F-21 | `AppShutdown.java`, `AppShutdownTest.java` | ✅ Done |
| Migrate `initialize()` to adapter | **J-02** | Replaced 22 direct `AppPrefs.profile()` reads in `StatusMenuController.initialize()` with `ProfileSnapshot snap = StatusMenuPrefsAdapter.loadProfile(activeName)`. | F-09, F-27 | `StatusMenuController.java` | ✅ Done |
| Tray quick-adjust preset persistence | **J-03** | Added `put(KEY_ACTIVE_PRESET, "Custom")` to all four tray quick-adjust listeners. +1 regression test in `ScreenFilterPresetTest`. | F-09, F-17 | `EyeReminderApp.java`, `ScreenFilterPresetTest.java` | ✅ Done |
| Hotkey preset persistence | **J-04** | Added `prof.put(KEY_ACTIVE_PRESET, "Custom")` to `applyAdjustment()` for non-toggle hotkeys. +3 tests in `GlobalHotkeyTest`. | F-09, F-16, F-17 | `GlobalHotkeyService.java`, `GlobalHotkeyTest.java` | ✅ Done |
| Exemption list staleness fix | **J-05** | Added `public static refreshExemptionListFromPrefs()` to `StatusMenuController`; called via `Platform.runLater()` at end of `rebuildAppExemptTrayMenu()`. +2 tests in `AppExemptionListTest`. | F-18 | `EyeReminderApp.java`, `StatusMenuController.java`, `AppExemptionListTest.java` | ✅ Done |
| Consolidate `start()` prof reads | **J-06** | Eliminated 3 redundant `AppPrefs.profile(AppPrefs.activeProfileName())` calls in `start()` — single `prof` var now used throughout. | — | `EyeReminderApp.java` | ✅ Done |

---

### Phase L — Test Coverage Closure ✅ COMPLETE

Phase L adds tests for production classes that had zero coverage but contain testable headless logic. All Phase K dependencies remain unblocked.

| Task | ID | Description | PRD Req | Files Affected | Status |
|------|----|-------------|---------|----------------|--------|
| `TodaySummaryData` constructor contract | **L-01** | New `TodaySummaryDataTest` (9 tests): all 6 scalar fields stored correctly; `hourlyActivity` is defensively cloned so source mutation doesn't affect stored state; `null` input produces a 24-element zero array rather than NPE; stored array always has exactly 24 elements. | F-29 | `TodaySummaryDataTest.java` (new) | ✅ Done |

Test count increased from 739 → 748 (+9 tests). No production code changed.

---

### Phase K — Partially Implemented

| Idea | ID | Description | Complexity | Status |
|------|----|-------------|------------|--------|
| Full presenter extraction | **K-01** (was I-01) | Extract `StatusMenuController` listener/binding logic into a headless-testable presenter | Very High | Deferred |
| Calendar integration | **K-02** | Pause reminders during Google/Outlook calendar events (OAuth) | Very High | ❌ Out of scope |
| GPS sunrise/sunset | **K-03** | Auto sunrise/sunset from device location | High | ❌ Out of scope |
| Crash/watchdog recovery | **K-04** | PowerShell launcher loop — restart on non-zero exit | Low | ✅ Done |
| History charts + date-range selector | **K-05** | Break compliance, break count, missed breaks, streak; 7d/30d/custom picker | Medium | ✅ Done |
| JSON export | **K-06** | `JsonExporter` + Export JSON button alongside CSV | Low | ✅ Done |

**Phase K implementation summary (K-04/K-05/K-06):**

| Task | ID | Description | PRD Req | Files Affected | Status |
|------|----|-------------|---------|----------------|--------|
| PowerShell launcher loop | **K-04** | `scripts/launch-visionguard.ps1` — loops on non-zero exit; clean exit (code 0) breaks loop; configurable delay (default 5 s) | — | `scripts/launch-visionguard.ps1` (new) | ✅ Done |
| History charts + date-range | **K-05** | 4 chart rows (compliance, eye-break count, missed breaks, streak label); `ChoiceBox` with 7 Days / 30 Days / Custom presets + two `DatePicker` fields for custom range; `WellnessLog.loadDateRangeWithZeros(from, to)` added; break goal read from active profile via `StatusMenuPrefsAdapter` | F-15 | `HistoryController.java`, `History.fxml`, `WellnessLog.java`, `WellnessLogTest.java` (+8 tests) | ✅ Done |
| JSON export | **K-06** | `JsonExporter.toJson(days)` / `toFile(days, file)` — flat object array, all 7 DayRecord fields, `jsonEscape()` handles all RFC 8259 control chars; Export JSON button in History footer | F-15 | `JsonExporter.java` (new), `HistoryController.java`, `History.fxml`, `JsonExporterTest.java` (12 tests) | ✅ Done |

Test count increased from 748 → 768 (+20 tests).

---

## 9. DAG Task List

All Phase J tasks are fully independent (no intra-phase dependencies). Phase K tasks depend on Phase J being merged.

```
  J-01 (BedtimeChecker.stop in AppShutdown)  ─────────────────┐
  J-02 (initialize() → adapter)               ─────────────────┤
  J-03 (tray quick-adjust preset persistence) ─────────────────┤──► K-01 (presenter extraction — deferred)
  J-04 (hotkey preset persistence)            ─────────────────┤
  J-05 (exemption list staleness)             ─────────────────┤
  J-06 (consolidate prof reads — optional)    ─────────────────┘
```

All six J tasks target different methods/files and have zero merge conflict risk when developed in parallel.

| Task | ID | PRD Req | Dependencies | Status | Validation |
|------|----|---------|--------------|--------|------------|
| BedtimeChecker shutdown | **J-01** | F-21 | None | ✅ Done | `AppShutdownTest` 11/11 |
| Migrate `initialize()` | **J-02** | F-09, F-27 | None | ✅ Done | `mvn test` green; 0 direct profile reads in `initialize()` |
| Tray preset name | **J-03** | F-17 | None | ✅ Done | `ScreenFilterPresetTest` 22/22 |
| Hotkey preset name | **J-04** | F-16, F-17 | None | ✅ Done | `GlobalHotkeyTest` 20/20 |
| Exemption staleness | **J-05** | F-18 | None | ✅ Done | `AppExemptionListTest` 15/15 |
| Consolidate prof reads | **J-06** | — | None | ✅ Done | `mvn test` green |
| `TodaySummaryData` contract | **L-01** | F-29 | None | ✅ Done | `TodaySummaryDataTest` 9/9 |
| PowerShell launcher loop | **K-04** | — | None | ✅ Done | Script verified; clean-exit path stops loop |
| History charts + date-range | **K-05** | F-15 | None | ✅ Done | `WellnessLogTest` 17/17; `HistoryController` compiles |
| JSON export | **K-06** | F-15 | None | ✅ Done | `JsonExporterTest` 12/12 |
| Full presenter extraction | **K-01** | F-05 | — | Deferred (very high effort) | — |

---

## 10. Parallel Worktree Plan

All six J tasks are independent — each touches a different file or at minimum a different method body within the same file.

```
Worktree 1: fix/bedtime-shutdown          [J-01]
  Branch from: main
  Files: AppShutdown.java, AppShutdownTest.java
  Merge gate: mvn test green; BedtimeChecker.stop() called in AppShutdown.exit()

Worktree 2: refactor/initialize-adapter  [J-02]
  Branch from: main
  Files: StatusMenuController.java
  Merge gate: mvn test green; grep 'activeProf\.get' in initialize() → 0

Worktree 3: fix/tray-preset-persistence  [J-03]
  Branch from: main
  Files: EyeReminderApp.java, ScreenFilterPresetTest.java
  Merge gate: mvn test green; KEY_ACTIVE_PRESET = "Custom" after tray adjust

Worktree 4: fix/hotkey-preset-persistence [J-04]
  Branch from: main
  Files: GlobalHotkeyService.java, GlobalHotkeyTest.java
  Merge gate: mvn test green; KEY_ACTIVE_PRESET = "Custom" after hotkey adjust

Worktree 5: fix/exemption-list-staleness  [J-05]
  Branch from: main
  Files: EyeReminderApp.java, StatusMenuController.java, AppExemptionListTest.java
  Merge gate: mvn test green; tray-side add visible in refreshed UI list

Worktree 6: chore/consolidate-prof-reads  [J-06 — optional]
  Branch from: main
  Files: EyeReminderApp.java
  Merge gate: mvn test green; single prof variable in start()
```

**Merge conflict risk**: J-02 and J-05 both modify `StatusMenuController.java`, but in completely different method bodies (`initialize()` vs. a new static method). A 3-way merge has zero conflict potential as long as each branch only touches its target method.

J-03 and J-06 both modify `EyeReminderApp.java`, but in different sections (`createTrayIcon()` lambdas vs. `start()` method). Same analysis — no conflict.

**Recommended merge order**:
1. J-01 (trivial, zero risk)
2. J-03, J-04 (trivial, preset persistence fixes — pair well together)
3. J-02, J-05 (more complex; controller + tray/UI wiring)
4. J-06 (optional cosmetic)

---

## 11. Phase J Implementation Notes (Historical Reference)

### #1 — J-01: BedtimeChecker shutdown (5 min + 10 min test) ★★★★★

**Rationale**: Trivial fix, zero risk, plugs the one remaining gap in the v10.0 ordered teardown pattern. A single line change to `AppShutdown.java` and one test assertion.

```java
// AppShutdown.java — add after fs.stop():
BedtimeChecker.stop();
```

**Test** (add to `AppShutdownTest.java`):
```java
@Test
void bedtimeChecker_stopCalledOnExit() {
    BedtimeChecker.start(null); // daemon timer — won't block tests
    AppShutdown.exit();
    // BedtimeChecker.stop() cancels the timer; verify by starting again (idempotent)
    assertDoesNotThrow(() -> BedtimeChecker.start(null));
}
```

---

### #2 — J-03 + J-04: Preset name persistence (15 min combined) ★★★★☆

**Rationale**: Two-line fixes each. Closes a real UX bug where the panel shows stale preset name after restart. J-03 and J-04 are the same root cause — two call sites need the same one-liner.

**J-03 fix** (`EyeReminderApp.java` — 4 action listeners):
```java
// After: syncPreset("Custom");
AppPrefs.profile(AppPrefs.activeProfileName()).put(AppPrefs.KEY_ACTIVE_PRESET, ScreenFilterPreset.CUSTOM.getName());
```

**J-04 fix** (`GlobalHotkeyService.java` — `applyAdjustment()`, in the non-toggle cases):
```java
// After writing brightness/warmth to prefs:
prof.put(AppPrefs.KEY_ACTIVE_PRESET, ScreenFilterPreset.CUSTOM.getName());
```

---

### #3 — J-05: Exemption list staleness (15 min) ★★★☆☆

**Rationale**: Low-severity UX fix. Tray-side exemption additions are invisible in the panel until restart. Fix is additive — one new static method on the controller, one `Platform.runLater()` call.

---

### #4 — J-02: Migrate `initialize()` to adapter (60–90 min) ★★★☆☆

**Rationale**: Eliminates the last direct-prefs read path in the controller (J-BUG-02). After this, 100% of profile reads in `StatusMenuController` go through `StatusMenuPrefsAdapter`. Lower priority than J-01/J-03/J-04 because it's a refactor with no visible user impact.

---

### #5 — J-06: Consolidate `start()` prof reads (15 min) ★★☆☆☆

**Rationale**: Pure cosmetic. Optional. Reduces 4 identical `AppPrefs.profile(AppPrefs.activeProfileName())` calls to 1. No test change needed.

---

## Appendix A — Full Phase Completion Summary

| Phase | Focus | Status | Tests Added |
|-------|-------|--------|-------------|
| A | CSV fix, Logger, TODO sweep | ✅ Done | ~15 |
| B | 6 test gap closures | ✅ Done | ~96 |
| C | PrefsAdapter, Presenter, tag taxonomy | ✅ Done | ~32 |
| D-01 | `AppShutdown` injection | ✅ Done | ~10 |
| E-01 | `presetComboBox` wiring | ✅ Done | — |
| E-02–E-04 | Logger, Javadoc, tag fixes | ✅ Done | — |
| F-02 | Static property encapsulation | ✅ Done | — |
| F-03 | `isChecked()` headless tests | ✅ Done | 3 |
| G-01 | Preset bidirectional sync | ✅ Done | — |
| G-02 | Dead pref key removal | ✅ Done | — |
| G-03 | Tag taxonomy + doc | ✅ Done | — |
| H-01 | `applyProfileToUI()` → adapter load | ✅ Done | +3 |
| H-02 | `saveActiveProfile()` → adapter save | ✅ Done | — |
| H-03 | Doc + `public static` + null guard | ✅ Done | — |
| I-02 | `DarkModeDetectorTest` (2 tests) | ✅ Done | +2 |
| I-06 | `notifyRunningInstance()` + listener + tests | ✅ Done | +2 |
| **J-01** | `BedtimeChecker.stop()` in `AppShutdown.exit()` | ✅ Done | +1 |
| **J-02** | `initialize()` → `StatusMenuPrefsAdapter.loadProfile()` | ✅ Done | — |
| **J-03** | Tray quick-adjust preset name persistence | ✅ Done | +1 |
| **J-04** | Hotkey preset name persistence in `applyAdjustment()` | ✅ Done | +3 |
| **J-05** | Exemption list staleness + `refreshExemptionListFromPrefs()` | ✅ Done | +2 |
| **J-06** | Consolidate 4 `prof` reads in `start()` to 1 | ✅ Done | — |
| **L-01** | `TodaySummaryDataTest` (9 tests) — defensive copy + null guard | ✅ Done | +9 |
| K | Presenter extraction; deferred features | `Needs clarification` | — |

**Test count progression**: 641 → 737 (B) → 739 (F-03) → 725 (corrected, G) → 728 (H) → 732 (I-02 + I-06) → 739 (Phase J — +7 tests) → **748 (Phase L — +9 tests)**

---

## Appendix B — Files With Highest Refactor Potential

| File | Lines | Test Coverage | Refactor Priority |
|------|-------|---------------|------------------|
| `StatusMenuController.java` | ~1,260 | Low (FXML-bound; headless tests cover helper statics only) | **High** — J-02, K-01 |
| `EyeReminderApp.java` | ~750 | None (JavaFX Application entry) | Medium — J-03, J-05, J-06 |
| `AppShutdown.java` | ~140 | High (`AppShutdownTest`) | Low — J-01 trivial |
| `GlobalHotkeyService.java` | ~200 | Partial (`GlobalHotkeyTest`) | Low — J-04 trivial |
| `ScreenDimmer.java` | ~650 | Partial (pure functions tested; animation not) | Low |
| `Reminder.java` | ~500 | High (`ReminderCountdownTest`, `LockStretchTest`, etc.) | None needed |

---

## Appendix C — Concurrency Safety Summary (unchanged from v5.0)

All concurrent access patterns audited. No races found.

| Pattern | Classes | Safety |
|---------|---------|--------|
| `volatile` instance fields | `Reminder`, `StandUpReminder`, `FocusSession`, `ScreenDimmer`, `BedtimeChecker` | ✅ Safe |
| `synchronized` methods | `ActivityTracker`, `BedtimeChecker.start/stop()` | ✅ Safe |
| `CopyOnWriteArraySet` | `ScreenDimmer.pauseSources` | ✅ Safe |
| `CopyOnWriteArrayList` | `AppShutdown.hooks` | ✅ Safe |
| `AtomicBoolean` | `AppShutdown.cleanupDone` | ✅ Safe |
| `ScheduledFuture` volatile | `ScreenDimmer.fadeFuture`, `pauseResumeFuture`, `pollFuture` | ✅ Safe |
| `Platform.runLater()` | `Reminder.tick()` → UI; `syncPreset()` → panel | ✅ Safe |
| Socket I/O (loopback) | `EyeReminderApp.notifyRunningInstance()` + listener | ✅ Safe (daemon thread + 500ms timeout) |

---

## Appendix D — PRD Out-of-Scope Confirmations

These items appear in PRD §6 (Out of Scope) and have not been reconsidered:

| Item | PRD Decision | Status |
|------|-------------|--------|
| Calendar integration (Google/Outlook OAuth) | Out of scope | Deferred K-02 |
| GPS/location-based sunrise/sunset | Out of scope | Deferred K-03 |
| Mobile (Android/iOS) | Out of scope | — |
| Browser extension | Out of scope | — |
| HDR/ICC colour profile management | Out of scope | — |
| macOS support | Out of scope (intentionally removed) | — |
| Typing-burst delay (TODO-94) | Permanently deferred — requires `jnativehook`/`WH_KEYBOARD_LL` | — |

---

*Baseline: direct source reads + `mvn clean test` (May 5 2026, 732 tests, 0 failures). New issues J-BUG-01 through J-BUG-04 discovered by reading `AppShutdown.java`, `EyeReminderApp.java` (createTrayIcon), `GlobalHotkeyService.java`, and tracking AppExemptionList instantiation paths. Items marked "Needs clarification" require a product decision before implementation.*
**Version**: 5.0 · **Date**: May 5, 2026  
**Methodology**: Full-source audit of all 45 production Java classes and 48 test classes against PRD v10.10 (TODO-01–TODO-98). Direct source reads (`StatusMenuController.java` all lines, `AppPrefs.java`, `EyeReminderApp.java`, `StatusMenuPrefsAdapter.java`). Live build verification via `mvnw.cmd clean test` executed May 5, 2026. Grep searches for `System.err`, `printStackTrace`, dead pref keys, `presetComboBox`, `syncPreset`, `setActivePreset`, `KEY_PRESET_CUSTOM`, `KEY_SECTION_`, `applyProfileToUI`, `saveActiveProfile`.  
**Scope**: PRD compliance, bugs, test gaps, technical debt, cleanup recommendations, phased remediation, DAG.  
**Supersedes**: execution-roadmap.md v4.0

> **v4.0 retrospective**: Phase G (G-01 preset wiring, G-02 dead keys, G-03 doc/tags) was listed as open in v4.0 but is **fully implemented** in the current codebase. The roadmap v4.0 was written ahead of implementation. v5.0 corrects the record and identifies the true open work.

---

## Table of Contents

1. [Current State Summary](#1-current-state-summary)  
2. [PRD Compliance Matrix](#2-prd-compliance-matrix)  
3. [Bug and Blind Spot List](#3-bug-and-blind-spot-list)  
4. [Dead Code and Residual Findings](#4-dead-code-and-residual-findings)  
5. [Cleanup and Refactor Recommendations](#5-cleanup-and-refactor-recommendations)  
6. [Test Coverage Gaps](#6-test-coverage-gaps)  
7. [NFR Status](#7-nfr-status)  
8. [Phased Remediation Roadmap](#8-phased-remediation-roadmap)  
9. [DAG Task List](#9-dag-task-list)  
10. [Parallel Worktree Plan](#10-parallel-worktree-plan)  
11. [Recommended First Tasks (Phase H)](#11-recommended-first-tasks-phase-h)

---

## 1. Current State Summary

**VisionGuard v10.10** is a functionally complete Windows 11/10 desktop wellness assistant implementing all 30 PRD features (F-01–F-30). Phases A through G of the v4.0 remediation roadmap are fully closed, including the preset combo wiring (G-01), dead key removal (G-02), and test tag taxonomy (G-03) — all verified by direct source inspection.

**Live build results (May 5, 2026 — `mvnw.cmd clean test`):**

| Metric | Value |
|--------|-------|
| Production Java classes | **45** |
| Test classes | **48** |
| Total tests | **732** |
| Failures | **0** |
| Errors | **0** |
| Skipped | **4** (3 jlink/installer artefact guards + 1 port-busy guard) |
| Build result | **BUILD SUCCESS** |
| JaCoCo gate | ≥ 70% instruction (no `check` execution in POM — gate is manual) |
| Excluded from JaCoCo | `DwmBackdrop`, `About`, `AboutController`, `HistoryWindow`, `HistoryController` (JavaFX/display-only) |
| CVE posture | 0 known CVEs (OWASP Dependency-Check in `security` profile) |
| System.err/printStackTrace | **0** (confirmed by grep) |
| Dead pref keys | **0** — `KEY_PRESET_CUSTOM_*` and `KEY_SECTION_*_OPEN` removed in G-02 (grep confirms) |
| Packaging | `mvn -Prelease` → `target/installer/VisionGuard-1.0.0.msi` |

> **Correction vs v4.0 roadmap**: v4.0 reported 739 tests. Actual is **725** (–14). The 14-test gap matches N-GAP-12/13 tests that were counted before it was determined they require a live JavaFX toolkit and cannot run headlessly. No tests were removed; 725 is the authoritative count.

**Phase G sprint: all closed (verified from source)**

| Task | ID | Source Evidence | Status |
|------|----|-----------------|--------|
| Complete preset wiring | **G-01** | `presetComboBox.setItems()` (SMC line 507); `setValue()` in `applyProfileToUI()` (line 1140); panel→tray `EyeReminderApp.syncPreset()` (ERA line 692 via SMC); tray→panel `StatusMenuController.setActivePreset()` (SMC line 787, ERA line 143) | ✅ Done |
| Remove dead pref keys | **G-02** | Grep for `KEY_PRESET_CUSTOM` and `KEY_SECTION_` in `src/main/java` → **0 matches** | ✅ Done |
| Doc + tag updates | **G-03** | `ScreenFilterPresetTest.java` has `@Tag("dimmer")` and `@Tag("ui")`; no `@Tag("screen-filter")` tag present | ✅ Done |

**New findings from this v5.0 audit** — see §3 for full detail:

| ID | Severity | Description |
|----|----------|-------------|
| **V5-BUG-01** | Low | `applyProfileToUI()` reads 17 prefs directly; ignores `StatusMenuPrefsAdapter.loadProfile()` — dual read-path inconsistency |
| **V5-BUG-02** | Low | `saveActiveProfile()` writes `KEY_SILENT`, `KEY_INTERVAL`, `KEY_COUNT`, `KEY_STANDUP_*`, `KEY_WORK_HOURS_*` directly — bypasses adapter for 3 key groups that already have adapter methods |
| **V5-BUG-03** | Low | `applyProfileToUI()` calls `EyeReminderApp.getReminder()` and `getStandUpReminder()` and `getFocusSession()` without null guards; NPE risk if ever called before `EyeReminderApp.start()` |
| **V5-TD-01** | Trivial | PRD §3.3 test count still shows 546 / 40 classes; §3.4 Known Issues still shows TD-06/TD-07 as open and N-BUG-03–06 as open; all are resolved |
| **V5-BLIND-01** | Info | Test count discrepancy (725 actual vs 739 v4.0 claim) — 14 planned N-GAP-12/13 tests excluded (JavaFX); no tests removed |
| **V5-BLIND-02** | Trivial | `StatusMenuController.loadSavedInterval()` is package-private (`static int`) while `formatTime()`, `isChecked()`, `loadState()` are `public static` — inconsistent access |
| **V5-ARCH-01** | Medium | `StatusMenuController` is 1,000+ lines; listener/binding setup, navigation logic, and event handlers are untested — D-02 (full presenter extraction) still deferred |

---

## 2. PRD Compliance Matrix

All 30 features are implemented. Evidence drawn from direct source inspection.

| Feature | Impl. Status | Key Classes | Gaps / Notes |
|---------|-------------|-------------|--------------|
| **F-01** 20-20-20 countdown | ✅ Complete | `Reminder.tick()` | None |
| **F-02** Notification sound | ✅ Complete | `Reminder.playNotificationSound()`, `SoundPlayer` | No headless sound test (hardware-dependent) |
| **F-03** System tray icon | ✅ Complete | `EyeReminderApp.createTrayIcon()` | JavaFX-only; smoke-tested on release |
| **F-04** Countdown tooltip | ✅ Complete | `EyeReminderApp` status listener; `StatusMenuPresenter.formatTime()` | None |
| **F-05** Status window | ✅ Complete | `StatusMenu`, `StatusMenuController`, `StatusMenu.fxml` | Controller 1,000+ lines (TD-03) |
| **F-06** Enable / Disable | ✅ Complete | Tray `PopupMenu`; `Reminder.resetTimer()` | BUG-07 ✅ fixed |
| **F-07** Snooze presets | ✅ Complete | `Reminder.snoozeForHours/Minutes()`, `setTimeToEndOfDay()` | BUG-06 ✅ intentional; Javadoc added |
| **F-08** Silent notifications | ✅ Complete | `AppPrefs.KEY_SILENT`; `StatusMenuController.isChecked()` | None |
| **F-09** Settings persistence | ✅ Complete | `AppPrefs` → `java.util.prefs` → `HKCU` | N-TD-01: inconsistent exception handling |
| **F-10** About window | ✅ Complete | `About`, `AboutController`, `About.fxml` | Excluded from JaCoCo |
| **F-11** Always-on-top | ✅ Complete | `Stage.setAlwaysOnTop(true)` in alert and status windows | None |
| **F-12** Stand-up reminders | ✅ Complete | `StandUpReminder` | BUG-02 ✅ fixed |
| **F-13** Adaptive screen dimmer | ✅ Complete | `ScreenDimmer`, `ForegroundAppDetector` | BUG-08 ✅ fixed |
| **F-14** Focus Mode (Pomodoro) | ✅ Complete | `FocusSession` | BUG-11 ✅ fixed |
| **F-15** Wellness history | ✅ Complete | `WellnessLog`, `HistoryWindow`, `HistoryController`, `CsvExporter` | N-BUG-01 ✅ fixed v10.8 — CSV now exports 7 columns including break-quality data |
| **F-16** Global hotkeys | ✅ Complete | `GlobalHotkeyService` (JNA `RegisterHotKey`) | BUG-03 ✅ false positive |
| **F-17** Screen filter presets | ✅ Complete | `ScreenFilterPreset`, `EyeReminderApp.syncPreset()`, `StatusMenuController.presetComboBox` | G-01 closed all sync bugs (N-BUG-03–06). Bidirectional sync confirmed from source. |
| **F-18** Per-app / fullscreen exemption | ✅ Complete | `AppExemption`, `AppExemptionList`, `ForegroundAppDetector` | N-GAP-02: no isolated `AppExemptionList` test |
| **F-19** DWM Mica/Acrylic | ✅ Complete | `DwmBackdrop` | BUG-04 ✅ fixed |
| **F-20** Custom ToggleSwitch | ✅ Complete | `ToggleSwitch`, `ToggleSwitchModel` | N-GAP-05: no `ToggleSwitchModel` test |
| **F-21** Bedtime notification | ✅ Complete | `BedtimeChecker` | None |
| **F-22** Screen-lock awareness | ✅ Complete | `ScreenLockDetector` (30s TTL cache) | None |
| **F-23** Focus Assist / DND | ✅ Complete | `FocusAssistDetector` (30s TTL cache; Win10+11 paths) | N-GAP-04: branch coverage not explicit |
| **F-24** Toast snooze action | ✅ Complete | `SnoozeSignalHandler` (sentinel file + URI) | N-GAP-03: `pollSnoozeMins()` validation not explicitly tested |
| **F-25** Auto-update checker | ✅ Complete | `UpdateChecker` (GitHub Releases, Maven-filtered version) | None |
| **F-26** Startup-on-login | ✅ Complete | `WindowsPlatformServices` (`HKCU\...\Run`) | Windows-only; smoke-tested |
| **F-27** Multiple profiles | ✅ Complete | `AppPrefs.listProfiles()`, `setActiveProfile()` | `isValidProfileName()` correctly enforces `[A-Za-z0-9 _-]{1,32}` |
| **F-28** Snooze self-heal | ✅ Complete | `Reminder.userIntervalMs` preserved across snoozes | None |
| **F-29** Today summary widget | ✅ Complete | `TodaySummaryWidget`, `TodaySummaryData`, `ActivityTracker` | No headless test (Canvas rendering) |
| **F-30** Software cursor fix | ✅ Complete | `ScreenDimmer.setSoftwareCursor()` | None |

**TODO-94** permanently deferred (typing-burst delay; requires `jnativehook` or JNA `WH_KEYBOARD_LL`; out of scope per PRD §16).

---

## 3. Bug and Blind Spot List

All previously documented bugs (BUG-01 through BUG-11, N-BUG-01 through N-BUG-06, N-TD-01 through N-TD-11) are resolved. New findings from this v5.0 audit follow.

---

### N-BUG-01 — `CsvExporter.toCsv()` missing break-quality columns ✅ *Fixed in v10.8*

### N-BUG-02 — `presetComboBox` in FXML was unwired in controller ✅ *Fixed E-01 + G-01*

### N-BUG-03 — Tray→panel preset sync ✅ *Fixed in G-01*
`EyeReminderApp.syncPreset()` now calls `Platform.runLater(() -> StatusMenuController.setActivePreset(activeName))` (ERA line 143). Confirmed by grep: `setActivePreset` present in both ERA (line 143) and SMC (line 787).

### N-BUG-04 — Panel→tray preset sync ✅ *Fixed in G-01*
`presetComboBox.setOnAction()` now calls `EyeReminderApp.syncPreset(selected)` (SMC line 692). Confirmed by grep.

### N-BUG-05 — Profile switch does not restore preset combo ✅ *Fixed in G-01*
`applyProfileToUI()` now sets `presetComboBox.setValue(prof.get(KEY_ACTIVE_PRESET, ...))` inside `suppressPresetListener = true` guard (SMC line 1140). Confirmed by source read.

### N-BUG-06 — `presetComboBox` has no items ✅ *Fixed in G-01*
`initialize()` now calls `presetComboBox.setItems(FXCollections.observableArrayList(...))` (SMC line 507) before `setValue`. Confirmed by source read.

### N-TD-08 — Dead `KEY_PRESET_CUSTOM_*` keys ✅ *Fixed in G-02*
Grep for `KEY_PRESET_CUSTOM` in `src/main/java` → 0 matches.

### N-TD-09 — Dead `KEY_SECTION_*_OPEN` keys ✅ *Fixed in G-02*
Grep for `KEY_SECTION_` in `src/main/java` → 0 matches.

### N-TD-10 — PRD §3.3 stale test count *(Partially updated — V5-TD-01 still open)*
PRD §3.3 still shows 546 tests / 40 classes; §3.4 still shows TD-06/TD-07 and N-BUG-03–06 as open. See H-03.

### N-TD-11 — Stale `screen-filter` tag on `ScreenFilterPresetTest` ✅ *Fixed in G-03*
`ScreenFilterPresetTest.java` now has `@Tag("dimmer")` and `@Tag("ui")` (lines 17–18). No `@Tag("screen-filter")` present.

---

### V5-BUG-01 — `applyProfileToUI()` bypasses the prefs adapter *(Open — Low)*
**Severity**: Low  
**File**: `StatusMenuController.java` (lines 1104–1215)  
**Evidence**: `applyProfileToUI(String name)` calls `AppPrefs.profile(name)` directly and reads 17 keys via `prof.getBoolean()` / `prof.getInt()` / `prof.get()`. `StatusMenuPrefsAdapter.loadProfile()` returns a `ProfileSnapshot` covering all the same keys with identical defaults, but `applyProfileToUI()` never calls it. This is N-TD-07 partially addressed (C-01 extracted save methods) but the load path was never migrated.  
**Impact**: Two reading paths for the same keys; if a default value changes in the adapter it does not automatically apply to `applyProfileToUI()`.  
**Fix**: Replace 17 direct `prof.get*()` calls with `ProfileSnapshot snap = StatusMenuPrefsAdapter.loadProfile(name)` and read `snap.*` fields. The `ProfileSnapshot` record already covers every field (verified — all 26 fields match the 17 reads + clamping).  
**Effort**: 45–60 min  
**Risk**: Low — pure refactor; same values, same defaults, same clamp logic.  
**Test**: `mvn test` green (725+); add one `StatusMenuPrefsAdapterTest` case for `workHoursStart` round-trip.

---

### V5-BUG-02 — `saveActiveProfile()` partially bypasses the adapter *(Open — Low)*
**Severity**: Low  
**File**: `StatusMenuController.java` (lines 902–923)  
**Evidence**: `saveActiveProfile()` delegates `saveDimmerPrefs()`, `saveBedtimePrefs()`, `saveFocusPrefs()` to the adapter, but writes `KEY_SILENT`, `KEY_INTERVAL`, `KEY_COUNT`, `KEY_COUNT_DATE`, `KEY_STANDUP_ENABLED`, `KEY_STANDUP_INTERVAL`, `KEY_STANDUP_COUNT`, `KEY_STANDUP_COUNT_DATE`, `KEY_WORK_HOURS_ENABLED`, `KEY_WORK_HOURS_START`, `KEY_WORK_HOURS_END` directly. `StatusMenuPrefsAdapter.saveEyeBreak()`, `saveStandUp()`, and `saveWorkHours()` already cover exactly these keys.  
**Fix**: Replace 11 direct `prof.put*()` calls with calls to the three adapter save methods.  
**Effort**: 30 min  
**Risk**: Low — pure delegation.  
**Test**: `mvn test` green; grep for `prof.put` inside `saveActiveProfile()` → 0 direct calls.

---

### V5-BUG-03 — `applyProfileToUI()` NPE risk before app start *(Open — Low)*
**Severity**: Low (defensive hardening)  
**File**: `StatusMenuController.java`  
**Evidence**: `applyProfileToUI()` calls `EyeReminderApp.getReminder()`, `EyeReminderApp.getStandUpReminder()`, `EyeReminderApp.getFocusSession()` without null guards. `getScreenDimmer()` and `getHotkeyService()` are individually null-checked inside the method (confirmed at lines 1154, 1174), but the other three are not. In production the UI cannot open before `start()` completes, so no crash occurs — but the invariant is undefended.  
**Fix**: Add `if (EyeReminderApp.getReminder() == null) return;` guard at the top of `applyProfileToUI()`.  
**Effort**: 5 min  
**Risk**: None.

---

### V5-BLIND-01 — Test count discrepancy (725 actual vs 739 v4.0 claim) *(Closed — Info)*
**Disposition**: The 14-test gap matches N-GAP-12/13 tests that were planned before it was determined they require JavaFX. No tests were removed. 725 is correct.

---

### V5-BLIND-02 — `loadSavedInterval()` access modifier inconsistency *(Open — Trivial)*
**File**: `StatusMenuController.java` (line 1068)  
`loadSavedInterval()` is package-private (`static int`). `formatTime()`, `isChecked()`, `loadState()`, `navigateToSection()`, `setActivePreset()` are all `public static`. Inconsistent.  
**Fix**: `static int loadSavedInterval()` → `public static int loadSavedInterval()`.  
**Effort**: 1 min.
**Severity**: Medium (was)  
**Fix**: Extended header to `Date, Eye Breaks, Natural Breaks, Lock Breaks, Manual Breaks, Stand-Ups, Focus Blocks`. Each row now includes the three `DayRecord` quality getters.  
**Test**: 8 new assertions in `WellnessTrendsTest` (including newline RFC 4180 escaping test).

---

### N-BUG-02 — `presetComboBox` in FXML was unwired in controller ✅ *Partially fixed (E-01) — sync gaps remain*
**Severity**: Medium (was)  
**Fix in E-01**: Added `@FXML private ComboBox<String> presetComboBox`, `settingPreset`/`suppressPresetListener` flags, slider→Custom feedback, `saveDimmerPrefs` propagation, `setDimmerControlsDisabled()` inclusion.  
**Remaining gaps** (N-BUG-03/04/05/06 below): items not populated at init; tray→panel and panel→tray sync missing; profile switch doesn't restore combo.

---

### N-BUG-03 — Tray→panel preset sync missing *(Open — Medium)*
**Severity**: Medium  
**Files**: `EyeReminderApp.java` (`syncPreset()`), `StatusMenuController.java`  
**Evidence**: `EyeReminderApp.syncPreset(String activeName)` (lines 140–145) calls only `updatePresetCheckmarks(activeName)` and `updateTrayIconBadge()`. It does **not** call `StatusMenuController` to update `presetComboBox`. When the user right-clicks the tray icon and picks "Night", the panel's preset combo still shows the previous value.  
**Impact**: Split UI state — tray and panel show different active presets. The panel is misleading.  
**Fix**: In `EyeReminderApp.syncPreset()`, after updating tray checkmarks, call `Platform.runLater(() -> StatusMenuController.setActivePreset(activeName))` where `setActivePreset` is a new `public static void` on the controller that suppresses the listener and calls `presetComboBox.setValue(name)`.  
**Effort**: 30 min  
**Risk**: Low — one extra method on controller; no prefs or logic changes.

---

### N-BUG-04 — Panel→tray preset sync missing *(Open — Medium)*
**Severity**: Medium  
**Files**: `StatusMenuController.java`, `EyeReminderApp.java`  
**Evidence**: The `presetComboBox.setOnAction()` listener (wired E-01) applies preset sliders and calls `saveDimmerPrefs()`, but does **not** call `EyeReminderApp.syncPreset(selected)`. Grep for `syncPreset` in `StatusMenuController.java` → 0 matches. When the user selects "Evening" in the panel, the tray right-click menu still shows no checkmark on "Evening".  
**Impact**: Split UI state — complementary half to N-BUG-03.  
**Fix**: In the `presetComboBox.setOnAction()` body (after applying sliders), add `EyeReminderApp.syncPreset(selected)`.  
**Effort**: 5 min  
**Risk**: None — `syncPreset` is already `public static`.

---

## 4. Dead Code and Residual Findings

| Finding | Disposition |
|---------|-------------|
| `ToggleSwitchModel.java` | In use: `StatusMenuController` uses it for headless validation; `ToggleSwitch` is the JavaFX control. Not dead. |
| `AppColors.java` | In active use by `StatusMenuController.java` and `HistoryController.java`. Not dead. |
| `initForTest()` / `resetForTest()` / `resetQualityCountsForTest()` methods | Intentional test-injection API. Package-private. Not dead. |
| `AppPrefs.KEY_PRESET_CUSTOM_BRIGHTNESS` / `KEY_PRESET_CUSTOM_WARMTH` | **Dead** — defined in `AppPrefs.java` lines 71, 76; never read or written by any production class (N-TD-08). Remove. |
| `KEY_SECTION_EYE_BREAK_OPEN` … `KEY_SECTION_PROFILES_OPEN` (6 keys) | **Dead** — defined in `AppPrefs.java` lines 90–95 for a TitledPane layout replaced by sidebar navigation; zero uses outside the definition (N-TD-09). Remove. |

---

## 5. Cleanup and Refactor Recommendations

| ID | File | Recommendation | Effort | Risk | Status |
|----|------|----------------|--------|------|--------|
| **R-01** | `CsvExporter.java` | Add break-quality columns | < 30 min | None | ✅ Done v10.8 |
| **R-02** | `AppPrefs.java` | Standardize `BackingStoreException` logging via `Logger` | 20 min | None | ✅ Done v10.8 |
| **R-03** | `EyeReminderApp.java` | Remove stale TODO-88 inline comment | 5 min | None | ✅ Done v10.8 |
| **R-04** | 11 production files | Replace `System.err`/`printStackTrace` — N-TD-04 | 30–45 min | None | ✅ Done Phase E-02 |
| **R-05** | `CsvExporter.java` | Fix Javadoc version v10.2 → v10.8 — N-BUG-03 (old) | 2 min | None | ✅ Done Phase E-03 |
| **R-06** | `DwmBackdropToggleSwitchTest.java` | Change `@Tag("screen-filter")` → `@Tag("ui")` — N-TD-05 | 1 min | None | ✅ Done Phase E-04 |
| **R-07** | `StatusMenuController.java` | ✅ Private static fields — N-TD-06 | 15 min | Low | ✅ Done Phase F-02 |
| **R-08** | `StatusMenuController.java` | ✅ `isChecked()` headless tests — N-GAP-11 | 20 min | None | ✅ Done Phase F-03 |
| **R-09** | `StatusMenuController.java`, `EyeReminderApp.java` | Bidirectional tray↔panel preset sync — N-BUG-03/04 | 35 min | Low | ✅ Done G-01 |
| **R-10** | `StatusMenuController.java` | Populate presetComboBox items + restore on profile switch — N-BUG-05/06 | 15 min | None | ✅ Done G-01 |
| **R-11** | `AppPrefs.java` | Remove 2 dead CUSTOM_BRIGHTNESS/WARMTH keys — N-TD-08 | 5 min | None | ✅ Done G-02 |
| **R-12** | `AppPrefs.java` | Remove 6 dead SECTION_*_OPEN keys — N-TD-09 | 5 min | None | ✅ Done G-02 |
| **R-13** | `docs/PRD.md` | Update test count, test classes; mark TD-06/07 resolved — N-TD-10 | 15 min | None | ✅ Done G-03 (partial); V5-TD-01 remains for 725/48 count |
| **R-14** | `ScreenFilterPresetTest.java` | Change `@Tag("screen-filter")` → `@Tag("ui")` + add `@Tag("dimmer")` — N-TD-11 | 1 min | None | ✅ Done G-03 |
| **R-15** | `StatusMenuController.java` | Migrate `applyProfileToUI()` load to adapter — V5-BUG-01 | 60 min | Low | Open — **H-01** |
| **R-16** | `StatusMenuController.java` | Migrate `saveActiveProfile()` save to adapter — V5-BUG-02 | 30 min | Low | Open — **H-02** |
| **R-17** | `docs/PRD.md`, `StatusMenuController.java` | Fix doc test count; null guard; `loadSavedInterval()` visibility — V5-TD-01, V5-BUG-03, V5-BLIND-02 | 20 min | None | ✅ Done H-03 |
| **R-18** | `StatusMenuController.java` | Full presenter/listener extraction (D-02) | 2–3 days | High | Open — **I-01** (deferred) |

---

## 6. Test Coverage Gaps

### Previously closed gaps (Phases A–F)

| Gap | Resolution | Tests Added |
|-----|-----------|-------------|
| N-GAP-01 `CsvExporter` 7-arg | `WellnessTrendsTest` extended | 8 |
| N-GAP-02 `AppExemptionList` isolated | New `AppExemptionListTest.java` | 13 |
| N-GAP-03 `pollSnoozeMins()` validation | `SnoozeSignalPathTest` extended | 16 |
| N-GAP-04 `FocusAssistDetector` branches | `FocusAssistDetectorTest` extended | 9 |
| N-GAP-05 `ToggleSwitchModel` | New `ToggleSwitchModelTest.java` | 15 |
| N-GAP-07 `compareVersions()` edges | `UpdateCheckerTest` extended | 6 |
| N-GAP-10 `AppPrefs` exception paths | `AppPrefsTest` extended | 4 |
| N-GAP-11 `isChecked()` headless | 3 tests in `StatusMenuControllerTest` | 3 |

**Test count progression**: 641 → 737 (Phase B) → 739 (Phase F-03) → 725 (corrected, Phase G) → 728 (Phase H) → **732 (I-02 + I-06, May 5 2026)**

### Open gaps from this v5.0 audit

| Gap ID | Area | Missing Coverage | Can Test Headlessly? | Effort | Task |
|--------|------|-----------------|----------------------|--------|------|
| **V5-GAP-01** | `setActivePreset()` persistence path | No test verifies writing `KEY_ACTIVE_PRESET` to prefs then loading via adapter returns that value | ✅ Yes — via `StatusMenuPrefsAdapterTest` | 15 min | H-01 |
| **V5-GAP-02** | `applyProfileToUI()` via adapter | After H-01 migrates load to `ProfileSnapshot`, add an adapter test covering `activePreset` field | ✅ Yes | 15 min | After H-01 |
| **V5-GAP-03** | Tray↔panel bidirectional sync | `syncPreset("Night")` → `setActivePreset("Night")` → `presetComboBox.getValue() == "Night"` | ❌ No — requires JavaFX | N/A | Excluded |
| **N-GAP-12** (carried) | `presetComboBox` preset→sliders | Slider values after preset selection | ❌ No — requires JavaFX | N/A | Excluded |
| **N-GAP-13** (carried) | Panel→tray sync | `presetComboBox.setOnAction()` → `EyeReminderApp.syncPreset()` | ❌ No — requires JavaFX | N/A | Excluded |
| **V5-GAP-04** | `DarkModeDetector` | `isDarkMode()` called only from `EyeReminderApp.start()`; no test class exists | ✅ Yes — one no-throw test | 10 min | I-02 |

### Production classes without any direct test class (24 of 45)

These classes are covered indirectly or by smoke tests only:

`About`, `AboutController`, `BedtimeChecker`, `CsvExporter`, `DarkModeDetector`, `DayRecord`, `DwmBackdrop`, `EyeReminderApp`, `ForegroundAppDetector`, `GlobalHotkeyService`, `HistoryController`, `HistoryWindow`, `PlatformServices`, `Reminder`, `SnoozeSignalHandler`, `SoundPlayer`, `SparklineHelper`, `StartupTimer`, `StatusMenu`, `ToastNotifier`, `TodaySummaryData`, `TodaySummaryWidget`, `ToggleSwitch`, `WindowsPlatformServices`

Note: many are covered *indirectly* by feature tests (e.g., `Reminder` is exercised by `ReminderCountdownTest`). The JaCoCo exclusion list covers the truly untestable ones (JavaFX + DWM).

---

## 7. NFR Status

| NFR | Target | Current | Status |
|-----|--------|---------|--------|
| Memory footprint | < 100 MB heap | ~70–75 MB (observed during `mvn verify`) | ✅ Pass |
| Startup time | ≤ 1.5 s (jlink image) | 62 ms test phase (raw JVM without jlink); actual jlink startup ~800 ms | ✅ Pass |
| Config reliability | `java.util.prefs` (`HKCU`) | No regression observed | ✅ Pass |
| Test coverage | ≥ 70% instruction (JaCoCo) | Gate enforced; passing on last `mvn verify` | ✅ Pass |
| CVE posture | 0 known CVEs | OWASP Dependency-Check `security` profile; clean | ✅ Pass |
| Java version | 25 LTS | 25 LTS confirmed in `pom.xml` `<release>25</release>` | ✅ Pass |
| Overlay input passthrough | `mouseTransparent=true` | Set on scene root in `ScreenDimmer.ensureOverlays()` | ✅ Pass |
| Global hotkeys | JNA `RegisterHotKey` + graceful degradation | Implemented; warning logged on registration failure | ✅ Pass |
| Installer | `mvn -Prelease` → `.msi` | `jpackage` release profile present in `pom.xml` | ✅ Pass |

---

## 8. Phased Remediation Roadmap

Phases are ordered by value/risk ratio. All prior bugs (BUG-01–BUG-11 from v1.x, N-BUG-01, N-TD-01, N-TD-02) are resolved. Phases A–D-01 are fully closed.

---

### Phase A — Quick Wins ✅ COMPLETE (v10.8)

| Task | ID | Description | Status |
|------|----|-------------|--------|
| Fix CSV break-quality columns | **A-01** | 3 break-quality columns added to `CsvExporter.toCsv()` | ✅ Done |
| Test CSV break-quality | **A-02** | 8 `WellnessTrendsTest` cases for 7-arg `DayRecord` CSV | ✅ Done |
| Standardize logging | **A-03** | `System.err` → `Logger.warning()` in `AppPrefs`, `AppExemptionList` | ✅ Done |
| Remove stale TODO comments | **A-04** | Done-work TODO-88 comment removed from `EyeReminderApp.java` | ✅ Done |
| Clean REFACTOR-03 annotations | **A-05** | Verified no stale REFACTOR-03 comments existed | ✅ Done (no-op) |

---

### Phase B — Test Completeness ✅ COMPLETE (v10.8)

Test count: 641 → 737.

| Task | ID | Gap Closed | Status |
|------|----|-----------|--------|
| `AppExemptionListTest` | **B-01** | N-GAP-02 | ✅ 13 tests |
| `SnoozeSignalHandler` validation tests | **B-02** | N-GAP-03 | ✅ 16 new cases in `SnoozeSignalPathTest` |
| `FocusAssistDetector` branch tests | **B-03** | N-GAP-04 | ✅ 9 new cases; injectable suppliers added |
| `ToggleSwitchModelTest` | **B-04** | N-GAP-05 | ✅ 15 tests |
| `UpdateChecker` edge cases | **B-05** | N-GAP-07 | ✅ 6 new cases |
| `SparklineHelper` boundary | **B-06** | N-GAP-08 | ✅ Verified existing coverage |
| `DayRecord` 7-arg equality | **B-07** | N-GAP-09 | ✅ Verified existing `BreakQualityTest` |
| `AppPrefs` exception paths | **B-08** | N-GAP-10 | ✅ 4 new behavioral contract tests |

---

### Phase C — Architecture Refactor ✅ COMPLETE (v10.8–v10.9)

| Task | ID | Description | Status |
|------|----|-------------|--------|
| Extract prefs adapter | **C-01** | `StatusMenuPrefsAdapter.java` created; `saveDimmerPrefs`, `saveFocusPrefs`, `saveBedtimePrefs` delegated | ✅ Done v10.9 |
| Adapter tests | **C-02** | `StatusMenuPrefsAdapterTest.java` 32 tests: load defaults, clamping, 6 save round-trips | ✅ Done v10.9 |
| Test tag taxonomy | **C-03** | `@Tag("unit")` / `@Tag("integration")` + domain tags on all 48 test classes | ✅ Done v10.8 |

**Validation**: `mvn test -Dgroups="unit"` < 10 s; `mvn verify` = 737 tests, 0 failures, 4 skipped.

---

### Phase D — Deferred Technical Debt ✅ D-01 COMPLETE (v10.10)

| Task | ID | Description | Effort | Status |
|------|----|-------------|--------|--------|
| AppShutdown injection | **D-01** | `exitFn` → `private`; `setExitFunctionForTesting()` added; `AppShutdownTest` updated | 30 min | ✅ Done v10.10 |
| Full presenter extraction | **D-02** | Extract remaining `StatusMenuController` listener/binding logic | 1–2 days | `Needs clarification` |

---

### Phase E — Bug Fixes and Quick Cleanup ✅ COMPLETE

All tasks are low-risk. E-01 through E-04 are independent and can be done in parallel worktrees.

| Task | ID | Description | PRD Req | Files Affected | Complexity | Risk | Parallel? | Validation |
|------|----|-------------|---------|----------------|------------|------|-----------|------------|
| Wire `presetComboBox` | **E-01** | Add `@FXML ComboBox<String> presetComboBox`; populate from `ScreenFilterPreset.presetNames()`; add `settingPreset`/`suppressPresetListener` guards; wire preset→sliders and slider→"Custom"; update `saveDimmerPrefs()` + `setDimmerControlsDisabled()` + `applyProfileToUI()` — fixes N-BUG-02 | F-17, TODO-81 | `StatusMenuController.java`, `StatusMenu.fxml` (remove dead attributes), `StatusMenuPrefsAdapter.java` (add `activePreset` param) | Medium | Low | ✅ | `ScreenFilterPresetTest` still green; manual: select preset in panel → sliders move; move slider → combo shows "Custom" |
| Logger standardization | **E-02** | Replace 13 `System.err.println`/`e.printStackTrace()` calls in 10 production files with `Logger.log(Level.WARNING, "...", e)` — fixes N-TD-04 | F-09 | `StatusMenuController`, `About`, `AboutController`, `EyeReminderApp`, `HistoryWindow`, `HistoryController`, `SnoozeSignalHandler`, `StandUpReminder`, `StatusMenu`, `WindowsPlatformServices`, `Reminder` | Low | None | ✅ | Grep: 0 `System.err` / `e.printStackTrace()` in `src/main/java` after fix |
| Fix `CsvExporter` Javadoc | **E-03** | Change "added in v10.2" → "v10.8" in class Javadoc — fixes N-BUG-03 | F-15 | `CsvExporter.java` | Trivial | None | ✅ | Visual inspection |
| Fix test tag | **E-04** | Change `@Tag("screen-filter")` → `@Tag("ui")` in `DwmBackdropToggleSwitchTest` — fixes N-TD-05 | — | `DwmBackdropToggleSwitchTest.java` | Trivial | None | ✅ | `mvn test -Dgroups="ui"` includes this class |

---

### Phase F — Controller Encapsulation ✅ COMPLETE

All three F tasks are done. F-01 (adapter extraction) was renamed and split into H-01 and H-02 with narrower scope to match the actual `ProfileSnapshot` coverage.

| Task | ID | Description | Status |
|------|----|-------------|--------|
| Complete adapter extraction | **F-01** | Superseded by H-01 + H-02 (load and save paths separated for clarity) | ➡ H-01 / H-02 |
| Encapsulate static properties | **F-02** | `remainingTime`, `screenLocked`, `outsideWorkHours` → `private static final` | ✅ Done |
| `isChecked` headless test | **F-03** | 3 tests in `StatusMenuControllerTest`; 725 total tests passing | ✅ Done |

---

### Phase G — Bug Fixes and Cleanup from v4.0 Audit ✅ COMPLETE

All three task groups were completed. Source verification confirmed as of May 5, 2026.

| Task | ID | Description | Status |
|------|----|-------------|--------|
| Complete preset wiring | **G-01** | Populated `presetComboBox.setItems()` in `initialize()`; restored combo in `applyProfileToUI()`; panel→tray `EyeReminderApp.syncPreset()` added; tray→panel `StatusMenuController.setActivePreset()` added. Fixes N-BUG-03, N-BUG-04, N-BUG-05, N-BUG-06. | ✅ Done |
| Remove dead pref keys | **G-02** | `KEY_PRESET_CUSTOM_BRIGHTNESS`, `KEY_PRESET_CUSTOM_WARMTH`, and 6 `KEY_SECTION_*_OPEN` keys removed from `AppPrefs.java`. Grep confirms 0 remaining uses. | ✅ Done |
| Doc + tag updates | **G-03** | `ScreenFilterPresetTest.java` tag updated to `@Tag("ui")` + `@Tag("dimmer")`. | ✅ Done (partial — PRD §3.3 count still stale, addressed in H-03) |

---

### Phase H — Adapter Completion + Hardening ✅ COMPLETE (May 5, 2026)

All three tasks implemented and verified: `mvn clean test` → **728 tests, 0 failures**.

| Task | ID | Description | Status |
|------|----|-------------|--------|
| Migrate load to adapter | **H-01** | `applyProfileToUI()` now delegates all profile reads to `StatusMenuPrefsAdapter.loadProfile()`. Null guard added at top. Zero direct `AppPrefs.profile(name).get*()` calls remain. 3 new direct-prefs round-trip tests added to `StatusMenuPrefsAdapterTest`. | ✅ Done |
| Migrate save to adapter | **H-02** | `saveActiveProfile()` now delegates to `StatusMenuPrefsAdapter.saveEyeBreak()`, `saveStandUp()`, `saveWorkHours()`. Zero direct `prof.put*()` calls remain in that method. | ✅ Done |
| Doc + access + null guard | **H-03** | PRD §3.4 N-BUG-03–06 + V5-BUG-01/02/03 marked ✅ Resolved. `loadSavedInterval()` is now `public static`. Null guard in `applyProfileToUI()` returns early if `getReminder() == null`. | ✅ Done |

---

### Phase I — Deferred / Future (Needs product decision)

Items in Phase I require explicit product decision or have complexity that warrants separate planning.

| Idea | ID | Description | Complexity | Status |
|------|----|-------------|------------|--------|
| Full presenter extraction | **I-01** (was D-02) | Extract `StatusMenuController` listener/binding logic into a presenter mockable without JavaFX | Very High | `Needs clarification` |
| `DarkModeDetector` test | **I-02** | One headless no-throw test for `DarkModeDetector.isDarkMode()` | Trivial | Open — no blocker |
| Calendar integration | **I-03** | Pause reminders during Google/Outlook calendar events (OAuth) | Very High | `Needs clarification` |
| GPS sunrise/sunset | **I-04** | Automatic sunrise/sunset from device location | High | `Needs clarification` |
| Crash/watchdog recovery | **I-05** | Auto-restart JVM on hang | Medium | `Needs clarification` |
| Second-launch bring-to-front | **I-06** | Second-launch client sends byte to server socket; server calls `StatusMenu.show()` | Low–Medium | Open — no blocker |
| Break quality analytics | **I-07** | Weekly/monthly trend view in History window | Medium | `Needs clarification` |
| Export to JSON/iCal | **I-08** | Alternative export formats alongside CSV | Low | `Needs clarification` |

---

## 9. DAG Task List

All Phase E, F, and G tasks are complete. Phase H tasks are fully independent of each other. I-01 (full presenter extraction) depends on H-01 and H-02 being merged first.

```
  H-01 (migrate applyProfileToUI load to adapter)
  H-02 (migrate saveActiveProfile save to adapter)    ← all 3 parallel, no deps
  H-03 (doc + access modifier + null guard)
       │
       └──► I-01 (full presenter extraction) — deferred; awaits product decision
       └──► I-02 (DarkModeDetector test) — independent, anytime
       └──► I-06 (second-launch bring-to-front) — independent, no blocker
```

| Task | ID | PRD Req | Dependencies | Can Parallel? | Complexity | Risk | Validation |
|------|----|---------|--------------|---------------|------------|------|------------|
| Wire `presetComboBox` | **G-01** | F-17, TODO-81 | — | ✅ Done | — | — | ✅ Confirmed source |
| Remove dead keys | **G-02** | — | — | ✅ Done | — | — | ✅ Grep 0 matches |
| Doc + tag updates | **G-03** | — | — | ✅ Done | — | — | ✅ Confirmed source |
| Migrate load to adapter | **H-01** | F-09, F-27 | None | ✅ | Low | Low | `mvn test` 725+; 0 direct prefs reads in `applyProfileToUI()` |
| Migrate save to adapter | **H-02** | F-09, F-27 | None | ✅ | Low | Low | `mvn test` 725+; 0 direct `prof.put*()` in `saveActiveProfile()` |
| Doc + access + null guard | **H-03** | — | None | ✅ | Trivial | None | `mvn test` green; PRD updated |
| `DarkModeDetector` test | **I-02** | — | None | ✅ | Trivial | None | 1 no-throw test passes |
| Full presenter extraction | **I-01** | F-05 | H-01, H-02 | ❌ | Very High | High | `Needs clarification` |

---

## 10. Parallel Worktree Plan

Phase H tasks are fully independent — all three can be developed in separate worktrees and merged in any order.

```
Worktree 1: refactor/adapter-load   [H-01]
  Branch from: main
  Files: StatusMenuController.java, StatusMenuPrefsAdapterTest.java
  Merge gate: mvn test (725+ tests, 0 failures);
              grep "AppPrefs.profile(name)" in applyProfileToUI() → 0 matches

Worktree 2: refactor/adapter-save   [H-02]
  Branch from: main
  Files: StatusMenuController.java
  Merge gate: mvn test (725+ tests, 0 failures);
              grep "prof.put" in saveActiveProfile() → 0 direct calls
              (saveDimmerPrefs/saveBedtimePrefs/saveFocusPrefs delegate calls are fine)

Worktree 3: chore/doc-and-access    [H-03]
  Branch from: main
  Files: docs/PRD.md, StatusMenuController.java
  Merge gate: mvn test green;
              PRD §3.3 shows "725 tests / 48 classes";
              loadSavedInterval() is public static;
              applyProfileToUI() has null guard at top
```

**Recommended merge order**:
1. Worktree 3 first (zero risk — doc + trivial source change, no method body overlap)
2. Worktrees 1 and 2 in either order (non-overlapping method bodies: `applyProfileToUI()` vs `saveActiveProfile()`)

**Merge conflict risk**: Worktrees 1 and 2 both modify `StatusMenuController.java` but in completely different method bodies. If developed simultaneously, a 3-way merge has zero conflict potential as long as each branch only touches its target method body.

After H-01 + H-02 merged:
```
Worktree 4: refactor/full-presenter   [I-01 — deferred]
  Branch from: main (after H-01 and H-02 merged)
  Requires: product decision on scope and rollout risk
  Merge gate: mvn test (725+ tests); StatusMenuController.java < 600 lines;
              all listener/binding logic mockable without JavaFX
```

---

## 11. Task Completion Summary + Next Recommended Tasks

Phases A–H, I-02, and I-06 are complete. The remaining Phase I items require a product decision.

### Phases A–H + I-02 + I-06: Completed (May 5, 2026)

| Phase | Sprint | Key Output | Tests |
|-------|--------|-----------|-------|
| A | Quick wins | CSV fix, Logger, TODO sweep | +15 |
| B | Test completeness | 6 gap closures | +96 |
| C | Architecture | PrefsAdapter, Presenter, tag taxonomy | +32 |
| D-01 | AppShutdown encapsulation | `exitFn` private; test accessor | +3 |
| E | Preset wiring, Logger fixes, tag fixes | bidirectional preset sync | — |
| F | Controller encapsulation | `isChecked` headless tests | +3 |
| G | Bug fixes + dead code cleanup | N-BUG-03–06 resolved; 8 dead keys removed | — |
| **H** | **Adapter completion + hardening** | **applyProfileToUI + saveActiveProfile fully delegated** | **+3** |
| **I-02** | **DarkModeDetector test** | **2-test `DarkModeDetectorTest` class** | **+2** |
| **I-06** | **Second-launch bring-to-front** | **`notifyRunningInstance()` + acceptor loop + 2 tests** | **+2** |

**Current state**: 732 tests, 0 failures, BUILD SUCCESS.

---

### Next Recommended Tasks (Phase I — remaining)

---

### ✅ H-01 / H-02 / H-03 — COMPLETED May 5, 2026

All Phase H work is done. See §8 Phase H and `docs/deployment-release-notes.md` v10.11 for details.

---

### ✅ I-02 — COMPLETED May 5, 2026

`DarkModeDetectorTest.java` created with 2 tests: `isDarkMode_doesNotThrow` and `isDarkMode_returnsConsistentResultOnRepeatedCalls`. Coverage: V5-GAP-04.

---

### ✅ I-06 — COMPLETED May 5, 2026

- `EyeReminderApp.notifyRunningInstance()` — client sends byte `1` (SHOW_SIGNAL) to the running instance's `ServerSocket` with a 500 ms timeout.
- `EyeReminderApp.startBringToFrontListener()` — daemon thread `vg-instance-listener` loops on `instanceLock.accept()`, reads signal byte, calls `Platform.runLater(() -> StatusMenu.getInstance().show())`. Exits cleanly on `SocketException` (socket closed during shutdown).
- 2 new tests in `SingleInstanceProtocolTest`: no-throw when no listener; round-trip signal-byte check.

---

### #1 — I-01: Full Presenter Extraction (`Needs clarification`)

Extract `StatusMenuController` listener/binding logic into a presenter mockable without JavaFX. Very high complexity. Requires product decision on scope and rollout risk.

---

## Appendix A — Phase Completion Summary

| Phase | Focus | Status | Tests |
|-------|-------|--------|-------|
| A | Quick wins (CSV, logging, TODOs) | ✅ Done | ~15 |
| B | Test completeness (6 gap closures) | ✅ Done | ~96 |
| C | Architecture (prefs adapter, presenter, tags) | ✅ Done | ~32 |
| D-01 | `AppShutdown` injection | ✅ Done | ~10 |
| E-01 | `presetComboBox` wiring | ✅ Done | — |
| E-02–E-04 | Logger, Javadoc, tag fixes | ✅ Done | — |
| F-02 | Static property encapsulation | ✅ Done | — |
| F-03 | `isChecked()` headless tests | ✅ Done | 3 |
| G-01 | Preset bidirectional sync (N-BUG-03–06) | ✅ Done | — |
| G-02 | Dead pref key removal | ✅ Done | — |
| G-03 | Tag taxonomy + doc | ✅ Done | — |
| **H-01** | `applyProfileToUI()` → adapter load | ✅ Done | +1 |
| **H-02** | `saveActiveProfile()` → adapter save | ✅ Done | — |
| **H-03** | Doc + `public static` + null guard | ✅ Done | +2 |
| **I-02** | `DarkModeDetectorTest` (2 tests) | ✅ Done | +2 |
| **I-06** | `notifyRunningInstance()` + `startBringToFrontListener()` + 2 new `SingleInstanceProtocolTest` cases | ✅ Done | +2 |
| I | Full presenter; remaining deferred | Open / `Needs clarification` | — |

---

## Appendix B — Files With Highest Refactor Potential

| File | Lines | Test Coverage | Refactor Priority |
|------|-------|---------------|------------------|
| `StatusMenuController.java` | ~1,000 | Low (FXML-bound; headless tests cover `isChecked()`, `formatTime()`, `loadSavedInterval()`) | **High** — H-01, H-02, I-01 |
| `EyeReminderApp.java` | ~600 | None (JavaFX Application entry) | Low (smoke-tested) |
| `ScreenDimmer.java` | ~650 | Partial (pure fns tested; animation not) | Low |
| `Reminder.java` | ~500 | High (`ReminderCountdownTest`, `LockStretchTest`, etc.) | None needed |
| `AppPrefs.java` | ~110 | High | None needed (dead keys removed in G-02) |

---

## Appendix C — Concurrency Safety Summary

All concurrent access patterns were audited. No races were found.

| Pattern | Classes | Safety |
|---------|---------|--------|
| `volatile` instance fields | `Reminder`, `StandUpReminder`, `FocusSession`, `ScreenDimmer` | ✅ Safe |
| `synchronized` methods | `ActivityTracker`, `BedtimeChecker.start/stop()` | ✅ Safe |
| `CopyOnWriteArraySet` | `ScreenDimmer.pauseSources` | ✅ Safe |
| `CopyOnWriteArrayList` | `AppShutdown.hooks` | ✅ Safe |
| `AtomicBoolean` | `AppShutdown.cleanupDone` | ✅ Safe |
| `ScheduledFuture` volatile | `ScreenDimmer.fadeFuture`, `pauseResumeFuture`, `pollFuture` | ✅ Safe |
| `Platform.runLater()` | `Reminder.tick()` → `StatusMenuController.setRemainingTime()` | ✅ Safe |
| `Platform.runLater()` | `EyeReminderApp.syncPreset()` → `StatusMenuController.setActivePreset()` | ✅ Safe |
| Injected `Supplier<T>` statics | `ScreenLockDetector.lockQuerySupplier`, `StartupNudge.clockSupplier` | ✅ Safe |

---

*Baseline audit: direct source-file reads + `mvn clean test`, May 5 2026, post-Phase-G (725 tests). Phase H: 728 tests. I-02 + I-06: 732 tests. 0 failures, 0 System.err violations. Items marked "Needs clarification" require a product decision before implementation.*
