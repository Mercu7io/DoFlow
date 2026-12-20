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
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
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
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import java.util.concurrent.TimeUnit

class DoFlowApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ensureKoinStarted(this)
        scheduleBackgroundSync()
        TaskReminderWorker.schedulePeriodicCheck(this)
        appScope.launch {
            runCatching { TaskReminderWorker.ensureChannel(this@DoFlowApplication) }
            runCatching { TaskReminderWorker.deliverDueRemindersAndReschedule(this@DoFlowApplication) }
        }
        observeTasksForWidgetRefresh()
        observeNetworkConnectivity()
        observeCompanionSyncToWatch()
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
                        val sync = koin.get<DeltaSyncEngine>()
                        if (auth.session.value != null) {
                            runCatching { sync.syncNow(forceFullResync = false, reconcileSnapshot = true) }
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

    private fun scheduleBackgroundSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<DeltaSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    companion object {
        private const val SYNC_WORK_NAME = "doflow_periodic_delta_sync"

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
        val syncEngine = GlobalContext.get().get<DeltaSyncEngine>()
        val ok = syncEngine.syncNow(forceFullResync = false)
        WidgetConfigStore.notifyChanged()
        runCatching { DoFlowGlanceWidget().updateAll(applicationContext) }
        DoFlowApplication.refreshCalendarAndScheduleWidgetsSuspend(applicationContext)
        return if (ok) Result.success() else Result.retry()
    }
}
