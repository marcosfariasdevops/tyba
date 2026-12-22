package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.Volume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeTitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.byEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import kotlin.test.Test
import kotlin.test.assertEquals

/** The entries a work's page lists (docs/ui.md): what its tools ask for, without what the content gate hides. */
class SeriesBodyTest {
    private fun chapter(n: Int, rating: ContentRating? = null) = Item("c$n", ContentType.COMIC, "Chapter $n", "https://c.test/$n", entry = EntryRef("m", "Manga", "v1", 1, n.toDouble()), contentRating = rating)

    private val chapters = listOf(chapter(1), chapter(2, ContentRating.SAFE), chapter(3))

    private fun body(rating: ContentRating?, tools: EntryTools = EntryTools(), selected: List<String> = emptyList()): SeriesBody {
        val volume = ShelfVolume(
            volume = Volume("v1", VolumeKind.SOURCE, "Volume 1", 1, emptyList()),
            title = VolumeTitle.Named("Volume 1"),
            custom = null,
            chapters = chapters,
            complete = true,
            more = false,
            error = null,
            count = 3,
            numbers = "1–3",
            finished = 0,
            started = false,
            art = null,
            entries = chapters.byEntry(emptyList()),
        )
        return SeriesBody(
            source = "test",
            info = SeriesInfo("test", Series("m", "Manga", "https://c.test/m", type = ContentType.COMIC, contentRating = rating), followed = false),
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
            shelfState = ShelfState(volumes = listOf(volume), open = volume, selected = selected),
            gate = ContentGate(sfwMode = true, style = SfwStyle.HIDE),
            items = SeriesItemsUi(ItemStatuses.EMPTY, NoMenu, {}, emptyMap()) { _, _, _ -> },
            tools = tools,
        )
    }

    private fun SeriesBody.listed() = rows.map { it.shown.id }

    @Test fun anEntryWithoutARatingGoesByTheSeries() {
        assertEquals(listOf("c2"), body(ContentRating.EROTICA).listed())
        assertEquals(listOf("c1", "c2", "c3"), body(ContentRating.SAFE).listed())
        assertEquals(listOf("c2"), body(ContentRating.EROTICA).run { shown(chapters.map { it.toPlayItem(source) }) }.map { it.itemId })
    }

    @Test fun pickedEntriesAreTheOpenVolumesOnes() {
        assertEquals(listOf("c1", "c3"), body(ContentRating.SAFE, selected = listOf("c3", "c1")).picked.map { it.shown.id })
    }

    @Test fun theToolsDecideWhatIsListedAndHow() {
        assertEquals(listOf("c3", "c2", "c1"), body(ContentRating.SAFE, EntryTools(EntryView(order = EntryOrder.NEWEST_FIRST))).listed())
        assertEquals(listOf("c3"), body(ContentRating.SAFE, EntryTools(EntryView("chapter 3"))).listed())
    }
}
