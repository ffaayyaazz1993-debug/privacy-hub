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
    val detoxProfileId: Long? = null,
    val label: String = "",
    val profileId: Long = 0L,
    // Mind-map node this profile is pinned to. Elapsed records inherit it too,
    // harmlessly. Null on legacy rows; gson ignores the missing key.
    val nodeId: Long? = null,
    // True only for elapsed-time snapshots saved from the paused row. They are
    // activity records owned by a profile (profileId points at the owner), not
    // profiles themselves, so list UIs must never show them as profile cards.
    val elapsedRecord: Boolean = false,
    // Which tab saved an elapsed snapshot: the Short break tab sets this so a
    // profile's Saved Pomodoro Activities dialog can show each tab only its
    // own kind of record (focus saves vs break saves never mix).
    val shortBreak: Boolean = false,
)
