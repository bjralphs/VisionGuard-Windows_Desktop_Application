# Tradeoff Analysis — VisionGuard

**Version**: 10.1  
**Date**: May 2026

---

## Overview

This document records the significant engineering tradeoffs made during VisionGuard's design and development. Each decision is presented with alternatives considered, the chosen approach, and the reasoning. Future contributors should consult this document before revisiting these decisions to avoid rediscovering the same constraints.

---

## 1. Timer Implementation: `java.util.Timer` vs `ScheduledExecutorService`

**Decision**: Use `java.util.Timer` for `Reminder` and `StandUpReminder`; use `ScheduledExecutorService` for `ScreenDimmer` and `FocusSession`.

### Options Considered

| Option | Pros | Cons |
|--------|------|------|
| `java.util.Timer` (single thread) | Simple API; cancel/schedule idiom; low overhead; easily mockable | Single-threaded: a slow task delays subsequent tasks |
| `ScheduledExecutorService` | Thread pool; task failures don't kill the scheduler; `Future` for cancellation | Heavier API; shutdown requires `awaitTermination`; test complexity |
| `javafx.animation.Timeline` | Runs on JFXA; no `Platform.runLater` needed | Cannot run headlessly in tests; tightly couples domain logic to JavaFX |

### Chosen Approach

`Reminder` and `StandUpReminder` use `java.util.Timer` because:
- `tick()` completes in <1 ms (property update + optional notify call); no risk of task-backlog.
- The simple cancel/schedule pattern is straightforward to test by calling `tick()` directly in headless tests (no thread involvement needed).
- `ScheduledExecutorService` shutdown requires `awaitTermination` which adds complexity to `AppShutdown`.

`ScreenDimmer` uses `ScheduledExecutorService` because:
- `animateTo()` is a multi-step animation that submits many tasks; a `ScheduledExecutorService` handles overlapping schedules more cleanly.
- `pollSmartDisable()` can take 10–50 ms (JNA process enumeration); running it on `java.util.Timer`'s single thread would delay `tick()` and cause countdown jitter.

`FocusSession` uses `ScheduledExecutorService` for the same concurrency isolation reason.

### Cost of This Decision

- Two different concurrency abstractions in the codebase require developers to understand both.
- `AppShutdown` must call `stop()` correctly on each type (cancel for `Timer`; `shutdownNow()` for executors).

---

## 2. Configuration Storage: `java.util.prefs` (Windows Registry) vs File-Based Config

**Decision**: Use `java.util.prefs` backed by the Windows registry (`HKCU`).

### Options Considered

| Option | Pros | Cons |
|--------|------|------|
| `java.util.prefs` (HKCU) | OS-integrated; survives app reinstall; no file path management; automatic per-user isolation | Windows-only (acceptable here); registry size limits (64 KB per value); no human-readable config file |
| `%APPDATA%\VisionGuard\config.json` | Human-readable; easy to backup/share; cross-platform | Requires atomic write logic; file locking; path resolution on startup; migration on schema change |
| `%APPDATA%\VisionGuard\config.properties` | Simple key=value; no JSON parser | Same file management complexity; no type safety |
| SQLite | Structured; queryable | Adds dependency; overkill for scalar prefs |

### Chosen Approach

`java.util.prefs` was chosen because:
- The application is Windows-only; HKCU integration is natural.
- `java.util.prefs` is atomic (OS-level registry write transaction) — no partial-write corruption.
- Per-user isolation is provided by HKCU without any code.
- Multiple named profiles map cleanly to `Preferences` child nodes.
- The JVM standard library provides `Preferences` with no external dependency.

### Cost of This Decision

- Config is not human-readable (requires `regedit` to inspect).
- Registry key name length limit (255 chars) constrains key naming.
- Profile names must satisfy the registry node name rules (enforced by `isValidProfileName()`).
- `java.util.prefs` on older JDKs had Windows registry flush bugs; JDK 25 is clean.

---

## 3. Overlay Implementation: JavaFX Transparent Stage vs AWT / DirectX Overlay

**Decision**: Use per-monitor JavaFX `Stage` instances with `mouseTransparent=true` and `UNDECORATED` + `StageStyle.TRANSPARENT`.

### Options Considered

| Option | Pros | Cons |
|--------|------|------|
| JavaFX transparent stages | In-process; no native DLL; multi-monitor via `Screen.getScreens()`; CSS-styleable | Always-on-top limited to Java-level Z-order; some fullscreen apps push overlay behind |
| AWT `Window` with `AlwaysOnTop` | Lightweight; native Z-order on some Windows versions | No GPU-accelerated tinting; no smooth animation; AWT rendering artefacts |
| JNA `SetLayeredWindowAttributes` on a Win32 `HWND` | True Win32 Z-order control; works over DirectX fullscreen | Native DLL, complex lifecycle; not portable even within Java |
| DWM thumbnail overlay | Proven for HUD apps | COM interop; significant complexity; not needed for a dimmer |

### Chosen Approach

