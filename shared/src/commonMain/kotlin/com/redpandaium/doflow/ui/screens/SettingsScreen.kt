package com.redpandaium.doflow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.AppLanguage
import com.redpandaium.doflow.domain.model.AppThemeMode
import com.redpandaium.doflow.domain.model.AuthSession
import com.redpandaium.doflow.domain.model.ConflictResolutionPolicy
import com.redpandaium.doflow.domain.model.E2eeState
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.SyncStatusState
import com.redpandaium.doflow.domain.model.SyncStrategy
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.auth_manage_account_btn
import com.redpandaium.doflow.resources.auth_sign_in_btn
import com.redpandaium.doflow.resources.auth_sign_out_btn
import com.redpandaium.doflow.resources.detail_close
import com.redpandaium.doflow.resources.dialog_save
import com.redpandaium.doflow.resources.last_synced_fmt
import com.redpandaium.doflow.resources.settings_desktop_hotkey
import com.redpandaium.doflow.ui.components.E2eeSettingsCard
import com.redpandaium.doflow.resources.nav_account_connected
import com.redpandaium.doflow.resources.never_synced
import com.redpandaium.doflow.resources.settings_cache_cleared
import com.redpandaium.doflow.resources.settings_clear_cache
import com.redpandaium.doflow.resources.settings_completion_sound
import com.redpandaium.doflow.resources.settings_conflict_client
import com.redpandaium.doflow.resources.settings_conflict_lww
import com.redpandaium.doflow.resources.settings_conflict_policy
import com.redpandaium.doflow.resources.settings_conflict_server
import com.redpandaium.doflow.resources.settings_connection_section
import com.redpandaium.doflow.resources.settings_db_section
import com.redpandaium.doflow.resources.settings_default_list
import com.redpandaium.doflow.resources.settings_donate_button
import com.redpandaium.doflow.resources.settings_donate_desc
import com.redpandaium.doflow.resources.settings_donate_title
import com.redpandaium.doflow.resources.settings_export_logs
import com.redpandaium.doflow.resources.settings_force_resync
import com.redpandaium.doflow.resources.settings_language
import com.redpandaium.doflow.resources.settings_logs_exported
import com.redpandaium.doflow.resources.settings_module_calendar
import com.redpandaium.doflow.resources.settings_module_pomodoro
import com.redpandaium.doflow.resources.settings_module_recurrence
import com.redpandaium.doflow.resources.settings_modules_section
import com.redpandaium.doflow.resources.settings_pomo_default_fullscreen
import com.redpandaium.doflow.resources.settings_pomo_interval
import com.redpandaium.doflow.resources.settings_pomo_long
import com.redpandaium.doflow.resources.settings_pomo_short
import com.redpandaium.doflow.resources.settings_pomo_work
import com.redpandaium.doflow.resources.settings_pomodoro_section
import com.redpandaium.doflow.resources.settings_smart_lists
import com.redpandaium.doflow.resources.settings_sync_interval_fmt
import com.redpandaium.doflow.resources.settings_sync_manual
import com.redpandaium.doflow.resources.settings_sync_periodic
import com.redpandaium.doflow.resources.settings_sync_realtime
import com.redpandaium.doflow.resources.settings_sync_strategy
import com.redpandaium.doflow.resources.settings_tab_advanced
import com.redpandaium.doflow.resources.settings_tab_simple
import com.redpandaium.doflow.resources.settings_theme
import com.redpandaium.doflow.resources.settings_theme_dark
import com.redpandaium.doflow.resources.settings_theme_light
import com.redpandaium.doflow.resources.settings_theme_system
import com.redpandaium.doflow.resources.settings_title
import com.redpandaium.doflow.resources.smart_assigned
import com.redpandaium.doflow.resources.smart_important
import com.redpandaium.doflow.resources.smart_my_day
import com.redpandaium.doflow.resources.smart_planned
import com.redpandaium.doflow.resources.smart_tasks
import com.redpandaium.doflow.resources.status_disconnected
import com.redpandaium.doflow.ui.i18n.toStringResource
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.ui.viewmodel.SettingsViewModel
import com.redpandaium.doflow.util.formatLocalDateTimeShort
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    projects: List<ProjectItem>,
    authSession: AuthSession?,
    syncStatus: SyncStatusState,
    e2eeState: E2eeState = E2eeState(),
    onUnlockE2eePassphrase: (String, (Boolean) -> Unit) -> Unit = { _, _ -> },
    onUnlockE2eeRecoveryKey: (String, (Boolean) -> Unit) -> Unit = { _, _ -> },
    onLockE2ee: () -> Unit = {},
    onOpenAuth: () -> Unit,
    onSignOut: (clearLocalData: Boolean, onDone: () -> Unit) -> Unit = { _, done -> done() },
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsState()
    val exportedLogs by viewModel.exportedLogText.collectAsState()
    val settingsError by viewModel.settingsError.collectAsState()
    val cacheCleared by viewModel.cacheClearedFlag.collectAsState()

    var selectedTab by remember { mutableStateOf(0) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(Res.string.detail_close))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(Res.string.settings_title), style = MaterialTheme.typography.titleLarge)
        }

        // Segmented Tabs: Simple vs Advanced
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2)
            ) {
                Text(stringResource(Res.string.settings_tab_simple))
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2)
            ) {
                Text(stringResource(Res.string.settings_tab_advanced))
            }
        }

        if (settingsError != null) {
            Text(
                text = stringResource(settingsError!!.toStringResource()),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        if (cacheCleared) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                color = DoFlowColors.Emerald.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(Res.string.settings_cache_cleared), color = DoFlowColors.Emerald)
                    TextButton(onClick = viewModel::dismissCacheClearedNotice) {
                        Text(stringResource(Res.string.detail_close))
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (selectedTab == 0) {
                // === SIMPLE SETTINGS ===
                // Default List
                var defaultListMenu by remember { mutableStateOf(false) }
                SettingsCard {
                    Text(stringResource(Res.string.settings_default_list), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    val currentDefaultLabel = when (val smart = SmartListType.fromStableId(settings.defaultListId)) {
                        SmartListType.MY_DAY -> stringResource(Res.string.smart_my_day)
                        SmartListType.IMPORTANT -> stringResource(Res.string.smart_important)
                        SmartListType.PLANNED -> stringResource(Res.string.smart_planned)
                        SmartListType.ASSIGNED_TO_ME -> stringResource(Res.string.smart_assigned)
                        SmartListType.TASKS -> stringResource(Res.string.smart_tasks)
                        null -> projects.firstOrNull { it.id == settings.defaultListId }?.name
                            ?: stringResource(Res.string.smart_tasks)
                    }
                    Box {
                        OutlinedButton(onClick = { defaultListMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(currentDefaultLabel)
                        }
                        DropdownMenu(expanded = defaultListMenu, onDismissRequest = { defaultListMenu = false }) {
                            listOf(
                                SmartListType.MY_DAY to stringResource(Res.string.smart_my_day),
                                SmartListType.TASKS to stringResource(Res.string.smart_tasks)
                            ).forEach { (smart, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = { viewModel.setDefaultListId(smart.stableId); defaultListMenu = false }
                                )
                            }
                            projects.forEach { proj ->
                                DropdownMenuItem(
                                    text = { Text(proj.name) },
                                    onClick = { viewModel.setDefaultListId(proj.id); defaultListMenu = false }
                                )
                            }
                        }
                    }
                }

                // Theme Mode
                SettingsCard {
                    Text(stringResource(Res.string.settings_theme), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val modes = listOf(
                            AppThemeMode.SYSTEM to stringResource(Res.string.settings_theme_system),
                            AppThemeMode.LIGHT to stringResource(Res.string.settings_theme_light),
                            AppThemeMode.DARK to stringResource(Res.string.settings_theme_dark)
                        )
                        modes.forEachIndexed { idx, (mode, label) ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, modes.size)
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }
                }

                // Language Selector (all 10 languages with immediate live switching + RTL)
                SettingsCard {
                    Text(stringResource(Res.string.settings_language), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    var langMenuOpen by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { langMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("${settings.language.nativeName} (${settings.language.tag})")
                        }
                        DropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                            AppLanguage.entries.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text("${lang.nativeName} (${lang.tag})") },
                                    onClick = {
                                        viewModel.setLanguage(lang)
                                        langMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Smart Lists Visibility Toggles
                SettingsCard {
                    Text(stringResource(Res.string.settings_smart_lists), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    val vis = settings.smartListVisibility
                    ToggleRow(stringResource(Res.string.smart_my_day), vis.showMyDay) {
                        viewModel.setSmartListVisibility(vis.copy(showMyDay = it))
                    }
                    ToggleRow(stringResource(Res.string.smart_important), vis.showImportant) {
                        viewModel.setSmartListVisibility(vis.copy(showImportant = it))
                    }
                    ToggleRow(stringResource(Res.string.smart_planned), vis.showPlanned) {
                        viewModel.setSmartListVisibility(vis.copy(showPlanned = it))
                    }
                    ToggleRow(stringResource(Res.string.smart_assigned), vis.showAssignedToMe) {
                        viewModel.setSmartListVisibility(vis.copy(showAssignedToMe = it))
                    }
                    ToggleRow(stringResource(Res.string.smart_tasks), vis.showTasks) {
                        viewModel.setSmartListVisibility(vis.copy(showTasks = it))
                    }
                }

                // Completion sound toggle
                SettingsCard {
                    ToggleRow(
                        label = stringResource(Res.string.settings_completion_sound),
                        checked = settings.completionSoundEnabled,
                        onCheckedChange = viewModel::setCompletionSound
                    )
                }

                // Support / Donate card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = DoFlowColors.Crimson)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(Res.string.settings_donate_title), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(Res.string.settings_donate_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(onClick = viewModel::openDonateUrl) {
                            Text(stringResource(Res.string.settings_donate_button))
                        }
                    }
                }
            } else {
                // === ADVANCED SETTINGS ===
                // Server & Auth
                SettingsCard {
                    Text(stringResource(Res.string.settings_connection_section), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (authSession != null) {
                            stringResource(Res.string.nav_account_connected, "${authSession.serverUrl} (${authSession.authMode.name})")
                        } else {
                            stringResource(Res.string.status_disconnected)
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = syncStatus.lastSyncedAt?.let {
                            stringResource(Res.string.last_synced_fmt, formatLocalDateTimeShort(it))
                        } ?: stringResource(Res.string.never_synced),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = onOpenAuth) {
                            Text(
                                stringResource(
                                    if (authSession != null) Res.string.auth_manage_account_btn else Res.string.auth_sign_in_btn
                                )
                            )
                        }
                        if (authSession != null) {
                            TextButton(onClick = { showSignOutConfirm = true }) {
                                Text(
                                    stringResource(Res.string.auth_sign_out_btn),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // OpenTodo End-to-End Encryption Card
                E2eeSettingsCard(
                    e2eeState = e2eeState,
                    onUnlockPassphrase = onUnlockE2eePassphrase,
                    onUnlockRecoveryKey = onUnlockE2eeRecoveryKey,
                    onLock = onLockE2ee
                )

                Text(
                    text = stringResource(Res.string.settings_desktop_hotkey),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                // Sync Strategy & Conflict Policy
                SettingsCard {
                    Text(stringResource(Res.string.settings_sync_strategy), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val strategies = listOf(
                            SyncStrategy.REALTIME to stringResource(Res.string.settings_sync_realtime),
                            SyncStrategy.PERIODIC to stringResource(Res.string.settings_sync_periodic),
                            SyncStrategy.MANUAL to stringResource(Res.string.settings_sync_manual)
                        )
                        strategies.forEachIndexed { idx, (strat, label) ->
                            SegmentedButton(
                                selected = settings.syncStrategy == strat,
                                onClick = { viewModel.setSyncStrategy(strat) },
                                shape = SegmentedButtonDefaults.itemShape(idx, strategies.size)
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }
                    if (settings.syncStrategy == SyncStrategy.PERIODIC) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(Res.string.settings_sync_interval_fmt, settings.periodicSyncIntervalMinutes),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = { viewModel.setPeriodicIntervalMinutes((settings.periodicSyncIntervalMinutes - 1).coerceAtLeast(1)) }) {
                                Text("-")
                            }
                            OutlinedButton(onClick = { viewModel.setPeriodicIntervalMinutes((settings.periodicSyncIntervalMinutes + 1).coerceAtMost(120)) }) {
                                Text("+")
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    Text(stringResource(Res.string.settings_conflict_policy), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val policies = listOf(
                            ConflictResolutionPolicy.LAST_WRITE_WINS to stringResource(Res.string.settings_conflict_lww),
                            ConflictResolutionPolicy.SERVER_WINS to stringResource(Res.string.settings_conflict_server),
                            ConflictResolutionPolicy.CLIENT_WINS to stringResource(Res.string.settings_conflict_client)
                        )
                        policies.forEachIndexed { idx, (policy, label) ->
                            SegmentedButton(
                                selected = settings.conflictPolicy == policy,
                                onClick = { viewModel.setConflictPolicy(policy) },
                                shape = SegmentedButtonDefaults.itemShape(idx, policies.size)
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }
                }

                // Pomodoro Configuration
                SettingsCard {
                    Text(stringResource(Res.string.settings_pomodoro_section), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    var workText by remember(settings.pomodoroConfig.workMinutes) { mutableStateOf(settings.pomodoroConfig.workMinutes.toString()) }
                    var shortText by remember(settings.pomodoroConfig.shortBreakMinutes) { mutableStateOf(settings.pomodoroConfig.shortBreakMinutes.toString()) }
                    var longText by remember(settings.pomodoroConfig.longBreakMinutes) { mutableStateOf(settings.pomodoroConfig.longBreakMinutes.toString()) }
                    var intervalText by remember(settings.pomodoroConfig.longBreakInterval) { mutableStateOf(settings.pomodoroConfig.longBreakInterval.toString()) }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = workText,
                            onValueChange = { workText = it },
                            label = { Text(stringResource(Res.string.settings_pomo_work)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = shortText,
                            onValueChange = { shortText = it },
                            label = { Text(stringResource(Res.string.settings_pomo_short)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = longText,
                            onValueChange = { longText = it },
                            label = { Text(stringResource(Res.string.settings_pomo_long)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = intervalText,
                            onValueChange = { intervalText = it },
                            label = { Text(stringResource(Res.string.settings_pomo_interval)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.setPomodoroConfig(
                                settings.pomodoroConfig.copy(
                                    workMinutes = workText.toIntOrNull() ?: -1,
                                    shortBreakMinutes = shortText.toIntOrNull() ?: -1,
                                    longBreakMinutes = longText.toIntOrNull() ?: -1,
                                    longBreakInterval = intervalText.toIntOrNull() ?: -1
                                )
                            )
                        }
                    ) {
                        Text(stringResource(Res.string.dialog_save))
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    ToggleRow(
                        label = stringResource(Res.string.settings_pomo_default_fullscreen),
                        checked = settings.pomodoroConfig.defaultFullScreen,
                        onCheckedChange = viewModel::setPomodoroDefaultFullScreen
                    )
                }

                // Optional Module Toggles
                SettingsCard {
                    Text(stringResource(Res.string.settings_modules_section), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    val mods = settings.modules
                    ToggleRow(stringResource(Res.string.settings_module_pomodoro), mods.pomodoroEnabled) {
                        viewModel.setModuleFlags(mods.copy(pomodoroEnabled = it))
                    }
                    ToggleRow(stringResource(Res.string.settings_module_calendar), mods.calendarLinkingEnabled) {
                        viewModel.setModuleFlags(mods.copy(calendarLinkingEnabled = it))
                    }
                    ToggleRow(stringResource(Res.string.settings_module_recurrence), mods.recurrenceEnabled) {
                        viewModel.setModuleFlags(mods.copy(recurrenceEnabled = it))
                    }
                }

                // Database & Cache tools
                SettingsCard {
                    Text(stringResource(Res.string.settings_db_section), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = viewModel::forceFullResync, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Sync, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(Res.string.settings_force_resync))
                        }
                        OutlinedButton(onClick = viewModel::exportDebugLogs, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(Res.string.settings_export_logs))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = viewModel::clearLocalCache, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(Res.string.settings_clear_cache), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (exportedLogs != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissExportedLogs,
            title = { Text(stringResource(Res.string.settings_logs_exported)) },
            text = {
                OutlinedTextField(
                    value = exportedLogs.orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 14,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = viewModel::dismissExportedLogs) {
                    Text(stringResource(Res.string.detail_close))
                }
            }
        )
    }

    if (showSignOutConfirm) {
        SignOutConfirmDialog(
            onDismiss = { showSignOutConfirm = false },
            onConfirm = { clearLocalData ->
                onSignOut(clearLocalData) { showSignOutConfirm = false }
            }
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
