package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistResume
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayingNow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** docs/ui.md, "Playlist page": what the page's search and order leave of a playlist, which row is lit and how long it is. */
class PlaylistToolsTest {
    private fun item(id: String, title: String, creator: String? = null, seconds: Long? = 60) = PlayItem("s", id, ContentType.VIDEO, title, "https://h/$id", creatorName = creator, durationSeconds = seconds)

    private val items = listOf(item("1", "beta rain", "Ann"), item("2", "Alpha", "Bo Rain"), item("3", "Gamma", null))

    private fun ids(view: PlaylistView) = items.viewed(view) { it }.map { it.itemId }

    @Test fun thePlaylistItselfIsNotCopied() = assertSame(items, items.viewed(PlaylistView(" ")) { it })

    @Test fun aSearchLooksInTitlesAndCreatorsForEveryWord() {
        assertEquals(listOf("1", "2"), ids(PlaylistView("RAIN")))
        assertEquals(listOf("2"), ids(PlaylistView("rain  alp")))
        assertEquals(emptyList(), ids(PlaylistView("rain gamma")))
    }

    @Test fun anOrderTurnsTheListAroundOrGoesByTitle() {
        assertEquals(listOf("3", "2", "1"), ids(PlaylistView(order = PlaylistOrder.REVERSED)))
        assertEquals(listOf("2", "1", "3"), ids(PlaylistView(order = PlaylistOrder.TITLE)))
    }

    @Test fun aRowThatChangesTheListIsNotClosed() {
        val tools = PlaylistTools()
        assertTrue(tools.toggleRow())
        assertFalse(tools.toggleRow())
        tools.search("rain")
        assertTrue(tools.toggleRow())
        assertTrue(tools.takeFocus())
        tools.search("")
        assertTrue(tools.open, "the field stays while it is typed in")
        assertFalse(tools.toggleRow())
    }

    @Test fun theItemInThePlayerIsLitBeforeTheOneToGoOnWith() {
        assertNull(litKey(items, null, PlayingNow()))
        assertEquals("s/2", litKey(items, PlaylistResume(1), PlayingNow()))
        assertEquals("s/3", litKey(items, PlaylistResume(1), PlayingNow(items[2])))
        assertEquals("s/2", litKey(items, PlaylistResume(1), PlayingNow(item("9", "Elsewhere"))))
    }

    @Test fun aLengthIsKnownOnlyWhenEveryItemsIs() {
        assertEquals(180_000, playlistLength(items))
        assertNull(playlistLength(items + item("4", "Live", seconds = null)))
        assertNull(playlistLength(emptyList()))
    }
}
