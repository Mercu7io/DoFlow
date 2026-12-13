package com.redpandaium.doflow.wear.tile

import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.redpandaium.doflow.data.repository.AuthRepository
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskItem
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.wear.DoFlowWearApplication
import com.redpandaium.doflow.wear.WearMainActivity
import com.redpandaium.doflow.wear.datalayer.WearCompanionClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

class DoFlowTileService : TileService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        CallbackToFutureAdapter.getFuture { completer ->
            val job = serviceScope.launch {
                val tile = runCatching {
                    DoFlowWearApplication.ensureKoinStarted(this@DoFlowTileService)
                    val koin = GlobalContext.getOrNull()
                    if (koin != null) {
                        val taskRepo = koin.get<TaskRepository>()
                        val authRepo = koin.get<AuthRepository>()
                        val clickedId = requestParams.currentState.lastClickableId
                        val toggleId = WearSurfaceMapper.parseToggleTaskId(clickedId)
                        if (toggleId != null) {
                            taskRepo.toggleTaskCompletion(toggleId, authRepo.session.value?.user?.id)
                            WearCompanionClient.nudgePhoneSync(this@DoFlowTileService)
                            DoFlowWearApplication.requestWearSurfacesUpdate(this@DoFlowTileService)
                        }
                        val myDay = taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.MY_DAY))
                        val inbox = taskRepo.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.TASKS))
                        val snapshot = WearSurfaceMapper.buildTileSnapshot(myDay, inbox)
                        buildTile(snapshot)
                    } else {
                        buildTile(WearTileSnapshot("DoFlow • My Day", emptyList(), 0))
                    }
                }.getOrElse {
                    buildTile(WearTileSnapshot("DoFlow • My Day", emptyList(), 0))
                }
                completer.set(tile)
            }
            completer.addCancellationListener({ job.cancel() }, Runnable::run)
            "DoFlowTileRequest"
        }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> =
        CallbackToFutureAdapter.getFuture { completer ->
            completer.set(ResourceBuilders.Resources.Builder().setVersion(RESOURCES_VERSION).build())
            "DoFlowTileResources"
        }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildTile(snapshot: WearTileSnapshot): TileBuilders.Tile {
        val column = LayoutElementBuilders.Column.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)

        column.addContent(
            LayoutElementBuilders.Text.Builder()
                .setText("${snapshot.headerLabel} (${snapshot.totalOpen})")
                .setFontStyle(
                    LayoutElementBuilders.FontStyle.Builder()
                        .setSize(sp(13f))
                        .setColor(argb(COLOR_COBALT))
                        .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                        .build()
                )
                .build()
        )
        column.addContent(spacerHeight(6f))

        if (snapshot.tasks.isEmpty()) {
            column.addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText("All clear for today")
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(13f))
                            .setColor(argb(COLOR_TEXT_MUTED))
                            .build()
                    )
                    .build()
            )
        } else {
            snapshot.tasks.forEach { task ->
                column.addContent(buildTaskTileRow(task))
                column.addContent(spacerHeight(4f))
            }
        }

        column.addContent(spacerHeight(6f))
        column.addContent(buildActionRow())

        val rootBox = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder().setColor(argb(COLOR_BLACK)).build()
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(18f))
                            .setEnd(dp(18f))
                            .setTop(dp(16f))
                            .setBottom(dp(14f))
                            .build()
                    )
                    .build()
            )
            .addContent(column.build())
            .build()

        val layout = LayoutElementBuilders.Layout.Builder()
            .setRoot(rootBox)
            .build()

        val timeline = TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(TimelineBuilders.TimelineEntry.Builder().setLayout(layout).build())
            .build()

        return TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setTileTimeline(timeline)
            .setFreshnessIntervalMillis(FRESHNESS_MS)
            .build()
    }

    private fun buildTaskTileRow(task: TaskItem): LayoutElementBuilders.LayoutElement {
        val toggleClickable = ModifiersBuilders.Clickable.Builder()
            .setId("${WearSurfaceMapper.ACTION_TOGGLE_PREFIX}${task.id}")
            .setOnClick(ActionBuilders.LoadAction.Builder().build())
            .build()

        val openClickable = ModifiersBuilders.Clickable.Builder()
            .setId("open:${task.id}")
            .setOnClick(
                launchWearActivity(WearMainActivity.EXTRA_TASK_ID, task.id)
            )
            .build()

        val checkCircle = LayoutElementBuilders.Box.Builder()
            .setWidth(dp(16f))
            .setHeight(dp(16f))
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(toggleClickable)
                    .setBorder(
                        ModifiersBuilders.Border.Builder()
                            .setWidth(dp(1.5f))
                            .setColor(argb(COLOR_COBALT))
                            .build()
                    )
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(8f)).build())
                            .build()
                    )
                    .build()
            )
            .build()

        val titleText = LayoutElementBuilders.Text.Builder()
            .setText(task.title)
            .setMaxLines(1)
            .setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE_END)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(12f))
                    .setColor(argb(COLOR_TEXT_WHITE))
                    .build()
            )
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(openClickable)
                    .build()
            )
            .build()

        return LayoutElementBuilders.Row.Builder()
            .setWidth(expand())
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(COLOR_SURFACE_CARD))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(14f)).build())
                            .build()
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(10f))
                            .setEnd(dp(10f))
                            .setTop(dp(6f))
                            .setBottom(dp(6f))
                            .build()
                    )
                    .build()
            )
            .addContent(checkCircle)
            .addContent(LayoutElementBuilders.Spacer.Builder().setWidth(dp(8f)).build())
            .addContent(titleText)
            .build()
    }

    private fun buildActionRow(): LayoutElementBuilders.LayoutElement {
        return LayoutElementBuilders.Row.Builder()
            .setWidth(wrap())
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(
                buildActionPill(
                    label = "+ Add",
                    bgColor = COLOR_COBALT,
                    extraKey = WearMainActivity.EXTRA_QUICK_ADD
                )
            )
            .addContent(LayoutElementBuilders.Spacer.Builder().setWidth(dp(8f)).build())
            .addContent(
                buildActionPill(
                    label = "Focus",
                    bgColor = COLOR_SURFACE_ELEVATED,
                    extraKey = WearMainActivity.EXTRA_OPEN_POMODORO
                )
            )
            .build()
    }

    private fun buildActionPill(
        label: String,
        bgColor: Int,
        extraKey: String
    ): LayoutElementBuilders.LayoutElement {
        val clickable = ModifiersBuilders.Clickable.Builder()
            .setId("launch:$extraKey")
            .setOnClick(launchWearActivityBoolean(extraKey, true))
            .build()

        return LayoutElementBuilders.Box.Builder()
            .setWidth(wrap())
            .setHeight(wrap())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(clickable)
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(bgColor))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(16f)).build())
                            .build()
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(12f))
                            .setEnd(dp(12f))
                            .setTop(dp(6f))
                            .setBottom(dp(6f))
                            .build()
                    )
                    .build()
            )
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText(label)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(12f))
                            .setColor(argb(COLOR_TEXT_WHITE))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .build()
                    )
                    .build()
            )
            .build()
    }

    private fun launchWearActivity(extraKey: String, value: String): ActionBuilders.LaunchAction =
        ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(WearMainActivity::class.java.name)
                    .addKeyToExtraMapping(extraKey, ActionBuilders.AndroidStringExtra.Builder().setValue(value).build())
                    .build()
            )
            .build()

    private fun launchWearActivityBoolean(extraKey: String, value: Boolean): ActionBuilders.LaunchAction =
        ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(WearMainActivity::class.java.name)
                    .addKeyToExtraMapping(extraKey, ActionBuilders.AndroidBooleanExtra.Builder().setValue(value).build())
                    .build()
            )
            .build()

    private fun spacerHeight(heightDp: Float) =
        LayoutElementBuilders.Spacer.Builder().setHeight(dp(heightDp)).build()

    companion object {
        private const val RESOURCES_VERSION = "1"
        private const val FRESHNESS_MS = 15 * 60 * 1000L
        private const val COLOR_BLACK = 0xFF000000.toInt()
        private const val COLOR_COBALT = 0xFF2564CF.toInt()
        private const val COLOR_SURFACE_CARD = 0xFF1A1D24.toInt()
        private const val COLOR_SURFACE_ELEVATED = 0xFF242934.toInt()
        private const val COLOR_TEXT_WHITE = 0xFFF8FAFC.toInt()
        private const val COLOR_TEXT_MUTED = 0xFF94A3B8.toInt()
    }
}
