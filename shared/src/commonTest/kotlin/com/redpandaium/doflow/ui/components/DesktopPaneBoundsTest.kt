package com.redpandaium.doflow.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopPaneBoundsTest {

    @Test
    fun clampWidths_preservesMinimumCenterPane_andRespectsBounds() {
        // Wide window allows full range up to MAX
        assertEquals(
            DesktopPaneBounds.MAX_SIDEBAR_DP.toFloat(),
            DesktopPaneBounds.clampSidebarWidthDp(900f, totalWidthDp = 1400f, detailWidthDp = 340f, isDetailVisible = true)
        )
        // Narrow window shrinks max sidebar so center keeps >= 320dp
        assertEquals(
            340f,
            DesktopPaneBounds.clampSidebarWidthDp(500f, totalWidthDp = 1000f, detailWidthDp = 340f, isDetailVisible = true)
        )
        // Min bound enforced
        assertEquals(
            DesktopPaneBounds.MIN_DETAIL_DP.toFloat(),
            DesktopPaneBounds.clampDetailWidthDp(100f, totalWidthDp = 1200f, sidebarWidthDp = 260f)
        )
        // RTL flips horizontal drag sign
        assertEquals(20f, DesktopPaneBounds.deltaDpForSide(40f, density = 2f, isRtl = false, growsWithPointerRight = true))
        assertEquals(-20f, DesktopPaneBounds.deltaDpForSide(40f, density = 2f, isRtl = true, growsWithPointerRight = true))
        assertEquals(-20f, DesktopPaneBounds.deltaDpForSide(40f, density = 2f, isRtl = false, growsWithPointerRight = false))
        assertEquals(20f, DesktopPaneBounds.deltaDpForSide(40f, density = 2f, isRtl = true, growsWithPointerRight = false))
    }
}
