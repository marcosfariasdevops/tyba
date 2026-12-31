package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.Volume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeTitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.byEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

/** The entries a work's page lists (docs/ui.md): what its tools ask for, without what the content gate hides. */
@OptIn(ExperimentalTestApi::class)
class SeriesBodyTest : UiTest() {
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

    @Test fun playWaitsOnlyUntilTheFirstSectionAnswers() {
        val graph = testGraph()
        val sections = listOf(Section("s1", "S1", 1), Section("s2", "S2", 2))
        fun page(section: String) = section to SectionPage(SectionWalk(graph.seriesRepository, "test", EntryRef("sr", "Show", section)))

        fun awaits(vararg answered: String, shelved: Boolean = false, of: List<Section> = sections) = SeriesBody(
            source = "test",
            info = null,
            comic = false,
            shelved = shelved,
            sections = of,
            section = of.lastOrNull(),
            terms = Terms.of(ContentType.PODCAST),
            pages = answered.associate(::page),
            progress = emptyMap(),
            select = {},
            more = {},
            retry = {},
            items = SeriesItemsUi(ItemStatuses.EMPTY, NoMenu, {}, emptyMap()) { _, _, _ -> },
        ).awaitsFirst

        assertEquals(true, awaits())
        assertEquals(true, awaits("s2"), "another section's answer is not what Play starts")
        assertEquals(false, awaits("s1"))
        assertEquals(false, awaits(shelved = true), "a shelf has its own first entry")
        assertEquals(false, awaits(of = emptyList()))
    }

    private fun season(n: Int, art: String?, kind: VolumeKind = VolumeKind.SOURCE) = ShelfVolume(
        volume = Volume("s$n", kind, "Season $n", n, emptyList()),
        title = VolumeTitle.Named("Season $n"),
        custom = null,
        chapters = emptyList(),
        complete = true,
        more = false,
        error = null,
        count = 0,
        numbers = null,
        finished = 0,
        started = false,
        art = art,
        entries = emptyList(),
    )

    private fun art(vararg seasons: ShelfVolume) = SeriesBody(
        source = "test",
        info = SeriesInfo("test", Series("m", "Show", "https://c.test/m", poster = "poster", type = ContentType.VIDEO), followed = false),
        comic = false,
        shelved = true,
        sections = emptyList(),
        section = null,
        terms = Terms.of(ContentType.VIDEO),
        pages = emptyMap(),
        progress = emptyMap(),
        select = {},
        more = {},
        retry = {},
        shelfState = ShelfState(volumes = seasons.toList(), open = seasons.first()),
        items = SeriesItemsUi(ItemStatuses.EMPTY, NoMenu, {}, emptyMap()) { _, _, _ -> },
    ).run { seasons.map { artOf(it) } }

    @Test fun aGroupIsDrawnWithItsPictureElseThePoster() {
        assertEquals(listOf<String?>("a", "poster"), art(season(1, "a"), season(2, null)))
        assertEquals(listOf<String?>("a", "b"), art(season(1, "a", VolumeKind.BLOCK), season(2, "b", VolumeKind.BLOCK)))
    }

    @Test fun theOnlyGroupIsThePosterUnlessTheSourceHasAPictureOfIt() {
        assertEquals(listOf<String?>("poster"), art(season(1, "a", VolumeKind.BLOCK)))
        assertEquals(listOf<String?>("a"), art(season(1, "a")))
    }

    @Test fun onlyAShelfsEntriesFillAPaneWiderThanAListReads() = runComposeUiTest {
        val fills = mutableMapOf<String, Boolean>()
        setContent {
            fills["chapters"] = shelfLayout(1300.dp, chapters = true).fills
            fills["episodes"] = shelfLayout(500.dp, episodes = true).fills
            fills["tracks"] = shelfLayout(1300.dp).fills
        }
        waitForIdle()
        assertEquals(mapOf("chapters" to true, "episodes" to true, "tracks" to false), fills.toMap())
    }

    @Test fun chaptersTakeASecondColumnWhereEachOneIsAsWideAsAPhones() {
        assertEquals(listOf(1, 1, 1, 2, 2), listOf(360.dp, 700.dp, 799.dp, 800.dp, 2000.dp).map { chapterColumns(it, 1f) })
        assertEquals(listOf(1, 2), listOf(1000.dp, 1200.dp).map { chapterColumns(it, 1.5f) }, "large text needs more room")
        assertEquals(1, chapterColumns(700.dp, 0.8f), "small text does not make a narrow row comfortable")
    }
}