JavaFX transparent stages were chosen because:
- The overlay just needs to tint the screen — a semi-transparent `Rectangle` on a transparent stage achieves this with zero native code.
- `mouseTransparent=true` ensures the overlay does not intercept any user input.
- `Screen.getScreens()` provides the exact bounds for each monitor without JNA.
- The smooth `animateTo()` animation uses JavaFX's GPU-accelerated rendering pipeline.

### Cost of This Decision

- Exclusive-fullscreen DirectX applications (some games) may draw over the overlay, making it invisible. This is handled by the `fullscreen` pause source in `pauseSources` — the overlay is hidden rather than showing beneath the game.
- Windows 11 "layered window" Z-order can sometimes reorder the overlay below pop-up menus. Observed in testing; accepted as low-impact cosmetic issue.

---

## 4. Global Hotkeys: JNA `RegisterHotKey` vs `java.awt.Toolkit` Global Event Listener

**Decision**: Use JNA `RegisterHotKey` / `UnregisterHotKey` Win32 API.

### Options Considered

| Option | Pros | Cons |
|--------|------|------|
| JNA `RegisterHotKey` | True OS-level global hotkey; fires even when app has no focus | Windows-only; requires daemon message-pump thread; key conflicts with other apps |
| `java.awt.Toolkit` global event listener | Cross-platform API attempt | Not reliably global on Windows; requires Java security permissions on older JVMs; deprecated in Java 17+ |
| `jnativehook` library | Cross-platform low-level keyboard hook | Additional dependency; requires native DLL; GPL-licensed (incompatible with planned closed distribution) |
| AHK / AutoHotkey subprocess | Easy to prototype | Requires AHK installed; separate process management; not distributable in MSI |

### Chosen Approach

JNA `RegisterHotKey` was chosen because:
- JNA is already a project dependency (used for `ForegroundAppDetector`, `ScreenLockDetector`, `DwmBackdrop`).
- `RegisterHotKey` is the official Win32 API for system-wide hotkeys.
- No additional dependency or native DLL needed beyond JNA platform.
- Conflict detection is trivial: `RegisterHotKey` returns `false` on conflict; the app gracefully falls back with a tray warning.

### Cost of This Decision

- The JNA message-pump thread (`GlobalHotkeyService`) runs as a daemon thread for the lifetime of the process. This is acceptable but means the JVM cannot exit cleanly via `Platform.exit()` alone — `AppShutdown.exit()` must explicitly call `deregister()` first to exit the `GetMessage` loop.
- If another app (e.g., OBS Studio) has claimed `Alt+PgUp`, the hotkey silently does nothing for VisionGuard. The tray warning on failed registration is the only UX signal.

---

## 5. Toast Notifications: Windows Toast XML via PowerShell vs Java Notification Library

**Decision**: Dispatch Windows Toast notifications by writing XML to a temp file and invoking a PowerShell one-liner.

### Options Considered

| Option | Pros | Cons |
|--------|------|------|
| PowerShell Toast XML dispatch | Zero Java library dependency; uses official Windows Toast API; action buttons (Snooze) supported | Spawns a subprocess per notification (~200–800 ms on first cold-start); requires PowerShell available |
| `twelvemonkeys/notifications` or similar library | Java API | No mature, maintained library as of Java 25; most are abandoned or Windows-8 only |
| JNA COM interop to `Windows.UI.Notifications` | Direct, no subprocess | Complex COM vtable marshalling; no JNA Platform support for WinRT COM |
| AWT `TrayIcon.displayMessage()` | Simple; in-JVM | No action buttons; plain balloon only; deprecated look on Windows 11 |
| `java.awt.Desktop` API | Cross-platform | No action buttons; no Windows-style toast; shows in notification history only on some JDKs |

### Chosen Approach

PowerShell Toast XML dispatch was chosen because:
- Action buttons (specifically "Snooze 5 min") are a required feature. Only the Windows Toast API supports interactive toast actions.
- The PowerShell dispatch approach works with zero external Java libraries.
- The 3-second `waitFor` timeout (added in v10.0) prevents the subprocess from becoming a reliability issue.
- The temp XML file is deleted in a `finally` block to avoid leaking disk space.

### Cost of This Decision

- Cold-start PowerShell invocation adds ~200–800 ms latency before the notification appears. This is acceptable for a break reminder (the user does not need sub-second notification delivery).
- PowerShell must be available (`pwsh.exe` or `powershell.exe`). On all supported Windows 10/11 versions this is guaranteed.
- The URI protocol action (`visionguard://snooze/5`) requires MSI registration. In `mvn javafx:run` dev mode, snooze actions from toasts silently do nothing.

---

## 6. Single-Instance Guard: Loopback Socket vs Named Mutex vs Lock File

**Decision**: Use a loopback `ServerSocket` bound to `127.0.0.1:47247` as the single-instance guard.

### Options Considered

