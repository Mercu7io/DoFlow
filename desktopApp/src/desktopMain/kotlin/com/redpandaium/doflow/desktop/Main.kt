package com.redpandaium.doflow.desktop

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.di.initDoFlowKoin
import com.redpandaium.doflow.di.shutdownDoFlowKoin
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.app_name
import com.redpandaium.doflow.resources.doflow_logo
import com.redpandaium.doflow.resources.tray_exit
import com.redpandaium.doflow.resources.tray_show_main
import com.redpandaium.doflow.resources.tray_sync_now
import com.redpandaium.doflow.resources.tray_toggle_overlay
import com.redpandaium.doflow.ui.DoFlowApp
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.core.context.GlobalContext

fun main() {
    initDoFlowKoin()

    application {
        val koin = remember { GlobalContext.get() }
        val shellViewModel = remember { koin.get<MainShellViewModel>() }
        val syncEngine = remember { koin.get<DeltaSyncEngine>() }
        val settings by shellViewModel.settings.collectAsState()
        val scope = rememberCoroutineScope()

        var isMainWindowVisible by remember { mutableStateOf(true) }
        var isOverlayVisible by remember { mutableStateOf(false) }

        val trayState = rememberTrayState()
        val trayIcon = painterResource(Res.drawable.doflow_logo)

        val shutdownAndExit = {
            shutdownDoFlowKoin()
            exitApplication()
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
                    onClick = { scope.launch { syncEngine.syncNow(forceFullResync = false) } }
                )
                Separator()
                Item(
                    text = stringResource(Res.string.tray_exit),
                    onClick = shutdownAndExit
                )
            }
        )

        if (isMainWindowVisible) {
            val mainWindowState = rememberWindowState(width = 1140.dp, height = 740.dp)
            Window(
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
        }

        if (isOverlayVisible) {
            CompactOverlayWindow(
                onCloseOverlay = { isOverlayVisible = false },
                onShowMainWindow = { isMainWindowVisible = true }
            )
        }
    }
}
