package com.redpandaium.doflow.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.itemsIndexed
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.layout.wrapContentWidth
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.redpandaium.doflow.DoFlowApplication
import com.redpandaium.doflow.MainActivity
import com.redpandaium.doflow.R
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.ProjectRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.platform.SoundEffects
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.due_today
import com.redpandaium.doflow.resources.due_tomorrow
import com.redpandaium.doflow.resources.smart_assigned
import com.redpandaium.doflow.resources.smart_important
import com.redpandaium.doflow.resources.smart_my_day
import com.redpandaium.doflow.resources.smart_planned
import com.redpandaium.doflow.resources.smart_tasks
import com.redpandaium.doflow.resources.widget_empty
import com.redpandaium.doflow.resources.widget_quick_add
import com.redpandaium.doflow.resources.widget_locked_message
import com.redpandaium.doflow.resources.widget_refresh
import com.redpandaium.doflow.resources.widget_settings_title
import com.redpandaium.doflow.resources.widget_switch_list_cd
import com.redpandaium.doflow.util.DateHelpers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.jetbrains.compose.resources.getString
import org.koin.core.context.GlobalContext

class DoFlowGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        DoFlowApplication.ensureKoinStarted(context)
        val koin = GlobalContext.get()
        val taskRepository = koin.get<TaskRepository>()
        val projectRepository = koin.get<ProjectRepository>()
        val authRepository = koin.get<AuthRepository>()
        val settingsRepository = koin.get<SettingsRepository>()

        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(-1)

        val (initialConfig, initialSettings, stringsBundle, lockedText) = coroutineScope {
            val cfg = if (appWidgetId >= 0) WidgetConfigStore.getConfig(context, appWidgetId) else WidgetConfig()
            val settingsDeferred = async { settingsRepository.getSettings() }
            val emptyDeferred = async { getString(Res.string.widget_empty) }
            val lockedDeferred = async { getString(Res.string.widget_locked_message) }
            val refreshDeferred = async { getString(Res.string.widget_refresh) }
            val quickAddDeferred = async { getString(Res.string.widget_quick_add) }
            val switchListDeferred = async { getString(Res.string.widget_switch_list_cd) }
            val settingsDescDeferred = async { getString(Res.string.widget_settings_title) }
            val todayDeferred = async { getString(Res.string.due_today) }
            val tomorrowDeferred = async { getString(Res.string.due_tomorrow) }
            QuadWidgetInit(
                cfg,
                settingsDeferred.await(),
                WidgetStaticStrings(
                    emptyText = emptyDeferred.await(),
                    refreshDesc = refreshDeferred.await(),
                    quickAddDesc = quickAddDeferred.await(),
                    switchListDesc = switchListDeferred.await(),
                    settingsDesc = settingsDescDeferred.await(),
                    todayLabel = todayDeferred.await(),
                    tomorrowLabel = tomorrowDeferred.await()
                ),
                lockedDeferred.await()
            )
        }

        val initialIsDark = WidgetThemeAndHelpers.resolveIsDark(context, initialSettings.themeMode)
        val initialHideForLock = initialSettings.appLockEnabled && initialSettings.appLockHideWidgets
        val initialListTitle = resolveLocalizedTitle(initialConfig.listId, projectRepository)
        val initialTasks = if (initialHideForLock) emptyList() else loadWidgetTasks(
            taskRepository = taskRepository,
            config = initialConfig,
            userId = authRepository.session.value?.user?.id,
            todayLabel = stringsBundle.todayLabel,
            tomorrowLabel = stringsBundle.tomorrowLabel
        )

        provideContent {
            val changeVersion by WidgetConfigStore.changeVersion.collectAsState()
            var config by remember { mutableStateOf(initialConfig) }
            var isDark by remember { mutableStateOf(initialIsDark) }
            var listTitle by remember { mutableStateOf(initialListTitle) }
            var tasks by remember { mutableStateOf(initialTasks) }
            var hideForLock by remember { mutableStateOf(initialHideForLock) }
            var lastSeenVersion by remember { mutableStateOf(changeVersion) }

            LaunchedEffect(changeVersion) {
                if (changeVersion == lastSeenVersion) return@LaunchedEffect
                lastSeenVersion = changeVersion
                val updatedConfig = if (appWidgetId >= 0) {
                    WidgetConfigStore.getConfig(context, appWidgetId)
                } else {
                    WidgetConfig()
                }
                val currentSettings = settingsRepository.getSettings()
                val shouldHide = currentSettings.appLockEnabled && currentSettings.appLockHideWidgets
                config = updatedConfig
                isDark = WidgetThemeAndHelpers.resolveIsDark(context, currentSettings.themeMode)
                hideForLock = shouldHide
                listTitle = resolveLocalizedTitle(updatedConfig.listId, projectRepository)
                tasks = if (shouldHide) emptyList() else loadWidgetTasks(
                    taskRepository = taskRepository,
                    config = updatedConfig,
                    userId = authRepository.session.value?.user?.id,
                    todayLabel = stringsBundle.todayLabel,
                    tomorrowLabel = stringsBundle.tomorrowLabel
                )
            }

            GlanceTheme {
                WidgetBody(
                    appWidgetId = appWidgetId,
                    config = config,
                    isDark = isDark,
                    listTitle = listTitle,
                    tasks = tasks,
                    strings = if (hideForLock) stringsBundle.copy(emptyText = lockedText) else stringsBundle,
                    context = context
                )
            }
        }
    }

    private suspend fun loadWidgetTasks(
        taskRepository: TaskRepository,
        config: WidgetConfig,
        userId: String?,
        todayLabel: String,
        tomorrowLabel: String
    ): List<WidgetTaskRowModel> {
        val smart = SmartListType.fromStableId(config.listId)
        val selection = smart?.let { TaskListSelection.Smart(it) }
            ?: TaskListSelection.CustomProject(config.listId)
        val showProjectBadge = smart != null

        val filtered = taskRepository.getTasksSnapshotForSelection(selection, userId)
            .filter { task ->
                val completionOk = config.showCompleted || !task.isCompleted
                val overdueOk = !config.overdueOnly || DateHelpers.isOverdue(task.dueDate, task.isCompleted)
                completionOk && overdueOk
            }
            .sortedWith(compareBy<TaskItem> { it.isCompleted }.thenBy { it.position })
            .take(30)

        return filtered.map { task ->
            val details = if (config.showTaskDetails) {
                WidgetThemeAndHelpers.formatTaskDetailsFast(task, showProjectBadge, todayLabel, tomorrowLabel)
            } else {
                ""
            }
            WidgetTaskRowModel(task = task, detailsText = details)
        }
    }

    private suspend fun resolveLocalizedTitle(
        listId: String,
        projectRepository: ProjectRepository
    ): String {
        return when (SmartListType.fromStableId(listId)) {
            SmartListType.MY_DAY -> getString(Res.string.smart_my_day)
            SmartListType.IMPORTANT -> getString(Res.string.smart_important)
            SmartListType.PLANNED -> getString(Res.string.smart_planned)
            SmartListType.ASSIGNED_TO_ME -> getString(Res.string.smart_assigned)
            SmartListType.TASKS -> getString(Res.string.smart_tasks)
            null -> projectRepository.getProjectById(listId)?.name ?: getString(Res.string.smart_tasks)
        }
    }
}

