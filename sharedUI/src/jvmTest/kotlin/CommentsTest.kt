package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.graphics.Color
import io.gitlab.marcosfariasdev.tyba.core.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.ui.player.CommentsUi
import io.gitlab.marcosfariasdev.tyba.ui.player.PanelTab
import io.gitlab.marcosfariasdev.tyba.ui.player.panelTabs
import io.gitlab.marcosfariasdev.tyba.ui.player.readableColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommentsTest {
    private fun ui(chat: Boolean, timed: Boolean, mode: CommentsMode) = CommentsUi(chat, timed, mode, null, null)

    @Test fun tabOnlyInPanelMode() {
        assertTrue(ui(false, true, CommentsMode.PANEL).tab)
        assertFalse(ui(false, true, CommentsMode.OVERLAY).tab)
        assertFalse(ui(true, false, CommentsMode.OFF).tab)
        assertEquals(listOf(PanelTab.CHAT, PanelTab.QUEUE), panelTabs(false, false, true, chat = ui(true, false, CommentsMode.PANEL).tab).enabled)
        assertEquals(listOf(PanelTab.QUEUE), panelTabs(false, false, true, chat = ui(true, false, CommentsMode.OVERLAY).tab).enabled)
        assertFalse(PanelTab.CHAT in panelTabs(false, false, true, chat = ui(true, false, CommentsMode.OVERLAY).tab).row)
    }

    @Test fun controlHiddenWithoutComments() {
        assertFalse(ui(false, false, CommentsMode.PANEL).available)
        assertTrue(ui(true, false, CommentsMode.OFF).available)
        assertTrue(ui(false, true, CommentsMode.OFF).available)
    }


    @Test fun colourMustReadOnSurface() {
        assertNull(readableColor("#FFFFFF", Color.White))
        assertEquals(Color(0xFFFF0000), readableColor("#FF0000", Color.White))
        assertNull(readableColor(null, Color.White))
    }
}
