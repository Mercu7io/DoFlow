package com.redpandaium.doflow.wear.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.currentBackStackEntryAsState
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.SettingsRepository
import com.redpandaium.doflow.data.sync.DeltaSyncEngine
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.ui.viewmodel.AuthViewModel
import com.redpandaium.doflow.ui.viewmodel.MainShellViewModel
import com.redpandaium.doflow.ui.viewmodel.PomodoroViewModel
import com.redpandaium.doflow.ui.viewmodel.SettingsViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskDetailViewModel
import com.redpandaium.doflow.ui.viewmodel.TaskListViewModel
import com.redpandaium.doflow.wear.theme.DoFlowWearTheme
import kotlinx.coroutines.flow.collectLatest
import org.koin.compose.koinInject

private object WearRoute {
    const val TASKS = "tasks"
    const val LISTS = "lists"
    const val POMODORO = "pomodoro"
    const val SETTINGS = "settings"
    const val DETAIL = "detail/{taskId}"
    fun detail(taskId: String) = "detail/$taskId"
}

@Composable
fun DoFlowWearApp(
    initialListId: String? = null,
    initialTaskId: String? = null,
    initialQuickAdd: Boolean = false,
    initialPomodoro: Boolean = false,
    onInitialIntentsConsumed: () -> Unit = {}
) {
    val shellVm: MainShellViewModel = koinInject()
    val listVm: TaskListViewModel = koinInject()
    val detailVm: TaskDetailViewModel = koinInject()
    val pomodoroVm: PomodoroViewModel = koinInject()
    val authVm: AuthViewModel = koinInject()
    val settingsVm: SettingsViewModel = koinInject()
    val authRepo: AuthRepository = koinInject()
    val settingsRepo: SettingsRepository = koinInject()
    val syncEngine: DeltaSyncEngine = koinInject()

    LaunchedEffect(shellVm, listVm) {
        shellVm.selection.collectLatest { sel ->
            listVm.bindSelection(sel)
        }
    }

    var resolvedStartRoute by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (resolvedStartRoute == null) {
            val startOnLists = runCatching { settingsRepo.getSettings().wearStartOnLists }.getOrDefault(false)
            resolvedStartRoute = if (
                startOnLists &&
                initialListId.isNullOrBlank() &&
                initialTaskId.isNullOrBlank() &&
                !initialQuickAdd &&
                !initialPomodoro
            ) {
                WearRoute.LISTS
            } else {
                WearRoute.TASKS
            }
        }
    }

    val startRoute = resolvedStartRoute
    if (startRoute == null) {
        DoFlowWearTheme {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        }
        return
    }

    val navController = rememberSwipeDismissableNavController()
    val currentBackEntry by navController.currentBackStackEntryAsState()
    val canGoBack = navController.previousBackStackEntry != null || currentBackEntry?.destination?.route != startRoute
    var pendingQuickAdd by remember { mutableStateOf(false) }

    // Ensure Galaxy Watch physical Back button ALWAYS pops back cleanly before closing the app
    BackHandler(enabled = canGoBack) {
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack()
        }
    }

    LaunchedEffect(initialListId, initialTaskId, initialQuickAdd, initialPomodoro) {
        if (!initialListId.isNullOrBlank()) {
            shellVm.selectListById(initialListId)
        } else if (shellVm.selection.value == TaskListSelection.Smart(SmartListType.TASKS)) {
            shellVm.selectList(TaskListSelection.Smart(SmartListType.MY_DAY))
        }
        when {
            initialPomodoro -> navController.navigate(WearRoute.POMODORO) { launchSingleTop = true }
            !initialTaskId.isNullOrBlank() -> navController.navigate(WearRoute.detail(initialTaskId)) { launchSingleTop = true }
            initialQuickAdd -> {
                if (currentBackEntry?.destination?.route != WearRoute.TASKS) {
                    navController.navigate(WearRoute.TASKS) { launchSingleTop = true }
                }
                pendingQuickAdd = true
            }
        }
        if (!initialListId.isNullOrBlank() || !initialTaskId.isNullOrBlank() || initialQuickAdd || initialPomodoro) {
            onInitialIntentsConsumed()
        }
    }

    DoFlowWearTheme {
        SwipeDismissableNavHost(
            navController = navController,
            startDestination = startRoute
        ) {
            composable(WearRoute.TASKS) {
                WearTaskListScreen(
                    shellVm = shellVm,
                    listVm = listVm,
                    triggerQuickAddOnOpen = pendingQuickAdd,
                    onQuickAddConsumed = { pendingQuickAdd = false },
                    onOpenLists = {
                        if (navController.previousBackStackEntry?.destination?.route == WearRoute.LISTS) {
                            navController.popBackStack()
                        } else {
                            navController.navigate(WearRoute.LISTS) { launchSingleTop = true }
                        }
                    },
                    onOpenTask = { taskId ->
                        navController.navigate(WearRoute.detail(taskId)) { launchSingleTop = true }
                    },
                    onOpenPomodoro = {
                        navController.navigate(WearRoute.POMODORO) { launchSingleTop = true }
                    }
                )
            }
            composable(WearRoute.LISTS) {
                WearListsScreen(
                    shellVm = shellVm,
                    onSelectList = { sel ->
                        shellVm.selectList(sel)
                        if (startRoute == WearRoute.LISTS) {
                            navController.navigate(WearRoute.TASKS) { launchSingleTop = true }
                        } else if (!navController.popBackStack(WearRoute.TASKS, inclusive = false)) {
                            navController.navigate(WearRoute.TASKS) { launchSingleTop = true }
                        }
                    },
                    onOpenPomodoro = {
                        navController.navigate(WearRoute.POMODORO) { launchSingleTop = true }
                    },
                    onOpenSettings = {
                        navController.navigate(WearRoute.SETTINGS) { launchSingleTop = true }
                    }
                )
            }
            composable(WearRoute.DETAIL) { entry ->
                val taskId = entry.arguments?.getString("taskId").orEmpty()
                WearTaskDetailScreen(
                    taskId = taskId,
                    detailVm = detailVm,
                    listVm = listVm,
                    pomodoroVm = pomodoroVm,
                    onStartPomodoroForTask = {
                        pomodoroVm.startOrResume()
                        navController.navigate(WearRoute.POMODORO) { launchSingleTop = true }
                    },
                    onDeleted = {
                        if (navController.previousBackStackEntry != null) {
                            navController.popBackStack()
                        }
                    }
                )
            }
            composable(WearRoute.POMODORO) {
                WearPomodoroScreen(pomodoroVm = pomodoroVm)
            }
            composable(WearRoute.SETTINGS) {
                WearSettingsScreen(
                    shellVm = shellVm,
                    authVm = authVm,
                    settingsVm = settingsVm,
                    authRepo = authRepo,
                    syncEngine = syncEngine
                )
            }
        }
    }
}
