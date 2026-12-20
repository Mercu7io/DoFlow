package com.redpandaium.doflow.notifications

import android.Manifest
import android.app.AlarmManager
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
        deliverDueRemindersAndReschedule(applicationContext)
        return Result.success()
    }

    companion object {
        private const val CHANNEL_ID = "doflow_reminders"
        private const val PREFS_NAME = "doflow_notified_reminders"
        private const val PERIODIC_WORK = "doflow_periodic_reminders"
        private const val NEXT_WORK = "doflow_next_reminder"
        private const val ALARM_REQUEST_CODE = 4201
        private const val LATE_WINDOW_MS = 24L * 3_600_000L

        suspend fun deliverDueRemindersAndReschedule(context: Context) {
            val appCtx = context.applicationContext
            DoFlowApplication.ensureKoinStarted(appCtx)
            ensureChannel(appCtx)

            val canPost = (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(appCtx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
                NotificationManagerCompat.from(appCtx).areNotificationsEnabled()

            val taskRepo = GlobalContext.get().get<TaskRepository>()
            val dueTasks = runCatching { taskRepo.getTasksWithPendingReminders() }.getOrDefault(emptyList())
            val now = currentEpochMillis()
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val manager = NotificationManagerCompat.from(appCtx)

            if (canPost) {
                val channelTitle = runCatching { getString(Res.string.notif_reminder_title) }
                    .getOrDefault("DoFlow Reminder")
                val snooze15Label = runCatching { getString(Res.string.notif_snooze_15m) }
                    .getOrDefault("Snooze 15m")
                val snooze1hLabel = runCatching { getString(Res.string.notif_snooze_1h) }
                    .getOrDefault("Snooze 1h")

                for (task in dueTasks) {
                    val remAt = task.reminderAt ?: continue
                    val key = "rem_${task.id}_$remAt"
                    if (remAt <= now && remAt >= now - LATE_WINDOW_MS && !prefs.getBoolean(key, false)) {
                        val notifId = task.id.hashCode() and 0x7FFFFFFF
                        val tapIntent = Intent(appCtx, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra(MainActivity.EXTRA_WIDGET_LIST_ID, task.projectId ?: SmartListType.TASKS.stableId)
                            putExtra(MainActivity.EXTRA_WIDGET_TASK_ID, task.id)
                            data = Uri.parse("doflow://reminder/open/${task.id}")
                        }
                        val pending = PendingIntent.getActivity(
                            appCtx,
                            notifId,
                            tapIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        val snooze15Intent = Intent(appCtx, ReminderActionReceiver::class.java).apply {
                            action = ReminderActionReceiver.ACTION_SNOOZE_15M
                            putExtra(ReminderActionReceiver.EXTRA_TASK_ID, task.id)
                            putExtra(ReminderActionReceiver.EXTRA_NOTIF_ID, notifId)
                            data = Uri.parse("doflow://reminder/snooze/${task.id}/15m")
                        }
                        val pending15m = PendingIntent.getBroadcast(
                            appCtx,
                            ((notifId * 31) + 1) and 0x7FFFFFFF,
                            snooze15Intent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        val snooze1hIntent = Intent(appCtx, ReminderActionReceiver::class.java).apply {
                            action = ReminderActionReceiver.ACTION_SNOOZE_1H
                            putExtra(ReminderActionReceiver.EXTRA_TASK_ID, task.id)
                            putExtra(ReminderActionReceiver.EXTRA_NOTIF_ID, notifId)
                            data = Uri.parse("doflow://reminder/snooze/${task.id}/1h")
                        }
                        val pending1h = PendingIntent.getBroadcast(
                            appCtx,
                            ((notifId * 31) + 2) and 0x7FFFFFFF,
                            snooze1hIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        val notification = NotificationCompat.Builder(appCtx, CHANNEL_ID)
                            .setSmallIcon(R.drawable.ic_stat_reminder)
                            .setContentTitle(channelTitle)
                            .setContentText(task.title)
                            .setStyle(NotificationCompat.BigTextStyle().bigText(task.title))
                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                            .setCategory(NotificationCompat.CATEGORY_REMINDER)
                            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                            .setDefaults(NotificationCompat.DEFAULT_ALL)
                            .setAutoCancel(true)
                            .setContentIntent(pending)
                            .addAction(0, snooze15Label, pending15m)
                            .addAction(0, snooze1hLabel, pending1h)
                            .build()

                        val notified = runCatching {
                            manager.notify(notifId, notification)
                            true
                        }.getOrDefault(false)
                        if (notified) {
                            prefs.edit().putBoolean(key, true).apply()
                        }
                    }
                }
            }

            pruneOldNotificationKeys(prefs, now)
            scheduleNextFromList(appCtx, dueTasks, prefs, now)
        }

        suspend fun scheduleNextFromDatabase(context: Context) {
            val appCtx = context.applicationContext
            DoFlowApplication.ensureKoinStarted(appCtx)
            val taskRepo = GlobalContext.get().get<TaskRepository>()
            val now = currentEpochMillis()
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val dueTasks = runCatching { taskRepo.getTasksWithPendingReminders() }.getOrDefault(emptyList())
            scheduleNextFromList(appCtx, dueTasks, prefs, now)
        }

        private fun scheduleNextFromList(
            context: Context,
            dueTasks: List<com.redpandaium.doflow.domain.model.TaskItem>,
            prefs: android.content.SharedPreferences,
            now: Long
        ) {
            val nextRemAt = dueTasks
                .mapNotNull { task ->
                    val remAt = task.reminderAt ?: return@mapNotNull null
                    val key = "rem_${task.id}_$remAt"
                    if (!prefs.getBoolean(key, false) && remAt >= now - LATE_WINDOW_MS) remAt else null
                }
                .minOrNull()

            if (nextRemAt != null) {
                scheduleNextReminder(context, (nextRemAt - now).coerceAtLeast(1_000L))
            } else {
                cancelScheduledReminder(context)
            }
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

        suspend fun ensureChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channelName = runCatching { getString(Res.string.notif_reminder_channel) }
                .getOrDefault("Task Reminders")
            val channel = NotificationChannel(
                CHANNEL_ID,
                channelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }

        fun schedulePeriodicCheck(context: Context) {
            val periodic = PeriodicWorkRequestBuilder<TaskReminderWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                periodic
            )
        }

        fun scheduleNextReminder(context: Context, delayMillis: Long) {
            val appCtx = context.applicationContext
            val clampedDelay = delayMillis.coerceIn(1_000L, 30L * 24L * 3_600_000L)
            val triggerAt = System.currentTimeMillis() + clampedDelay

            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (alarmManager != null) {
                val pending = alarmPendingIntent(appCtx)
                val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    alarmManager.canScheduleExactAlarms()
                } else {
                    true
                }
                runCatching {
                    if (canExact) {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                    } else {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                    }
                }.onFailure {
                    runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending) }
                }
            }

            // Keep WorkManager fallback in case OEM power management delays the alarm.
            val wmDelay = clampedDelay.coerceAtMost(7L * 24L * 3_600_000L)
            val request = OneTimeWorkRequestBuilder<TaskReminderWorker>()
                .setInitialDelay(wmDelay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(appCtx).enqueueUniqueWork(
                NEXT_WORK,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancelScheduledReminder(context: Context) {
            val appCtx = context.applicationContext
            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            alarmManager?.cancel(alarmPendingIntent(appCtx))
            WorkManager.getInstance(appCtx).cancelUniqueWork(NEXT_WORK)
        }

        private fun alarmPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                action = ReminderAlarmReceiver.ACTION_FIRE_REMINDER
            }
            return PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
