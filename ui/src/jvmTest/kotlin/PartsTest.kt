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
import kotlin.test.assertFalse
import kotlin.test.assertNull

class PartsTest {
    private fun np(parts: Int, index: Int?) = NowPlaying(
        PlayItem("s", "i", ContentType.VIDEO, "t", "u"),
        detail = Detail(Item("i", ContentType.VIDEO, "t", "u"), parts = List(parts) { Part("p$it", "P$it") }),
        partIndex = index,
    )

    @Test fun tabs() {
        assertEquals(listOf(PanelTab.CHAT, PanelTab.PARTS, PanelTab.QUEUE), panelTabs(false, false, true, chat = true, parts = true).enabled)
        assertEquals(listOf(PanelTab.QUEUE), panelTabs(false, false, false).enabled)
        assertEquals(PanelTab.PARTS, shownTab(listOf(PanelTab.PARTS, PanelTab.QUEUE), null))
        assertEquals(PanelTab.QUEUE, shownTab(listOf(PanelTab.PARTS, PanelTab.QUEUE), PanelTab.QUEUE))
    }

    @Test fun tabRow() {
        val all = PanelTab.entries
        assertEquals(all, panelTabs(true, true, true, chat = true, parts = true, transcript = true, bookmarks = true).row)
        assertFalse(PanelTab.BOOKMARKS in panelTabs(true, true, true, bookmarks = true, bookmarked = false).row)
        assertFalse(PanelTab.BOOKMARKS in panelTabs(true, true, true, bookmarks = true, bookmarked = false).enabled)
        assertEquals(listOf(PanelTab.CHAPTERS, PanelTab.BOOKMARKS, PanelTab.UP_NEXT, PanelTab.QUEUE), panelTabs(false, false, false).row)
        assertEquals(listOf(PanelTab.PARTS, PanelTab.CHAPTERS, PanelTab.BOOKMARKS, PanelTab.UP_NEXT, PanelTab.QUEUE), panelTabs(false, false, false, parts = true).row)
        assertEquals(listOf(PanelTab.CHAT, PanelTab.CHAPTERS, PanelTab.BOOKMARKS, PanelTab.UP_NEXT, PanelTab.QUEUE), panelTabs(false, false, false, chat = true).row)
        val hidden = panelTabs(true, false, true, upNextHidden = true)
        assertEquals(listOf(PanelTab.CHAPTERS, PanelTab.BOOKMARKS, PanelTab.QUEUE), hidden.row)
        assertEquals(listOf(PanelTab.CHAPTERS, PanelTab.QUEUE), hidden.enabled)
        val empty = panelTabs(false, false, true)
        assertEquals(listOf(PanelTab.QUEUE), empty.enabled)
        assertEquals(listOf(PanelTab.CHAPTERS, PanelTab.BOOKMARKS, PanelTab.UP_NEXT, PanelTab.QUEUE), empty.row)
        assertEquals(PanelTab.UP_NEXT, shownTab(panelTabs(false, true, false).enabled, null))
    }

    @Test fun position() {
        assertNull(partPosition(np(0, null)))
        assertNull(partPosition(np(1, 0)))
        assertEquals(3 to 3, partPosition(np(3, 2)))
    }
}
