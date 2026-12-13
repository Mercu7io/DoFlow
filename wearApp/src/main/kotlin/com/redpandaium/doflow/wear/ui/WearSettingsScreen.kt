package com.redpandaium.doflow.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.redpandaium.doflow.data.repository.AuthActionResult
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.model.ConnectionStatus
import com.redpandaium.doflow.ui.viewmodel.AuthViewModel
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import com.redpandaium.doflow.ui.viewmodel.SettingsViewModel
import com.redpandaium.doflow.wear.datalayer.WearCompanionClient
import com.redpandaium.doflow.wear.theme.WearPalette
import kotlinx.coroutines.launch

@Composable
fun WearSettingsScreen(
    shellVm: MainShellViewModel,
    authVm: AuthViewModel,
    settingsVm: SettingsViewModel,
    authRepo: AuthRepository,
    syncEngine: DeltaSyncEngine
) {
    val session by shellVm.authSession.collectAsState()
    val syncStatus by shellVm.syncStatus.collectAsState()
    val settings by settingsVm.settings.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScalingLazyListState()

    var phoneConnected by remember { mutableStateOf(false) }
    var serverUrlDraft by remember { mutableStateOf(session?.serverUrl ?: "https://") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        phoneConnected = WearCompanionClient.isPhoneConnected(context)
    }

    val launchServerUrlInput = rememberWearTextInputLauncher("OpenTodo Server URL") { entered ->
        serverUrlDraft = entered
        statusBanner = "URL set. Enter PAT next."
    }

    val launchPatLogin = rememberWearTextInputLauncher("Personal Access Token") { token ->
        scope.launch {
            val res = authRepo.loginWithPat(serverUrlDraft, token)
            statusBanner = when (res) {
                is AuthActionResult.Success -> {
                    syncEngine.syncNow(forceFullResync = true)
                    "Connected"
                }
                is AuthActionResult.RemoteError -> res.message
                is AuthActionResult.ValidationFailed -> "Invalid URL or PAT"
            }
        }
    }

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = scrollState) }
    ) {
        ScalingLazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentPadding = PaddingValues(top = 28.dp, bottom = 36.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Text(
                    text = if (session != null) {
                        session?.user?.email?.ifBlank { session?.serverUrl } ?: "Connected"
                    } else {
                        "Offline / Signed out"
                    },
                    color = WearPalette.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Medium
                )
            }

            if (statusBanner != null) {
                item {
                    Text(
                        text = statusBanner.orEmpty(),
                        color = WearPalette.Emerald,
                        fontSize = 11.sp
                    )
                }
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        scope.launch {
                            WearCompanionClient.requestAuthFromPhone(context)
                            WearCompanionClient.pullLatestFromDataLayer(context)
                            statusBanner = if (phoneConnected) "Requested sync from phone" else "Phone not connected"
                        }
                    },
                    label = { Text("Sync from Phone") },
                    secondaryLabel = { Text(if (phoneConnected) "Phone linked" else "Searching phone...") },
                    icon = { Icon(Icons.Rounded.PhonelinkSetup, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = ChipDefaults.primaryChipColors(backgroundColor = WearPalette.Cobalt)
                )
            }

            if (session != null) {
                item {
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { shellVm.triggerManualSync() },
                        label = { Text(if (syncStatus.connectionStatus == ConnectionStatus.SYNCING) "Syncing..." else "Sync Now") },
                        icon = { Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                    )
                }
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = launchServerUrlInput,
                    label = { Text("Standalone URL") },
                    secondaryLabel = { Text(serverUrlDraft, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                )
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = launchPatLogin,
                    label = { Text("Standalone PAT") },
                    icon = { Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                )
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { settingsVm.setWearStartOnLists(!settings.wearStartOnLists) },
                    label = { Text("Start Screen") },
                    secondaryLabel = { Text(if (settings.wearStartOnLists) "All Lists" else "Task List") },
                    icon = { Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                )
            }

            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        settingsVm.setPomodoroConfig(
                            settings.pomodoroConfig.copy(defaultFullScreen = !settings.pomodoroConfig.defaultFullScreen)
                        )
                    },
                    label = { Text("Fullscreen Focus") },
                    secondaryLabel = { Text(if (settings.pomodoroConfig.defaultFullScreen) "On" else "Off") },
                    icon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                )
            }

            if (session != null) {
                item {
                    Chip(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            authVm.signOut(clearLocalData = true) {
                                statusBanner = "Signed out"
                            }
                        },
                        label = { Text("Sign out", color = WearPalette.Crimson) },
                        icon = {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = WearPalette.Crimson, modifier = Modifier.size(18.dp))
                        },
                        colors = ChipDefaults.chipColors(backgroundColor = WearPalette.SurfaceCard)
                    )
                }
            }
        }
    }
}
