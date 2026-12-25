package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.Ad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.FakeAd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPiece
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaViewing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.windowInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val SOURCE = "@own"
private const val FIRST_MESSAGE = "This is the first message of the channel"
private val ROUTE = ChannelRoute(SOURCE, "harbor", "Harbor Clips")

/** #1634: the ad after a channel's last item, and what its service hears of it. */
@OptIn(ExperimentalTestApi::class)
class ChannelAdTest : UiTest() {
    private val opened = mutableListOf<String>()
    private val notices = SnackbarHostState()
    private lateinit var player: PlayerUi

    private class Media(private val posts: Int, private val more: Boolean) : MediaSource {
        override suspend fun place(creatorId: String) = MediaPlace.FIRST
        override suspend fun page(creatorId: String, filter: MediaFilter, oldestFirst: Boolean, cursor: String?): MediaPage {
            if (cursor != null) throw IOException("no answer")
            return MediaPage(List(posts) { MediaPost("p$it", (100L - it) * 1_000, "", listOf(MediaPiece("p$it", MediaKind.PICTURE, "Picture $it", ContentRating.SAFE))) }, "next".takeIf { more })
        }
    }

    private val answers = MutableStateFlow<Ad?>(null)

    private fun ComposeUiTest.open(ad: Ad?, posts: Int = 1, more: Boolean = false, playing: Boolean = false) {
        answers.value = ad
        val own = FakeBuiltInSources(SOURCE, listOf("harbor"), listOf(Item("upload", ContentType.VIDEO, "An upload", "https://h/upload", CreatorRef("harbor", "Harbor Clips")))).apply {
            media = Media(posts, more)
            ads = object : AdSource {
                override fun inChannel(creatorId: String): Flow<Ad?> = answers
            }
        }
        val graph = testGraph(builtInSources = listOf(own))
        player = testPlayerUi(graph)
        player.expanded = playing
        val shell = Shell(Navigator(NavState(), Overlays(player)), NavigationSuiteType.ShortNavigationBarCompact, windowInfo(420, 1400))
        val viewModel = testChannelViewModel(graph, ROUTE)
        val uri = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        setContent {
            CompositionLocalProvider(LocalUriHandler provides uri) {
                TestHost(graph, shell = shell, player = player) {
                    CompositionLocalProvider(LocalCompactWindow provides true, LocalNotices provides Notices(notices, rememberCoroutineScope())) {
                        ChannelScreen(ROUTE, {}, onView = { player.viewing = it }, onBack = {}, onOpenPlaylist = {}, viewModel = remember { viewModel })
                        MediaViewer(player)
                    }
                }
            }
        }
        waitUntilAtLeastOneExists(hasContentDescription("Picture 0", substring = true), 10_000)
        waitForIdle()
    }

