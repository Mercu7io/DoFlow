package com.redpandaium.doflow.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.priority_high
import com.redpandaium.doflow.resources.priority_medium
import com.redpandaium.doflow.resources.priority_normal
import com.redpandaium.doflow.resources.priority_urgent
import org.jetbrains.compose.resources.StringResource

data class PriorityVisual(
    val level: Int,
    val labelRes: StringResource,
    val color: Color,
    val isHighlighted: Boolean
)

@Composable
fun priorityVisualFor(priority: Int): PriorityVisual = when (priority.coerceIn(1, 4)) {
    1 -> PriorityVisual(
        level = 1,
        labelRes = Res.string.priority_urgent,
        color = DoFlowColors.Crimson,
        isHighlighted = true
    )
    2 -> PriorityVisual(
        level = 2,
        labelRes = Res.string.priority_high,
        color = DoFlowColors.Amber,
        isHighlighted = true
    )
    3 -> PriorityVisual(
        level = 3,
        labelRes = Res.string.priority_medium,
        color = DoFlowColors.Cobalt,
        isHighlighted = false
    )
    else -> PriorityVisual(
        level = 4,
        labelRes = Res.string.priority_normal,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        isHighlighted = false
    )
}
