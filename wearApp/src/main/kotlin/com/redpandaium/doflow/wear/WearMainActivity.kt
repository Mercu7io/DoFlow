package com.redpandaium.doflow.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.redpandaium.doflow.wear.ui.DoFlowWearApp

class WearMainActivity : ComponentActivity() {

    private var initialListId by mutableStateOf<String?>(null)
    private var initialTaskId by mutableStateOf<String?>(null)
    private var initialQuickAdd by mutableStateOf(false)
    private var initialPomodoro by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DoFlowWearApplication.ensureKoinStarted(this)
        handleLaunchIntent(intent)

        setContent {
            DoFlowWearApp(
                initialListId = initialListId,
                initialTaskId = initialTaskId,
                initialQuickAdd = initialQuickAdd,
                initialPomodoro = initialPomodoro,
                onInitialIntentsConsumed = {
                    initialListId = null
                    initialTaskId = null
                    initialQuickAdd = false
                    initialPomodoro = false
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        initialListId = intent?.getStringExtra(EXTRA_LIST_ID)
        initialTaskId = intent?.getStringExtra(EXTRA_TASK_ID)
        initialQuickAdd = intent?.getBooleanExtra(EXTRA_QUICK_ADD, false) == true
        initialPomodoro = intent?.getBooleanExtra(EXTRA_OPEN_POMODORO, false) == true
    }

    companion object {
        const val EXTRA_LIST_ID = "extra_wear_list_id"
        const val EXTRA_TASK_ID = "extra_wear_task_id"
        const val EXTRA_QUICK_ADD = "extra_wear_quick_add"
        const val EXTRA_OPEN_POMODORO = "extra_wear_open_pomodoro"
    }
}
