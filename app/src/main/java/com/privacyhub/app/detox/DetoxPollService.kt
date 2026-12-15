package com.privacyhub.app.detox

import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.Process
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.privacyhub.app.FocusMapApplication
import com.privacyhub.app.MainActivity
import com.privacyhub.app.R
import com.privacyhub.app.domain.detox.DetoxCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Accessibility-free detox guard. Polls the foreground package with
 * UsageStatsManager and hands it to [DetoxEnforcer], which launches the
 * Toll Gate for a blocked app. A foreground service is required because the
 * poll must survive while the user is inside the blocked app.
 */
class DetoxPollService : Service() {
    // Default, not Main.immediate: the flow below reads Room and drives
    // NotificationManager binder calls, and this app runs on a 768 MHz eight-core
    // device where any main-thread binder work janks the UI.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var enforcer: DetoxEnforcer

    /** Last profileId set DND was applied for, so re-emissions cost nothing. */
    private var dndAppliedFor: Long = NO_DND

    /** Most recent foreground package observed by UsageStats. */
    @Volatile private var lastForegroundPackage: String? = null

    override fun onCreate() {
        super.onCreate()
        enforcer = DetoxEnforcer(this)
        startForeground(NOTIF_ID, buildNotification("Focus guard active"))
        val repo = FocusMapApplication.instance.repository
        // Room flows emit when rows change, but an activation becoming expired
        // is a time transition, not a database write. Add a one-second clock
        // tick so live sources and their blocked packages are reevaluated even
        // when Room has no new emission.
        val expiryTicker = kotlinx.coroutines.flow.flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(POLL_MS)
            }
        }
        combine(
            repo.observeActivations(),
            repo.observeProfiles(),
            expiryTicker
        ) { activations, profiles, now -> Triple(activations, profiles, now) }
            .onEach { (activations, profiles, now) ->
                            // Reconcile the repo mirror to the database (expiry is a clock
                            // transition): the mirror is the zero-latency copy the guard
                            // reads on window events.
                            repo.publishLiveBlocked()
                            val live = DetoxCoordinator.liveSources(activations, now)
                val packages = mutableSetOf<String>()
                live.forEach { activation ->
                    packages += repo.blockedPackages(listOf(activation.profileId))
                }

                // Update the enforcement snapshot atomically for this tick.
                enforcer.refreshBlocked(activations, now, packages)

                val dndSource = live.firstOrNull { activation ->
                    profiles.firstOrNull { it.id == activation.profileId }?.dndEnabled == true
                }?.profileId ?: NO_DND
                if (dndSource != dndAppliedFor) {
                    if (dndSource == NO_DND) DndController.restore(this)
                    else DndController.applyAll(this)
                    dndAppliedFor = dndSource
                }

                if (live.isEmpty()) {
                    Log.d("DetoxPoll", "no live activation at ${now} -> clearing guard and stopping")
                    enforcer.setBlocked(emptySet())
                    enforcer.setLiveCount(0)
                    cancelGateNotification()
                    com.privacyhub.app.ui.detox.TollGateActivity.dismissIfShowing()
                    stopSelf()
                    return@onEach
                }
            }
            .launchIn(scope)
        scope.launch { pollLoop() }
    }

    private suspend fun pollLoop() {
            while (scope.isActive) {
                try {
                    // queryEvents is an expensive binder IPC to system_server — it
                    // must never run on the main thread.
                    withContext(Dispatchers.IO) {
                                                            // Same stale-window fix as the accessibility guard: seed the
                                        // enforcer from the repo mirror (published by the activation
                                        // write itself) before the Room flow emission lands, so the
                                        // first foreground tick after Start already enforces.
                                        val mirror = FocusMapApplication.instance.repository.liveBlockedPackages
                                        if (mirror.isNotEmpty()) {
                                            enforcer.setBlocked(enforcer.blocked + mirror)
                                            if (enforcer.liveCount <= 0) enforcer.setLiveCount(1)
                                        }
                                        val pkg = foregroundPackage()
                        if (enforcer.liveCount > 0 && enforcer.blocked.isNotEmpty()) {
                            val foreground = pkg ?: return@withContext
                            val blocked = foreground in enforcer.blocked
                            val pkg = foreground
                            // Our own package is foreground only because the Toll
                            // Gate itself is showing — never dismiss it from here,
                            // and never re-launch a gate for our own activity.
                            val ownApp = pkg == packageName
                            if (ownApp || pkg.contains("launcher") || pkg.contains("systemui")) {
                                                            // The gate (or home) is foreground: any pending
                                                            // gate alert has done its job.
                                                            cancelGateNotification()
                                                            enforcer.onNonBlockedForeground(pkg)
                                                        } else if (blocked) {
                                                            val until = enforcer.tollPassUntil(pkg)
                                                            if (enforcer.shouldTollGate(pkg, until)) {
                                                                Log.d("DetoxPoll", "blocked foreground=$pkg -> Toll Gate")
                                                                withContext(Dispatchers.Main) {
                                                                    // Activity first: a Home intent would
                                                                    // otherwise race and cover the gate.
                                                                    enforcer.launchTollGate(pkg)
                                                                }
                                                                // Android blocks most background activity
                                                                // launches (allowBackgroundActivityStart=false
                                                                // in logcat when the app has been away a
                                                                // while), so the direct launch above often
                                                                // never lands. A full-screen-intent
                                                                // notification is the sanctioned way back
                                                                // to the foreground - it surfaces the same
                                                                // Toll Gate even from background.
                                                                showGateNotification(pkg)
                                                            }
                                                        } else if (!blocked) {
                                                            // A non-blocked app came forward; any gate is stale.
                                                            cancelGateNotification()
                                                            com.privacyhub.app.ui.detox
                                                                .TollGateActivity.dismissIfShowing()
                                                            enforcer.onNonBlockedForeground(pkg)
                                                        }
                        }
                    }
                } catch (e: Exception) {
                    Log.e("DetoxPoll", "poll error", e)
                }
                delay(POLL_MS)
            }
        }

        /**
         * Foreground package from UsageStats. UsageEvents only emits a resume
         * event when an activity changes state; querying only the last 2.5 s
         * loses the foreground package as soon as the user stays in one app.
         * Keep a cached last-resumed package and query a wider event window.
         * UsageStats is a fallback for when the service starts after the
         * foreground activity's resume event has already happened.
         */
        private fun foregroundPackage(): String? {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return lastForegroundPackage
            if (!hasUsageAccess()) return lastForegroundPackage

            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - FOREGROUND_EVENT_WINDOW_MS, now)
            val ev = UsageEvents.Event()
            var latest: String? = null
            var latestTs = 0L

            if (events != null) {
                while (events.hasNextEvent()) {
                    events.getNextEvent(ev)
                    val resumed = ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                        ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                    if (resumed && ev.timeStamp > latestTs) {
                        latestTs = ev.timeStamp
                        latest = ev.packageName
                    }
                }
            }

            if (!latest.isNullOrBlank()) {
                lastForegroundPackage = latest
                return latest
            }

            // Events may be absent when the guard starts after the target app
            // was already opened. DAILY stats retain its latest foreground-use
            // timestamp, so use the newest one and cache it until a newer resume.
            val stats = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                now - USAGE_STATS_WINDOW_MS,
                now
            )
            val mostRecent = stats
                ?.asSequence()
                ?.filter { it.lastTimeUsed > 0L && it.packageName.isNotBlank() }
                ?.maxByOrNull { it.lastTimeUsed }
                ?.packageName

            if (!mostRecent.isNullOrBlank()) {
                lastForegroundPackage = mostRecent
                return mostRecent
            }
            return lastForegroundPackage
        }

    /** Full-screen-intent alert that opens the Toll Gate for [pkg]. Posted
     *  alongside the direct launch attempt in the poll loop: when Android
     *  blocks that background launch, this notification is what actually
     *  brings the gate to the foreground (heads-up when unlocked, full
     *  screen over the lock screen otherwise). */
    private fun showGateNotification(pkg: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(GATE_CHANNEL, "Detox gate", NotificationManager.IMPORTANCE_HIGH)
        )
        val intent = Intent(this, com.privacyhub.app.ui.detox.TollGateActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("packageName", pkg)
            putExtra("label", appLabel(pkg))
        }
        val pi = PendingIntent.getActivity(
            this, pkg.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(this, GATE_CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("${appLabel(pkg)} is blocked")
            .setContentText("Pass the toll to open it, or go back to your focus.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(GATE_NOTIF_ID, n)
    }

    private fun cancelGateNotification() {
        getSystemService(NotificationManager::class.java)?.cancel(GATE_NOTIF_ID)
    }

    private fun appLabel(pkg: String): String = try {
        val pm = packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), packageName
            )
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun buildNotification(text: String): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Detox guard", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle("FocusMap")
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
            private const val CHANNEL = "detox_guard"
                        private const val NOTIF_ID = 4301
                        private const val GATE_CHANNEL = "detox_gate"
                        private const val GATE_NOTIF_ID = 4302
            /** Sentinel meaning "no live profile asked for DND". */
            private const val NO_DND = -1L
            // Cadence: the foreground query is a binder IPC to system_server.
            // 1 s keeps launch latency invisible while halving CPU wakeups on
            // a 768 MHz device; the window must exceed it so an app that
            // resumed just before a tick is still seen.
            private const val POLL_MS = 1000L
            private const val POLL_WINDOW_MS = 2_500L
            private const val FOREGROUND_EVENT_WINDOW_MS = 60_000L
            private const val USAGE_STATS_WINDOW_MS = 24 * 60 * 60 * 1000L

        fun start(context: Context) {
            val i = Intent(context, DetoxPollService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
            else context.startService(i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DetoxPollService::class.java))
        }

        fun usageAccessSettingsIntent(): Intent =
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