    private fun ComposeUiTest.report() {
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("ad"))).performClick()
        onNodeWithText("Report ad").performClick()
        waitForIdle()
    }

    @Test fun itComesAfterTheLastItemAndCountsAsSeenOnce() = runComposeUiTest(420, 1400) {
        val ad = FakeAd()
        open(ad)
        onNodeWithText(FIRST_MESSAGE).assertExists()
        onNodeWithText("Paper Press").assertExists()
        onNodeWithText("Ad").assertExists()
        onNodeWithText("Shown by Telegram").assertExists()
        waitForIdle()
        assertEquals(listOf("seen"), ad.told)
    }

    @Test fun itIsNotSeenBeforeItsTextIsOnScreen() = runComposeUiTest(420, 700) {
        val ad = FakeAd()
        open(ad, posts = 40)
        assertEquals(emptyList(), ad.told)
        onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("ad-open"))
        waitForIdle()
        assertEquals(listOf("seen"), ad.told)
    }

    @Test fun aListThatGoesOnHasNoAdYet() = runComposeUiTest(420, 1400) {
        open(FakeAd(), more = true)
        onNodeWithTag("ad").assertDoesNotExist()
        onNodeWithText(FIRST_MESSAGE).assertDoesNotExist()
    }

    @Test fun aChannelWithoutAnAdStillSaysWhereItEnds() = runComposeUiTest(420, 1400) {
        open(null)
        onNodeWithText(FIRST_MESSAGE).assertExists()
        onNodeWithTag("ad").assertDoesNotExist()
    }

    @Test fun theOtherListsOfTheChannelEndWithItToo() = runComposeUiTest(420, 1400) {
        open(FakeAd(recommended = true))
        onNodeWithText("Uploads").performClick()
        waitUntilAtLeastOneExists(hasText("An upload", substring = true) or hasContentDescription("An upload", substring = true), 10_000)
        onNodeWithText("Recommended").assertExists()
        onNodeWithText(FIRST_MESSAGE).assertDoesNotExist()
    }

    @Test fun anOwnPageOpensAtOnce() = runComposeUiTest(420, 1400) {
        val ad = FakeAd()
        open(ad)
        onNodeWithText("View channel").performClick()
        waitForIdle()
        assertEquals(listOf("https://t.me/paperpress"), opened)
        assertEquals(listOf("seen", "opened"), ad.told)
    }

    @Test fun aPageOutsideAsksFirstAndCountsOnlyWhenOpened() = runComposeUiTest(420, 1400) {
        val ad = FakeAd(url = "https://press.example.com/sea", ownPage = false, button = "")
        open(ad)
        onNodeWithTag("ad-open").performClick()
        onNodeWithText("Open this link?").assertExists()
        onNodeWithText("Cancel").performClick()
        waitForIdle()
        assertEquals(listOf("seen"), ad.told)
        onNodeWithTag("ad-open").performClick()
        onNode(hasText("Open") and !hasTestTag("ad-open")).performClick()
        waitForIdle()
        assertEquals(listOf("https://press.example.com/sea"), opened)
        assertEquals(listOf("seen", "opened"), ad.told)
    }

    @Test fun aReportAsksWhyAndTheAdGoes() = runComposeUiTest(420, 1400) {
        val ad = FakeAd()
        open(ad)
        report()
        onNodeWithText("Scam").performClick()
        waitForIdle()
        assertEquals(listOf("seen", "report", "report Scam"), ad.told)
        onNodeWithTag("ad").assertDoesNotExist()
        assertEquals("Thank you. Telegram got your report.", notices.currentSnackbarData?.visuals?.message)
    }

    @Test fun anotherAdDoesNotCloseAReport() = runComposeUiTest(420, 1400) {
        val ad = FakeAd()
        open(ad)
        report()
        answers.value = FakeAd(text = "Another one")
        waitForIdle()
        onNodeWithText("Scam").performClick()
        waitForIdle()
        assertEquals(listOf("seen", "report", "report Scam"), ad.told)
        onNodeWithText("Another one").assertExists()
    }

    @Test fun whatComesUnderThePlayerIsNotSeen() = runComposeUiTest(420, 1400) {
        val ad = FakeAd()
        open(ad, playing = true)
        assertEquals(emptyList(), ad.told)
        runOnUiThread { player.expanded = false }
        waitForIdle()
        assertEquals(listOf("seen"), ad.told)
    }

    @Test fun whatAReportIsRefusedWithIsSaid() = runComposeUiTest(420, 1400) {
        val ad = FakeAd().apply { answer = AdReport.TooOld }
        open(ad)
        report()
        onNodeWithText("Scam").performClick()
        waitForIdle()
        assertEquals("This ad is too old to report.", notices.currentSnackbarData?.visuals?.message)
        onNodeWithTag("ad").assertExists()
    }

    @Test fun theInfoSaysWhoShowsItAndWhatTheyHear() = runComposeUiTest(420, 1400) {
        open(FakeAd(about = listOf("Paid by Paper Press Ltd"), canBeReported = false))
        onNodeWithContentDescription("About this ad").performClick()
        onNodeWithText("Paid by Paper Press Ltd").assertExists()
        onNodeWithText("Telegram is told when you see, open or report it.", substring = true).assertExists()
    }

    @Test fun theViewerEndsWithItAndThePageBehindDoesNotCount() = runComposeUiTest(420, 700) {
        val ad = FakeAd()
        open(ad, posts = 40)
        onNodeWithContentDescription("Picture 0", substring = true).performClick()
        waitUntilAtLeastOneExists(hasTestTag("media-viewer"), 10_000)
        assertEquals(emptyList(), ad.told)
        runOnUiThread { player.viewing = player.viewing?.let { MediaViewing(it.source, it.creator, it.list, "p39", "p39", ads = it.ads) } }
        waitForIdle()
        onNodeWithTag("media-viewer").performKeyInput { pressKey(Key.DirectionRight) }
        waitUntilAtLeastOneExists(hasTestTag("viewer-end"), 10_000)
        waitForIdle()
        onNodeWithText("Shown by Telegram").assertExists()
        assertEquals(listOf("seen"), ad.told)
    }

    @Test fun aSearchHasNoneNorHasTheViewerOpenedFromIt() = runComposeUiTest(420, 1400) {
        val ad = FakeAd()
        open(ad, posts = 2)
        onNodeWithTag("ad").assertExists()
        onNodeWithContentDescription("Search this channel").performClick()
        onNode(hasSetTextAction()).performTextInput("Picture 1")
        waitForIdle()
        onNodeWithTag("ad").assertDoesNotExist()
        onNodeWithContentDescription("Picture 1", substring = true).performClick()
        waitUntilAtLeastOneExists(hasTestTag("media-viewer"), 10_000)
        assertNull(player.viewing?.ads)
    }
}
