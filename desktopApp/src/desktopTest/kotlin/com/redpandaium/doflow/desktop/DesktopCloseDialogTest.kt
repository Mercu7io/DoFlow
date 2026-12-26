package com.redpandaium.doflow.desktop

import com.redpandaium.doflow.domain.model.DesktopCloseBehavior
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopCloseDialogTest {

    @Test
    fun resolveDesktopCloseAction_handlesAllBehaviorAndOverlayCombinations() {
        assertEquals(DesktopCloseAction.PROMPT_USER, resolveDesktopCloseAction(DesktopCloseBehavior.ASK, false))
        assertEquals(DesktopCloseAction.PROMPT_USER, resolveDesktopCloseAction(DesktopCloseBehavior.ASK, true))

        assertEquals(DesktopCloseAction.MINIMIZE_TO_TRAY, resolveDesktopCloseAction(DesktopCloseBehavior.MINIMIZE_TO_TRAY, false))
        assertEquals(DesktopCloseAction.MINIMIZE_TO_TRAY, resolveDesktopCloseAction(DesktopCloseBehavior.MINIMIZE_TO_TRAY, true))

        assertEquals(DesktopCloseAction.EXIT_APP, resolveDesktopCloseAction(DesktopCloseBehavior.EXIT, false))
        assertEquals(DesktopCloseAction.MINIMIZE_TO_TRAY, resolveDesktopCloseAction(DesktopCloseBehavior.EXIT, true))
    }
}
