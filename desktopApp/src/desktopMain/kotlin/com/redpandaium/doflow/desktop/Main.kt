package com.redpandaium.doflow.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.di.initDoFlowKoin
import com.redpandaium.doflow.di.shutdownDoFlowKoin
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.app_name
import com.redpandaium.doflow.resources.doflow_logo
import com.redpandaium.doflow.resources.notif_reminder_title
import com.redpandaium.doflow.resources.tray_exit
import com.redpandaium.doflow.resources.tray_show_main
import com.redpandaium.doflow.resources.tray_sync_now
import com.redpandaium.doflow.resources.tray_toggle_overlay
import com.redpandaium.doflow.ui.DoFlowApp
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import com.redpandaium.doflow.util.currentEpochMillis
import kotlinx.coroutines.delay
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

        var isMainWindowVisible by remember { mutableStateOf(true) }
        var isOverlayVisible by remember { mutableStateOf(false) }

        val trayState = rememberTrayState()
        val trayIcon = painterResource(Res.drawable.doflow_logo)
        val mainWindowState = rememberWindowState(width = 1140.dp, height = 740.dp)

        val shutdownAndExit = {
            releaseResources()
            exitApplication()
        }

        DisposableEffect(singleInstance) {
            singleInstance.setOnFocusRequested {
                SwingUtilities.invokeLater { isMainWindowVisible = true }
            }
            val hotkey = WindowsGlobalHotkey {
                SwingUtilities.invokeLater { isOverlayVisible = !isOverlayVisible }
            }
            onDispose {
                hotkey.close()
            }
        }

        // Windows Tray Reminder Notification Monitor (bounded deduplication map to avoid unbounded growth)
        LaunchedEffect(Unit) {
            val notified = mutableMapOf<String, Long>()
            while (true) {
                val now = currentEpochMillis()
                notified.entries.removeAll { (_, seenAt) -> now - seenAt > 25L * 3_600_000L }
                val dueReminders = runCatching {
                    taskRepository.getTasksWithPendingReminders()
                }.getOrDefault(emptyList())
                for (task in dueReminders) {
                    val remAt = task.reminderAt ?: continue
                    val key = "${task.id}:$remAt"
                    if (remAt <= now && remAt >= now - 24L * 3_600_000L && !notified.containsKey(key)) {
                        notified[key] = now
                        val notifTitle = runCatching { getString(Res.string.notif_reminder_title) }
                            .getOrDefault("DoFlow Reminder")
                        trayState.sendNotification(Notification(notifTitle, task.title, Notification.Type.Info))
                    }
                }
                delay(15_000L)
            }
        }

        Tray(
            state = trayState,
            icon = trayIcon,
            tooltip = stringResource(Res.string.app_name),
            onAction = { isMainWindowVisible = true },
            menu = {
                Item(
                    text = stringResource(Res.string.tray_show_main),
                    onClick = { isMainWindowVisible = true }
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
                if (isOverlayVisible) {
                    isMainWindowVisible = false
                } else {
                    shutdownAndExit()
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
        }

        if (isOverlayVisible) {
            CompactOverlayWindow(
                onCloseOverlay = { isOverlayVisible = false },
                onShowMainWindow = { isMainWindowVisible = true },
                onOpenTaskInMain = { listId, taskId ->
                    shellViewModel.openTaskFromWidget(listId, taskId)
                    isMainWindowVisible = true
                }
            )
        }
    }
}
