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
)
