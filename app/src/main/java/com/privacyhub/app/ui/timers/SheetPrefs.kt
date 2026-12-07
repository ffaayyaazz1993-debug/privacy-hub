package com.privacyhub.app.ui.timers

import android.content.Context

/**
 * The start sheet's last-used selection, so reopening it shows what the user
 * chose last time instead of resetting to Descent. The sheet is the place
 * people configure a session the same way every time - same mode, same
 * minutes, same shield - and a reset on every open reads as "the Pomodoro
 * option disappeared".
 *
 * Only the sheet's own controls are remembered. Priority is deliberately
 * absent: it belongs to the node, not to the user's habits.
 */
object SheetPrefs {
    private const val PREFS = "timer_sheet_prefs"

    private const val KEY_POMODORO = "pomodoro"
    private const val KEY_ASCENT = "ascent"
    private const val KEY_MINUTES = "minutes"
    private const val KEY_ROUNDS = "rounds"
    private const val KEY_SHIELD = "shield"

    data class State(
        val ascent: Boolean = false,
        val minutes: Int = 25,
        val rounds: Int = 1,
        /** 0 = auto, DetoxCoordinator.NO_SHIELD = none, otherwise a profile id. */
        val shieldChoice: Long = 0L,
    )

    fun load(context: Context): State {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return State(
            ascent = p.getBoolean(KEY_ASCENT, false),
            minutes = p.getInt(KEY_MINUTES, 25).coerceIn(1, 600),
            rounds = p.getInt(KEY_ROUNDS, 1).coerceIn(1, 8),
            shieldChoice = p.getLong(KEY_SHIELD, 0L),
        )
    }

    fun save(context: Context, state: State) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_POMODORO)
            .putBoolean(KEY_ASCENT, state.ascent)
            .putInt(KEY_MINUTES, state.minutes)
            .putInt(KEY_ROUNDS, state.rounds)
            .putLong(KEY_SHIELD, state.shieldChoice)
            .apply()
    }
}