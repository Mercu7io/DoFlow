package com.redpandaium.doflow

import android.app.Application
import android.content.Context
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
import com.redpandaium.doflow.widget.DoFlowGlanceWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
        observeTasksForWidgetRefresh()
    }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun observeTasksForWidgetRefresh() {
        val taskRepo = GlobalContext.get().get<com.redpandaium.doflow.data.repository.TaskRepository>()
        appScope.launch {
            taskRepo.observeAnyChangeSignal().debounce(400L).collect {
                runCatching { DoFlowGlanceWidget().updateAll(this@DoFlowApplication) }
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