private data class QuadWidgetInit(
    val config: WidgetConfig,
    val settings: com.redpandaium.doflow.domain.model.AppSettings,
    val strings: WidgetStaticStrings,
    val lockedText: String
)

private data class WidgetStaticStrings(
    val emptyText: String,
    val refreshDesc: String,
    val quickAddDesc: String,
    val switchListDesc: String,
    val settingsDesc: String,
    val todayLabel: String,
    val tomorrowLabel: String
)

private data class WidgetTaskRowModel(
    val task: TaskItem,
    val detailsText: String
)

@Composable
private fun WidgetBody(
    appWidgetId: Int,
    config: WidgetConfig,
    isDark: Boolean,
    listTitle: String,
    tasks: List<WidgetTaskRowModel>,
    strings: WidgetStaticStrings,
    context: Context
) {
    val palette = WidgetThemeAndHelpers.buildPalette(isDark, config.opacityPercent)

    val openListIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_WIDGET_LIST_ID, config.listId)
        putExtra(MainActivity.EXTRA_WIDGET_OPEN_LIST_ONLY, true)
        data = Uri.parse("doflow://widget/open/${config.listId}")
    }
    val quickAddIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_WIDGET_LIST_ID, config.listId)
        data = Uri.parse("doflow://widget/quickadd/${config.listId}")
    }
    val switchListIntent = if (appWidgetId >= 0) {
        Intent(context, WidgetConfigureActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(WidgetConfigureActivity.EXTRA_SHEET_MODE, WidgetConfigureActivity.MODE_LISTS)
            data = Uri.parse("doflow://widget/lists/$appWidgetId")
        }
    } else null
    val settingsIntent = if (appWidgetId >= 0) {
        Intent(context, WidgetConfigureActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(WidgetConfigureActivity.EXTRA_SHEET_MODE, WidgetConfigureActivity.MODE_SETTINGS)
            data = Uri.parse("doflow://widget/settings/$appWidgetId")
        }
    } else null

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(18.dp)
            .background(ColorProvider(palette.cardBg))
            .clickable(actionStartActivity(openListIntent))
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(ColorProvider(palette.headerBg))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            val switcherModifier = if (switchListIntent != null) {
                GlanceModifier
                    .wrapContentWidth()
                    .cornerRadius(8.dp)
                    .clickable(actionStartActivity(switchListIntent))
                    .padding(vertical = 3.dp, horizontal = 4.dp)
            } else {
                GlanceModifier.wrapContentWidth().padding(vertical = 3.dp, horizontal = 4.dp)
            }

            Row(
                modifier = switcherModifier,
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_app_logo),
                    contentDescription = strings.switchListDesc,
                    modifier = GlanceModifier.size(22.dp)
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                Text(
                    text = listTitle,
                    style = TextStyle(
                        color = ColorProvider(palette.primaryText),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (switchListIntent != null) {
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_chevron_down),
                        contentDescription = strings.switchListDesc,
                        colorFilter = ColorFilter.tint(ColorProvider(palette.secondaryText)),
                        modifier = GlanceModifier.size(16.dp)
                    )
                }
            }

            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .height(32.dp)
                    .clickable(actionStartActivity(openListIntent))
            ) {}

            Box(
                modifier = GlanceModifier
                    .size(32.dp)
                    .cornerRadius(16.dp)
                    .clickable(actionRunCallback<RefreshWidgetAction>()),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_refresh),
                    contentDescription = strings.refreshDesc,
                    colorFilter = ColorFilter.tint(ColorProvider(palette.primaryText)),
                    modifier = GlanceModifier.size(18.dp)
                )
            }

            Box(
                modifier = GlanceModifier
                    .size(32.dp)
                    .cornerRadius(16.dp)
                    .clickable(actionStartActivity(quickAddIntent)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_add),
                    contentDescription = strings.quickAddDesc,
                    colorFilter = ColorFilter.tint(ColorProvider(palette.primaryText)),
                    modifier = GlanceModifier.size(20.dp)
                )
            }

            if (settingsIntent != null) {
                Box(
                    modifier = GlanceModifier
                        .size(32.dp)
                        .cornerRadius(16.dp)
                        .clickable(actionStartActivity(settingsIntent)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_settings),
                        contentDescription = strings.settingsDesc,
                        colorFilter = ColorFilter.tint(ColorProvider(palette.primaryText)),
                        modifier = GlanceModifier.size(18.dp)
                    )
                }
            }
        }

        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ColorProvider(palette.dividerColor))
        ) {}

        if (tasks.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(actionStartActivity(openListIntent))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.emptyText,
                    style = TextStyle(
                        color = ColorProvider(palette.secondaryText),
                        fontSize = config.fontSize.titleSp.sp
                    )
                )
            }
        } else {
            LazyColumn(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp)
            ) {
                itemsIndexed(tasks, itemId = { _, item -> item.task.id.hashCode().toLong() }) { index, item ->
                    val task = item.task
                    val isImportant = task.isImportant || task.priority <= 2
                    val openTaskIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(MainActivity.EXTRA_WIDGET_LIST_ID, config.listId)
                        putExtra(MainActivity.EXTRA_WIDGET_TASK_ID, task.id)
                        data = Uri.parse("doflow://widget/task/${config.listId}/${task.id}")
                    }
                    val circleTint = when {
                        task.priority == 1 -> palette.urgentColor
                        task.priority == 2 -> palette.highColor
                        else -> palette.secondaryText
                    }

                    Column(modifier = GlanceModifier.fillMaxWidth()) {
                        Row(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.Vertical.CenterVertically
                        ) {
                            Box(
                                modifier = GlanceModifier
                                    .size(28.dp)
                                    .cornerRadius(14.dp)
                                    .clickable(
                                        actionRunCallback<ToggleTaskWidgetAction>(
                                            actionParametersOf(WidgetTaskIdKey to task.id)
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    provider = ImageProvider(
                                        if (task.isCompleted) {
                                            R.drawable.ic_widget_check_checked
                                        } else {
                                            R.drawable.ic_widget_check_unchecked
                                        }
                                    ),
                                    contentDescription = null,
                                    colorFilter = if (task.isCompleted) null else ColorFilter.tint(ColorProvider(circleTint)),
                                    modifier = GlanceModifier.size(20.dp)
                                )
                            }

                            Spacer(modifier = GlanceModifier.width(8.dp))

                            Column(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .clickable(actionStartActivity(openTaskIntent))
                            ) {
                                Text(
                                    text = task.title,
                                    style = TextStyle(
                                        color = ColorProvider(if (task.isCompleted) palette.secondaryText else palette.primaryText),
                                        fontSize = config.fontSize.titleSp.sp,
                                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null
                                    ),
                                    maxLines = 2
                                )
                                if (item.detailsText.isNotEmpty()) {
                                    Text(
                                        text = item.detailsText,
                                        style = TextStyle(
                                            color = ColorProvider(
                                                if (DateHelpers.isOverdue(task.dueDate, task.isCompleted)) palette.urgentColor else palette.secondaryText
                                            ),
                                            fontSize = config.fontSize.detailSp.sp
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }

                            Spacer(modifier = GlanceModifier.width(4.dp))

                            if (task.reminderAt != null) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_stat_reminder),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(ColorProvider(palette.accentColor)),
                                    modifier = GlanceModifier.size(13.dp)
                                )
                                Spacer(modifier = GlanceModifier.width(3.dp))
                            }

                            Box(
                                modifier = GlanceModifier
                                    .size(28.dp)
                                    .cornerRadius(14.dp)
                                    .clickable(
                                        actionRunCallback<ToggleImportantWidgetAction>(
                                            actionParametersOf(WidgetTaskIdKey to task.id)
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    provider = ImageProvider(
                                        if (isImportant) R.drawable.ic_widget_star_filled else R.drawable.ic_widget_star_outline
                                    ),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(
                                        ColorProvider(if (isImportant) palette.starActiveColor else palette.secondaryText.copy(alpha = 0.72f))
                                    ),
                                    modifier = GlanceModifier.size(18.dp)
                                )
                            }
                        }

                        if (index < tasks.lastIndex) {
                            Box(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp)
                            ) {
                                Box(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(ColorProvider(palette.dividerColor))
                                ) {}
                            }
                        }
                    }
                }
                item {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clickable(actionStartActivity(openListIntent))
                    ) {}
                }
            }
        }
    }
}

