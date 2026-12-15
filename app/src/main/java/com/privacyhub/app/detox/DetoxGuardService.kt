package com.privacyhub.app.detox

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import com.privacyhub.app.FocusMapApplication
import com.privacyhub.app.domain.detox.DetoxCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Narrow, user-requested restriction guard. Observes only window-state package
 * identity, never content. When a blocked app is opened during a live detox
 * session, the app is immediately sent to the background and the Toll Gate
 * activity (Breath/Recall/Map tolls) is launched. Any live activation can be
 * overridden; the Toll Gate always offers a visible way out.
 */
class DetoxGuardService : AccessibilityService() {
    // Default, not Main.immediate: this flow reads Room and drives
    // NotificationManager binder calls. On a 768 MHz eight-core device any
    // main-thread binder work janks the UI the user is interacting with.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var blocked: Set<String> = emptySet()
    @Volatile private var liveCount = 0
    /** In-memory mirror of live toll passes, so the check costs no DB hop. */
    private val tollPasses = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** Package the Toll Gate currently covers; reset when it leaves foreground. */
    @Volatile private var lastBlockedPackage: String? = null
    /** Last profileId set DND was applied for, so re-emissions cost nothing. */
        private var dndAppliedFor: Long = NO_DND

        // ---- Dumb Phone kiosk mode. While active, the allowlist below is the
        // ONLY set of windows permitted to stay in the foreground; everything
        // else (launcher, any app) is bounced back to DumbPhoneActivity, which
        // covers unlock-after-lock too.
        @Volatile private var dumbActive = false
        @Volatile private var dumbAllowed: Set<String> = emptySet()

