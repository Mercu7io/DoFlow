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
            taskRepo.observeAnyChangeSignal().debounce(400L).collect {
                WidgetConfigStore.notifyChanged()
                runCatching { DoFlowGlanceWidget().updateAll(this@DoFlowApplication) }
                val upcoming = runCatching {
                    taskRepo.getTasksWithPendingReminders()
                        .mapNotNull { it.reminderAt }
                        .filter { it >= currentEpochMillis() - 60_000L }
                        .minOrNull()
                }.getOrNull()
                if (upcoming != null) {
                    TaskReminderWorker.scheduleNextReminder(
                        this@DoFlowApplication,
                        (upcoming - currentEpochMillis()).coerceAtLeast(1_000L)
                    )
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

        fun refreshWidgetsAsync(context: Context, appWidgetId: Int = -1) {
            val appCtx = context.applicationContext
            WidgetConfigStore.notifyChanged()
            (appCtx as? DoFlowApplication)?.appScope?.launch {
                refreshWidgetsSuspend(appCtx, appWidgetId)
            }
        }

        suspend fun refreshWidgetsSuspend(context: Context, appWidgetId: Int = -1) {
            val appCtx = context.applicationContext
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
        runCatching { DoFlowGlanceWidget().updateAll(applicationContext) }
        return if (ok) Result.success() else Result.retry()
    }
}
