package com.redpandaium.doflow.wear.complication

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.redpandaium.doflow.data.repository.TaskRepository
import com.redpandaium.doflow.domain.model.SmartListType
import com.redpandaium.doflow.domain.model.TaskListSelection
import com.redpandaium.doflow.wear.DoFlowWearApplication
import com.redpandaium.doflow.wear.WearMainActivity
import com.redpandaium.doflow.wear.tile.WearSurfaceMapper
import org.koin.core.context.GlobalContext

class DoFlowComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? = when (type) {
        ComplicationType.SHORT_TEXT -> buildShortText(openCount = 4, tapAction = null)
        ComplicationType.RANGED_VALUE -> buildRangedValue(done = 3, total = 7, tapAction = null)
        else -> null
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        DoFlowWearApplication.ensureKoinStarted(this)
        val taskRepo = GlobalContext.getOrNull()?.get<TaskRepository>()
        val myDayTasks = taskRepo?.getTasksSnapshotForSelection(TaskListSelection.Smart(SmartListType.MY_DAY)).orEmpty()
        val summary = WearSurfaceMapper.buildComplicationSummary(myDayTasks)

        val tapIntent = Intent(this, WearMainActivity::class.java)
        val tapPendingIntent = PendingIntent.getActivity(
            this,
            request.complicationInstanceId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return when (request.complicationType) {
            ComplicationType.SHORT_TEXT -> buildShortText(summary.openCount, tapPendingIntent)
            ComplicationType.RANGED_VALUE -> buildRangedValue(summary.doneCount, summary.totalCount, tapPendingIntent)
            else -> null
        }
    }

    private fun buildShortText(openCount: Int, tapAction: PendingIntent?): ShortTextComplicationData =
        ShortTextComplicationData.Builder(
            text = PlainComplicationText.Builder("$openCount").build(),
            contentDescription = PlainComplicationText.Builder("DoFlow: $openCount open tasks").build()
        )
            .setTitle(PlainComplicationText.Builder("DoFlow").build())
            .setTapAction(tapAction)
            .build()

    private fun buildRangedValue(done: Int, total: Int, tapAction: PendingIntent?): RangedValueComplicationData =
        RangedValueComplicationData.Builder(
            value = done.toFloat(),
            min = 0f,
            max = total.coerceAtLeast(1).toFloat(),
            contentDescription = PlainComplicationText.Builder("DoFlow: $done of $total completed").build()
        )
            .setText(PlainComplicationText.Builder("$done/$total").build())
            .setTitle(PlainComplicationText.Builder("DoFlow").build())
            .setTapAction(tapAction)
            .build()
}
