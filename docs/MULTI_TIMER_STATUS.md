# Multi-mode timer implementation status

## Implemented
- Unified `TimerType` (STOPWATCH, COUNTDOWN, POMODORO, INTERVAL, CUSTOM) on the existing `sessions` table. Old rows default to POMODORO.
- Additive Room v7 migration: `timerType`, `configJson`, `pausedSeconds`, `activeSeconds`, `lapsJson`, `pauseTimestamp`, plus `custom_timers` table. No destructive migration.
- Reused the existing Pomodoro engine and foreground service. No second timer engine or service.
- Timestamp-based math in `TimerMath`: stopwatch elapsed, countdown remaining, HH:MM:SS display, interval round/phase derived from persisted timestamps + config.
- Session manager records active seconds, paused seconds, pause timestamp, laps JSON; pause/resume/stop/complete keep node links and Detox activation/repair.
- Stopwatch: open-ended, no auto-completion, lap button. Notification shows elapsed instead of countdown.
- Countdown: custom minutes + presets 1/5/10/15/25/30/45/60/90. Completion uses the existing service notification and session-history update.
- Pomodoro: existing behaviour preserved; auto-break only for POMODORO timer type.
- Interval: config JSON with work/rest/rounds/prep/sound/vibration/auto transitions; live round/phase/remaining text in Focus UI.
- Custom configurations: save, copy, delete; backed up in JSON.
- Analytics: timer-mode card with active / paused / wall time and completion counts per type, plus a type filter.
- Backup version 7; old version-6 backups still deserialize.

## Device-verified (Nokia C12 Pro)
- Focus screen shows all five mode chips; stopwatch starts with a linked mind-map node.
- Stopwatch recovered after app reinstall/process recreation with elapsed time intact (00:04:03).
- Lap, Pause, Resume and Stop work; after Stop the screen returns to READY.
- Debug and release builds + AAB succeed; 71 JVM tests pass.

## Not yet exercised on device
- Countdown completion notification and Detox completion behaviour.
- Countdown completion notification and Detox completion behaviour.
- Interval full multi-round run and early termination.
- Device-restart recovery and long background runs.

## Notes
Mode switching is disabled while a session is active via the chip `onClick` guard.
The existing node picker path remains the project/node selector; starting a timer
from a node still uses that node's ID.
