# FixVol architecture and validation

FixVol is an Android replacement for inconvenient or broken volume buttons. Automatic playback detection requests Android's own volume panel without intentionally changing the stream volume. Manual volume-panel requests are independent of automatic playback rules; explicit volume-up, volume-down and mute controls are separate actions.

## Event and control flow

```mermaid
flowchart TD
    UI["Compose UI / MainViewModel"] -->|save preferences| Settings["SettingsRepository / DataStore"]
    Settings -->|settingsFlow| UI
    UI -->|enable or disable| Lifecycle["MonitoringController / service lifecycle"]
    Lifecycle --> Service["PlaybackMonitorService"]
    UI -->|floating controls preference| Floating["FloatingControlsService"]
    Settings --> Service
    Settings --> Floating
    Android["Android AudioManager"] -->|playback callback| Monitor["PlaybackMonitor: classify / resolve UID when available"]
    Service --> Monitor
    Floating --> Monitor
    Monitor -->|PlaybackEvent| Rules["EventCoordinator: RuleEngine and duplicate/session checks"]
    Android -->|route-change callback| Route["Primary service route-transition handler"]
    Route --> Rules
    Service -->|notification Volume action| Manual["Manual panel request"]
    Floating -->|overlay / notification Volume action| Manual
    Rules -->|accepted automatic request| Native["NativeVolumeController"]
    Manual -->|independent MEDIA request| Native
    Native -->|ADJUST_SAME + FLAG_SHOW_UI| SystemUI["Android SystemUI (visibility device-dependent)"]
    Service -->|explicit + / - / mute| Android
    Android -->|volume-change broadcast / readback| Notification["Primary notification volume and monitoring status"]
    Service -->|registration status| Notification
    Service -->|registration status| UI
    Native -->|accepted or rejected| Result["Diagnostics / manual failure feedback"]
    Result --> UI
```

The two foreground services each construct their own monitor and coordinator; the diagram groups their common component types, not a shared singleton. The primary service registers a separate route-change callback. Its route-transition path uses a minimum cooldown; it is not the same as the playback rule-evaluation path.

### Read, decide, request, report

- [PlaybackMonitor](../app/src/main/kotlin/com/fixvol/app/audio/PlaybackMonitor.kt) registers an Android playback callback, classifies active configurations and caches package-name resolution when UID information is available. Devices may expose incomplete playback metadata. Callback registration failure is distinct from an initial playback-snapshot failure.
- [RuleEngine](../app/src/main/kotlin/com/fixvol/app/rules/RuleEngine.kt) first checks the master enabled flag, then explicit app/category overrides, app mode, global category and a final ignore fallback. [EventCoordinator](../app/src/main/kotlin/com/fixvol/app/core/EventCoordinator.kt) applies session, duplicate and global cooldown checks; manual panel requests do not change automatic playback statistics.
- [NativeVolumeController](../app/src/main/kotlin/com/fixvol/app/core/NativeVolumeController.kt) requests the appropriate Android audio stream panel. An accepted API call does not prove that SystemUI became visible. Its diagnostic compares before/after volume readings and asks for visual confirmation even when the request succeeds; a rejected request or unavailable reading is not a success.
- [SettingsRepository](../app/src/main/kotlin/com/fixvol/app/data/SettingsRepository.kt) persists category/app rules, enabled state, cooldown, first-play option and overlay settings in DataStore. It reads legacy floating-control/position keys and writes both key generations. The [UI](../app/src/main/kotlin/com/fixvol/app/ui/MainScreen.kt) distinguishes stored preference from callback status.
- [PlaybackMonitorService](../app/src/main/kotlin/com/fixvol/app/service/PlaybackMonitorService.kt) owns the primary notification. It reads actual media volume, maximum and mute state, refreshes from a volume-change broadcast, reports callback registration status, and retains manual controls if automatic registration fails. Rejected manual requests show feedback. It unregisters listeners on destruction. [FloatingControlsService](../app/src/main/kotlin/com/fixvol/app/service/FloatingControlsService.kt) manages a separate optional overlay; a failed overlay attachment is reported to the user. It does not publish the same primary monitoring-status flow.

## Evidence and reproducible benchmark plan

**Current evidence (not a performance benchmark):** [CI 53117475859](https://github.com/ziuus/FixVol/actions/runs/53117475859) passed unit tests, Android lint and debug APK assembly for commit `86833112528de327bda992765e24580acfcab8f1` using JDK 17. The build targets API 35 with minSdk 26. Tests in `app/src/test/kotlin/com/fixvol/app/` cover coordinator decisions, route detection, callback registration, native-panel diagnostic outcomes, DataStore settings and notification text. These tests and the debug artifact do not establish a signed production upgrade, observed SystemUI visibility, resource use or compatibility with every Android/OEM version.

Re-run source checks from the exact checkout with JDK 17 and Android SDK 35 installed:

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --no-daemon
```

**Device benchmark (not yet run):** use an authorized, isolated test device/emulator without personal data, with a locally generated short test tone, and record the exact source/APK digest, build type, device model, Android/API version, audio route, screen state and configuration. A verified older release can be a comparator only when its provenance and safe upgrade path are established; otherwise report the candidate alone, with monitoring-off same-build idle baseline. Do not replace a user's installation to obtain numbers.

| Journey | Proposed repetitions and measurement |
| --- | --- |
| Manual Volume action with automatic playback registered, unavailable or category suppressed | 30 trials per applicable state; capture tap-to-visible-panel latency, accepted requests, visual successes, failures and before/after stream volume. Measure notification and overlay independently. |
| Automatic playback and route changes | 30 eligible starts per route; separately run 30 repeated-event pairs within configured cooldown using the same source and volume. Record callback-to-request and observed panel latency, missing panels, duplicate panels and unchanged-volume checks. Include a both-services-on run because they use separate coordinators. |
| Idle overhead | Three 2-minute runs per configuration after a 30-second warm-up: monitoring off, monitoring on, and optional overlay on. Keep the screen and route consistent; record process CPU-time delta and sample app PSS at the end of each run. |
| State and persistence | Record fresh start, disable/enable, service destruction/recreation and overlay permission denial. Verify the visible service status, retained settings, and failure feedback; report skipped or unavailable states explicitly. |

The planned latency measurements require temporary instrumentation in a benchmark-only build: capture monotonic timestamps at playback callback entry and immediately before the request, without logging package identity. Use timestamped test-screen recording for visible-panel latency; do not substitute a log message for visual success. If the app process is absent in the monitoring-off baseline, report it as absent rather than inventing a PSS value. Report sample counts, median and p95 latency, failures/timeouts and volume changes alongside raw anonymized observations. Record the device and tool versions and compare only matched conditions. No latency, RAM, CPU or device-compatibility result is claimed until those tests are actually run.
