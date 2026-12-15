package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** What the player and the readers offer to start Watch together with (docs/ui.md). */
class WatchControlsTest {
    private class Started(val item: PlayItem, val positionMillis: Long, val reader: ReaderPosition?)

    private fun item(type: ContentType) = PlayItem("s", "i", type, "Title", "u")

    @Test fun aWatchableItemStartsAtItsPositionAndReaderPlace() {
        val started = mutableListOf<Started>()
        val controls = WatchControls(null, {}) { item, position, reader -> started += Started(item, position, reader) }
        val comic = item(ContentType.COMIC)
        val start = assertNotNull(controls.start(comic, position = { 42L }, reader = { ReaderPosition(3, 0L) }))
        assertEquals(0, started.size)
        start()
        val one = started.single()
        assertEquals(comic, one.item)
        assertEquals(42L, one.positionMillis)
        assertEquals(ReaderPosition(3, 0L), one.reader)
    }

    @Test fun everyWatchableTypeOffersAStart() {
        val started = mutableListOf<PlayItem>()
        val controls = WatchControls(null, {}) { item, _, _ -> started += item }
        val types = listOf(ContentType.VIDEO, ContentType.MUSIC, ContentType.COMIC, ContentType.BOOK)
        types.forEach { type -> assertNotNull(controls.start(item(type)), type.name).invoke() }
        assertEquals(types, started.map { it.type })
    }

    @Test fun aTypeThatCannotBeWatchedTogetherOffersNoStart() {
        val controls = WatchControls(null, {}) { _, _, _ -> }
        listOf(ContentType.LIVE, ContentType.PODCAST, ContentType.AUDIOBOOK).forEach { assertNull(controls.start(item(it)), it.name) }
    }

    @Test fun noStartWhileASessionRuns() {
        assertNull(WatchControls.None.start(item(ContentType.VIDEO)))
    }
}
