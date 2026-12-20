package com.redpandaium.doflow.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.runBlocking
import kotlin.concurrent.thread

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE_REMINDER) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        thread(isDaemon = true) {
            try {
                runBlocking {
                    TaskReminderWorker.deliverDueRemindersAndReschedule(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE_REMINDER = "com.redpandaium.doflow.ACTION_FIRE_REMINDER"
    }
}
