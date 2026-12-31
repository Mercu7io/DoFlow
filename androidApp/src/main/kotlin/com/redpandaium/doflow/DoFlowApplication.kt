package com.redpandaium.doflow

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.SyncQueueRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.model.BackgroundSyncLevel
import com.redpandaium.doflow.di.initDoFlowKoin
import com.redpandaium.doflow.notifications.TaskReminderWorker
import com.redpandaium.doflow.util.currentEpochMillis
import com.redpandaium.doflow.wear.PhoneWearBridge
import com.redpandaium.doflow.widget.DoFlowGlanceWidget
import com.redpandaium.doflow.widget.WidgetConfigStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import java.util.concurrent.TimeUnit

class DoFlowApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ensureKoinStarted(this)
        observeBackgroundSyncSettings()
        TaskReminderWorker.schedulePeriodicCheck(this)
        appScope.launch {
            runCatching { TaskReminderWorker.ensureChannel(this@DoFlowApplication) }
            runCatching { TaskReminderWorker.deliverDueRemindersAndReschedule(this@DoFlowApplication) }
        }
        observeTasksForWidgetRefresh()
        observeNetworkConnectivity()
        observeCompanionSyncToWatch()
    }

    private fun observeBackgroundSyncSettings() {
        val koin = GlobalContext.getOrNull() ?: return
        val settingsRepo = koin.get<SettingsRepository>()
        appScope.launch {
            settingsRepo.observeSettings()
                .map { Triple(it.backgroundSyncLevel, it.periodicSyncIntervalMinutes, it.syncWifiOnly) }
                .distinctUntilChanged()
                .collect { (level, intervalMin, wifiOnly) ->
                    rescheduleBackgroundSync(this@DoFlowApplication, level, intervalMin, wifiOnly)
                }
        }
        appScope.launch {
            settingsRepo.observeSettings()
                .map { it.appLockEnabled to it.appLockHideWidgets }
                .distinctUntilChanged()
                .collect {
                    WidgetConfigStore.notifyChanged()
                    runCatching { DoFlowGlanceWidget().updateAll(this@DoFlowApplication) }
                    refreshCalendarAndScheduleWidgetsSuspend(this@DoFlowApplication)
                }
        }
    }

    private fun observeCompanionSyncToWatch() {
        val koin = GlobalContext.getOrNull() ?: return
        val authRepo = koin.get<com.redpandaium.doflow.data.repository.AuthRepository>()
        val e2eeRepo = koin.get<com.redpandaium.doflow.data.repository.E2eeRepository>()
        appScope.launch {
            var hadActiveSession = false
            combine(authRepo.session, e2eeRepo.state) { session, e2ee ->
                session to e2ee.isUnlocked
            }.collect { (session, _) ->
                if (session != null) {
                    hadActiveSession = true
                    val payload = authRepo.exportWearCompanionPayload()
                    if (payload != null) {
                        PhoneWearBridge.pushAuthPayload(this@DoFlowApplication, payload)
                    }
                } else if (hadActiveSession) {
                    hadActiveSession = false
                    PhoneWearBridge.pushAuthClear(this@DoFlowApplication)
                }
            }
        }
    }

    private fun observeNetworkConnectivity() {
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    appScope.launch {
                        val koin = GlobalContext.getOrNull() ?: return@launch
                        val auth = koin.get<com.redpandaium.doflow.data.repository.AuthRepository>()
                        val settingsRepo = koin.get<SettingsRepository>()
                        val sync = koin.get<DeltaSyncEngine>()
                        val settings = settingsRepo.getSettings()
                        if (settings.backgroundSyncLevel == BackgroundSyncLevel.OFF) return@launch
                        if (settings.syncWifiOnly && cm.isActiveNetworkMetered) return@launch
                        if (auth.session.value != null) {
                            runCatching { sync.syncNow(forceFullResync = false, reconcileSnapshot = false) }
                        }
                    }
                }
            })
        }
    }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun observeTasksForWidgetRefresh() {
        val taskRepo = GlobalContext.get().get<com.redpandaium.doflow.data.repository.TaskRepository>()
        appScope.launch {
            taskRepo.observeAnyChangeSignal().debounce(50L).collect {
                val elapsed = currentEpochMillis() - lastDirectWidgetUpdateAtMs.get()
                if (elapsed !in 0L..350L) {
                    WidgetConfigStore.notifyChanged()
                    runCatching { DoFlowGlanceWidget().updateAll(this@DoFlowApplication) }
                    refreshCalendarAndScheduleWidgetsSuspend(this@DoFlowApplication)
                }
                runCatching {
                    TaskReminderWorker.scheduleNextFromDatabase(this@DoFlowApplication)
                }
            }
        }
    }

    companion object {
        private const val SYNC_WORK_NAME = "doflow_periodic_delta_sync"
        private const val FLUSH_WORK_NAME = "doflow_pending_sync_flush"

        fun rescheduleBackgroundSync(
            context: Context,
            level: BackgroundSyncLevel,
            periodicIntervalMinutes: Int,
            wifiOnly: Boolean
        ) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (level == BackgroundSyncLevel.OFF) {
                wm.cancelUniqueWork(SYNC_WORK_NAME)
                return
            }
            val intervalMinutes = when (level) {
                BackgroundSyncLevel.OFF -> return
                BackgroundSyncLevel.BATTERY_SAVER -> periodicIntervalMinutes.coerceAtLeast(15).toLong()
                BackgroundSyncLevel.BALANCED, BackgroundSyncLevel.RESPONSIVE -> 15L
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(level != BackgroundSyncLevel.RESPONSIVE)
                .build()
            val request = PeriodicWorkRequestBuilder<DeltaSyncWorker>(intervalMinutes, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                SYNC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun enqueuePendingFlushIfNeeded(context: Context) {
            val appCtx = context.applicationContext
            (appCtx as? DoFlowApplication)?.appScope?.launch {
                val koin = GlobalContext.getOrNull() ?: return@launch
                val settings = koin.get<SettingsRepository>().getSettings()
                if (settings.backgroundSyncLevel == BackgroundSyncLevel.OFF) return@launch
                val auth = koin.get<com.redpandaium.doflow.data.repository.AuthRepository>()
                if (auth.session.value == null) return@launch
                val pending = koin.get<SyncQueueRepository>().getPendingMutations()
                if (pending.isEmpty()) return@launch
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(if (settings.syncWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build()
                val req = OneTimeWorkRequestBuilder<DeltaSyncWorker>()
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(appCtx).enqueueUniqueWork(
                    FLUSH_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    req
                )
            }
        }

        fun ensureKoinStarted(context: Context) {
            if (GlobalContext.getOrNull() == null) {
                initDoFlowKoin {
                    androidContext(context.applicationContext)
                }
            }
        }

        private val lastDirectWidgetUpdateAtMs = java.util.concurrent.atomic.AtomicLong(0L)

        fun markDirectWidgetRefresh() {
            lastDirectWidgetUpdateAtMs.set(currentEpochMillis())
        }

        fun refreshCalendarAndScheduleWidgetsAsync(
            context: Context,
            excludeListGlanceId: androidx.glance.GlanceId? = null,
            excludeScheduleGlanceId: androidx.glance.GlanceId? = null
        ) {
            val appCtx = context.applicationContext
            (appCtx as? DoFlowApplication)?.appScope?.launch {
                val mgr = runCatching { GlanceAppWidgetManager(appCtx) }.getOrNull()
                if (excludeListGlanceId != null && mgr != null) {
                    runCatching {
                        val listIds = mgr.getGlanceIds(DoFlowGlanceWidget::class.java)
                        for (gid in listIds) {
                            if (gid != excludeListGlanceId) {
                                runCatching { DoFlowGlanceWidget().update(appCtx, gid) }
                            }
                        }
                    }
                }
                if (excludeScheduleGlanceId != null && mgr != null) {
                    runCatching { DoFlowGlanceWidget().updateAll(appCtx) }
                    runCatching { com.redpandaium.doflow.widget.DoFlowCalendarWidget().updateAll(appCtx) }
                    runCatching {
                        val scheduleIds = mgr.getGlanceIds(com.redpandaium.doflow.widget.DoFlowScheduleWidget::class.java)
                        for (gid in scheduleIds) {
                            if (gid != excludeScheduleGlanceId) {
                                runCatching { com.redpandaium.doflow.widget.DoFlowScheduleWidget().update(appCtx, gid) }
                            }
                        }
                    }
                } else {
                    refreshCalendarAndScheduleWidgetsSuspend(appCtx)
                }
            }
        }

        suspend fun refreshCalendarAndScheduleWidgetsSuspend(appCtx: Context) {
            runCatching { com.redpandaium.doflow.widget.DoFlowCalendarWidget().updateAll(appCtx) }
            runCatching { com.redpandaium.doflow.widget.DoFlowScheduleWidget().updateAll(appCtx) }
        }

        fun refreshWidgetsAsync(context: Context, appWidgetId: Int = -1) {
            val appCtx = context.applicationContext
            markDirectWidgetRefresh()
            WidgetConfigStore.notifyChanged()
            (appCtx as? DoFlowApplication)?.appScope?.launch {
                refreshWidgetsSuspend(appCtx, appWidgetId)
            }
        }

        suspend fun refreshWidgetsSuspend(context: Context, appWidgetId: Int = -1) {
            val appCtx = context.applicationContext
            markDirectWidgetRefresh()
            WidgetConfigStore.notifyChanged()
            val updatedSpecific = if (appWidgetId >= 0) {
                runCatching {
                    val glanceId = GlanceAppWidgetManager(appCtx).getGlanceIdBy(appWidgetId)
                    DoFlowGlanceWidget().update(appCtx, glanceId)
                    true
                }.getOrDefault(false)
            } else {
                false
            }
            if (!updatedSpecific) {
                runCatching { DoFlowGlanceWidget().updateAll(appCtx) }
            }
            refreshCalendarAndScheduleWidgetsSuspend(appCtx)
        }
    }
}

class DeltaSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        DoFlowApplication.ensureKoinStarted(applicationContext)
        val settingsRepo = GlobalContext.get().get<SettingsRepository>()
        if (settingsRepo.getSettings().backgroundSyncLevel == BackgroundSyncLevel.OFF) {
            return Result.success()
        }
        val syncEngine = GlobalContext.get().get<DeltaSyncEngine>()
        val ok = syncEngine.syncNow(forceFullResync = false)
        WidgetConfigStore.notifyChanged()
        runCatching { DoFlowGlanceWidget().updateAll(applicationContext) }
        DoFlowApplication.refreshCalendarAndScheduleWidgetsSuspend(applicationContext)
        runCatching { TaskReminderWorker.deliverDueRemindersAndReschedule(applicationContext) }
        return if (ok) Result.success() else Result.retry()
    }
}
