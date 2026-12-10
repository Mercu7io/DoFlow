package com.redpandaium.doflow

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.redpandaium.doflow.ui.DoFlowApp
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val shellViewModel: MainShellViewModel by inject()

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        handleWidgetQuickAddIntent(intent)

        setContent {
            Box(modifier = Modifier.safeDrawingPadding()) {
                DoFlowApp(showPinMiniWidgetButton = false)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetQuickAddIntent(intent)
    }

    private fun handleWidgetQuickAddIntent(intent: Intent?) {
        val listId = intent?.getStringExtra(EXTRA_WIDGET_LIST_ID)
        val taskId = intent?.getStringExtra(EXTRA_WIDGET_TASK_ID)
        if (!taskId.isNullOrBlank()) {
            shellViewModel.openTaskFromWidget(listId, taskId)
        } else if (!listId.isNullOrBlank()) {
            shellViewModel.openQuickAddForList(listId)
        }
    }

    companion object {
        const val EXTRA_WIDGET_LIST_ID = "extra_widget_list_id"
        const val EXTRA_WIDGET_TASK_ID = "extra_widget_task_id"
    }
}
