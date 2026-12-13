package com.redpandaium.doflow.wear

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.redpandaium.doflow.data.sync.WearCompanionAuthPayload
import com.redpandaium.doflow.data.sync.WearCompanionProtocol
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Pushes authenticated session snapshots (never raw passwords) and sync nudges
 * from the Android phone app to paired Wear OS watches via Wearable Data Layer.
 */
object PhoneWearBridge {

    suspend fun pushAuthPayload(context: Context, payload: WearCompanionAuthPayload) {
        val encoded = WearCompanionProtocol.encode(payload) ?: return
        val appCtx = context.applicationContext

        runCatching {
            val req = PutDataRequest.create(WearCompanionProtocol.PATH_AUTH_DATA).apply {
                data = encoded
                setUrgent()
            }
            Wearable.getDataClient(appCtx).putDataItem(req).awaitResult()
        }

        sendMessageToAllNodes(appCtx, WearCompanionProtocol.PATH_AUTH_SYNC, encoded)
    }

    suspend fun pushAuthClear(context: Context) {
        val appCtx = context.applicationContext
        runCatching {
            val uri = Uri.Builder()
                .scheme(PutDataRequest.WEAR_URI_SCHEME)
                .path(WearCompanionProtocol.PATH_AUTH_DATA)
                .build()
            Wearable.getDataClient(appCtx).deleteDataItems(uri).awaitResult()
        }
        sendMessageToAllNodes(appCtx, WearCompanionProtocol.PATH_AUTH_CLEAR, ByteArray(0))
    }

    suspend fun notifyWatchSync(context: Context) {
        sendMessageToAllNodes(context.applicationContext, WearCompanionProtocol.PATH_TRIGGER_SYNC, ByteArray(0))
    }

    private suspend fun sendMessageToAllNodes(context: Context, path: String, payload: ByteArray) {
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
        addOnCanceledListener {
            cont.cancel()
        }
    }
}
