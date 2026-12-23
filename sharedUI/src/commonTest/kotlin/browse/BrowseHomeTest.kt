package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.CompositionLocalProvider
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
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BROWSE_TYPE_ORDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.FeedState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.library.shelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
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

    @Test fun withNothingToPinOnlyViewIsOffered() = runComposeUiTest(400, 800) {
        setContent { TestHost(testGraph()) { BrowseActions(FeedDensity.AUTO, 400.dp, null) {} } }
        openMore()
        onNodeWithText("Manage shelves").assertDoesNotExist()
        onNodeWithText("View").assertExists()
    }
}
