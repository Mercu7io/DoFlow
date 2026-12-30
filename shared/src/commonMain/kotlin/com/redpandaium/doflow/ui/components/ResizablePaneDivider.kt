package com.redpandaium.doflow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.redpandaium.doflow.platform.horizontalResizePointerIcon

object DesktopPaneBounds {
    const val DEFAULT_SIDEBAR_DP = 260
    const val MIN_SIDEBAR_DP = 200
    const val MAX_SIDEBAR_DP = 440

    const val DEFAULT_DETAIL_DP = 340
    const val MIN_DETAIL_DP = 280
    const val MAX_DETAIL_DP = 580

    const val MIN_CENTER_DP = 320

    fun clampSidebarWidthDp(
        requestedDp: Float,
        totalWidthDp: Float,
        detailWidthDp: Float,
        isDetailVisible: Boolean
    ): Float {
        val reservedRight = if (isDetailVisible) detailWidthDp else 0f
        val dynamicMax = (totalWidthDp - MIN_CENTER_DP - reservedRight)
            .coerceAtLeast(MIN_SIDEBAR_DP.toFloat())
            .coerceAtMost(MAX_SIDEBAR_DP.toFloat())
        return requestedDp.coerceIn(MIN_SIDEBAR_DP.toFloat(), dynamicMax)
    }

    fun clampDetailWidthDp(
        requestedDp: Float,
        totalWidthDp: Float,
        sidebarWidthDp: Float
    ): Float {
        val dynamicMax = (totalWidthDp - MIN_CENTER_DP - sidebarWidthDp)
            .coerceAtLeast(MIN_DETAIL_DP.toFloat())
            .coerceAtMost(MAX_DETAIL_DP.toFloat())
        return requestedDp.coerceIn(MIN_DETAIL_DP.toFloat(), dynamicMax)
    }

    fun deltaDpForSide(deltaPx: Float, density: Float, isRtl: Boolean, growsWithPointerRight: Boolean): Float {
        if (density <= 0f) return 0f
        val base = deltaPx / density
        val directed = if (growsWithPointerRight) base else -base
        return if (isRtl) -directed else directed
    }
}

@Composable
fun ResizablePaneDivider(
    growsWithPointerRight: Boolean,
    onDeltaDp: (Float) -> Unit,
    onDragFinished: () -> Unit,
    onDoubleClickReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val curOnDelta by rememberUpdatedState(onDeltaDp)
    val curOnFinish by rememberUpdatedState(onDragFinished)
    val curOnReset by rememberUpdatedState(onDoubleClickReset)
    var isHovered by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .width(8.dp)
            .fillMaxHeight()
            .pointerHoverIcon(horizontalResizePointerIcon())
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Enter -> isHovered = true
                            PointerEventType.Exit -> isHovered = false
                            else -> Unit
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { curOnReset() })
            }
            .pointerInput(isRtl, growsWithPointerRight, density) {
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        curOnDelta(
                            DesktopPaneBounds.deltaDpForSide(
                                deltaPx = dragAmount,
                                density = density,
                                isRtl = isRtl,
                                growsWithPointerRight = growsWithPointerRight
                            )
                        )
                    },
                    onDragEnd = {
                        isDragging = false
                        curOnFinish()
                    },
                    onDragCancel = {
                        isDragging = false
                        curOnFinish()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val active = isHovered || isDragging
        Box(
            modifier = Modifier
                .width(if (active) 2.5.dp else 1.dp)
                .fillMaxHeight()
                .background(
                    if (active) MaterialTheme.colorScheme.primary.copy(alpha = if (isDragging) 0.85f else 0.55f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
        )
    }
}
