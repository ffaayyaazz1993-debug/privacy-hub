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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var enforcer: DetoxEnforcer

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
                    stopSelf()
                    return@onEach
                }
                val packages = mutableSetOf<String>()
                live.forEach { a -> packages += repo.blockedPackages(listOf(a.profileId)) }
                enforcer.setBlocked(packages)
                enforcer.refreshBlocked(activations, now, packages)
                val dndWanted = live.any { l ->
                    profiles.firstOrNull { it.id == l.profileId }?.dndEnabled == true
                }
                if (dndWanted) DndController.applyAll(this) else DndController.restore(this)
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
                        val fg = foregroundApp()
                        val pkg = fg?.first ?: return@withContext
                        val cls = fg.second
                        // Our own Toll Gate is the foreground activity: leave it
                        // alone, dismissing here would close it instantly.
                        val gateVisible = pkg == packageName && cls == TOLL_GATE_CLASS
                        if (gateVisible) {
                            Log.d("DetoxPoll", "gate visible pkg=$pkg")
                        } else {
                            val blocked = pkg in enforcer.blocked
                            val notEnforced = pkg == packageName ||
                                pkg.contains("launcher") ||
                                pkg.contains("systemui") ||
                                !blocked
                            if (notEnforced) {
                                // The blocked app is gone; drop any gate so
                                // FocusMap / launcher / allowed apps stay visible.
                                com.privacyhub.app.ui.detox
                                    .TollGateActivity.dismissIfShowing()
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
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("DetoxPoll", "poll error", e)
            }
            delay(POLL_MS)
        }
    }

    /** Foreground (package, activity-class) from the latest ACTIVITY_RESUMED. */
    private fun foregroundApp(): Pair<String, String>? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        if (!hasUsageAccess()) return null
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - POLL_WINDOW_MS, now) ?: return null
        val ev = UsageEvents.Event()
        var latestPkg: String? = null
        var latestCls: String? = null
        var latestTs = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            if (ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                if (ev.getTimeStamp() > latestTs) {
                    latestTs = ev.getTimeStamp()
                    latestPkg = ev.packageName
                    latestCls = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        (ev as? UsageEvents.ActivityEvent)?.className
                    } else null
                }
            }
        }
        return if (latestPkg == null) null else Pair(latestPkg, latestCls ?: "")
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
        private const val POLL_MS = 700L
        private const val POLL_WINDOW_MS = 3_000L
        private const val TOLL_GATE_CLASS =
            "com.privacyhub.app.ui.detox.TollGateActivity"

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
