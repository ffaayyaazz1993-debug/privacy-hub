package com.privacyhub.app.domain.pomodoro

/**
 * The live Pomodoro counter: a session that has run for 25 minutes has
 * finished one Pomodoro, at 50 minutes two, and so on. The counter is a
 * function of elapsed time and the block length only - it does not depend
 * on the timer having a planned end, so an open Ascent stopwatch counts
 * the same way a Descent countdown does.
 */
object PomodoroCounter {

    /**
     * Completed focus blocks of [blockSeconds] inside [elapsedSeconds].
     * A non-positive block means the session has no defined block length
     * and counts nothing, rather than dividing by zero into infinity.
     */
    fun completedBlocks(elapsedSeconds: Long, blockSeconds: Int): Int {
        if (blockSeconds <= 0 || elapsedSeconds <= 0) return 0
        return (elapsedSeconds / blockSeconds).toInt()
    }

    /**
     * Block length for a session, in seconds: the configured work length
     * when the session carries one, otherwise its planned duration (a
     * plain countdown's whole length is its single block). Zero means
     * "no block length defined" and disables counting for the session.
     */
    fun resolveBlockSeconds(configWorkSeconds: Int, plannedDurationSeconds: Int): Int =
        when {
            configWorkSeconds > 0 -> configWorkSeconds
            plannedDurationSeconds > 0 -> plannedDurationSeconds
            else -> 0
        }
}
