package com.redpandaium.doflow.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.redpandaium.doflow.DoFlowApplication
import com.redpandaium.doflow.MainActivity
import com.redpandaium.doflow.R
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.notif_reminder_channel
import com.redpandaium.doflow.resources.notif_reminder_title
import com.redpandaium.doflow.util.currentEpochMillis
import org.jetbrains.compose.resources.getString
import org.koin.core.context.GlobalContext
import java.util.concurrent.TimeUnit

class TaskReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        DoFlowApplication.ensureKoinStarted(applicationContext)
        ensureChannel(applicationContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val taskRepo = GlobalContext.get().get<TaskRepository>()
        val dueTasks = taskRepo.getTasksWithPendingReminders()
        val now = currentEpochMillis()
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val manager = NotificationManagerCompat.from(applicationContext)
        val channelTitle = runCatching { getString(Res.string.notif_reminder_title) }
            .getOrDefault("DoFlow Reminder")

        for (task in dueTasks) {
            val remAt = task.reminderAt ?: continue
            val key = "rem_${task.id}_$remAt"
            if (remAt <= now && remAt >= now - 3_600_000L && !prefs.getBoolean(key, false)) {
                val tapIntent = Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pending = PendingIntent.getActivity(
                    applicationContext,
                    task.id.hashCode(),
                    tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(channelTitle)
                    .setContentText(task.title)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pending)
                    .build()

                runCatching { manager.notify(task.id.hashCode(), notification) }
                prefs.edit().putBoolean(key, true).apply()
            }
        }
        return Result.success()
    }

    companion object {
        private const val CHANNEL_ID = "doflow_reminders"
        private const val PREFS_NAME = "doflow_notified_reminders"
        private const val PERIODIC_WORK = "doflow_periodic_reminders"
        private const val NEXT_WORK = "doflow_next_reminder"

        suspend fun ensureChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channelName = runCatching { getString(Res.string.notif_reminder_channel) }
                .getOrDefault("Task Reminders")
            val channel = NotificationChannel(
                CHANNEL_ID,
                channelName,
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        fun schedulePeriodicCheck(context: Context) {
            val periodic = PeriodicWorkRequestBuilder<TaskReminderWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                periodic
            )
        }

        fun scheduleNextReminder(context: Context, delayMillis: Long) {
            val clampedDelay = delayMillis.coerceIn(1_000L, 7 * 24 * 3_600_000L)
            val request = OneTimeWorkRequestBuilder<TaskReminderWorker>()
                .setInitialDelay(clampedDelay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                NEXT_WORK,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
