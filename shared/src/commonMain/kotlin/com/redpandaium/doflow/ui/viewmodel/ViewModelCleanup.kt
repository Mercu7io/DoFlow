package com.redpandaium.doflow.ui.viewmodel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin

internal suspend fun CoroutineScope.cancelAndAwaitChildren() {
    val job = coroutineContext[Job]
    if (job != null) {
        job.cancelAndJoin()
    } else {
        cancel()
    }
}
