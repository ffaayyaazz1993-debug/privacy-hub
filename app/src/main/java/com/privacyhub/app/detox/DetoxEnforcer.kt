package com.privacyhub.app.detox

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.util.Log
import com.privacyhub.app.FocusMapApplication
import com.privacyhub.app.data.db.DetoxActivationEntity
import com.privacyhub.app.domain.detox.DetoxCoordinator

/**
 * Shared detox enforcement used by both the accessibility guard and the
 * accessibility-free UsageStats poller. Holds the blocked set, the live
 * activation count and the in-memory mirror of live toll passes, so a
 * foreground change can be judged on the calling thread with zero DB latency.
 */
class DetoxEnforcer(private val context: Context) {
    @Volatile var blocked: Set<String> = emptySet()
        private set
    @Volatile var liveCount: Int = 0
        private set
    @Volatile var activePackage: String? = null

    /** Package the Toll Gate currently covers; cleared when it leaves foreground. */
    private var lastBlockedPackage: String? = null

    fun refreshBlocked(activations: List<DetoxActivationEntity>, now: Long, blocked: Set<String>) {
        val live = DetoxCoordinator.liveSources(activations, now)
        liveCount = live.size
        this.blocked = blocked
    }

    fun setBlocked(packages: Set<String>) { blocked = packages }
    fun setLiveCount(n: Int) { liveCount = n }

    /**
         * @return true when the given foreground package is blocked with no live
         *   toll pass AND the Toll Gate has not already been shown for it.
         *
         * The latch is per-package, so switching from one blocked app to another
         * always fires the Toll Gate again for the newly foregrounded app.
         */
        fun shouldTollGate(pkg: String, tollPassUntil: Long?): Boolean {
            if (liveCount <= 0 || blocked.isEmpty()) return false
            if (pkg !in blocked) return false
            val until = tollPassUntil ?: 0L
            if (until > System.currentTimeMillis()) return false
            if (lastBlockedPackage == pkg) return false
            lastBlockedPackage = pkg
            return true
        }

        /** True when the Toll Gate is already covering this exact package. */
        fun isGated(pkg: String): Boolean = lastBlockedPackage == pkg

    /** Clear the latch when the blocked app is no longer in the foreground. */
    fun onNonBlockedForeground(pkg: String) {
        activePackage = pkg
        if (lastBlockedPackage != null) lastBlockedPackage = null
    }

    /** Clear the Toll Gate latch (called when the Toll Gate grants a pass). */
    fun resetLatch() { lastBlockedPackage = null }

    fun launchTollGate(pkg: String) {
            // A single Top of a different blocked app must show a fresh instance,
            // never the previous app's title.
            val intent = Intent(context, com.privacyhub.app.ui.detox.TollGateActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        putExtra("packageName", pkg)
                        putExtra("label", appLabel(pkg))
                    }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e("DetoxEnforcer", "Failed to launch TollGate for $pkg", e)
        }
    }

    /** Send the blocked app to the background so the Toll Gate appears instantly. */
    fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(home)
        } catch (e: Exception) {
            Log.e("DetoxEnforcer", "goHome failed", e)
        }
    }

    fun appLabel(pkg: String): String {
        return try {
            context.packageManager.getApplicationLabel(
                context.packageManager.getApplicationInfo(pkg, 0)
            ).toString()
        } catch (e: Exception) { pkg }
    }

    suspend fun tollPassUntil(pkg: String): Long? =
            FocusMapApplication.instance.repository.tollPassUntil(pkg)
}
