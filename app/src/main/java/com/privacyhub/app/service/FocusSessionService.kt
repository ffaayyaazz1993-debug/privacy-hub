package com.privacyhub.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.privacyhub.app.FocusMapApplication
import com.privacyhub.app.MainActivity
import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerType
import com.privacyhub.app.domain.pomodoro.TimerMath
import com.privacyhub.app.domain.pomodoro.FocusSessionManager
import com.privacyhub.app.domain.pomodoro.Pomodoro
import com.privacyhub.app.util.formatClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * One shared foreground service coordinates every concurrent timer. State lives in
 * Room; each timer gets a stable notification id and its own completion callback.
 */
class FocusSessionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private val repo get() = FocusMapApplication.instance.repository
    private val manager by lazy { FocusSessionManager(repo) }
    private val runnables = HashMap<Long, Runnable>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_SYNC
        val id = intent?.getLongExtra(EXTRA_ID, -1L) ?: -1L
        scope.launch { handle(action, id) }
        return START_STICKY
    }

    private suspend fun handle(action: String, id: Long) {
        // Legacy notifications/intents carry no id: fall back to the newest active timer.
        val target = if (id >= 0) repo.sessions.get(id) else manager.active()
        when (action) {
            ACTION_PAUSE -> target?.let { manager.pauseTimer(it.id) }
            ACTION_RESUME -> target?.let { manager.resumeTimer(it.id) }
            ACTION_RESTART -> target?.let { manager.resetTimer(it.id); manager.resumeTimer(it.id) }
            ACTION_SKIP -> target?.let { manager.skip(it) }
            ACTION_COMPLETE -> target?.let { manager.completeTimer(it.id, ranToEnd = false); afterComplete(it); return }
            ACTION_STOP -> { target?.let { stopOne(it.id) }; return }
        }
        sync()
    }

    private suspend fun stopOne(id: Long) {
        manager.stopTimer(id)
        cancelCompletion(id)
        getSystemService(NotificationManager::class.java).cancel(notifId(id))
        if (manager.activeTimers().isEmpty()) shutdown() else sync()
    }

    private suspend fun sync() {
        val timers = manager.activeTimers()
        if (timers.isEmpty()) { shutdown(); return }
        val first = timers.firstOrNull { it.status == SessionStatus.RUNNING } ?: timers.first()
        startForeground(FOREGROUND_NOTIF_ID, buildNotification(first))
        val nm = getSystemService(NotificationManager::class.java)
        timers.forEach { s ->
            if (s.id.toInt() != FOREGROUND_NOTIF_ID) nm.notify(notifId(s.id), buildNotification(s))
            scheduleFor(s)
        }
    }

    private fun scheduleFor(s: FocusSessionEntity) {
        cancelCompletion(s.id)
        if (s.status != SessionStatus.RUNNING) return
        val openEnded = s.timerType == TimerType.STOPWATCH || s.plannedDurationSeconds <= 0
        if (openEnded) return
        val rem = Pomodoro.remainingSeconds(s, System.currentTimeMillis())
        if (rem <= 0) { scope.launch { onTimerEnd(s.id) }; return }
        val r = Runnable { scope.launch { onTimerEnd(s.id) } }
        runnables[s.id] = r
        handler.postDelayed(r, rem * 1000)
    }

    private fun cancelCompletion(id: Long) {
        runnables.remove(id)?.let { handler.removeCallbacks(it) }
    }

    private suspend fun onTimerEnd(id: Long) {
        val s = repo.sessions.get(id) ?: return
        if (s.status != SessionStatus.RUNNING) return
        if (s.timerType == TimerType.STOPWATCH || s.plannedDurationSeconds <= 0) return
        val rem = Pomodoro.remainingSeconds(s, System.currentTimeMillis())
        if (rem > 0) { scheduleFor(s); return }
        manager.completeTimer(id, ranToEnd = true)
        afterComplete(s)
    }

    private suspend fun afterComplete(s: FocusSessionEntity) {
        notifyCompletion(s)
        cancelCompletion(s.id)
        getSystemService(NotificationManager::class.java).cancel(notifId(s.id))
        // A Pomodoro timer and any profile-owned focus timer (the Focus profile
        // screen) both roll into their break, so the focus → short break →
        // focus cycle works from a profile without touching the mode selector.
        val rollsIntoBreak = s.type == SessionType.FOCUS &&
            (s.timerType == TimerType.POMODORO || s.profileId != 0L)
        if (rollsIntoBreak) {
            manager.startFollowingBreak(s); sync()
        } else if (manager.activeTimers().isEmpty()) shutdown() else sync()
    }

    private fun shutdown() {
        runnables.values.forEach { handler.removeCallbacks(it) }
        runnables.clear()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private suspend fun buildNotification(s: FocusSessionEntity): Notification {
        val node = repo.nodes.get(s.nodeId)
        val project = repo.projects.get(s.projectId)
        val mode = TimerMath.label(s.timerType)
        val kind = when (s.type) {
            SessionType.FOCUS -> mode
            SessionType.SHORT_BREAK -> "Short break"
            SessionType.LONG_BREAK -> "Long break"
        }
        val name = s.name.ifBlank { node?.title ?: "" }
        val title = if (s.type == SessionType.FOCUS) "$kind · $name" else kind
        val now = System.currentTimeMillis()
        val rem = Pomodoro.remainingSeconds(s, now)
        val openEnded = s.timerType == TimerType.STOPWATCH || s.plannedDurationSeconds <= 0
        val shown = if (openEnded) TimerMath.elapsedSeconds(s, now) else rem
        val builder = Notification.Builder(this, FocusMapApplication.CHANNEL_FOCUS)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle(title)
            .setContentText(project?.title ?: "")
            .setOngoing(true)
            .setGroup(GROUP_TIMERS)
            .setContentIntent(activityIntent())
        if (s.status == SessionStatus.RUNNING) {
            if (openEnded) builder.setContentText("${TimerMath.displayHms(shown)} · ${project?.title ?: ""}")
            else {
                builder.setWhen(now + rem * 1000).setUsesChronometer(true)
                if (Build.VERSION.SDK_INT >= 24) builder.setChronometerCountDown(true)
            }
            builder.addAction(android.R.drawable.ic_media_pause, "Pause", actionIntent(ACTION_PAUSE, s.id))
        } else {
            builder.setContentText("Paused · ${if (openEnded) TimerMath.displayHms(shown) else formatClock(rem) + " left"} · ${project?.title ?: ""}")
            builder.addAction(android.R.drawable.ic_media_play, "Resume", actionIntent(ACTION_RESUME, s.id))
        }
        builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", actionIntent(ACTION_STOP, s.id))
        return builder.build()
    }

    private fun notifyCompletion(s: FocusSessionEntity) {
        val kind = if (s.type == SessionType.FOCUS) "Timer complete" else "Break over"
        val n = Notification.Builder(this, FocusMapApplication.CHANNEL_COMPLETE)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(kind)
            .setContentText("${s.name.ifBlank { TimerMath.label(s.timerType) }} finished.")
            .setContentIntent(activityIntent())
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(notifId(s.id) + 1, n)
    }

    private fun actionIntent(action: String, id: Long = -1L): PendingIntent {
        val intent = Intent(this, FocusSessionService::class.java).setAction(action)
        if (id >= 0) intent.putExtra(EXTRA_ID, id)
        return PendingIntent.getService(this, (action + id).hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    private fun activityIntent(): PendingIntent =
        PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    override fun onDestroy() {
        scope.cancel(); runnables.values.forEach { handler.removeCallbacks(it) }; runnables.clear()
        super.onDestroy()
    }

    companion object {
        const val ACTION_SYNC = "com.privacyhub.app.focus.SYNC"
        const val ACTION_PAUSE = "com.privacyhub.app.focus.PAUSE"
        const val ACTION_RESUME = "com.privacyhub.app.focus.RESUME"
        const val ACTION_RESTART = "com.privacyhub.app.focus.RESTART"
        const val ACTION_SKIP = "com.privacyhub.app.focus.SKIP"
        const val ACTION_COMPLETE = "com.privacyhub.app.focus.COMPLETE"
        const val ACTION_STOP = "com.privacyhub.app.focus.STOP"
        const val EXTRA_ID = "com.privacyhub.app.focus.TIMER_ID"
        private const val FOREGROUND_NOTIF_ID = 43
        private const val GROUP_TIMERS = "timers"

        fun notifId(timerId: Long): Int = 1000 + (timerId % 9000).toInt()

        fun send(context: Context, action: String, id: Long = -1L) {
            val i = Intent(context, FocusSessionService::class.java).setAction(action)
            if (id >= 0) i.putExtra(EXTRA_ID, id)
            context.startService(i)
        }
        fun start(context: Context) = send(context, ACTION_SYNC)
    }
}
