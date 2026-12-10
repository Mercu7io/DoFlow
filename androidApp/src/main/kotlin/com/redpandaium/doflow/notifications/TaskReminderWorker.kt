package com.redpandaium.doflow.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.notif_reminder_channel
import com.redpandaium.doflow.resources.notif_reminder_title
import com.redpandaium.doflow.resources.notif_snooze_15m
import com.redpandaium.doflow.resources.notif_snooze_1h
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
        val snooze15Label = runCatching { getString(Res.string.notif_snooze_15m) }
            .getOrDefault("Snooze 15m")
        val snooze1hLabel = runCatching { getString(Res.string.notif_snooze_1h) }
            .getOrDefault("Snooze 1h")

        for (task in dueTasks) {
            val remAt = task.reminderAt ?: continue
            val key = "rem_${task.id}_$remAt"
            if (remAt <= now && remAt >= now - 3_600_000L && !prefs.getBoolean(key, false)) {
                val notifId = task.id.hashCode()
                val tapIntent = Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MainActivity.EXTRA_WIDGET_LIST_ID, task.projectId ?: SmartListType.TASKS.stableId)
                    putExtra(MainActivity.EXTRA_WIDGET_TASK_ID, task.id)
                    data = Uri.parse("doflow://reminder/open/${task.id}")
                }
                val pending = PendingIntent.getActivity(
                    applicationContext,
                    notifId,
                    tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val snooze15Intent = Intent(applicationContext, ReminderActionReceiver::class.java).apply {
                    action = ReminderActionReceiver.ACTION_SNOOZE_15M
                    putExtra(ReminderActionReceiver.EXTRA_TASK_ID, task.id)
                    putExtra(ReminderActionReceiver.EXTRA_NOTIF_ID, notifId)
                    data = Uri.parse("doflow://reminder/snooze/${task.id}/15m")
                }
                val pending15m = PendingIntent.getBroadcast(
                    applicationContext,
                    notifId * 31 + 1,
                    snooze15Intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val snooze1hIntent = Intent(applicationContext, ReminderActionReceiver::class.java).apply {
                    action = ReminderActionReceiver.ACTION_SNOOZE_1H
                    putExtra(ReminderActionReceiver.EXTRA_TASK_ID, task.id)
                    putExtra(ReminderActionReceiver.EXTRA_NOTIF_ID, notifId)
                    data = Uri.parse("doflow://reminder/snooze/${task.id}/1h")
                }
                val pending1h = PendingIntent.getBroadcast(
                    applicationContext,
                    notifId * 31 + 2,
                    snooze1hIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(channelTitle)
                    .setContentText(task.title)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pending)
                    .addAction(0, snooze15Label, pending15m)
                    .addAction(0, snooze1hLabel, pending1h)
                    .build()

                runCatching { manager.notify(notifId, notification) }
                prefs.edit().putBoolean(key, true).apply()
            }
        }
        pruneOldNotificationKeys(prefs, now)
        return Result.success()
    }

    private fun pruneOldNotificationKeys(prefs: android.content.SharedPreferences, nowMillis: Long) {
        val staleThreshold = nowMillis - 7L * 24L * 3_600_000L
        val toRemove = prefs.all.keys.filter { key ->
            val ts = key.substringAfterLast('_', "").toLongOrNull()
            ts != null && ts < staleThreshold
        }
        if (toRemove.isNotEmpty()) {
            prefs.edit().apply { toRemove.forEach(::remove) }.apply()
        }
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
