package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BROWSE_TYPE_ORDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.FeedState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.library.shelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A type's home in Browse (docs/ui.md): the type chips, a card per source, the shelves' headers and cards, and the bar's own actions. */
@OptIn(ExperimentalTestApi::class)
class BrowseHomeTest : UiTest() {
    private fun near(expected: Float, actual: Float) = assertTrue(kotlin.math.abs(expected - actual) < 0.6f, "expected about $expected, was $actual")

    private fun source(key: String, vararg titles: String, error: String? = null, setup: Boolean = false) = CatalogSource(key, setOf(ContentType.COMIC), titles.mapIndexed { i, t -> CatalogSection("s$i", t, ContentType.COMIC) }.takeIf { error == null }, error, needsSetup = setup)

    private fun view(sources: List<CatalogSource>, pins: List<ShelfPin>, titles: List<String> = listOf("Night Shift")) = CatalogView(
        CatalogState(sources, listOf(ContentType.COMIC), pins, hidden = false),
        { pin -> MutableStateFlow(FeedState(titles.mapIndexed { i, t -> SourcedItem(pin.sourceKey, Item("${pin.sectionId}-$i", ContentType.COMIC, t, "https://x/${pin.sectionId}/$i")) }, loading = false)) },
        {},
        { _, _ -> },
    )

    private fun env(names: Map<String, String>, languages: Map<String, List<String>> = emptyMap()) = shelfEnv(400.dp, names = names, languages = languages) {}

    // why: a card's title is in its merged content description, and a shelf's row holds the cards
    private fun shelfOf(card: String): SemanticsMatcher = hasScrollToIndexAction() and hasAnyDescendant(hasContentDescription(card, substring = true)) and hasAnyAncestor(hasScrollToIndexAction())

    @Test fun coversFillTheLineEightAcrossAnExpandedWindowAndThreeAcrossAPhone() {
        near(127f, shelfCardWidth(CardShape.PORTRAIT, null, 1128.dp, 16.dp, compactWindow = false).value)
        near(111.3f, shelfCardWidth(CardShape.PORTRAIT, null, 358.dp, 12.dp, compactWindow = true).value)
        near(127f, shelfCardWidth(CardShape.SQUARE, null, 1128.dp, 16.dp, compactWindow = false).value)
    }

    @Test fun videosFillTheLineAndOnAPhoneLeaveTheNextInSight() {
        near(270f, shelfCardWidth(CardShape.LANDSCAPE, null, 1128.dp, 16.dp, compactWindow = false).value)
        near(260f, shelfCardWidth(CardShape.LANDSCAPE, null, 358.dp, 12.dp, compactWindow = true).value)
    }

    @Test fun aLargerFontAsksForWiderCards() {
        near(173f, shelfCardWidth(CardShape.PORTRAIT, null, 358.dp, 12.dp, compactWindow = true, growth = 1.5f).value)
    }

    @Test fun aChosenColumnCountMakesThatManyCardsFit() {
        near(358f, shelfCardWidth(CardShape.PORTRAIT, 1, 358.dp, 12.dp, compactWindow = true).value)
        near(173f, shelfCardWidth(CardShape.LANDSCAPE, 2, 358.dp, 12.dp, compactWindow = true).value)
        near(96f, shelfCardWidth(CardShape.LANDSCAPE, 8, 358.dp, 12.dp, compactWindow = true).value)
    }

    @Test fun aPaneWithNoWidthStillGivesCardsAWidth() {
        for (shape in CardShape.entries) for (columns in listOf(null, 1, 3)) assertTrue(shelfCardWidth(shape, columns, (-48).dp, 16.dp, compactWindow = false) > 0.dp)
        assertTrue(sourceCardWidth(4, (-48).dp, 16.dp) >= 0.dp)
    }

    @Test fun sourceCardsFillTheLineWhileTheyAllFitElseTheRowScrolls() {
        near(270f, sourceCardWidth(4, 1128.dp, 16.dp).value)
        near(270f, sourceCardWidth(2, 1128.dp, 16.dp).value)
        near(220f, sourceCardWidth(5, 1128.dp, 16.dp).value)
        near(220f, sourceCardWidth(4, 358.dp, 12.dp).value)
    }

    @Test fun aLanguageCountsOnceHoweverManyOfItsRegionsAreListed() {
        assertEquals(listOf("English", "Português"), sourceLanguages(listOf("en", "pt-BR", "pt_PT", "EN")))
        assertEquals(1, sourceLanguages(listOf("iw", "he")).size, "the withdrawn code names the same language")
        assertEquals(emptyList(), sourceLanguages(emptyList()))
    }

