package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.ui.player.PanelTab
import io.gitlab.marcosfariasdev.tyba.ui.player.panelTabs
import io.gitlab.marcosfariasdev.tyba.ui.player.partPosition
import io.gitlab.marcosfariasdev.tyba.ui.player.shownTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PartsTest {
    private fun np(parts: Int, index: Int?) = NowPlaying(
        PlayItem("s", "i", ContentType.VIDEO, "t", "u"),
        detail = Detail(Item("i", ContentType.VIDEO, "t", "u"), parts = List(parts) { Part("p$it", "P$it") }),
        partIndex = index,
    )

    @Test fun tabs() {
        assertEquals(listOf(PanelTab.CHAT, PanelTab.PARTS, PanelTab.QUEUE), panelTabs(false, false, true, chat = true, parts = true))
        assertEquals(listOf(PanelTab.QUEUE), panelTabs(false, false, false))
        assertEquals(PanelTab.PARTS, shownTab(listOf(PanelTab.PARTS, PanelTab.QUEUE), null))
        assertEquals(PanelTab.QUEUE, shownTab(listOf(PanelTab.PARTS, PanelTab.QUEUE), PanelTab.QUEUE))
    }

    @Test fun position() {
        assertNull(partPosition(np(0, null)))
        assertNull(partPosition(np(1, 0)))
        assertEquals(3 to 3, partPosition(np(3, 2)))
    }
}
