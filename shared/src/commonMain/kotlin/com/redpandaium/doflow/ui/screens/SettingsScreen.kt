package com.redpandaium.doflow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.domain.model.AppLanguage
import com.redpandaium.doflow.domain.model.AppThemeMode
import com.redpandaium.doflow.domain.model.AuthSession
import com.redpandaium.doflow.domain.model.BackgroundSyncLevel
import com.redpandaium.doflow.domain.model.ConflictResolutionPolicy
import com.redpandaium.doflow.domain.model.DesktopCloseBehavior
import com.redpandaium.doflow.domain.model.E2eeState
import com.redpandaium.doflow.domain.model.ProjectItem
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.SyncStatusState
import com.redpandaium.doflow.domain.model.TaskSortOption
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.app_lock_timeout_now
import com.redpandaium.doflow.resources.auth_manage_account_btn
import com.redpandaium.doflow.resources.auth_sign_in_btn
import com.redpandaium.doflow.resources.auth_sign_out_btn
import com.redpandaium.doflow.resources.detail_close
import com.redpandaium.doflow.resources.dialog_save
import com.redpandaium.doflow.resources.last_synced_fmt
import com.redpandaium.doflow.resources.nav_account_connected
import com.redpandaium.doflow.resources.never_synced
import com.redpandaium.doflow.resources.pomodoro_chime_label
import com.redpandaium.doflow.resources.settings_app_lock_biometrics
import com.redpandaium.doflow.resources.settings_app_lock_change_pw
import com.redpandaium.doflow.resources.settings_app_lock_flag_secure
import com.redpandaium.doflow.resources.settings_app_lock_hide_widgets
import com.redpandaium.doflow.resources.settings_app_lock_now
import com.redpandaium.doflow.resources.settings_app_lock_summary_off
import com.redpandaium.doflow.resources.settings_app_lock_summary_on
import com.redpandaium.doflow.resources.settings_app_lock_timeout
import com.redpandaium.doflow.resources.settings_app_lock_title
import com.redpandaium.doflow.resources.settings_bg_sync_balanced
import com.redpandaium.doflow.resources.settings_bg_sync_battery_saver
import com.redpandaium.doflow.resources.settings_bg_sync_desc_balanced
import com.redpandaium.doflow.resources.settings_bg_sync_desc_battery_saver
import com.redpandaium.doflow.resources.settings_bg_sync_desc_off
import com.redpandaium.doflow.resources.settings_bg_sync_desc_responsive
import com.redpandaium.doflow.resources.settings_bg_sync_level
import com.redpandaium.doflow.resources.settings_bg_sync_off
import com.redpandaium.doflow.resources.settings_bg_sync_responsive
import com.redpandaium.doflow.resources.settings_cache_cleared
import com.redpandaium.doflow.resources.settings_clear_cache
import com.redpandaium.doflow.resources.settings_completion_sound
import com.redpandaium.doflow.resources.settings_conflict_client
import com.redpandaium.doflow.resources.settings_conflict_lww
import com.redpandaium.doflow.resources.settings_conflict_policy
import com.redpandaium.doflow.resources.settings_conflict_server
import com.redpandaium.doflow.resources.settings_db_section
import com.redpandaium.doflow.resources.settings_default_list
import com.redpandaium.doflow.resources.settings_default_sort
import com.redpandaium.doflow.resources.settings_desktop_close_ask
import com.redpandaium.doflow.resources.settings_desktop_close_behavior
import com.redpandaium.doflow.resources.settings_desktop_close_exit
import com.redpandaium.doflow.resources.settings_desktop_close_tray
import com.redpandaium.doflow.resources.settings_desktop_hotkey
import com.redpandaium.doflow.resources.settings_desktop_reset_panes
import com.redpandaium.doflow.resources.settings_donate_button
import com.redpandaium.doflow.resources.settings_donate_desc
import com.redpandaium.doflow.resources.settings_donate_title
import com.redpandaium.doflow.resources.settings_feedback_button
import com.redpandaium.doflow.resources.settings_feedback_desc
import com.redpandaium.doflow.resources.settings_feedback_title
import com.redpandaium.doflow.resources.settings_no_browser_error
import com.redpandaium.doflow.resources.settings_export_logs
import com.redpandaium.doflow.resources.settings_force_resync
import com.redpandaium.doflow.resources.settings_haptics
import com.redpandaium.doflow.resources.settings_language
import com.redpandaium.doflow.resources.settings_logs_exported
import com.redpandaium.doflow.resources.settings_module_calendar
import com.redpandaium.doflow.resources.settings_module_pomodoro
import com.redpandaium.doflow.resources.settings_module_recurrence
import com.redpandaium.doflow.resources.settings_module_what_now
import com.redpandaium.doflow.resources.settings_overlay_default_list
import com.redpandaium.doflow.resources.settings_pomo_default_fullscreen
import com.redpandaium.doflow.resources.settings_pomo_interval
import com.redpandaium.doflow.resources.settings_pomo_long
import com.redpandaium.doflow.resources.settings_pomo_short
import com.redpandaium.doflow.resources.settings_pomo_work
import com.redpandaium.doflow.resources.settings_search_placeholder
import com.redpandaium.doflow.resources.settings_sec_appearance
import com.redpandaium.doflow.resources.settings_sec_desktop
import com.redpandaium.doflow.resources.settings_sec_focus
import com.redpandaium.doflow.resources.settings_sec_home
import com.redpandaium.doflow.resources.settings_sec_interactions
import com.redpandaium.doflow.resources.settings_sec_security
import com.redpandaium.doflow.resources.settings_sec_server
import com.redpandaium.doflow.resources.settings_sec_smart
import com.redpandaium.doflow.resources.settings_show_completed_default
import com.redpandaium.doflow.resources.settings_smart_lists
import com.redpandaium.doflow.resources.settings_stuck_sync_badge_fmt
import com.redpandaium.doflow.resources.settings_stuck_sync_desc
import com.redpandaium.doflow.resources.settings_stuck_sync_discard
import com.redpandaium.doflow.resources.settings_stuck_sync_discard_confirm
import com.redpandaium.doflow.resources.settings_stuck_sync_retry
import com.redpandaium.doflow.resources.settings_stuck_sync_title_fmt
import com.redpandaium.doflow.resources.settings_sync_android_min_note
import com.redpandaium.doflow.resources.settings_sync_interval_fmt
import com.redpandaium.doflow.resources.settings_sync_wifi_only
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
import com.redpandaium.doflow.resources.sort_alphabetical
import com.redpandaium.doflow.resources.sort_created
import com.redpandaium.doflow.resources.sort_due_date
import com.redpandaium.doflow.resources.sort_manual
import com.redpandaium.doflow.resources.sort_priority
import com.redpandaium.doflow.resources.status_disconnected
import com.redpandaium.doflow.resources.tray_sync_now
import com.redpandaium.doflow.resources.vault_create_title
import com.redpandaium.doflow.resources.vault_keep_unlocked
import com.redpandaium.doflow.resources.vault_lock_all
import com.redpandaium.doflow.resources.vault_section_title
import com.redpandaium.doflow.resources.vault_unlock_title
import com.redpandaium.doflow.ui.components.AppLockSetupDialog
import com.redpandaium.doflow.ui.components.AppLockVerifyDisableDialog
import com.redpandaium.doflow.ui.components.DesktopPaneBounds
import com.redpandaium.doflow.ui.components.E2eeSettingsCard
import com.redpandaium.doflow.ui.components.SettingsAccordionSection
import com.redpandaium.doflow.ui.i18n.toStringResource
import com.redpandaium.doflow.ui.theme.DoFlowColors
import com.redpandaium.doflow.ui.viewmodel.SettingsViewModel
import com.redpandaium.doflow.util.formatLocalDateTimeShort
import org.jetbrains.compose.resources.stringResource

