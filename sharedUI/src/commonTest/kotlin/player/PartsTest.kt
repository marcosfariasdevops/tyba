package io.gitlab.marcosfariasdev.tyba.sharedui.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumberText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartsTest {
    private fun np(parts: Int, index: Int?) = NowPlaying(
        PlayItem("s", "i", ContentType.VIDEO, "t", "u"),
        detail = Detail(Item("i", ContentType.VIDEO, "t", "u"), parts = List(parts) { Part("p$it", "P$it") }),
        partIndex = index,
    )

    @Test fun aRowsOwnStillIsNeverReplacedByTheItemsCandidates() {
        val item = listOf("dearrow", "stored", "orig")
        assertEquals(listOf("own"), ownOrItem("own", item))
        assertEquals(item, ownOrItem(null, item))
    }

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
        assertEquals(listOf(PanelTab.QUEUE, PanelTab.UP_NEXT, PanelTab.CHAPTERS, PanelTab.BOOKMARKS), panelTabs(false, false, false).row)
        assertEquals(listOf(PanelTab.PARTS, PanelTab.QUEUE, PanelTab.UP_NEXT, PanelTab.CHAPTERS, PanelTab.BOOKMARKS), panelTabs(false, false, false, parts = true).row)
        assertEquals(listOf(PanelTab.CHAT, PanelTab.QUEUE, PanelTab.UP_NEXT, PanelTab.CHAPTERS, PanelTab.BOOKMARKS), panelTabs(false, false, false, chat = true).row)
        val hidden = panelTabs(true, false, true, upNextHidden = true)
        assertEquals(listOf(PanelTab.QUEUE, PanelTab.CHAPTERS, PanelTab.BOOKMARKS), hidden.row)
        assertEquals(listOf(PanelTab.QUEUE, PanelTab.CHAPTERS), hidden.enabled)
        val empty = panelTabs(false, false, true)
        assertEquals(listOf(PanelTab.QUEUE), empty.enabled)
        assertEquals(listOf(PanelTab.QUEUE, PanelTab.UP_NEXT, PanelTab.CHAPTERS, PanelTab.BOOKMARKS), empty.row)
        assertEquals(PanelTab.UP_NEXT, shownTab(panelTabs(false, true, false).enabled, null))
    }

    @Test fun entriesTabNeedsTwoEntriesAndNoParts() {
        val ref = EntryRef("sr", "Show", "s1", 1)
        fun ep(i: Int) = Item("e$i", ContentType.VIDEO, "E$i", "u", entry = ref)
        val one = NowPlaying(PlayItem("s", "e1", ContentType.VIDEO, "t", "u"), entryRef = ref, entries = listOf(ep(1)))
        assertFalse(showsEntries(one))
        val two = one.copy(entries = listOf(ep(1), ep(2)))
        assertTrue(showsEntries(two))
        assertEquals(0, two.entryIndex)
        assertFalse(showsEntries(np(3, 0).copy(entries = two.entries)))
    }

    @Test fun entryNumbers() {
        assertEquals("5", entryNumberText(5.0))
        assertEquals("12.5", entryNumberText(12.5))
    }

    @Test fun aTitleHasItsEntrysNumberBeforeItOnce() {
        assertEquals("2. Low water", numberedTitle(2.0, "Low water"))
        assertEquals("12.5. Between", numberedTitle(12.5, "Between"))
        assertEquals("Low water", numberedTitle(null, "Low water"))
        assertEquals("2 - Low water", numberedTitle(2.0, "2 - Low water"))
        assertEquals("2. 20 leagues", numberedTitle(2.0, "20 leagues"))
    }

    @Test fun position() {
        assertNull(partPosition(np(0, null)))
        assertNull(partPosition(np(1, 0)))
        assertEquals(3 to 3, partPosition(np(3, 2)))
    }
}
