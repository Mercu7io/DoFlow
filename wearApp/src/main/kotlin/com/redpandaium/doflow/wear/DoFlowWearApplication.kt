package com.redpandaium.doflow.wear

import android.app.Application
import android.content.ComponentName
import android.content.Context
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.E2eeRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.di.initDoFlowKoin
import com.redpandaium.doflow.wear.complication.DoFlowComplicationService
import com.redpandaium.doflow.wear.datalayer.WearCompanionClient
import com.redpandaium.doflow.wear.tile.DoFlowTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import java.util.concurrent.TimeUnit

class DoFlowWearApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ensureKoinStarted(this)
        bootstrapSessionAndCompanion()
        observeTasksForWearSurfaces()
        schedulePeriodicSync()
    }

    private fun bootstrapSessionAndCompanion() {
        val koin = GlobalContext.getOrNull() ?: return
        appScope.launch {
            val authRepo = koin.get<AuthRepository>()
            authRepo.initialize()
            koin.get<E2eeRepository>().initializeFromStore()
            WearCompanionClient.pullLatestFromDataLayer(this@DoFlowWearApplication)
            if (authRepo.session.value == null) {
                WearCompanionClient.requestAuthFromPhone(this@DoFlowWearApplication)
            } else {
                runCatching { koin.get<DeltaSyncEngine>().syncNow(forceFullResync = false) }
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun observeTasksForWearSurfaces() {
        val koin = GlobalContext.getOrNull() ?: return
        val taskRepo = koin.get<TaskRepository>()
        appScope.launch {
            taskRepo.observeAnyChangeSignal().debounce(400L).collect {
                requestWearSurfacesUpdate(this@DoFlowWearApplication)
            }
        }
    }

    private fun schedulePeriodicSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<WearDeltaSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            WEAR_SYNC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    companion object {
        private const val WEAR_SYNC_WORK = "doflow_wear_periodic_sync"

        fun ensureKoinStarted(context: Context) {
            if (GlobalContext.getOrNull() == null) {
                initDoFlowKoin {
                    androidContext(context.applicationContext)
                }
            }
        }

        fun requestWearSurfacesUpdate(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                TileService.getUpdater(appCtx).requestUpdate(DoFlowTileService::class.java)
            }
            runCatching {
                ComplicationDataSourceUpdateRequester.create(
                    appCtx,
                    ComponentName(appCtx, DoFlowComplicationService::class.java)
                ).requestUpdateAll()
            }
        }
    }
}

class WearDeltaSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        DoFlowWearApplication.ensureKoinStarted(applicationContext)
        val koin = GlobalContext.getOrNull() ?: return Result.retry()
        val authRepo = koin.get<AuthRepository>()
        if (authRepo.session.value == null) {
            WearCompanionClient.pullLatestFromDataLayer(applicationContext)
        }
        val ok = koin.get<DeltaSyncEngine>().syncNow(forceFullResync = false)
        DoFlowWearApplication.requestWearSurfacesUpdate(applicationContext)
        return if (ok) Result.success() else Result.retry()
    }
}
