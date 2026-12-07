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

    override fun onCreate() {
        super.onCreate()
        enforcer = DetoxEnforcer(this)
        startForeground(NOTIF_ID, buildNotification("Focus guard active"))
        val repo = FocusMapApplication.instance.repository
        combine(repo.observeActivations(), repo.observeProfiles()) { a, p -> a to p }
            .onEach { (activations, profiles) ->
                val now = System.currentTimeMillis()
                val live = DetoxCoordinator.liveSources(activations, now)
                enforcer.setLiveCount(live.size)
                if (live.isEmpty()) {
                                    Log.d("DetoxPoll", "no live activation -> stopping")
                                    cancelGateNotification()
                                    stopSelf()
                                    return@onEach
                                }
                val packages = mutableSetOf<String>()
                live.forEach { a -> packages += repo.blockedPackages(listOf(a.profileId)) }
                enforcer.setBlocked(packages)
                enforcer.refreshBlocked(activations, now, packages)

                val dndSource = live.firstOrNull { l ->
                    profiles.firstOrNull { it.id == l.profileId }?.dndEnabled == true
                }?.profileId ?: NO_DND
                // Apply DND only when the answer actually changes: every flow
                // emission otherwise costs two NotificationManager binder calls.
                if (dndSource != dndAppliedFor) {
                    if (dndSource == NO_DND) DndController.restore(this)
                    else DndController.applyAll(this)
                    dndAppliedFor = dndSource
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
                        if (enforcer.liveCount > 0 && enforcer.blocked.isNotEmpty()) {
                            val pkg = foregroundPackage() ?: return@withContext
                            val blocked = pkg in enforcer.blocked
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

        /** Foreground package from the most recent ACTIVITY_RESUMED usage event. */
        private fun foregroundPackage(): String? {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return null
            if (!hasUsageAccess()) return null
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - POLL_WINDOW_MS, now) ?: return null
            val ev = UsageEvents.Event()
            var latest: String? = null
            var latestTs = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                if (ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    if (ev.getTimeStamp() > latestTs) {
                        latestTs = ev.getTimeStamp()
                        latest = ev.packageName
                    }
                }
            }
            return latest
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
