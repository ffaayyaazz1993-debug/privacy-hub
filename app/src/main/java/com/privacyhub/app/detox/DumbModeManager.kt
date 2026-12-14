package com.privacyhub.app.detox

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Kiosk ("Dumb Phone") mode state. While active, the accessibility guard
 * (DetoxGuardService) bounces every foreground window that is not part of
 * the allowlist back to the Dumb Phone activity, so the whole phone shows
 * only that interface after Activate - also on unlock after a lock.
 *
 * Persisted in SharedPreferences so the mode survives reboot and the guard
 * can re-apply it from BootReceiver without the UI being opened.
 */
object DumbModeManager {
    private const val PREFS = "dumb_mode"
    private const val KEY_ACTIVE = "active"

    private val _active = MutableStateFlow(false)

    /** Live state observed by the guard service and the UI. */
    val active: StateFlow<Boolean> = _active

    /** Read the persisted flag once (guard init, boot). */
    fun isActive(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ACTIVE, false)

    /** Must run once per process so [active] replays the persisted value. */
    fun init(context: Context) {
        _active.value = isActive(context)
    }

    fun activate(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ACTIVE, true).apply()
        _active.value = true
    }

    fun deactivate(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ACTIVE, false).apply()
        _active.value = false
    }

    /**
     * Everything the kiosk may show: FocusMap itself, the three chosen slots,
     * every dialer handler and every messaging handler. The manifest <queries>
     * block grants visibility for the DIAL and APP_MESSAGING resolutions.
     */
    fun allowedPackages(context: Context, slotPackages: List<String>): Set<String> {
        val pm = context.packageManager
        val out = linkedSetOf(context.packageName)
        out += slotPackages
        runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_DIAL), 0)
                .forEach { out += it.activityInfo.packageName }
        }
        runCatching {
            pm.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING), 0
            ).forEach { out += it.activityInfo.packageName }
        }
        return out
    }
}