| Option | Pros | Cons |
|--------|------|------|
| Loopback `ServerSocket` | Pure Java; cross-platform API; OS reclaims on crash; `BindException` is unambiguous | Consumes a port number; port conflicts (unlikely on loopback) |
| JNA `CreateMutex` (named Win32 mutex) | Windows standard idiom; no port; automatic release on crash | Windows-only (acceptable); JNA call required |
| Lock file in `%TEMP%` | Simple | Stale lock file on crash requires cleanup logic; race window between check and lock |
| Registry flag | Simple | Stale flag on crash; not atomic |

### Chosen Approach

The loopback `ServerSocket` approach was chosen because:
- It is pure Java — no JNA call needed for this one feature.
- The OS automatically releases the port when the process terminates (even on crash).
- `BindException` is unambiguous: either the port is free (start) or taken (another instance running).
- Port 47247 was chosen as an unregistered, unlikely-to-conflict ephemeral port.

### Cost of This Decision

- Occupies port 47247 on the loopback interface for the lifetime of the process. This is visible in `netstat` and may confuse users who inspect network activity.
- If an unrelated application binds port 47247, VisionGuard cannot start. This is a theoretical edge case accepted as acceptable risk.

---

## 7. Wellness Storage: `java.util.prefs` vs SQLite vs CSV

**Decision**: Store 7-day wellness history in `java.util.prefs` as serialised string values per ISO date key.

### Options Considered

| Option | Pros | Cons |
|--------|------|------|
| `java.util.prefs` (existing storage) | No additional dependency; same infrastructure as settings | Not queryable; manual serialisation of `DayRecord` to string; 64 KB value limit (acceptable for 7 days) |
| SQLite (`sqlite-jdbc`) | Relational; queryable; easy to export | Adds ~2 MB dependency; requires `LD_LIBRARY_PATH` setup or bundled native; more complex teardown |
| Plain CSV file | Human-readable; easy to export | Requires file I/O; atomic write complexity; no indexes |
| H2 embedded database | Pure Java; relational | ~3 MB; overkill for 7 scalar records |

### Chosen Approach

`java.util.prefs` was chosen because:
- Wellness data is already in the same prefs namespace as settings.
- 7 days × ~80 bytes per record = ~560 bytes — well within registry limits.
- No additional dependency, no file management, no native library.
- `WellnessLog.loadRecentDaysWithZeros(7)` can fill gaps (missing dates → zero record) purely in Java.
- CSV export is still available via `CsvExporter` as a read-from-prefs-then-write path.

### Cost of This Decision

- The prefs-string format (`{"natural":4,"lock":1,"manual":0,...}`) is a custom serialisation, not standard JSON. A proper JSON library was deliberately excluded to avoid adding a dependency for this one use. The format is simple enough to parse with `String.split()` and `Integer.parseInt()`.
- Data older than the 7-day rolling window is purged (old keys deleted). Users cannot access historical data beyond 7 days unless they exported CSV.

---

## 8. Windows-Only vs Cross-Platform

**Decision**: VisionGuard is intentionally Windows-only. macOS support was removed.

### Reasoning

| Factor | Impact |
|--------|--------|
| AWT SystemTray | Cross-platform in theory; macOS `SystemTray` is unreliable in practice with JavaFX co-existing |
| JNA Win32 calls | `ForegroundAppDetector`, `ScreenLockDetector`, `DwmBackdrop`, `GlobalHotkeyService` — all Win32-specific |
| Windows Toast notifications | No equivalent cross-platform Java API for interactive toast actions |
| DWM Mica/Acrylic backdrop | Windows 11 only |
| Target market | Knowledge workers on corporate Windows machines |

Maintaining a macOS or Linux code path would require abstracting every Win32 call behind a platform interface, implementing macOS equivalents (CGEventSource for lock detection, NSUserNotification for toasts, etc.), and running a separate CI runner. This cost was evaluated against the user base and rejected.

### Cost of This Decision

- VisionGuard cannot run on macOS or Linux. Users who switch OS lose the application.
- `PlatformServices` interface exists (for `startup-on-login`), making future platform extension possible at the cost of implementing the Win32-specific subsystems for each new platform.

---

## 9. Typing Burst Delay (TODO-94): Permanently Deferred

**Decision**: The "adaptive interval — typing burst delay" feature was permanently deferred and will not be implemented.

### Reasoning

Implementing keyboard activity detection to extend the break interval when the user is "in flow" requires one of:
- `jnativehook` library: GPL-licensed; native DLL; adds ~4 MB dependency.
- JNA `SetWindowsHookEx(WH_KEYBOARD_LL)`: Win32 low-level keyboard hook; requires the message pump to run on a dedicated thread; any hook processing delay >200 ms causes Windows to remove the hook silently.

Both options introduce significant complexity and risk for a feature that is behavioural opinion: some users want breaks during typing bursts; others do not. The 20-20-20 rule is time-based, not activity-based. The lock-stretch credit (TODO-93) covers the most important case (extended absence) without any keyboard monitoring.

### Accepted Tradeoff

The reminder interval is purely time-based. Users who are in flow and do not want an interruption can use snooze (5 min preset, or custom). The lock-stretch credit handles the "I was away from the desk" case automatically.
