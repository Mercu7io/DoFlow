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
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.redpandaium.doflow.DoFlowApplication
import com.redpandaium.doflow.MainActivity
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
import com.redpandaium.doflow.resources.smart_assigned
import com.redpandaium.doflow.resources.smart_important
import com.redpandaium.doflow.resources.smart_my_day
import com.redpandaium.doflow.resources.smart_planned
import com.redpandaium.doflow.resources.smart_tasks
import com.redpandaium.doflow.resources.widget_empty
import com.redpandaium.doflow.resources.widget_quick_add
import com.redpandaium.doflow.resources.widget_refresh
import com.redpandaium.doflow.util.DateHelpers
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.koin.core.context.GlobalContext

class DoFlowGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        DoFlowApplication.ensureKoinStarted(context)
        val koin = GlobalContext.get()
        val taskRepository = koin.get<TaskRepository>()
        val projectRepository = koin.get<ProjectRepository>()
        val authRepository = koin.get<AuthRepository>()

        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(-1)

        val initialListId = if (appWidgetId >= 0) {
            WidgetConfigStore.getSelectedListId(context, appWidgetId)
        } else {
            SmartListType.MY_DAY.stableId
        }
        val initialOverdueOnly = if (appWidgetId >= 0) {
            WidgetConfigStore.isOverdueOnly(context, appWidgetId)
        } else {
            false
        }

        val initialListTitle = resolveLocalizedTitle(context, initialListId, projectRepository)
        val emptyText = getString(Res.string.widget_empty)
        val refreshDesc = getString(Res.string.widget_refresh)
        val quickAddDesc = getString(Res.string.widget_quick_add)

        val userId = authRepository.session.value?.user?.id
        val initialTasks = loadWidgetTasks(taskRepository, initialListId, initialOverdueOnly, userId)

        provideContent {
            val changeVersion by WidgetConfigStore.changeVersion.collectAsState()
            var listId by remember { mutableStateOf(initialListId) }
            var listTitle by remember { mutableStateOf(initialListTitle) }
            var tasks by remember { mutableStateOf(initialTasks) }

            LaunchedEffect(changeVersion) {
                val updatedListId = if (appWidgetId >= 0) {
                    WidgetConfigStore.getSelectedListId(context, appWidgetId)
                } else {
                    SmartListType.MY_DAY.stableId
                }
                val updatedOverdue = if (appWidgetId >= 0) {
                    WidgetConfigStore.isOverdueOnly(context, appWidgetId)
                } else {
                    false
                }
                listId = updatedListId
                listTitle = resolveLocalizedTitle(context, updatedListId, projectRepository)
                tasks = loadWidgetTasks(
                    taskRepository,
                    updatedListId,
                    updatedOverdue,
                    authRepository.session.value?.user?.id
                )
            }

            GlanceTheme {
                WidgetBody(
                    appWidgetId = appWidgetId,
                    listId = listId,
                    listTitle = listTitle,
                    tasks = tasks,
                    emptyText = emptyText,
                    refreshDesc = refreshDesc,
                    quickAddDesc = quickAddDesc,
                    context = context
                )
            }
        }
    }

    private suspend fun loadWidgetTasks(
        taskRepository: TaskRepository,
        listId: String,
        overdueOnly: Boolean,
        userId: String?
    ): List<TaskItem> {
        val selection = SmartListType.fromStableId(listId)
            ?.let { TaskListSelection.Smart(it) }
            ?: TaskListSelection.CustomProject(listId)
        return taskRepository.getTasksSnapshotForSelection(selection, userId)
            .filter { !it.isCompleted && (!overdueOnly || DateHelpers.isOverdue(it.dueDate, false)) }
            .take(25)
    }

    private suspend fun resolveLocalizedTitle(
        context: Context,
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

@Composable
private fun WidgetBody(
    appWidgetId: Int,
    listId: String,
    listTitle: String,
    tasks: List<TaskItem>,
    emptyText: String,
    refreshDesc: String,
    quickAddDesc: String,
    context: Context
) {
    val quickAddIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_WIDGET_LIST_ID, listId)
        data = Uri.parse("doflow://widget/quickadd/$listId")
    }
    val switchListIntent = if (appWidgetId >= 0) {
        Intent(context, WidgetConfigureActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            data = Uri.parse("doflow://widget/configure/$appWidgetId")
        }
    } else {
        null
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(18.dp)
            .background(GlanceTheme.colors.surface)
            .padding(12.dp)
    ) {
        // Header: Selected List Name + Refresh + Prominent "+" quick-add button
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .cornerRadius(12.dp)
                .background(GlanceTheme.colors.primary)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            val titleContainerModifier = if (switchListIntent != null) {
                GlanceModifier
                    .defaultWeight()
                    .cornerRadius(8.dp)
                    .clickable(actionStartActivity(switchListIntent))
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            } else {
                GlanceModifier.defaultWeight().padding(horizontal = 4.dp, vertical = 6.dp)
            }
            Row(
                modifier = titleContainerModifier,
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Text(
                    text = if (switchListIntent != null) "$listTitle ▾" else listTitle,
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Box(
                modifier = GlanceModifier
                    .size(32.dp)
                    .cornerRadius(16.dp)
                    .clickable(actionRunCallback<RefreshWidgetAction>()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "↻",
                    style = TextStyle(color = GlanceTheme.colors.onPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = GlanceModifier.width(6.dp))

            Box(
                modifier = GlanceModifier
                    .size(34.dp)
                    .cornerRadius(17.dp)
                    .background(GlanceTheme.colors.primaryContainer)
                    .clickable(actionStartActivity(quickAddIntent)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+",
                    style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        if (tasks.isEmpty()) {
            Box(
                modifier = GlanceModifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = emptyText,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp)
                )
            }
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(tasks, itemId = { it.id.hashCode().toLong() }) { task ->
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        CheckBox(
                            checked = task.isCompleted,
                            onCheckedChange = actionRunCallback<ToggleTaskWidgetAction>(
                                actionParametersOf(WidgetTaskIdKey to task.id)
                            ),
                            text = task.title,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontSize = 14.sp
                            ),
                            modifier = GlanceModifier.fillMaxWidth()
                        )
                    }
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

        val completedNow = taskRepo.toggleTaskCompletion(taskId, authRepo.session.value?.user?.id)
        if (completedNow && settingsRepo.getSettings().completionSoundEnabled) {
            sound.playCompletionChime()
        }
        WidgetConfigStore.notifyChanged()
        DoFlowGlanceWidget().updateAll(context)
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        DoFlowApplication.ensureKoinStarted(context)
        val syncEngine = GlobalContext.get().get<DeltaSyncEngine>()
        runCatching { syncEngine.syncNow(forceFullResync = false) }
        WidgetConfigStore.notifyChanged()
        DoFlowGlanceWidget().updateAll(context)
    }
}
