package com.privacyhub.app.detox

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Restores schedule alarms and re-applies active manual sources after reboot/update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        // The poller self-stops when no activation is live, so starting it
        // unconditionally after boot/update is safe and cheap.
        DetoxPollService.start(context)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { DetoxScheduler.scheduleAll(context) } catch (_: Exception) { } finally { pending.finish() }
        }
        // Planner task reminders do not survive reboot; re-arm them from the DB.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { com.privacyhub.app.ui.planner.TodoReminder.rescheduleAll(context) } catch (_: Exception) { }
        }
    }
}
