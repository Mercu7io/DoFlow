package com.redpandaium.doflow.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.security.AppLockManager
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.di.initDoFlowKoin
import com.redpandaium.doflow.di.shutdownDoFlowKoin
import com.redpandaium.doflow.domain.model.DesktopCloseBehavior
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.app_name
import com.redpandaium.doflow.resources.doflow_logo
import com.redpandaium.doflow.resources.notif_reminder_title
import com.redpandaium.doflow.resources.tray_exit
import com.redpandaium.doflow.resources.tray_show_main
import com.redpandaium.doflow.resources.tray_sync_now
import com.redpandaium.doflow.resources.tray_toggle_overlay
import com.redpandaium.doflow.ui.DoFlowApp
import com.redpandaium.doflow.ui.theme.DoFlowTheme
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.core.context.GlobalContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

fun main() {
    val singleInstance = DesktopSingleInstance.acquireOrSignalExisting() ?: return
    initDoFlowKoin()
    val shutdownOnce = AtomicBoolean(false)
    val releaseResources = {
        if (shutdownOnce.compareAndSet(false, true)) {
            singleInstance.release()
            shutdownDoFlowKoin()
        }
    }
    Runtime.getRuntime().addShutdownHook(Thread({ releaseResources() }, "DoFlow-ShutdownHook"))

    application {
        val koin = remember { GlobalContext.get() }
        val shellViewModel = remember { koin.get<MainShellViewModel>() }
        val taskRepository = remember { koin.get<TaskRepository>() }
        val settingsRepository = remember { koin.get<SettingsRepository>() }
        val syncEngine = remember { koin.get<DeltaSyncEngine>() }
        val appLockManager = remember { koin.get<AppLockManager>() }
        val appScope = rememberCoroutineScope()
        val settings by shellViewModel.settings.collectAsState()

        var isMainWindowVisible by remember { mutableStateOf(true) }
        var isOverlayVisible by remember { mutableStateOf(false) }
        var showCloseConfirmDialog by remember { mutableStateOf(false) }

        val trayState = rememberTrayState()
        val trayIcon = painterResource(Res.drawable.doflow_logo)
        val mainWindowState = rememberWindowState(width = 1140.dp, height = 740.dp)

        val shutdownAndExit = {
            releaseResources()
            exitApplication()
        }

        val showMainAndResume = {
            isMainWindowVisible = true
            appScope.launch {
                val cur = settingsRepository.getSettings()
                appLockManager.onAppForegrounded(cur.appLockEnabled, cur.appLockTimeoutMinutes)
            }
            syncEngine.setForegroundState(true)
            syncEngine.requestForegroundResumeSync(minIntervalMs = 15_000L)
        }

        DisposableEffect(singleInstance) {
            singleInstance.setOnFocusRequested {
                SwingUtilities.invokeLater { showMainAndResume() }
            }
            val hotkey = WindowsGlobalHotkey {
                SwingUtilities.invokeLater { isOverlayVisible = !isOverlayVisible }
            }
            onDispose {
                hotkey.close()
            }
        }

        // Windows Tray Reminder Notification Monitor (sleeps until next upcoming reminder up to 5 min, or wakes immediately on sync/local DB changes)
        LaunchedEffect(Unit) {
            val notified = mutableMapOf<String, Long>()
            while (true) {
                val now = currentEpochMillis()
                notified.entries.removeAll { (_, seenAt) -> now - seenAt > 25L * 3_600_000L }
                val dueReminders = runCatching {
                    taskRepository.getTasksWithPendingReminders()
                }.getOrDefault(emptyList())
                var nextUpcomingAt: Long? = null
                for (task in dueReminders) {
                    val remAt = task.reminderAt ?: continue
                    val key = "${task.id}:$remAt"
                    if (remAt <= now && remAt >= now - 24L * 3_600_000L && !notified.containsKey(key)) {
                        notified[key] = now
                        val notifTitle = runCatching { getString(Res.string.notif_reminder_title) }
                            .getOrDefault("DoFlow Reminder")
                        trayState.sendNotification(Notification(notifTitle, task.title, Notification.Type.Info))
                    } else if (remAt > now && (nextUpcomingAt == null || remAt < nextUpcomingAt)) {
                        nextUpcomingAt = remAt
                    }
                }
                val sleepMs = if (nextUpcomingAt != null) {
                    (nextUpcomingAt - now + 250L).coerceIn(1_000L, 5L * 60_000L)
                } else {
                    5L * 60_000L
                }
                withTimeoutOrNull(sleepMs) {
                    merge(
                        syncEngine.syncCompletedSignal.drop(1).map { Unit },
                        taskRepository.observeAnyChangeSignal().drop(1).map { Unit }
                    ).first()
                }
            }
        }

        Tray(
            state = trayState,
            icon = trayIcon,
            tooltip = stringResource(Res.string.app_name),
            onAction = { showMainAndResume() },
            menu = {
                Item(
                    text = stringResource(Res.string.tray_show_main),
                    onClick = { showMainAndResume() }
                )
                Item(
                    text = stringResource(Res.string.tray_toggle_overlay),
                    onClick = { isOverlayVisible = !isOverlayVisible }
                )
                Item(
                    text = stringResource(Res.string.tray_sync_now),
                    onClick = { shellViewModel.triggerManualSync() }
                )
                Separator()
                Item(
                    text = stringResource(Res.string.tray_exit),
                    onClick = shutdownAndExit
                )
            }
        )

        Window(
            visible = isMainWindowVisible,
            onCloseRequest = {
                when (resolveDesktopCloseAction(settings.desktopCloseBehavior, isOverlayVisible)) {
                    DesktopCloseAction.PROMPT_USER -> showCloseConfirmDialog = true
                    DesktopCloseAction.MINIMIZE_TO_TRAY -> {
                        appLockManager.onAppBackgrounded()
                        isMainWindowVisible = false
                        syncEngine.setForegroundState(false)
                    }
                    DesktopCloseAction.EXIT_APP -> shutdownAndExit()
                }
            },
            state = mainWindowState,
            title = stringResource(Res.string.app_name),
            icon = trayIcon
        ) {
            DoFlowApp(
                showPinMiniWidgetButton = true,
                onPinMiniWidget = { isOverlayVisible = true }
            )
            if (showCloseConfirmDialog) {
                DoFlowTheme(themeMode = settings.themeMode) {
                    DesktopCloseConfirmDialog(
                        onChoose = { targetBehavior, rememberChoice ->
                            showCloseConfirmDialog = false
                            if (rememberChoice) {
                                appScope.launch { settingsRepository.updateDesktopCloseBehavior(targetBehavior) }
                            }
                            if (targetBehavior == DesktopCloseBehavior.MINIMIZE_TO_TRAY) {
                                isMainWindowVisible = false
                                syncEngine.setForegroundState(false)
                            } else if (isOverlayVisible) {
                                isMainWindowVisible = false
                                syncEngine.setForegroundState(false)
                            } else {
                                shutdownAndExit()
                            }
                        },
                        onDismiss = { showCloseConfirmDialog = false }
                    )
                }
            }
        }

        if (isOverlayVisible) {
            CompactOverlayWindow(
                onCloseOverlay = { isOverlayVisible = false },
                onShowMainWindow = { showMainAndResume() },
                onOpenTaskInMain = { listId, taskId ->
                    shellViewModel.openTaskFromWidget(listId, taskId)
                    showMainAndResume()
                }
            )
        }
    }
}
