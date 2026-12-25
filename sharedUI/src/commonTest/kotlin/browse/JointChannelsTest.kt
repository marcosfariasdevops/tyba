package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPiece
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JointMediaRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TelegramChannelsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionLinks
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.JointMediaScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.JointMediaViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

private const val OWN = "@own"

/** #1816: Browse's entry for the channels chosen in one of the app's own sources. */
@OptIn(ExperimentalTestApi::class)
class JointChannelsTest : UiTest() {
    private val harbor = CreatorRef("harbor", "Harbor Clips")
    private val buses = CreatorRef("buses", "Night Buses")
    private val played = mutableListOf<PlayItem>()
    private val chosen = MutableStateFlow(listOf(harbor, buses))
    private val stack = NavState()
    private lateinit var graph: TestGraph

    private fun video(id: String, by: CreatorRef) = MediaPost(id, 2_000, "", listOf(MediaPiece(id, MediaKind.VIDEO, "Clip $id", ContentRating.SAFE, item = Item(id, ContentType.VIDEO, "Clip $id", "https://h/$id", by))), creator = by)
    private fun picture(id: String, by: CreatorRef) = MediaPost(id, 1_000, "", listOf(MediaPiece(id, MediaKind.PICTURE, "Picture $id", ContentRating.SAFE)), creator = by)
    private var posts = listOf(video("v1", harbor), video("v2", buses), picture("p1", harbor), picture("p2", buses))

    private inner class Media : MediaSource {
        override val creators = chosen
        override suspend fun place(creatorId: String) = MediaPlace.FIRST
        override suspend fun page(creatorId: String, filter: MediaFilter, oldestFirst: Boolean, cursor: String?) = MediaPage(posts.filter { it.creator?.id == creatorId && (filter.kind == null || it.pieces.any { p -> p.kind == filter.kind }) }, null)
    }

    private fun ComposeUiTest.open(gate: ContentGate = ContentGate(), wide: Boolean = true, types: Set<ContentType> = setOf(ContentType.VIDEO)) {
        val own = FakeBuiltInSources(OWN, listOf("harbor", "buses"), posts.flatMap { post -> post.pieces.mapNotNull { it.item } }).apply {
            media = Media()
            sources.value = sources.value.map { it.copy(types = types) }
        }
        graph = testGraph(builtInSources = listOf(own))
        val shell = testShell(rail = wide, large = wide, stack = stack)
        val session = testBrowseViewModel(graph)
        setContent {
            TestHost(graph, shell = shell) {
                CompositionLocalProvider(LocalContentGate provides gate, LocalCompactWindow provides !wide, LocalSourcesPane provides wide) { BrowseScreen(session, onView = {}) { played += it } }
            }
        }
    }

    private fun ComposeUiTest.pick() {
        waitUntilAtLeastOneExists(hasText(OWN), 10_000)
        onNodeWithText(OWN).performClick()
        waitUntilAtLeastOneExists(hasText("Your channels"), 10_000)
    }

    @Test fun theEntryShowsTheChannelsAndWhatIsNewInAllOfThem() = runComposeUiTest(1280, 1000) {
        open()
        pick()
        onNodeWithText(OWN).assertIsSelected()
        onAllNodesWithTag("joint-channel").assertCountEquals(2)
        waitUntilAtLeastOneExists(hasContentDescription("Picture p2", substring = true), 10_000)
        onNodeWithContentDescription("Picture p1", substring = true).assertExists()
        onNodeWithText("Search your 2 channels", useUnmergedTree = true).assertExists()
        onAllNodes(hasClickAction() and (hasText("Clip v2", substring = true) or hasContentDescription("Clip v2", substring = true))).onFirst().performClick()
        assertEquals(listOf("v2"), played.map { it.itemId })
        assertEquals(OWN, runBlocking { graph.prefs.prefValue(BrowseChannelsPref) })
    }

    @Test fun itsSearchAsksTheChannelsAloneAndSaysSo() = runComposeUiTest(1280, 1000) {
        open()
        pick()
        // why: the open search draws its own field over the page's
        val field = { onAllNodes(hasSetTextAction()).onLast() }
        onNode(hasSetTextAction()).performClick()
        waitForIdle()
        field().performTextInput("Clip")
        field().performImeAction()
        waitUntilAtLeastOneExists(hasText("in $OWN", substring = true), 10_000)
        onNodeWithText("in all sources", substring = true).assertDoesNotExist()
    }

