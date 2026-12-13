package com.redpandaium.doflow.wear.datalayer

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.CacheMaintenanceRepository
import com.redpandaium.doflow.data.repository.DebugLogRepository
import com.redpandaium.doflow.data.repository.E2eeRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.data.sync.WearCompanionAuthPayload
import com.redpandaium.doflow.data.sync.WearCompanionProtocol
import com.redpandaium.doflow.wear.DoFlowWearApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.koin.core.context.GlobalContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object WearCompanionClient {

    suspend fun isPhoneConnected(context: Context): Boolean = runCatching {
        Wearable.getNodeClient(context.applicationContext).connectedNodes.awaitResult().isNotEmpty()
    }.getOrDefault(false)

    suspend fun requestAuthFromPhone(context: Context) {
        sendMessageToNodes(context.applicationContext, WearCompanionProtocol.PATH_AUTH_REQUEST, ByteArray(0))
    }

    suspend fun nudgePhoneSync(context: Context) {
        sendMessageToNodes(context.applicationContext, WearCompanionProtocol.PATH_TRIGGER_SYNC, ByteArray(0))
    }

    suspend fun pullLatestFromDataLayer(context: Context) {
        val appCtx = context.applicationContext
        runCatching {
            val uri = Uri.Builder()
                .scheme(PutDataRequest.WEAR_URI_SCHEME)
                .path(WearCompanionProtocol.PATH_AUTH_DATA)
                .build()
            val items = Wearable.getDataClient(appCtx).getDataItems(uri).awaitResult()
            try {
                for (item in items) {
                    val data = item.data ?: continue
                    val payload = WearCompanionProtocol.decode(data) ?: continue
                    applyCompanionAuth(appCtx, payload)
                }
            } finally {
                items.release()
            }
        }
    }

    internal suspend fun applyCompanionAuth(context: Context, payload: WearCompanionAuthPayload) {
        DoFlowWearApplication.ensureKoinStarted(context)
        val koin = GlobalContext.getOrNull() ?: return
        val authRepo = koin.get<AuthRepository>()
        val cacheRepo = koin.get<CacheMaintenanceRepository>()
        val e2eeRepo = koin.get<E2eeRepository>()
        val debugRepo = koin.get<DebugLogRepository>()
        val syncEngine = koin.get<DeltaSyncEngine>()

        val switchedAccount = authRepo.applyWearCompanionPayload(payload)
        if (switchedAccount) {
            cacheRepo.clearLocalCache()
        }
        e2eeRepo.initializeFromStore()
        debugRepo.log("INFO", "WearSync", "Applied ${WearCompanionProtocol.redactedSummary(payload)}")
        runCatching { syncEngine.syncNow(forceFullResync = switchedAccount, reconcileSnapshot = true) }
        DoFlowWearApplication.requestWearSurfacesUpdate(context)
    }

    internal suspend fun handleAuthClear(context: Context) {
        DoFlowWearApplication.ensureKoinStarted(context)
        val koin = GlobalContext.getOrNull() ?: return
        val authRepo = koin.get<AuthRepository>()
        val e2eeRepo = koin.get<E2eeRepository>()
        val cacheRepo = koin.get<CacheMaintenanceRepository>()
        authRepo.logout()
        e2eeRepo.clearOnLogout()
        cacheRepo.clearLocalCache()
        DoFlowWearApplication.requestWearSurfacesUpdate(context)
    }

    private suspend fun sendMessageToNodes(context: Context, path: String, payload: ByteArray) {
        runCatching {
            val nodes = Wearable.getNodeClient(context).connectedNodes.awaitResult()
            val messageClient = Wearable.getMessageClient(context)
            nodes.forEach { node ->
                runCatching { messageClient.sendMessage(node.id, path, payload).awaitResult() }
            }
        }
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exc ->
            if (cont.isActive) cont.resumeWithException(exc)
        }
        addOnCanceledListener { cont.cancel() }
    }
}

class WearCompanionListenerService : WearableListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        when (messageEvent.path) {
            WearCompanionProtocol.PATH_AUTH_SYNC -> {
                val payload = WearCompanionProtocol.decode(messageEvent.data) ?: return
                serviceScope.launch {
                    WearCompanionClient.applyCompanionAuth(this@WearCompanionListenerService, payload)
                }
            }
            WearCompanionProtocol.PATH_AUTH_CLEAR -> {
                serviceScope.launch {
                    WearCompanionClient.handleAuthClear(this@WearCompanionListenerService)
                }
            }
            WearCompanionProtocol.PATH_TRIGGER_SYNC -> {
                serviceScope.launch {
                    DoFlowWearApplication.ensureKoinStarted(this@WearCompanionListenerService)
                    val koin = GlobalContext.getOrNull() ?: return@launch
                    val auth = koin.get<AuthRepository>()
                    if (auth.session.value != null) {
                        runCatching {
                            koin.get<DeltaSyncEngine>().syncNow(forceFullResync = false, reconcileSnapshot = true)
                        }
                        DoFlowWearApplication.requestWearSurfacesUpdate(this@WearCompanionListenerService)
                    }
                }
            }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        super.onDataChanged(dataEvents)
        for (event in dataEvents) {
            if (event.dataItem.uri.path != WearCompanionProtocol.PATH_AUTH_DATA) continue
            when (event.type) {
                DataEvent.TYPE_CHANGED -> {
                    val data = event.dataItem.data ?: continue
                    val payload = WearCompanionProtocol.decode(data) ?: continue
                    serviceScope.launch {
                        WearCompanionClient.applyCompanionAuth(this@WearCompanionListenerService, payload)
                    }
                }
                DataEvent.TYPE_DELETED -> {
                    serviceScope.launch {
                        WearCompanionClient.handleAuthClear(this@WearCompanionListenerService)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
