package com.redpandaium.doflow

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.model.AppThemeMode
import com.redpandaium.doflow.ui.DoFlowApp
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val shellViewModel: MainShellViewModel by inject()
    private val calendarViewModel: com.redpandaium.doflow.ui.viewmodel.CalendarViewModel by inject()
    private val syncEngine: DeltaSyncEngine by inject()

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
            val settings by shellViewModel.settings.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
                AppThemeMode.SYSTEM -> systemDark
            }
            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isDark) Color(0xFF121418) else Color(0xFFF6F7F9))
                    .safeDrawingPadding()
            ) {
                DoFlowApp(showPinMiniWidgetButton = false)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        syncEngine.setForegroundState(true)
        syncEngine.requestForegroundResumeSync(minIntervalMs = 15_000L)
    }

    override fun onStop() {
        syncEngine.setForegroundState(false)
        DoFlowApplication.enqueuePendingFlushIfNeeded(this)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetQuickAddIntent(intent)
    }

    private fun handleWidgetQuickAddIntent(intent: Intent?) {
        val openCalendar = intent?.getBooleanExtra(EXTRA_OPEN_CALENDAR, false) == true
        val calendarDate = intent?.getStringExtra(EXTRA_CALENDAR_DATE)
        if (openCalendar) {
            if (!calendarDate.isNullOrBlank()) {
                calendarViewModel.selectDateIso(calendarDate)
            }
            shellViewModel.setShowCalendar(true)
            return
        }

        val listId = intent?.getStringExtra(EXTRA_WIDGET_LIST_ID)
        val taskId = intent?.getStringExtra(EXTRA_WIDGET_TASK_ID)
        val openListOnly = intent?.getBooleanExtra(EXTRA_WIDGET_OPEN_LIST_ONLY, false) == true
        if (!taskId.isNullOrBlank()) {
            shellViewModel.openTaskFromWidget(listId, taskId)
        } else if (!listId.isNullOrBlank()) {
            if (openListOnly) {
                shellViewModel.openListFromWidget(listId)
            } else {
                shellViewModel.openQuickAddForList(listId)
            }
        }
    }

    companion object {
        const val EXTRA_WIDGET_LIST_ID = "extra_widget_list_id"
        const val EXTRA_WIDGET_TASK_ID = "extra_widget_task_id"
        const val EXTRA_WIDGET_OPEN_LIST_ONLY = "extra_widget_open_list_only"
        const val EXTRA_OPEN_CALENDAR = "extra_open_calendar"
        const val EXTRA_CALENDAR_DATE = "extra_calendar_date"
    }
}