    @Test fun aSourceCardSaysItsLanguagesElseItsSectionsAndFirstOfAllWhatIsWrong() = runComposeUiTest(400, 1200) {
        val sources = listOf(source("two", "A"), source("many", "A"), source("none", "A", "B"), source("down", error = "HTTP 503"), source("setup", error = "not configured", setup = true))
        val langs = mapOf("two" to listOf("en", "pt"), "many" to listOf("en", "pt", "es", "fr"), "down" to listOf("en"), "setup" to listOf("en"))
        setContent { TestHost(testGraph()) { TypeHome(view(sources, emptyList()), ContentType.COMIC, rememberLazyGridState(), env(sources.associate { it.key to it.key }, langs), {}, {}) } }
        val lines = listOf("two" to "English, Português", "many" to "4 languages", "none" to "2 sections", "down" to "Could not load", "setup" to "Needs setup")
        lines.forEachIndexed { i, (key, line) ->
            onNode(hasScrollToIndexAction() and hasContentDescription("Sources")).performScrollToIndex(i)
            onNode(hasTestTag("source-card-$key") and hasText(line)).assertExists()
        }
    }

    @Test fun aSourceCardOpensItsSource() = runComposeUiTest(400, 800) {
        val opened = mutableListOf<String>()
        setContent { TestHost(testGraph()) { TypeHome(view(listOf(source("a", "Popular")), emptyList()), ContentType.COMIC, rememberLazyGridState(), env(mapOf("a" to "Alpha")), { opened += it }, {}) } }
        onNodeWithTag("source-card-a").performClick()
        assertEquals(listOf("a"), opened)
    }

    @Test fun typesThatDoNotFitWaitInTheMoreChipAndThePickedOneStaysInTheRow() = runComposeUiTest(390, 800) {
        val picked = mutableListOf<ContentType>()
        setContent { TestHost(testGraph()) { BrowseTypeBar(BROWSE_TYPE_ORDER, BROWSE_TYPE_ORDER.last(), { picked += it }) } }
        onNode(hasText(typeName(BROWSE_TYPE_ORDER.last())) and hasClickAction()).assertIsSelected()
        val behind = BROWSE_TYPE_ORDER.dropLast(1).last()
        onNodeWithText(typeName(behind)).assertDoesNotExist()
        onNodeWithTag("browse-type-more").performClick()
        onNodeWithText(typeName(behind)).performClick()
        assertEquals(listOf(behind), picked)
    }

    private fun typeName(t: ContentType) = when (t) {
        ContentType.VIDEO -> "Videos"
        ContentType.LIVE -> "Live"
        ContentType.MUSIC -> "Music"
        ContentType.PODCAST -> "Podcasts"
        ContentType.COMIC -> "Comics"
        ContentType.BOOK -> "Books"
        ContentType.AUDIOBOOK -> "Audiobooks"
    }

    @Test fun aShelfsHeaderOpensItsSourceAndItsSectionFromTargetsThatDoNotTouch() = runComposeUiTest(400, 800) {
        val opened = mutableListOf<String>()
        val pin = ShelfPin("a", "s0")
        setContent { TestHost(testGraph()) { Shelf(view(listOf(source("a", "Popular")), listOf(pin)), pin, env(mapOf("a" to "Alpha")), { opened += "section" }, { opened += "source" }) } }
        val link = onNode(hasText("Alpha") and hasClickAction())
        val all = onNode(hasText("See all") and hasClickAction())
        val a: DpRect = link.getBoundsInRoot()
        val b: DpRect = all.getBoundsInRoot()
        assertTrue(a.height >= 48.dp, "the source link is ${a.height} tall")
        assertTrue(a.right <= b.left, "the link ends at ${a.right}, See all starts at ${b.left}")
        link.performClick()
        all.performClick()
        assertEquals(listOf("source", "section"), opened)
    }

    @Test fun aSectionWithoutANameIsHeadedByItsSource() = runComposeUiTest(400, 800) {
        val pin = ShelfPin("a", "s0")
        setContent { TestHost(testGraph()) { Shelf(view(listOf(source("a", "")), listOf(pin)), pin, env(mapOf("a" to "Alpha")), {}, {}) } }
        assertEquals(1, onAllNodesWithText("Alpha").fetchSemanticsNodes().size)
    }

