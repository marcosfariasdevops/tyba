package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.DownloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.Volume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeTitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.byEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.flowOf
import kotlin.test.Test
import kotlin.test.assertEquals

/** The rows of a work's entries (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class EntryRowsTest : UiTest() {
    private val done = mutableListOf<Pair<String, ItemAction>>()
    private val menu = ItemMenuEvents(
        { _, _ -> flowOf(emptyList()) },
        { _, _ -> emptyList() },
        { item, action ->
            done += item.itemId to action
            null
        },
        { _, _ -> },
    )

    private fun body(): SeriesBody {
        val chapters = listOf(Item("c1", ContentType.COMIC, "Chapter 1", "https://c.test/1", entry = EntryRef("m", "Manga", "v1", 1, 1.0)))
        val volume = ShelfVolume(
            volume = Volume("v1", VolumeKind.SOURCE, "Volume 1", 1, emptyList()),
            title = VolumeTitle.Named("Volume 1"),
            custom = null,
            chapters = chapters,
            complete = true,
            more = false,
            error = null,
            count = 1,
            numbers = "1",
            finished = 0,
            started = false,
            art = null,
            entries = chapters.byEntry(emptyList()),
        )
        return SeriesBody(
            source = "test",
            info = SeriesInfo("test", Series("m", "Manga", "https://c.test/m", type = ContentType.COMIC), followed = false),
            comic = true,
            shelved = true,
            sections = emptyList(),
            section = null,
            terms = Terms.of(ContentType.COMIC),
            pages = emptyMap(),
            progress = emptyMap(),
            select = {},
            more = {},
            retry = {},
            shelfState = ShelfState(volumes = listOf(volume), open = volume),
            gate = ContentGate(),
            items = SeriesItemsUi(ItemStatuses.EMPTY, menu, {}, emptyMap()) { _, _, _ -> },
        )
    }

    // why: nobody picks a format on the row's button, so a stopped download goes on in its own
    @Test fun theDownloadButtonOfARowKeepsTheFormatOfAStoppedDownload() = runComposeUiTest(420, 800) {
        val body = body()
        setContent {
            TestHost(testGraph()) {
                val layout = gridLayout(FeedDensity.LIST, 420.dp)
                LazyVerticalGrid(GridCells.Fixed(1)) { shelfVolumes(body, layout, {}, null) }
            }
        }
        onNodeWithContentDescription("Download").performClick()
        waitForIdle()
        assertEquals(listOf<Pair<String, ItemAction>>("c1" to ItemAction.Download(DownloadOffer.AVAILABLE, keepsFormat = true)), done)
    }
}
