package com.redpandaium.doflow.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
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
import androidx.glance.appwidget.updateAll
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
import com.redpandaium.doflow.domain.model.AppThemeMode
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
import com.redpandaium.doflow.resources.steps_progress_fmt
import com.redpandaium.doflow.resources.widget_empty
import com.redpandaium.doflow.resources.widget_quick_add
import com.redpandaium.doflow.resources.widget_refresh
import com.redpandaium.doflow.resources.widget_settings_title
import com.redpandaium.doflow.resources.widget_switch_list_cd
import com.redpandaium.doflow.util.DateHelpers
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

        val initialConfig = if (appWidgetId >= 0) {
            WidgetConfigStore.getConfig(context, appWidgetId)
        } else {
            WidgetConfig()
        }

        val initialSettings = settingsRepository.getSettings()
        val initialIsDark = resolveIsDark(context, initialSettings.themeMode)
        val initialListTitle = resolveLocalizedTitle(initialConfig.listId, projectRepository)
        val emptyText = getString(Res.string.widget_empty)
        val refreshDesc = getString(Res.string.widget_refresh)
        val quickAddDesc = getString(Res.string.widget_quick_add)
        val switchListDesc = getString(Res.string.widget_switch_list_cd)
        val settingsDesc = getString(Res.string.widget_settings_title)
        val todayLabel = getString(Res.string.due_today)
        val tomorrowLabel = getString(Res.string.due_tomorrow)

        val initialTasks = loadWidgetTasks(
            taskRepository = taskRepository,
            config = initialConfig,
            userId = authRepository.session.value?.user?.id,
            todayLabel = todayLabel,
            tomorrowLabel = tomorrowLabel
        )

        provideContent {
            val changeVersion by WidgetConfigStore.changeVersion.collectAsState()
            var config by remember { mutableStateOf(initialConfig) }
            var isDark by remember { mutableStateOf(initialIsDark) }
            var listTitle by remember { mutableStateOf(initialListTitle) }
            var tasks by remember { mutableStateOf(initialTasks) }

            LaunchedEffect(changeVersion) {
                val updatedConfig = if (appWidgetId >= 0) {
                    WidgetConfigStore.getConfig(context, appWidgetId)
                } else {
                    WidgetConfig()
                }
                val currentSettings = settingsRepository.getSettings()
                config = updatedConfig
                isDark = resolveIsDark(context, currentSettings.themeMode)
                listTitle = resolveLocalizedTitle(updatedConfig.listId, projectRepository)
                tasks = loadWidgetTasks(
                    taskRepository = taskRepository,
                    config = updatedConfig,
                    userId = authRepository.session.value?.user?.id,
                    todayLabel = todayLabel,
                    tomorrowLabel = tomorrowLabel
                )
            }

            GlanceTheme {
                WidgetBody(
                    appWidgetId = appWidgetId,
                    config = config,
                    isDark = isDark,
                    listTitle = listTitle,
                    tasks = tasks,
                    emptyText = emptyText,
                    refreshDesc = refreshDesc,
                    quickAddDesc = quickAddDesc,
                    switchListDesc = switchListDesc,
                    settingsDesc = settingsDesc,
                    context = context
                )
            }
        }
    }

    private fun resolveIsDark(context: Context, themeMode: AppThemeMode): Boolean = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM ->
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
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
                buildTaskDetails(task, showProjectBadge, todayLabel, tomorrowLabel)
            } else {
                ""
            }
            WidgetTaskRowModel(
                task = task,
                detailsText = details
            )
        }
    }

    private suspend fun buildTaskDetails(
        task: TaskItem,
        showProjectBadge: Boolean,
        todayLabel: String,
        tomorrowLabel: String
    ): String {
        val parts = mutableListOf<String>()
        val projectName = task.projectName
        if (showProjectBadge && !projectName.isNullOrBlank()) {
            parts.add(projectName)
        }
        if (task.totalSteps > 0) {
            parts.add(getString(Res.string.steps_progress_fmt, task.completedSteps, task.totalSteps))
        }
        val dueDate = task.dueDate
        if (!dueDate.isNullOrBlank()) {
            val dueText = when {
                DateHelpers.isToday(dueDate) -> todayLabel
                DateHelpers.isTomorrow(dueDate) -> tomorrowLabel
                else -> dueDate
            }
            parts.add(if (task.dueTime != null) "$dueText ${task.dueTime}" else dueText)
        }
        return parts.joinToString(" • ")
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
    emptyText: String,
    refreshDesc: String,
    quickAddDesc: String,
    switchListDesc: String,
    settingsDesc: String,
    context: Context
) {
    val bodyAlpha = (config.opacityPercent.coerceIn(15, 100)) / 100f
    val headerAlpha = (bodyAlpha + 0.14f).coerceIn(0.35f, 0.98f)

    val cardBg = if (isDark) Color(0xFF1A1C20).copy(alpha = bodyAlpha) else Color(0xFFFFFFFF).copy(alpha = bodyAlpha)
    val headerBg = if (isDark) Color(0xFF282B30).copy(alpha = headerAlpha) else Color(0xFFEEF2F7).copy(alpha = headerAlpha)
    val primaryText = if (isDark) Color(0xFFF3F4F6) else Color(0xFF181A1E)
    val secondaryText = if (isDark) Color(0xFFA1A6B0) else Color(0xFF5F6368)
    val dividerColor = if (isDark) Color(0x36FFFFFF) else Color(0x22000000)
    val accentColor = if (isDark) Color(0xFF6BA5FF) else Color(0xFF2564CF)
    val starActiveColor = Color(0xFFEC4899)
    val urgentColor = Color(0xFFEF4444)
    val highColor = Color(0xFFF59E0B)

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
            .background(ColorProvider(cardBg))
            .clickable(actionStartActivity(openListIntent))
    ) {
        // MS To Do Style Top Bar: [Mini Logo + Current List v] + [Blank opens list] + Refresh + Quick Add + Settings Gear
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(ColorProvider(headerBg))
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
                    contentDescription = switchListDesc,
                    modifier = GlanceModifier.size(22.dp)
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                Text(
                    text = listTitle,
                    style = TextStyle(
                        color = ColorProvider(primaryText),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (switchListIntent != null) {
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_chevron_down),
                        contentDescription = switchListDesc,
                        colorFilter = ColorFilter.tint(ColorProvider(secondaryText)),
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
                    contentDescription = refreshDesc,
                    colorFilter = ColorFilter.tint(ColorProvider(primaryText)),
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
                    contentDescription = quickAddDesc,
                    colorFilter = ColorFilter.tint(ColorProvider(primaryText)),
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
                        contentDescription = settingsDesc,
                        colorFilter = ColorFilter.tint(ColorProvider(primaryText)),
                        modifier = GlanceModifier.size(18.dp)
                    )
                }
            }
        }

        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ColorProvider(dividerColor))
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
                    text = emptyText,
                    style = TextStyle(
                        color = ColorProvider(secondaryText),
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
                        task.priority == 1 -> urgentColor
                        task.priority == 2 -> highColor
                        else -> secondaryText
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
                                        color = ColorProvider(if (task.isCompleted) secondaryText else primaryText),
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
                                                if (DateHelpers.isOverdue(task.dueDate, task.isCompleted)) urgentColor else secondaryText
                                            ),
                                            fontSize = config.fontSize.detailSp.sp
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }

                            Spacer(modifier = GlanceModifier.width(4.dp))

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
                                        ColorProvider(if (isImportant) starActiveColor else secondaryText.copy(alpha = 0.72f))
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
                                        .background(ColorProvider(dividerColor))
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
        DoFlowApplication.refreshWidgetsSuspend(context)
    }
}

class ToggleImportantWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        DoFlowApplication.ensureKoinStarted(context)
        val taskId = parameters[WidgetTaskIdKey] ?: return
        val taskRepo = GlobalContext.get().get<TaskRepository>()
        taskRepo.toggleImportant(taskId)
        DoFlowApplication.refreshWidgetsSuspend(context)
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