val WidgetTaskIdKey = ActionParameters.Key<String>("widget_task_id")

class ToggleTaskWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        DoFlowApplication.ensureKoinStarted(context)
        val taskId = parameters[WidgetTaskIdKey] ?: return
        val koin = GlobalContext.get()
        val taskRepo = koin.get<TaskRepository>()
        val authRepo = koin.get<AuthRepository>()
        val settingsRepo = koin.get<SettingsRepository>()
        val sound = koin.get<SoundEffects>()

        val (completedNow, _) = taskRepo.toggleTaskCompletionWithNextDue(taskId, authRepo.session.value?.user?.id)
        if (completedNow && settingsRepo.getSettings().completionSoundEnabled) {
            sound.playCompletionChime()
        }
        // Refresh widgets cleanly without double-triggering the active Glance session
        WidgetConfigStore.notifyChanged()
        DoFlowApplication.markDirectWidgetRefresh()
        DoFlowGlanceWidget().update(context.applicationContext, glanceId)
        DoFlowApplication.refreshCalendarAndScheduleWidgetsAsync(context, excludeListGlanceId = glanceId)
    }
}

class ToggleImportantWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        DoFlowApplication.ensureKoinStarted(context)
        val taskId = parameters[WidgetTaskIdKey] ?: return
        val taskRepo = GlobalContext.get().get<TaskRepository>()
        taskRepo.toggleImportant(taskId)
        WidgetConfigStore.notifyChanged()
        DoFlowApplication.markDirectWidgetRefresh()
        DoFlowGlanceWidget().update(context.applicationContext, glanceId)
        DoFlowApplication.refreshCalendarAndScheduleWidgetsAsync(context, excludeListGlanceId = glanceId)
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        DoFlowApplication.ensureKoinStarted(context)
        val syncEngine = GlobalContext.get().get<DeltaSyncEngine>()
        runCatching { syncEngine.syncNow(forceFullResync = false, reconcileSnapshot = true) }
        DoFlowApplication.refreshWidgetsSuspend(context)
    }
}
