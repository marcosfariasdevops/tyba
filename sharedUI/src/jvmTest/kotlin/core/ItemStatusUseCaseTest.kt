package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ItemStatusUseCase (docs/ui.md) over the in-memory repositories of testGraph(): one lookup for a whole list of items. */
class ItemStatusUseCaseTest {
    private fun item(id: String) = PlayItem("s", id, ContentType.VIDEO, id, "u")

    private fun useCase(graph: TestGraph) = ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository)

    @Test fun anItemNothingIsKnownAboutGetsTheDefaults() {
        val ui = useCase(testGraph()).statusesNow().of(item("a"))
        assertEquals(ItemStatus.NONE, ui.status)
        assertFalse(ui.queued)
        assertNull(ui.pinnedThumbnail)
    }

    @Test fun anItemCarriesItsWatchedMarkItsPinnedImageAndItsPlaceUpNext() = runTest {
        val graph = testGraph()
        val a = item("a")
        val image = byteArrayOf(1, 2, 3)
        graph.history.markWatched(a)
        graph.artwork.setPinnedThumbnail(a.source, a.itemId, null, image)
        graph.queueRepository.enqueue(a)
        val ui = useCase(graph).statuses().first { s -> s.of(a).let { it.status.watched && it.queued && it.pinnedThumbnail != null } }.of(a)
        assertTrue(ui.pinnedThumbnail.contentEquals(image))
        // why: another item of the same source shares none of it
        assertEquals(MediaItemUi(item("b")), useCase(graph).statuses().first().of(item("b")))
    }

    @Test fun itemsFollowTheListAndTheirStatus() = runTest {
        val graph = testGraph()
        val a = item("a")
        graph.history.markWatched(a)
        val shown = useCase(graph).items(flowOf(listOf(a, item("b")))).first { it.first().status.watched }
        assertEquals(listOf("a", "b"), shown.map { it.item.itemId })
        assertFalse(shown[1].status.watched)
    }

    @Test fun twoStatesAreEqualOnlyWithTheSamePinnedImage() {
        val image = byteArrayOf(1)
        assertEquals(MediaItemUi(item("a"), pinnedThumbnail = image), MediaItemUi(item("a"), pinnedThumbnail = image))
        // why: the image is compared by identity, so an equal copy is a new state (one emission hands every item the same array)
        assertNotEquals(MediaItemUi(item("a"), pinnedThumbnail = image), MediaItemUi(item("a"), pinnedThumbnail = image.copyOf()))
    }
}
