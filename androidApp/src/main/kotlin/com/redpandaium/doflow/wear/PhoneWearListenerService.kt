package com.redpandaium.doflow.wear

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.redpandaium.doflow.DoFlowApplication
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.data.sync.WearCompanionProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

class PhoneWearListenerService : WearableListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        DoFlowApplication.ensureKoinStarted(this)
        val koin = GlobalContext.getOrNull() ?: return
        when (messageEvent.path) {
            WearCompanionProtocol.PATH_AUTH_REQUEST -> {
                serviceScope.launch {
                    val authRepo = koin.get<AuthRepository>()
                    val payload = authRepo.exportWearCompanionPayload()
                    if (payload != null) {
                        PhoneWearBridge.pushAuthPayload(this@PhoneWearListenerService, payload)
                    } else {
                        PhoneWearBridge.pushAuthClear(this@PhoneWearListenerService)
                    }
                }
            }
            WearCompanionProtocol.PATH_TRIGGER_SYNC -> {
                serviceScope.launch {
                    val authRepo = koin.get<AuthRepository>()
                    if (authRepo.session.value != null) {
                        runCatching {
                            koin.get<DeltaSyncEngine>().syncNow(forceFullResync = false, reconcileSnapshot = true)
                        }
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