    @Test fun aChannelOpensItsPageAndSeeAllOpensTheListOfThatKind() = runComposeUiTest(1280, 1000) {
        open()
        pick()
        onNodeWithText("Night Buses").performClick()
        assertEquals(ChannelRoute(OWN, "buses", "Night Buses"), stack.top)
        waitUntilAtLeastOneExists(hasContentDescription("Picture p2", substring = true), 10_000)
        onAllNodesWithText("See all")[1].performClick()
        assertEquals(JointMediaRoute(OWN, MediaFilter.PICTURES), stack.top)
        onNodeWithText("Choose channels").performClick()
        assertEquals(TelegramChannelsRoute, stack.top)
    }

    @Test fun withNothingChosenThereIsNoEntryAndAPickedOneGivesWay() = runComposeUiTest(1280, 1000) {
        open()
        pick()
        chosen.value = emptyList()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText(OWN).fetchSemanticsNodes().isEmpty() }
        onNodeWithText("Your channels").assertDoesNotExist()
    }

    @Test fun aTypeTakesItsPlaceAgain() = runComposeUiTest(1280, 1000) {
        open()
        val session = testBrowseViewModel(graph)
        runBlocking { graph.prefs.set(BrowseChannelsPref, OWN) }
        waitUntilAtLeastOneExists(hasText("Your channels"), 10_000)
        session.selectType(ContentType.VIDEO)
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Your channels").fetchSemanticsNodes().isEmpty() }
        assertEquals(null, runBlocking { graph.prefs.prefValue(BrowseChannelsPref) })
    }

    @Test fun whatTheGateHidesDoesNotTakeThePlaceOfWhatItShows() = runComposeUiTest(1280, 1000) {
        // why: more than a page of the joint list, which is cut before the gate
        posts = (1..130).map { video("n$it", buses) } + video("v1", harbor).copy(publishedAtMillis = 1_000) + picture("p2", buses)
        val adult = sourceKey(OWN, "buses")
        open(ContentGate(sfwMode = true, style = SfwStyle.HIDE, adultSources = setOf(adult), builtInSources = setOf(adult)))
        pick()
        waitUntilAtLeastOneExists(hasText("Clip v1", substring = true) or hasContentDescription("Clip v1", substring = true), 10_000)
        // why: the only picture is of the hidden channel, so its shelf says why it has none
        onNodeWithText("SFW mode", substring = true).assertExists()
    }

    @Test fun withNothingOfATypeToBrowseTheChannelsShowWithoutBeingPicked() = runComposeUiTest(420, 1400) {
        open(wide = false, types = emptySet())
        waitUntilAtLeastOneExists(hasText("Your channels"), 10_000)
    }

    @Test fun aPhoneHasTheEntryInTheMenuOfItsChip() = runComposeUiTest(420, 1400) {
        open(wide = false)
        waitUntilAtLeastOneExists(hasTestTag("browse-type-chip"), 10_000)
        onNodeWithTag("browse-type-chip").performClick()
        onNodeWithText(OWN).performClick()
        waitUntilAtLeastOneExists(hasText("Your channels"), 10_000)
        onNodeWithTag("browse-type-chip").assertTextContains(OWN)
    }

    @Test fun aChannelTheGateBlursIsNotNamed() = runComposeUiTest(1280, 1000) {
        val adult = sourceKey(OWN, "buses")
        open(ContentGate(sfwMode = true, style = SfwStyle.BLUR, adultSources = setOf(adult), builtInSources = setOf(adult)))
        pick()
        onNodeWithText("Harbor Clips").assertExists()
        onNodeWithText("Night Buses").assertDoesNotExist()
        onAllNodesWithTag("joint-channel").assertCountEquals(2)
    }

    @Test fun theListOfAllTheChannelsSaysWhoseEachPostIs() = runComposeUiTest(420, 1400) {
        graph = testGraph(builtInSources = listOf(FakeBuiltInSources(OWN, listOf("harbor", "buses")).apply { media = Media() }))
        val route = JointMediaRoute(OWN, MediaFilter.PICTURES)
        val page = JointMediaViewModel(graph.channels, graph.prefs, sectionItemActions(graph), sectionLinks(graph), route)
        setContent { TestHost(graph, shell = testShell(stack = stack)) { CompositionLocalProvider(LocalCompactWindow provides true) { JointMediaScreen(route, { played += it }, onView = {}, onBack = {}, viewModel = page) } } }
        waitUntilAtLeastOneExists(hasContentDescription("Picture p1", substring = true), 10_000)
        onNodeWithTag("media-filter-pictures").assertIsSelected()
        onNodeWithContentDescription("Clip v1", substring = true).assertDoesNotExist()
        onNodeWithTag("media-timeline").performClick()
        waitUntilAtLeastOneExists(hasText("Night Buses"), 10_000)
        onNodeWithText("Harbor Clips").performClick()
        assertEquals(ChannelRoute(OWN, "harbor", "Harbor Clips"), stack.top)
    }
}