        private fun launchDumbPhone() {
            val intent = Intent(this, com.privacyhub.app.ui.detox.DumbPhoneActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            try {
                startActivity(intent)
            } catch (e: Exception) {
                Log.e("DetoxGuard", "failed to launch DumbPhone", e)
            }
        }

            companion object {
                /** Sentinel meaning "no live profile asked for DND". */
                private const val NO_DND = -1L
            }

        override fun onServiceConnected() {
                super.onServiceConnected()
                val repo = FocusMapApplication.instance.repository
                // Dumb Phone kiosk state, persisted in SharedPreferences so it also
                // applies after a reboot: the service reconnects, replays the flag
                // and bounces non-allowlisted windows (including the launcher after
                // unlock) back to the dumb interface.
                DumbModeManager.init(this)
                combine(
                    repo.observeDumbSlots,
                    DumbModeManager.active
                ) { slots, active -> slots to active }
                    .onEach { (slots, active) ->
                        dumbActive = active
                        dumbAllowed = if (active) {
                            DumbModeManager.allowedPackages(this, slots.map { it.packageName })
                        } else emptySet()
                    }
                    .launchIn(scope)
        // Blocked apps per live activation + live toll passes, kept in memory so
        // an event can be judged on the calling thread with zero latency.
        // Expiry is a clock transition, not a Room write. Re-evaluate active
        // sessions every second so restrictions and the Toll Gate disappear
        // automatically even when no database row changes at the end time.
        val expiryTicker = kotlinx.coroutines.flow.flow {
            while (true) {
                emit(System.currentTimeMillis())
                kotlinx.coroutines.delay(1000L)
            }
        }
        combine(
            repo.observeActivations(),
            repo.observeProfiles(),
            expiryTicker
        ) { activations, profiles, now -> Triple(activations, profiles, now) }
            .onEach { (activations, profiles, now) ->
                val live = DetoxCoordinator.liveSources(activations, now)
                liveCount = live.size
                val packages = mutableSetOf<String>()
                live.forEach { activation ->
                    packages += repo.blockedPackages(listOf(activation.profileId))
                }
                blocked = packages
                // Keep the repo mirror reconciled to the database (expiry is a
                // clock transition, not a write): every tick republishes it.
                repo.publishLiveBlocked()
                val dndSource = live.firstOrNull { activation ->
                    profiles.firstOrNull { it.id == activation.profileId }?.dndEnabled == true
                }?.profileId ?: NO_DND
                if (dndSource != dndAppliedFor) {
                    if (dndSource == NO_DND) DndController.restore(this@DetoxGuardService)
                    else DndController.applyAll(this@DetoxGuardService)
                    dndAppliedFor = dndSource
                }
            }
            .launchIn(scope)

        // Re-emits on every pass write; stale entries are simply expired in memory.
        combine(
            repo.observeLiveTollPasses(System.currentTimeMillis()),
            repo.observeActivations()
        ) { passes, _ -> passes }
            .onEach { passes ->
                val now = System.currentTimeMillis()
                tollPasses.clear()
                passes.forEach { p ->
                    if (p.until > now) tollPasses[p.packageName] = p.until
                }
            }
            .launchIn(scope)
    }

    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) {
        val eventType = event?.eventType ?: return
        if (eventType != android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != android.view.accessibility.AccessibilityEvent.TYPE_WINDOWS_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        if (pkg == packageName) {
                    // Keep the latch while our Toll Gate is covering the blocked app,
                    // but clear it once the user returns to FocusMap so a later attempt
                    // to open the same app can be gated again.
                    val className = event.className?.toString().orEmpty()
                    if (!className.contains("TollGateActivity")) lastBlockedPackage = null
                    return
                }
                if (dumbActive) {
                            // Kiosk mode overrides the detox rules: systemui stays (the lock
                            // screen and the notification shade cannot be suppressed without
                            // device owner), the IME stays (typing inside Phone/Messages), the
                            // allowlist stays, everything else - the launcher included - is
                            // bounced back to the dumb interface.
                            if (pkg.contains("systemui") || pkg.contains("keyguard") ||
                                pkg.contains("inputmethod")
                            ) return
                            if (pkg in dumbAllowed) {
                                lastBlockedPackage = null
                                return
                            }
                            Log.d("DetoxGuard", "dumb mode bounce window=$pkg")
                            launchDumbPhone()
                            return
                        }
                if (pkg == "com.android.settings" || pkg.contains("launcher") || pkg.contains("systemui")) {
            lastBlockedPackage = null
            return
        }
        // The mirror is the zero-latency copy published by the repo on every
                        // activation write; the Room combine (blocked) lags a write by
                        // an emission, so the FIRST window event after Start must be
                        // judged on the mirror or the app stays usable until the next
                        // window change.
                        val mirror = FocusMapApplication.instance.repository.liveBlockedPackages
                        val effectiveBlocked: Set<String> =
                            if (mirror.isNotEmpty()) mirror else blocked
                        if (effectiveBlocked.isEmpty()) return

                        if (pkg in effectiveBlocked) {
            val passUntil = tollPasses[pkg]
            val hasPass = passUntil != null && passUntil > System.currentTimeMillis()
            Log.d("DetoxGuard", "blocked window=$pkg hasPass=$hasPass last=$lastBlockedPackage")
            if (!hasPass && lastBlockedPackage != pkg) {
                lastBlockedPackage = pkg
                // Launch the gate itself: it covers the blocked app, and a
                // global ACTION_BACK costs a binder round trip while making
                // the blocked app navigate somewhere unpredictable.
                launchTollGate(pkg)
            }
        } else {
            // The blocked app is gone; allow the Toll Gate to fire again next time.
            if (lastBlockedPackage != null) lastBlockedPackage = null
        }
    }

    private fun launchTollGate(pkg: String) {
        val intent = Intent(this, com.privacyhub.app.ui.detox.TollGateActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("packageName", pkg)
            putExtra("label", getAppLabel(pkg))
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Log.e("DetoxGuard", "Failed to launch TollGate for $pkg", e)
        }
    }

    private fun getAppLabel(pkg: String): String {
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }
    }

    override fun onInterrupt() {}
}
