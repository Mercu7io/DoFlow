package com.redpandaium.doflow

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import com.redpandaium.doflow.ui.DoFlowApp
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val shellViewModel: MainShellViewModel by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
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
        if (!listId.isNullOrBlank()) {
            shellViewModel.openQuickAddForList(listId)
        }
    }

    companion object {
        const val EXTRA_WIDGET_LIST_ID = "extra_widget_list_id"
    }
}
