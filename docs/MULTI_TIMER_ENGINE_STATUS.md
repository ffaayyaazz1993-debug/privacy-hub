# Phase 15 — Multi-timer status

## Implemented
- Room v8 additive migration: `sessions` gains `name`, `createdAt`, `updatedAt` plus a
  status index. No destructive change; old Pomodoro rows keep their IDs and history.
- One session row = one independent timer instance (unique id, name, mode, project,
  node, config, timestamps, active/paused durations, state, laps).
- `FocusSessionManager.startTimer()` starts a new instance without stopping any other.
  `pauseTimer/resumeTimer/stopTimer/resetTimer/completeTimer/deleteTimer/lapTimer`
  are keyed by timer ID.
- `MultiTimerMonitor`: one shared 1 s ticker + Room flow feeds all cards. No
  per-timer coroutine or polling loop.
- `FocusSessionService`: still one foreground service; every active timer gets a
  stable notification id (`1000 + id % 9000`), grouped notifications, and
  Pause/Resume/Stop actions carrying the timer id.
- Active Timers screen with per-card controls and an Add Timer dialog (project,
  node, mode, duration/intervals, name). Entry points: Home, Focus, and a "Timer"
  chip on a selected mind-map node (pre-selects that node).
- Detox activation is keyed by session id, so each timer owns an independent
  activation source.
- Backups bumped to v8; old backups remain importable.

## Device-verified (Nokia C12 Pro)
- Five timers ran simultaneously on the same mind-map node: STOPWATCH, COUNTDOWN,
  POMODORO, INTERVAL, CUSTOM — all RUNNING at once.
- Pausing T2 left T1/T3 RUNNING.
- Stopping T3 removed only T3; T2 stayed PAUSED, T5 stayed RUNNING.
- Resetting a timer returned it to PAUSED without touching others.
- Debug + release + AAB build; JVM tests pass.

## Crash found on device and fixed (v9)
The v7/v8 migrations used ALTER TABLE ... DEFAULT ..., but the entity declares no
column defaults, so Room's schema validation killed the app at launch
("Migration didn't properly handle: sessions"). Fixed by rebuilding the sessions
table in migrations 7->9 and 8->9 (same rows/IDs/history, DDL matching the entity),
and declaring the status index on the entity. Verified on the real device: the
previously crashing install upgraded in place with all projects and the active
session intact, no crash.

## Bug found and fixed during verification
`stopTimer` re-wrote the pre-stop snapshot (status RUNNING) after stopping, reviving
the timer. Now re-reads the row before updating `updatedAt`.

## Not device-exercised
- Countdown completion while other timers run (notification + completion path).
- Process recreation / device reboot recovery with multiple timers.
- Notification action buttons per timer.
- Analytics union-of-intervals accounting (per-type totals exist; overlapping
  wall-clock union is not computed yet).