    @Test fun theSourceHeadingAShelfOpensItAsTheOtherLinksDo() = runComposeUiTest(400, 800) {
        var opened = 0
        val pin = ShelfPin("a", "s0")
        setContent { TestHost(testGraph()) { Shelf(view(listOf(source("a", "")), listOf(pin)), pin, env(mapOf("a" to "Alpha")), {}, { opened++ }) } }
        val link = onNode(hasText("Alpha") and hasClickAction())
        assertTrue(link.getBoundsInRoot().height >= 48.dp)
        link.performClick()
        assertEquals(1, opened)
    }

    @Test fun onTheSourcesOwnPageItsNameIsNoLink() = runComposeUiTest(400, 800) {
        val pin = ShelfPin("a", "s0")
        setContent { TestHost(testGraph()) { Shelf(view(listOf(source("a", "")), listOf(pin)), pin, env(mapOf("a" to "Alpha")), {}, showSource = false) } }
        onNode(hasText("Alpha") and hasClickAction()).assertDoesNotExist()
        onNodeWithText("Alpha").assertExists()
    }

    private fun series(id: String, type: ContentType) = SourcedItem("a", Item(id, type, "Work $id", "https://x/$id", kind = ItemKind.SERIES))

    private fun feedView(feed: MutableStateFlow<FeedState>) = CatalogView(CatalogState(listOf(source("a", "Popular")), listOf(ContentType.COMIC), listOf(ShelfPin("a", "s0")), hidden = false), { feed }, {}, { _, _ -> })

