package com.privacyhub.app.domain.model

enum class TimerType { STOPWATCH, COUNTDOWN, POMODORO, INTERVAL, CUSTOM;
    companion object { fun from(s: String?): TimerType = entries.firstOrNull { it.name == s } ?: POMODORO }
}

/** Serializable configuration shared by saved custom timers and interval sessions. */
data class TimerConfig(
    val workSeconds: Int = 1500,
    val restSeconds: Int = 300,
    val rounds: Int = 1,
    val preparationSeconds: Int = 0,
    val sound: Boolean = true,
    val vibration: Boolean = true,
    val autoTransitions: Boolean = false,
    // Explicit detox link for this focus profile: when enabled, a session
    // started from this profile activates [detoxProfileId] instead of the
    // auto-resolved profile, and pauses suspend it. Null/0 profile id means
    // "no detox profile chosen yet".
    val detoxProfileId: Long? = null,
    val detoxEnabled: Boolean = false,
    val label: String = "",
    val profileId: Long = 0L,
    // Mind-map node this profile is pinned to. Elapsed records inherit it too,
        // harmlessly. Null on legacy rows; gson ignores the missing key.
        val nodeId: Long? = null,
        // Planner task this profile is attached to (Focus inter): the "Select Task"
        // journey writes it, the profile row shows "project · task", and Clear
        // drops the task link plus the row. Null = no task attached.
        val plannerTaskId: Long? = null,
    // True only for elapsed-time snapshots saved from the paused row. They are
    // activity records owned by a profile (profileId points at the owner), not
    // profiles themselves, so list UIs must never show them as profile cards.
    val elapsedRecord: Boolean = false,
    // Which tab saved an elapsed snapshot: the Short break tab sets this so a
    // profile's Saved Pomodoro Activities dialog can show each tab only its
    // own kind of record (focus saves vs break saves never mix).
    val shortBreak: Boolean = false,
    // Planner project this profile is attached to (Inter mode). Name kept
    // alongside the id so the profile card can render without a join.
    val plannerProjectId: Long = 0L,
    val plannerProjectName: String = "",
    // Profile-level priority for contexts with no node (NONE/PROJECT modes).
    val priority: Int = 0,
    // Auto-recorded event type for the FAB dialog: PAUSE, RESUME, STOP, COMPLETE.
    // When set, this row is an activity entry (elapsedRecord=true) created
    // automatically on state transitions, not a manual save.
    val autoRecordedEvent: String = "",
    // Aggregate stats on the profile itself (updated in-place on the profile row).
    val pauseCount: Int = 0,
    val totalPausedSeconds: Long = 0L,
    val lastPauseTimestamp: Long = 0L,
    val lastResumeTimestamp: Long = 0L,
    val isCompleted: Boolean = false,
    val completedAt: Long = 0L,
)
