package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaylistResumeTest {
    private val items = listOf("a", "b", "c", "d").map { PlayItem("yt", it, ContentType.VIDEO, it, "https://yt/$it") }

    private fun seen(id: String, atMillis: Long, finished: Boolean, source: String = "yt") = HistoryEntry(source, id, ContentType.VIDEO, id, "https://yt/$id", positionMillis = 60_000, durationMillis = 600_000, lastWatchedAtMillis = atMillis, finished = finished)

    private fun resume(vararg rows: HistoryEntry) = playlistResume(items, rows.associateBy { "${it.source}/${it.itemId}" })

    @Test fun aPlaylistNeverOpenedHasNoPlace() {
        assertNull(resume())
        assertNull(resume(seen("a", 1, finished = false, source = "other")), "another source's item with the same id")
    }

    @Test fun theItemOpenedLastGoesOn() {
        val b = seen("b", 5, finished = false)
        assertEquals(PlaylistResume(1, b), resume(seen("a", 1, finished = true), b, seen("d", 3, finished = false)))
    }

    @Test fun aFinishedItemGoesOnWithTheNextUnfinishedOne() {
        val d = seen("d", 2, finished = false)
        assertEquals(PlaylistResume(1), resume(seen("a", 9, finished = true)))
        assertEquals(PlaylistResume(3, d), resume(seen("b", 9, finished = true), seen("c", 1, finished = true), d))
    }

    @Test fun nothingIsLeftAfterTheEnd() {
        assertNull(resume(seen("d", 9, finished = true)), "what comes before the last one opened is not started for the user")
    }
}
