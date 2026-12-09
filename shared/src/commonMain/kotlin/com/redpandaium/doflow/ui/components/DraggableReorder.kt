package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Clean drag handle that moves items vertically via pointer/touch drag without interfering
 * with LazyColumn scrolling, row selection, or checkbox taps.
 */
@Composable
fun DragReorderHandle(
    index: Int,
    itemCount: Int,
    onMoveStep: (direction: Int) -> Unit,
    contentDescription: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
    stepHeightDp: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val latestIndex by rememberUpdatedState(index)
    val latestCount by rememberUpdatedState(itemCount)
    val latestOnMove by rememberUpdatedState(onMoveStep)
    var accumulatedY by remember { mutableFloatStateOf(0f) }
    var lastMovedFrom by remember { mutableIntStateOf(-1) }

    Icon(
        imageVector = Icons.Rounded.DragIndicator,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
            .size(18.dp)
            .pointerInput(index, itemCount) {
                val thresholdPx = stepHeightDp.toPx().coerceAtLeast(24f)
                detectDragGestures(
                    onDragStart = {
                        accumulatedY = 0f
                        lastMovedFrom = latestIndex
                    },
                    onDragEnd = { accumulatedY = 0f },
                    onDragCancel = { accumulatedY = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumulatedY += dragAmount.y
                        if (accumulatedY > thresholdPx && latestIndex < latestCount - 1) {
                            accumulatedY -= thresholdPx
                            latestOnMove(+1)
                        } else if (accumulatedY < -thresholdPx && latestIndex > 0) {
                            accumulatedY += thresholdPx
                            latestOnMove(-1)
                        }
                    }
                )
            }
    )
}
