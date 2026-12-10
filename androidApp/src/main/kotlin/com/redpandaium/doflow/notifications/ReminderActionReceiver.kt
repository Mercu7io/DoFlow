package com.redpandaium.doflow.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.redpandaium.doflow.DoFlowApplication
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.util.currentEpochMillis
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, taskId.hashCode())
        val snoozeMs = when (intent.action) {
            ACTION_SNOOZE_15M -> 15L * 60_000L
            ACTION_SNOOZE_1H -> 60L * 60_000L
            else -> return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        thread(isDaemon = true) {
            try {
                DoFlowApplication.ensureKoinStarted(appContext)
                val taskRepo = GlobalContext.get().get<TaskRepository>()
                val nextAt = currentEpochMillis() + snoozeMs
                runBlocking {
                    taskRepo.snoozeTaskReminder(taskId, nextAt)
                    DoFlowApplication.refreshWidgetsSuspend(appContext)
                }
                TaskReminderWorker.scheduleNextReminder(appContext, snoozeMs)
                NotificationManagerCompat.from(appContext).cancel(notifId)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SNOOZE_15M = "com.redpandaium.doflow.ACTION_SNOOZE_15M"
        const val ACTION_SNOOZE_1H = "com.redpandaium.doflow.ACTION_SNOOZE_1H"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }
}