private enum class SettingsSectionId {
    APPEARANCE,
    HOME,
    INTERACTIONS,
    FOCUS,
    SMART,
    SERVER,
    SECURITY,
    DESKTOP,
    STORAGE
}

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
    onSetupAppLockPassword: suspend (String) -> Boolean = { false },
    onVerifyDisableAppLock: suspend (String) -> Boolean = { false },
    onLockAppNow: () -> Unit = {},
    onOpenCreateHiddenList: () -> Unit = {},
    onOpenUnlockHiddenList: () -> Unit = {},
    onLockAllVaults: () -> Unit = {},
    onToggleVaultKeepUnlocked: (projectId: String, keepUnlocked: Boolean) -> Unit = { _, _ -> },
    isVaultKeepUnlocked: (projectId: String) -> Boolean = { true },
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsState()
    val exportedLogs by viewModel.exportedLogText.collectAsState()
    val settingsError by viewModel.settingsError.collectAsState()
    val cacheCleared by viewModel.cacheClearedFlag.collectAsState()
    val stuckSyncItems by viewModel.stuckSyncItems.collectAsState()
    val browserError by viewModel.browserErrorFlag.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val noBrowserMessage = stringResource(Res.string.settings_no_browser_error)

    LaunchedEffect(browserError) {
        if (browserError) {
            snackbarHostState.showSnackbar(noBrowserMessage)
            viewModel.dismissBrowserError()
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var expandedSections by remember { mutableStateOf(setOf(SettingsSectionId.APPEARANCE)) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showAppLockSetupDialog by remember { mutableStateOf(false) }
    var showAppLockDisableDialog by remember { mutableStateOf(false) }
    var showDiscardStuckConfirm by remember { mutableStateOf(false) }

    val q = searchQuery.trim().lowercase()
    fun matches(vararg keywords: String): Boolean =
        q.isEmpty() || keywords.any { it.lowercase().contains(q) }

    fun toggleSection(id: SettingsSectionId) {
        expandedSections = if (id in expandedSections) expandedSections - id else expandedSections + id
    }

    fun isExpanded(id: SettingsSectionId): Boolean = q.isNotEmpty() || id in expandedSections

    val themeSummary = when (settings.themeMode) {
        AppThemeMode.SYSTEM -> stringResource(Res.string.settings_theme_system)
        AppThemeMode.LIGHT -> stringResource(Res.string.settings_theme_light)
        AppThemeMode.DARK -> stringResource(Res.string.settings_theme_dark)
    }

    val defaultListLabel = when (val smart = SmartListType.fromStableId(settings.defaultListId)) {
        SmartListType.MY_DAY -> stringResource(Res.string.smart_my_day)
        SmartListType.IMPORTANT -> stringResource(Res.string.smart_important)
        SmartListType.PLANNED -> stringResource(Res.string.smart_planned)
        SmartListType.ASSIGNED_TO_ME -> stringResource(Res.string.smart_assigned)
        SmartListType.TASKS -> stringResource(Res.string.smart_tasks)
        null -> projects.firstOrNull { it.id == settings.defaultListId }?.name
            ?: stringResource(Res.string.smart_tasks)
    }

    val overlayListLabel = when (val smart = SmartListType.fromStableId(settings.overlayListId)) {
        SmartListType.MY_DAY -> stringResource(Res.string.smart_my_day)
        SmartListType.IMPORTANT -> stringResource(Res.string.smart_important)
        SmartListType.PLANNED -> stringResource(Res.string.smart_planned)
        SmartListType.ASSIGNED_TO_ME -> stringResource(Res.string.smart_assigned)
        SmartListType.TASKS -> stringResource(Res.string.smart_tasks)
        null -> projects.firstOrNull { it.id == settings.overlayListId }?.name
            ?: stringResource(Res.string.smart_my_day)
    }

    val syncStrategyLabel = when (settings.backgroundSyncLevel) {
        BackgroundSyncLevel.OFF -> stringResource(Res.string.settings_bg_sync_off)
        BackgroundSyncLevel.BATTERY_SAVER -> stringResource(Res.string.settings_bg_sync_battery_saver)
        BackgroundSyncLevel.BALANCED -> stringResource(Res.string.settings_bg_sync_balanced)
        BackgroundSyncLevel.RESPONSIVE -> stringResource(Res.string.settings_bg_sync_responsive)
    }

    Box(modifier = modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(Res.string.detail_close))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(Res.string.settings_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        }

        // Instant Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(stringResource(Res.string.settings_search_placeholder)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(Res.string.detail_close))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        )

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
                shape = RoundedCornerShape(10.dp),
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
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Pinned Account & Sync Hero Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (authSession?.user?.name?.firstOrNull() ?: 'D').uppercase(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = authSession?.user?.name ?: stringResource(Res.string.status_disconnected),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = authSession?.serverUrl
                                    ?: (syncStatus.lastSyncedAt?.let {
                                        stringResource(Res.string.last_synced_fmt, formatLocalDateTimeShort(it))
                                    } ?: stringResource(Res.string.never_synced)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (authSession != null) {
                            IconButton(onClick = viewModel::forceFullResync) {
                                Icon(Icons.Rounded.Sync, contentDescription = stringResource(Res.string.tray_sync_now))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
            }

            // 1. Appearance & Language
            val secAppearanceTitle = stringResource(Res.string.settings_sec_appearance)
            if (matches(secAppearanceTitle, "theme", "dark", "light", "language", "langue", "rtl", themeSummary, settings.language.nativeName)) {
                SettingsAccordionSection(
                    icon = Icons.Rounded.Palette,
                    iconTint = DoFlowColors.Cobalt,
                    title = secAppearanceTitle,
                    summary = "$themeSummary • ${settings.language.nativeName}",
                    expanded = isExpanded(SettingsSectionId.APPEARANCE),
                    onToggleExpand = { toggleSection(SettingsSectionId.APPEARANCE) }
                ) {
                    Text(stringResource(Res.string.settings_theme), style = MaterialTheme.typography.labelLarge)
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

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(stringResource(Res.string.settings_language), style = MaterialTheme.typography.labelLarge)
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
            }

            // 2. Lists & Home Screen
            val secHomeTitle = stringResource(Res.string.settings_sec_home)
            val vis = settings.smartListVisibility
            val enabledSmartCount = listOf(vis.showMyDay, vis.showImportant, vis.showPlanned, vis.showAssignedToMe, vis.showTasks).count { it }
            if (matches(secHomeTitle, "home", "list", "default", "smart", "inbox", "sort", "completed", defaultListLabel)) {
                SettingsAccordionSection(
                    icon = Icons.Rounded.Home,
                    iconTint = DoFlowColors.Emerald,
                    title = secHomeTitle,
                    summary = "$defaultListLabel • $enabledSmartCount/5",
                    expanded = isExpanded(SettingsSectionId.HOME),
                    onToggleExpand = { toggleSection(SettingsSectionId.HOME) }
                ) {
                    var defaultListMenu by remember { mutableStateOf(false) }
                    Text(stringResource(Res.string.settings_default_list), style = MaterialTheme.typography.labelLarge)
                    Box {
                        OutlinedButton(onClick = { defaultListMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(defaultListLabel)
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

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(stringResource(Res.string.settings_default_sort), style = MaterialTheme.typography.labelLarge)
                    var sortMenuOpen by remember { mutableStateOf(false) }
                    val sortLabel = when (settings.defaultSortOption) {
                        TaskSortOption.MANUAL -> stringResource(Res.string.sort_manual)
                        TaskSortOption.DUE_DATE -> stringResource(Res.string.sort_due_date)
                        TaskSortOption.PRIORITY -> stringResource(Res.string.sort_priority)
                        TaskSortOption.ALPHABETICAL -> stringResource(Res.string.sort_alphabetical)
                        TaskSortOption.CREATED_DATE -> stringResource(Res.string.sort_created)
                    }
                    Box {
                        OutlinedButton(onClick = { sortMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(sortLabel)
                        }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            val opts = listOf(
                                TaskSortOption.MANUAL to stringResource(Res.string.sort_manual),
                                TaskSortOption.DUE_DATE to stringResource(Res.string.sort_due_date),
                                TaskSortOption.PRIORITY to stringResource(Res.string.sort_priority),
                                TaskSortOption.ALPHABETICAL to stringResource(Res.string.sort_alphabetical),
                                TaskSortOption.CREATED_DATE to stringResource(Res.string.sort_created)
                            )
                            opts.forEach { (opt, lbl) ->
                                DropdownMenuItem(
                                    text = { Text(lbl) },
                                    onClick = { viewModel.setDefaultSortOption(opt); sortMenuOpen = false }
                                )
                            }
                        }
                    }

                    ToggleRow(stringResource(Res.string.settings_show_completed_default), settings.showCompletedTasks) {
                        viewModel.setShowCompletedTasks(it)
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(stringResource(Res.string.settings_smart_lists), style = MaterialTheme.typography.labelLarge)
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
            }

            // 3. Interactions & Feedback
            val secInteractionsTitle = stringResource(Res.string.settings_sec_interactions)
            val feedbackSummary = buildList {
                if (settings.completionSoundEnabled) add(stringResource(Res.string.settings_completion_sound))
                if (settings.hapticsEnabled) add(stringResource(Res.string.settings_haptics))
            }.joinToString(" • ")
            if (matches(secInteractionsTitle, "sound", "chime", "haptic", "vibration", "feedback")) {
                SettingsAccordionSection(
                    icon = Icons.Rounded.Vibration,
                    iconTint = DoFlowColors.Amber,
                    title = secInteractionsTitle,
                    summary = feedbackSummary.ifBlank { "Off" },
                    expanded = isExpanded(SettingsSectionId.INTERACTIONS),
                    onToggleExpand = { toggleSection(SettingsSectionId.INTERACTIONS) }
                ) {
                    ToggleRow(
                        label = stringResource(Res.string.settings_completion_sound),
                        checked = settings.completionSoundEnabled,
                        onCheckedChange = viewModel::setCompletionSound
                    )
                    ToggleRow(
                        label = stringResource(Res.string.settings_haptics),
                        checked = settings.hapticsEnabled,
                        onCheckedChange = viewModel::setHapticsEnabled
                    )
                }
            }

            // 4. Focus & Pomodoro
            val secFocusTitle = stringResource(Res.string.settings_sec_focus)
            val pomo = settings.pomodoroConfig
            if (matches(secFocusTitle, "pomodoro", "focus", "timer", "break", "chime", "fullscreen")) {
                SettingsAccordionSection(
                    icon = Icons.Rounded.Timer,
                    iconTint = DoFlowColors.Crimson,
                    title = secFocusTitle,
                    summary = "${pomo.workMinutes}m / ${pomo.shortBreakMinutes}m / ${pomo.longBreakMinutes}m",
                    expanded = isExpanded(SettingsSectionId.FOCUS),
                    onToggleExpand = { toggleSection(SettingsSectionId.FOCUS) }
                ) {
                    val mods = settings.modules
                    ToggleRow(stringResource(Res.string.settings_module_pomodoro), mods.pomodoroEnabled) {
                        viewModel.setModuleFlags(mods.copy(pomodoroEnabled = it))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    var workText by remember(pomo.workMinutes) { mutableStateOf(pomo.workMinutes.toString()) }
                    var shortText by remember(pomo.shortBreakMinutes) { mutableStateOf(pomo.shortBreakMinutes.toString()) }
                    var longText by remember(pomo.longBreakMinutes) { mutableStateOf(pomo.longBreakMinutes.toString()) }
                    var intervalText by remember(pomo.longBreakInterval) { mutableStateOf(pomo.longBreakInterval.toString()) }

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
                    Button(
                        onClick = {
                            viewModel.setPomodoroConfig(
                                pomo.copy(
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
                    ToggleRow(
                        label = stringResource(Res.string.settings_pomo_default_fullscreen),
                        checked = pomo.defaultFullScreen,
                        onCheckedChange = viewModel::setPomodoroDefaultFullScreen
                    )
                    ToggleRow(
                        label = stringResource(Res.string.pomodoro_chime_label),
                        checked = pomo.finishChimeEnabled,
                        onCheckedChange = viewModel::setPomodoroChime
                    )
                }
            }

            // 5. Smart Features & Modules
            val secSmartTitle = stringResource(Res.string.settings_sec_smart)
            val mods = settings.modules
            val smartSummary = buildList {
                if (mods.whatToDoNowEnabled) add(stringResource(Res.string.settings_module_what_now))
                if (mods.calendarLinkingEnabled) add(stringResource(Res.string.settings_module_calendar))
                if (mods.recurrenceEnabled) add(stringResource(Res.string.settings_module_recurrence))
            }.joinToString(" • ")
            if (matches(secSmartTitle, "smart", "what", "now", "recommend", "calendar", "recurrence", "repeat", "module")) {
                SettingsAccordionSection(
                    icon = Icons.Rounded.AutoAwesome,
                    iconTint = DoFlowColors.Teal,
                    title = secSmartTitle,
                    summary = smartSummary.ifBlank { "Off" },
                    expanded = isExpanded(SettingsSectionId.SMART),
                    onToggleExpand = { toggleSection(SettingsSectionId.SMART) }
                ) {
                    ToggleRow(stringResource(Res.string.settings_module_what_now), mods.whatToDoNowEnabled) {
                        viewModel.setModuleFlags(mods.copy(whatToDoNowEnabled = it))
                    }
                    ToggleRow(stringResource(Res.string.settings_module_calendar), mods.calendarLinkingEnabled) {
                        viewModel.setModuleFlags(mods.copy(calendarLinkingEnabled = it))
                    }
                    ToggleRow(stringResource(Res.string.settings_module_recurrence), mods.recurrenceEnabled) {
                        viewModel.setModuleFlags(mods.copy(recurrenceEnabled = it))
                    }
                }
            }

            // 6. OpenTodo Server & Sync
            val secServerTitle = stringResource(Res.string.settings_sec_server)
            if (matches(secServerTitle, "server", "opentodo", "sync", "conflict", "e2ee", "encryption", "auth")) {
                SettingsAccordionSection(
                    icon = Icons.Rounded.CloudSync,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = secServerTitle,
                    summary = if (authSession != null) {
                        "${authSession.serverUrl} • $syncStrategyLabel"
                    } else {
                        stringResource(Res.string.status_disconnected)
                    },
                    expanded = isExpanded(SettingsSectionId.SERVER),
                    onToggleExpand = { toggleSection(SettingsSectionId.SERVER) }
                ) {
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

                    E2eeSettingsCard(
                        e2eeState = e2eeState,
                        onUnlockPassphrase = onUnlockE2eePassphrase,
                        onUnlockRecoveryKey = onUnlockE2eeRecoveryKey,
                        onLock = onLockE2ee
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(stringResource(Res.string.settings_bg_sync_level), style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val levels = listOf(
                            BackgroundSyncLevel.OFF to stringResource(Res.string.settings_bg_sync_off),
                            BackgroundSyncLevel.BATTERY_SAVER to stringResource(Res.string.settings_bg_sync_battery_saver),
                            BackgroundSyncLevel.BALANCED to stringResource(Res.string.settings_bg_sync_balanced),
                            BackgroundSyncLevel.RESPONSIVE to stringResource(Res.string.settings_bg_sync_responsive)
                        )
                        levels.forEachIndexed { idx, (lvl, label) ->
                            SegmentedButton(
                                selected = settings.backgroundSyncLevel == lvl,
                                onClick = { viewModel.setBackgroundSyncLevel(lvl) },
                                shape = SegmentedButtonDefaults.itemShape(idx, levels.size)
                            ) {
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    val bgSyncDesc = when (settings.backgroundSyncLevel) {
                        BackgroundSyncLevel.OFF -> stringResource(Res.string.settings_bg_sync_desc_off)
                        BackgroundSyncLevel.BATTERY_SAVER -> stringResource(Res.string.settings_bg_sync_desc_battery_saver)
                        BackgroundSyncLevel.BALANCED -> stringResource(Res.string.settings_bg_sync_desc_balanced)
                        BackgroundSyncLevel.RESPONSIVE -> stringResource(Res.string.settings_bg_sync_desc_responsive)
                    }
                    Text(
                        text = bgSyncDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (settings.backgroundSyncLevel == BackgroundSyncLevel.BATTERY_SAVER) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(Res.string.settings_sync_interval_fmt, settings.periodicSyncIntervalMinutes.coerceAtLeast(15)),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall
                            )
                            listOf(30, 60, 120, 240).forEach { preset ->
                                OutlinedButton(
                                    onClick = { viewModel.setPeriodicIntervalMinutes(preset) },
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("${preset}m", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    if (settings.backgroundSyncLevel != BackgroundSyncLevel.OFF) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(Res.string.settings_sync_wifi_only),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = settings.syncWifiOnly,
                                onCheckedChange = { viewModel.setSyncWifiOnly(it) }
                            )
                        }
                        Text(
                            text = stringResource(Res.string.settings_sync_android_min_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(stringResource(Res.string.settings_conflict_policy), style = MaterialTheme.typography.labelLarge)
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
            }

            // 6b. Security & Privacy (App Lock, Biometrics & Hidden Encrypted Lists)
            val secSecurityTitle = stringResource(Res.string.settings_sec_security)
            if (matches(secSecurityTitle, "security", "lock", "password", "pin", "biometric", "hidden", "vault", "privacy")) {
                val appLockSummary = stringResource(
                    if (settings.appLockEnabled) Res.string.settings_app_lock_summary_on else Res.string.settings_app_lock_summary_off
                )
                SettingsAccordionSection(
                    icon = Icons.Rounded.Lock,
                    iconTint = DoFlowColors.Violet,
                    title = secSecurityTitle,
                    summary = appLockSummary,
                    expanded = isExpanded(SettingsSectionId.SECURITY),
                    onToggleExpand = { toggleSection(SettingsSectionId.SECURITY) }
                ) {
                    ToggleRow(
                        label = stringResource(Res.string.settings_app_lock_title),
                        checked = settings.appLockEnabled,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable) {
                                showAppLockSetupDialog = true
                            } else {
                                showAppLockDisableDialog = true
                            }
                        }
                    )
                    if (settings.appLockEnabled) {
                        ToggleRow(
                            label = stringResource(Res.string.settings_app_lock_biometrics),
                            checked = settings.appLockBiometricsEnabled,
                            onCheckedChange = { viewModel.setAppLockPrefs(biometricsEnabled = it) }
                        )
                        ToggleRow(
                            label = stringResource(Res.string.settings_app_lock_flag_secure),
                            checked = settings.appLockFlagSecure,
                            onCheckedChange = { viewModel.setAppLockPrefs(flagSecure = it) }
                        )
                        ToggleRow(
                            label = stringResource(Res.string.settings_app_lock_hide_widgets),
                            checked = settings.appLockHideWidgets,
                            onCheckedChange = { viewModel.setAppLockPrefs(hideWidgets = it) }
                        )
                        Text(stringResource(Res.string.settings_app_lock_timeout), style = MaterialTheme.typography.labelLarge)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            val options = listOf(
                                0 to stringResource(Res.string.app_lock_timeout_now),
                                1 to "1m",
                                5 to "5m",
                                15 to "15m",
                                30 to "30m"
                            )
                            options.forEachIndexed { idx, (min, lbl) ->
                                SegmentedButton(
                                    selected = settings.appLockTimeoutMinutes == min,
                                    onClick = { viewModel.setAppLockPrefs(timeoutMinutes = min) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, options.size)
                                ) { Text(lbl, maxLines = 1) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { showAppLockSetupDialog = true }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(Res.string.settings_app_lock_change_pw), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(onClick = onLockAppNow, modifier = Modifier.weight(1f)) {
                                Text(stringResource(Res.string.settings_app_lock_now), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(stringResource(Res.string.vault_section_title), style = MaterialTheme.typography.labelLarge)
                    val vaultProjects = projects.filter { it.isVault }
                    val lockedVaults = vaultProjects.filter { it.isVaultLocked }
                    val unlockedVaults = vaultProjects.filter { !it.isVaultLocked }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(onClick = onOpenCreateHiddenList, modifier = Modifier.weight(1f)) {
                            Text(stringResource(Res.string.vault_create_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (lockedVaults.isNotEmpty()) {
                            OutlinedButton(onClick = onOpenUnlockHiddenList, modifier = Modifier.weight(1f)) {
                                Text(stringResource(Res.string.vault_unlock_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else if (unlockedVaults.isNotEmpty()) {
                            OutlinedButton(onClick = onLockAllVaults, modifier = Modifier.weight(1f)) {
                                Text(stringResource(Res.string.vault_lock_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    unlockedVaults.forEach { vault ->
                        ToggleRow(
                            label = "${vault.name} — ${stringResource(Res.string.vault_keep_unlocked)}",
                            checked = isVaultKeepUnlocked(vault.id),
                            onCheckedChange = { keep -> onToggleVaultKeepUnlocked(vault.id, keep) }
                        )
                    }
                }
            }

            // 7. Desktop & Floating Overlay
            val secDesktopTitle = stringResource(Res.string.settings_sec_desktop)
            if (matches(secDesktopTitle, "desktop", "windows", "hotkey", "overlay", "mini", "widget")) {
                SettingsAccordionSection(
                    icon = Icons.Rounded.DesktopWindows,
                    iconTint = DoFlowColors.Cobalt,
                    title = secDesktopTitle,
                    summary = "Ctrl+Shift+Space • $overlayListLabel",
                    expanded = isExpanded(SettingsSectionId.DESKTOP),
                    onToggleExpand = { toggleSection(SettingsSectionId.DESKTOP) }
                ) {
                    Text(
                        text = stringResource(Res.string.settings_desktop_hotkey),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            viewModel.setDesktopPaneWidths(
                                DesktopPaneBounds.DEFAULT_SIDEBAR_DP,
                                DesktopPaneBounds.DEFAULT_DETAIL_DP
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(Res.string.settings_desktop_reset_panes))
                    }
                    Text(stringResource(Res.string.settings_desktop_close_behavior), style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val behaviors = listOf(
                            DesktopCloseBehavior.ASK to stringResource(Res.string.settings_desktop_close_ask),
                            DesktopCloseBehavior.MINIMIZE_TO_TRAY to stringResource(Res.string.settings_desktop_close_tray),
                            DesktopCloseBehavior.EXIT to stringResource(Res.string.settings_desktop_close_exit)
                        )
                        behaviors.forEachIndexed { idx, (beh, label) ->
                            SegmentedButton(
                                selected = settings.desktopCloseBehavior == beh,
                                onClick = { viewModel.setDesktopCloseBehavior(beh) },
                                shape = SegmentedButtonDefaults.itemShape(idx, behaviors.size)
                            ) {
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Text(stringResource(Res.string.settings_overlay_default_list), style = MaterialTheme.typography.labelLarge)
                    var overlayMenuOpen by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { overlayMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(overlayListLabel)
                        }
                        DropdownMenu(expanded = overlayMenuOpen, onDismissRequest = { overlayMenuOpen = false }) {
                            listOf(
                                SmartListType.MY_DAY to stringResource(Res.string.smart_my_day),
                                SmartListType.IMPORTANT to stringResource(Res.string.smart_important),
                                SmartListType.TASKS to stringResource(Res.string.smart_tasks)
                            ).forEach { (smart, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = { viewModel.setOverlayListId(smart.stableId); overlayMenuOpen = false }
                                )
                            }
                            projects.forEach { proj ->
                                DropdownMenuItem(
                                    text = { Text(proj.name) },
                                    onClick = { viewModel.setOverlayListId(proj.id); overlayMenuOpen = false }
                                )
                            }
                        }
                    }
                }
            }

            // 8. Storage & Diagnostics
            val secStorageTitle = stringResource(Res.string.settings_db_section)
            if (matches(secStorageTitle, "storage", "cache", "resync", "logs", "debug", "database", "rejected", "failed", "stuck", "retry")) {
                val storageSummary = if (stuckSyncItems.isNotEmpty()) {
                    stringResource(Res.string.settings_stuck_sync_badge_fmt, stuckSyncItems.size)
                } else {
                    "${stringResource(Res.string.settings_force_resync)} • ${stringResource(Res.string.settings_export_logs)}"
                }
                SettingsAccordionSection(
                    icon = Icons.Rounded.Storage,
                    iconTint = if (stuckSyncItems.isNotEmpty()) DoFlowColors.Amber else MaterialTheme.colorScheme.secondary,
                    title = secStorageTitle,
                    summary = storageSummary,
                    expanded = isExpanded(SettingsSectionId.STORAGE),
                    onToggleExpand = { toggleSection(SettingsSectionId.STORAGE) }
                ) {
                    if (stuckSyncItems.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = DoFlowColors.Amber.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = DoFlowColors.Amber)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(Res.string.settings_stuck_sync_title_fmt, stuckSyncItems.size),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                Text(
                                    text = stringResource(Res.string.settings_stuck_sync_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val errorSamples = stuckSyncItems
                                    .mapNotNull { item ->
                                        val err = item.last_error?.takeIf { it.isNotBlank() } ?: item.status
                                        "${item.entity_type}.${item.field_name}: $err"
                                    }
                                    .distinct()
                                    .take(3)
                                if (errorSamples.isNotEmpty()) {
                                    Text(
                                        text = errorSamples.joinToString("\n"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = viewModel::retryStuckSyncItems, modifier = Modifier.weight(1f)) {
                                        Text(stringResource(Res.string.settings_stuck_sync_retry), maxLines = 1)
                                    }
                                    TextButton(onClick = { showDiscardStuckConfirm = true }) {
                                        Text(
                                            text = stringResource(Res.string.settings_stuck_sync_discard),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = viewModel::forceFullResync, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Sync, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(Res.string.settings_force_resync), maxLines = 1)
                        }
                        OutlinedButton(onClick = viewModel::exportDebugLogs, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(Res.string.settings_export_logs), maxLines = 1)
                        }
                    }
                    OutlinedButton(onClick = viewModel::clearLocalCache, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(Res.string.settings_clear_cache), color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            // Feedback / Bug Report footer card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(Res.string.settings_feedback_title), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(Res.string.settings_feedback_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(onClick = viewModel::openFeedbackForm) {
                        Text(stringResource(Res.string.settings_feedback_button))
                    }
                }
            }

            // Support / Donate footer card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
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
        }
    }
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
    )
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

    if (showAppLockSetupDialog) {
        AppLockSetupDialog(
            onDismiss = { showAppLockSetupDialog = false },
            onSavePassword = onSetupAppLockPassword
        )
    }

    if (showAppLockDisableDialog) {
        AppLockVerifyDisableDialog(
            onDismiss = { showAppLockDisableDialog = false },
            onVerifyAndDisable = onVerifyDisableAppLock
        )
    }

    if (showDiscardStuckConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardStuckConfirm = false },
            title = { Text(stringResource(Res.string.settings_stuck_sync_discard)) },
            text = { Text(stringResource(Res.string.settings_stuck_sync_discard_confirm)) },
            confirmButton = {
                Button(onClick = {
                    showDiscardStuckConfirm = false
                    viewModel.discardStuckSyncItems()
                }) {
                    Text(stringResource(Res.string.settings_stuck_sync_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardStuckConfirm = false }) {
                    Text(stringResource(Res.string.detail_close))
                }
            }
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