    private fun ComposeUiTest.badges() = onAllNodesWithText("Series", useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun aSeriesSaysSoOnlyAmongVideosAndAlwaysToAScreenReader() = runComposeUiTest(800, 800) {
        val feed = MutableStateFlow(FeedState(listOf(series("c", ContentType.COMIC), series("b", ContentType.BOOK)), loading = false))
        setContent { TestHost(testGraph()) { Shelf(feedView(feed), ShelfPin("a", "s0"), shelfEnv(800.dp) {}, {}) } }
        assertEquals(0, badges())
        onNode(hasContentDescription("Work c", substring = true) and hasContentDescription("Series", substring = true)).assertExists()
        feed.value = FeedState(listOf(series("v", ContentType.VIDEO), SourcedItem("a", Item("m", ContentType.VIDEO, "Film", "https://x/m"))), loading = false)
        waitForIdle()
        assertEquals(1, badges())
    }

    @Test fun aListShelfLeavesTheSeriesBadgeOffComicsToo() = runComposeUiTest(400, 800) {
        val feed = MutableStateFlow(FeedState(listOf(series("c", ContentType.COMIC)), loading = false))
        setContent { TestHost(testGraph()) { Shelf(feedView(feed), ShelfPin("a", "s0"), shelfEnv(400.dp, density = FeedDensity.LIST) {}, {}) } }
        onNode(hasContentDescription("Work c", substring = true)).assertExists()
        assertEquals(0, badges())
    }

    @Test fun theResultsOfComicsAndBooksHaveNoSeriesBadgeUntilVideosJoinThem() = runComposeUiTest(400, 900) {
        val graph = testGraph()
        val session = testBrowseViewModel(graph).field
        val comics = listOf(series("c", ContentType.COMIC))
        var results by mutableStateOf(comics)
        setContent {
            TestHost(graph) {
                SearchResults(
                    session, SearchState(searched = "work", results = results, loaded = results.size), BrowseView.RESULTS, listOf("a"), listOf("a"), "Alpha", shelfEnv(400.dp, prefs = graph.prefs), FeedDensity.LIST, {}, false, {}, {},
                    prefs = graph.prefs, filters = FacetFilters(SavedStateHandle()),
                ) {}
            }
        }
        waitForIdle()
        onNode(hasContentDescription("Work c", substring = true)).assertExists()
        assertEquals(0, badges())
        results = comics + SourcedItem("a", Item("m", ContentType.VIDEO, "Film", "https://x/m"))
        waitForIdle()
        assertEquals(1, badges())
    }

    @Test fun aShelfIsNoTallerThanItsCardsOnceTheyReplaceTheSkeletons() = runComposeUiTest(400, 900) {
        val feed = MutableStateFlow(FeedState(loading = true))
        val pin = ShelfPin("a", "s0")
        setContent {
            TestHost(testGraph()) {
                Column {
                    Shelf(feedView(feed), pin, shelfEnv(400.dp) {}, {}, rows = 2)
                    Text("Below")
                }
            }
        }
        waitForIdle()
        feed.value = FeedState(listOf(series("c", ContentType.COMIC)), loading = false)
        waitForIdle()
        val card = onNode(hasContentDescription("Work c", substring = true)).getBoundsInRoot()
        assertEquals(card.bottom, onNodeWithText("Below").getBoundsInRoot().top)
    }

    private fun hintOf(width: Int, shell: Shell, hint: String) = runComposeUiTest(width, 800) {
        val graph = testGraph()
        graph.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", "")))
        for (id in listOf("one", "two")) {
            val manifest = """{"id":"$id","name":"$id","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":[],"capabilities":["search","feed"],"types":["comic"]}"""
            graph.db.extensions().upsertInstalled(InstalledExtension(id, "https://repo.test/index.json", id, "1.0.0", manifest, "", ""))
        }
        val session = testBrowseViewModel(graph)
        setContent { TestHost(graph, shell = shell) { BrowseScreen(session) {} } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(hint, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun theSearchFieldSaysHowManySourcesItAsks() = hintOf(1000, testShell(rail = true), "Search comics in 2 sources")

    @Test fun aPhonesSearchFieldNamesTheTypeAlone() = hintOf(400, testShell(), "Search comics")

    @Test fun aCoverLeavesItsMenuButtonOutHoweverLargeTheFont() = runComposeUiTest(1000, 900) {
        val pin = ShelfPin("a", "s0")
        val wide = shelfEnv(1000.dp, names = mapOf("a" to "Alpha")) {}
        setContent {
            TestHost(testGraph(), shell = testShell(rail = true)) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f)) { Shelf(view(listOf(source("a", "Popular")), listOf(pin)), pin, wide, {}, {}) }
            }
        }
        onNode(hasContentDescription("Night Shift", substring = true)).assertExists()
        onNode(hasContentDescription("More")).assertDoesNotExist()
    }

    @Test fun theNextShelfKeepsItsPlaceWhileACardWithALongTitleScrollsAway() = runComposeUiTest(400, 900) {
        val pins = listOf(ShelfPin("a", "s0"), ShelfPin("a", "s1"))
        val titles = listOf("The very long way back to the pier at the end") + (1..12).map { "Tale $it" }
        setContent { TestHost(testGraph()) { TypeHome(view(listOf(source("a", "Popular", "New")), pins, titles), ContentType.COMIC, rememberLazyGridState(), env(mapOf("a" to "Alpha")), {}, {}) } }
        val before = onNodeWithText("New").getBoundsInRoot().top
        val shelves = onAllNodes(shelfOf("Tale 1"))
        shelves[0].performScrollToIndex(9)
        waitForIdle()
        assertEquals(before, onNodeWithText("New").getBoundsInRoot().top)
    }

    private fun ComposeUiTest.openMore() = onNode(hasContentDescription("More options") and hasClickAction()).performClick()

    @Test fun onAPhoneTheOverflowHoldsManageShelvesAndView() = runComposeUiTest(400, 800) {
        var managed = 0
        setContent { TestHost(testGraph()) { BrowseActions(FeedDensity.AUTO, 400.dp, { managed++ }) {} } }
        onNode(hasContentDescription("Manage shelves")).assertDoesNotExist()
        openMore()
        onNodeWithText("Manage shelves").performClick()
        assertEquals(1, managed)
        openMore()
        onNodeWithText("View").performClick()
        onNodeWithTag("view-options").assertExists()
    }

    @Test fun fromMediumManageShelvesIsAButtonAndTheOverflowHoldsView() = runComposeUiTest(1000, 800) {
        var managed = 0
        setContent { TestHost(testGraph(), shell = testShell(rail = true)) { Row { BrowseActions(FeedDensity.AUTO, 900.dp, { managed++ }) {} } } }
        onNode(hasContentDescription("Manage shelves") and hasClickAction()).performClick()
        assertEquals(1, managed)
        openMore()
        onNodeWithText("Manage shelves").assertDoesNotExist()
        onNodeWithText("View").performClick()
        onNodeWithTag("view-options").assertExists()
    }

    @Test fun sfwModeIsTurnedOnFromTheOverflow() = runComposeUiTest {
        val asked = mutableListOf<Boolean>()
        setContent { TestHost(testGraph()) { BrowseActions(FeedDensity.AUTO, 400.dp, null, SfwToggle(offered = true), { asked += it }) {} } }
        openMore()
        onNodeWithTag("sfw-item").performClick()
        waitForIdle()
        assertEquals(listOf(true), asked)
        onNodeWithTag("sfw-item").assertDoesNotExist()
    }

    @Test fun withNothingToPinOnlyViewIsOffered() = runComposeUiTest(400, 800) {
        setContent { TestHost(testGraph()) { BrowseActions(FeedDensity.AUTO, 400.dp, null) {} } }
        openMore()
        onNodeWithText("Manage shelves").assertDoesNotExist()
        onNodeWithText("View").assertExists()
    }
}
