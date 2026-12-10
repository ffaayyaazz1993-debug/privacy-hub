package com.privacyhub.app.ui.planner

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.launch
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.privacyhub.app.FocusMapApplication
import com.privacyhub.app.MainActivity

/**
 * Deadline reminders for planner tasks. One inexact alarm per task, keyed by
 * the task id, fires at (deadline - reminderMinutes) and posts a notification.
 * Alarms are re-armed after reboot through [rescheduleAll].
 */
object TodoReminder {
    private const val CHANNEL = "todo_reminder"
    private const val REQUEST_BASE = 20000

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Task reminders",
                NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun pendingIntent(context: Context, todoId: Long, title: String): PendingIntent {
        val intent = Intent(context, TodoReminderReceiver::class.java)
            .putExtra("todoId", todoId)
            .putExtra("title", title)
        return PendingIntent.getBroadcast(context, (REQUEST_BASE + todoId.toInt()) and 0x0000FFFF,
            intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Arms (or replaces) the reminder for one task. triggerAt is the fire time. */
    fun schedule(context: Context, todoId: Long, title: String, triggerAt: Long) {
        if (triggerAt <= System.currentTimeMillis()) return
        ensureChannel(context)
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt,
            pendingIntent(context, todoId, title))
    }

    fun cancel(context: Context, todoId: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pendingIntent(context, todoId, ""))
    }

    /** Re-arms reminders for every task that still has one; called after boot. */
    fun rescheduleAll(context: Context) {
        val app = context.applicationContext as? FocusMapApplication ?: return
        val repo = app.repository
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() +
            kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                val todos = repo.todos.getAll()
                val now = System.currentTimeMillis()
                todos.forEach { t ->
                    val deadline = t.deadlineAt
                    val minutes = t.reminderMinutes
                    if (deadline != null && minutes > 0 && !t.done) {
                        val trigger = deadline - minutes * 60_000L
                        if (trigger > now) schedule(context, t.id, t.title, trigger)
                        else cancel(context, t.id)
                    } else if (deadline == null || minutes <= 0) {
                        cancel(context, t.id)
                    }
                }
            } catch (_: Exception) { }
        }
    }
}

class TodoReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "Task"
        TodoReminder.ensureChannel(context)
        if (TodoReminder.canPost(context) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            val open = PendingIntent.getActivity(context, (20000 + (intent.getLongExtra("todoId", 0L)).toInt()) and 0x0000FFFF,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notifyId = (20000 + intent.getLongExtra("todoId", 0L).toInt()) and 0x0000FFFF
            NotificationCompat.Builder(context, "todo_reminder")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Task due")
                .setContentText(title)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build().let { NotificationManagerCompat.from(context).notify(notifyId, it) }
        }
    }
}