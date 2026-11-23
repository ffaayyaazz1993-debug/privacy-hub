package com.privacyhub.app.domain.pomodoro

import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.domain.model.TimerConfig
import com.privacyhub.app.domain.model.TimerType
import kotlin.math.max

/** Pure timestamp math shared by every timer mode. No UI counter is authoritative. */
object TimerMath {
    fun elapsedSeconds(s: FocusSessionEntity, now: Long): Long = Pomodoro.elapsedSeconds(s, now)

    fun remainingSeconds(s: FocusSessionEntity, now: Long): Long =
        if (s.plannedDurationSeconds > 0) (s.plannedDurationSeconds - elapsedSeconds(s, now)).coerceAtLeast(0) else 0L

    fun displayHms(seconds: Long): String {
        val v = seconds.coerceAtLeast(0)
        return "%02d:%02d:%02d".format(v / 3600, (v % 3600) / 60, v % 60)
    }

    fun label(type: TimerType): String = when (type) {
        TimerType.STOPWATCH -> "STOPWATCH"
        TimerType.COUNTDOWN -> "COUNTDOWN"
        TimerType.POMODORO -> "POMODORO"
        TimerType.INTERVAL -> "INTERVAL"
        TimerType.CUSTOM -> "CUSTOM"
    }

    data class IntervalState(val round: Int, val phase: String, val remaining: Long, val totalElapsed: Long)

    /** Derives interval position from elapsed active seconds + persisted config. */
    fun intervalState(s: FocusSessionEntity, now: Long, cfg: TimerConfig): IntervalState {
        val elapsed = elapsedSeconds(s, now)
        var left = elapsed
        if (cfg.preparationSeconds > 0) {
            if (left < cfg.preparationSeconds) return IntervalState(0, "PREPARE", cfg.preparationSeconds - left, elapsed)
            left -= cfg.preparationSeconds
        }
        val work = max(1, cfg.workSeconds)
        val rest = max(0, cfg.restSeconds)
        val rounds = max(1, cfg.rounds)
        for (r in 1..rounds) {
            if (left < work) return IntervalState(r, "WORK", work - left, elapsed)
            left -= work
            if (r < rounds && rest > 0) {
                if (left < rest) return IntervalState(r, "REST", rest - left, elapsed)
                left -= rest
            }
        }
        return IntervalState(rounds, "DONE", 0, elapsed)
    }
}
