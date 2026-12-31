package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.SaveToPlaylistScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.PlaylistsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val SECRET = "https://x/secret.png"
private const val OPEN = "https://x/open.png"

/** docs/ui.md, "SFW toggle": the lists and cards beside the Feed's show neither the name nor the picture of what the gate blurs or hides. */
@OptIn(ExperimentalTestApi::class, coil3.annotation.ExperimentalCoilApi::class, coil3.annotation.DelicateCoilApi::class)
class SfwSurfacesTest : UiTest() {
    private val asked = concurrentSet<Any>()
    private val blur = ContentGate(sfwMode = true, style = SfwStyle.BLUR)

    @BeforeTest fun recordImages() = SingletonImageLoader.setUnsafe { context ->
        ImageLoader.Builder(context).components {
            add(
                Interceptor { chain ->
                    asked += chain.request.data
                    ErrorResult(null, chain.request, IllegalStateException("recorded"))
                },
            )
        }.build()
    }

    // why: the fake loader is process-wide and would make every later test in this JVM fail setSingletonImageLoaderFactory
    @AfterTest fun resetLoader() {
        SingletonImageLoader.reset()
    }

    private fun item(id: String, name: String, picture: String?, rating: ContentRating) = PlayItem("test", id, ContentType.VIDEO, "$name video", "https://x/$id", "c-$name", "$name creator", picture, 600, contentRating = rating)

    private val secret = item("1", "Secret", SECRET, ContentRating.EROTICA)
    private val open = item("2", "Open", OPEN, ContentRating.SAFE)

    private fun ComposeUiTest.await(condition: () -> Boolean) = waitUntil(timeoutMillis = 10_000, condition = condition)

    private fun ComposeUiTest.awaitTag(tag: String) = await { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.assertNoSecret() {
        onAllNodes(hasText("Secret", substring = true), useUnmergedTree = true).assertCountEquals(0)
        onAllNodes(hasContentDescription("Secret", substring = true), useUnmergedTree = true).assertCountEquals(0)
    }

    // why: the stored lists go through the graph's own gate, whose default limit hides the rated item before SFW mode does
    private fun graph(): TestGraph = testGraph().also { runBlocking { it.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC) } }

    private fun TestGraph.hideAdult() = runBlocking {
        prefs.set(SfwStylePref, SfwStyle.HIDE)
        prefs.set(SfwModePref, true)
    }

    private fun ComposeUiTest.pixels(tag: String): IntArray {
        val image = onNodeWithTag(tag, useUnmergedTree = true).captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    // Card avatars

    private fun ComposeUiTest.assertAvatarMasked(card: @Composable (PlayItem) -> Unit) {
        var gate by mutableStateOf(blur)
        var name by mutableStateOf("I")
        val graph = testGraph()
        setContent { TestHost(graph) { CompositionLocalProvider(LocalContentGate provides gate) { Box(Modifier.width(500.dp)) { card(secret.copy(thumbnail = null, creatorName = name)) } } } }
        fun drawn(shown: String): IntArray {
            name = shown
            waitForIdle()
            return pixels("card-avatar")
        }
        // why: the initial has no semantics, so the avatar must be drawn the same whatever the name
        assertTrue(drawn("I").contentEquals(drawn("W")), "a blurred card shows its creator's initial")
        assertFalse(SECRET in asked, "a blurred card loads its creator's picture")
        gate = gate.copy(sfwMode = false)
        assertFalse(drawn("I").contentEquals(drawn("W")), "the pixels do not tell two names apart")
        waitFor { SECRET in asked }
    }

    @Test fun theAvatarOfABlurredCardIsMasked() = runComposeUiTest { assertAvatarMasked { MediaCard(MediaItemUi(it), NoMenu, {}, creatorAvatar = CreatorAvatar(SECRET)) } }

    @Test fun theAvatarOfABlurredLargeRowIsMasked() = runComposeUiTest { assertAvatarMasked { MediaRow(MediaItemUi(it), NoMenu, {}, large = true, creatorAvatar = CreatorAvatar(SECRET)) } }

    // The channel list of a card

    private fun ComposeUiTest.openChannels() {
        val label = runBlocking { getString(CoreRes.string.channel_open) }
        val card = onNodeWithTag("the-card").fetchSemanticsNode()
        val action = (listOf(card) + card.children).firstNotNullOf { n -> n.config.getOrElseNullable(SemanticsActions.CustomActions) { null }?.firstOrNull { it.label == label } }
        runOnUiThread { action.action() }
        awaitTag("channel-list-dialog")
    }

    private fun ComposeUiTest.showCard(item: PlayItem, gate: ContentGate, copies: List<FeedItem> = emptyList()) {
        val graph = testGraph()
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                CompositionLocalProvider(LocalContentGate provides gate) { MediaCard(MediaItemUi(item), NoMenu, {}, Modifier.testTag("the-card"), copies = copies) }
            }
        }
    }

    private val collab = secret.copy(thumbnail = null, creators = listOf(CreatorRef("a", "Secret Alpha", avatar = SECRET), CreatorRef("b", "Secret Beta")))

    @Test fun theChannelListOfABlurredCardNamesNoChannelNorDoItsDialogs() = runComposeUiTest(1000, 800) {
        showCard(collab, blur)
        openChannels()
        assertNoSecret()
        assertFalse(SECRET in asked)
        onAllNodesWithText("Follow").onFirst().performClick()
        awaitTag("subscribe-dialog")
        assertNoSecret()
        onAllNodesWithText("Follow").onLast().performClick()
        await { onAllNodesWithText("Unfollow").fetchSemanticsNodes().isNotEmpty() && onAllNodesWithTag("subscribe-dialog").fetchSemanticsNodes().isEmpty() }
        onNodeWithText("Unfollow").performClick()
        await { onAllNodesWithText("Unfollow?").fetchSemanticsNodes().isNotEmpty() }
        assertNoSecret()
    }

    @Test fun theChannelListNamesItsChannelsWithSfwModeOff() = runComposeUiTest(1000, 800) {
        showCard(collab, blur.copy(sfwMode = false))
        openChannels()
        onNodeWithText("Secret Alpha").assertExists()
        waitFor { SECRET in asked }
    }

    private fun copy(id: String, name: String, rating: ContentRating) = FeedItem("other", id, "c-$name", name, ContentType.VIDEO, "Copy", "https://x/$id", contentRating = rating)

    private val copies = listOf(copy("3", "Beta", ContentRating.SAFE), copy("4", "Secret Gamma", ContentRating.EROTICA))

    @Test fun theChannelOfAHiddenCopyIsNotListed() = runComposeUiTest(1000, 800) {
        showCard(open, blur.copy(style = SfwStyle.HIDE), copies)
        openChannels()
        onNodeWithText("Beta").assertExists()
        assertNoSecret()
    }

    @Test fun theChannelOfABlurredCopyIsMasked() = runComposeUiTest(1000, 800) {
        showCard(open, blur, copies)
        openChannels()
        onNodeWithText("Beta").assertExists()
        onAllNodesWithText("Follow").assertCountEquals(3)
        assertNoSecret()
    }

    // Library > Bookmarks

    private fun ComposeUiTest.showBookmarks(graph: TestGraph, gate: ContentGate) {
        runBlocking {
            graph.prefs.set(StartSectionPref, LibrarySection.BOOKMARKS)
            graph.bookmarkRepository.add(open, 30_000L)
            graph.bookmarkRepository.add(secret, 30_000L, "my note")
        }
        setContent { TestHost(graph, shell = testShell()) { CompositionLocalProvider(LocalContentGate provides gate) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } } }
        awaitTag("bookmark-channel-card")
    }

    @Test fun aBlurredBookmarkIsNamedNowhere() = runComposeUiTest(400, 1000) {
        showBookmarks(graph(), blur)
        onAllNodesWithTag("bookmark-channel-card").assertCountEquals(2)
        waitFor { OPEN in asked }
        assertNoSecret()
        assertFalse(SECRET in asked, "the mosaic loads a blurred cover")
        // why: not by position, since two bookmarks of one millisecond are ordered by their random ids
        onNode(hasTestTag("bookmark-channel-card") and hasContentDescription("Adult content", substring = true)).performClick()
        awaitTag("bookmark-list-pane")
        assertNoSecret()
        onNodeWithText("18+", useUnmergedTree = true).assertExists()
        onNode(hasText("my note") and hasAnyAncestor(hasTestTag("bookmark-list-pane"))).performClick()
        awaitTag("bookmark-item-page")
        assertNoSecret()
        onNodeWithText("18+", useUnmergedTree = true).assertExists()
        onNodeWithText("my note").assertExists()
    }

    @Test fun aHiddenBookmarkHasNoCard() = runComposeUiTest(400, 1000) {
        val graph = graph()
        graph.hideAdult()
        showBookmarks(graph, blur.copy(style = SfwStyle.HIDE))
        onAllNodesWithTag("bookmark-channel-card").assertCountEquals(1)
        assertNoSecret()
    }

    @Test fun aBookmarkIsNamedWithSfwModeOff() = runComposeUiTest(400, 1000) {
        showBookmarks(graph(), blur.copy(sfwMode = false))
        onNode(hasContentDescription("Secret creator", substring = true)).performClick()
        awaitTag("bookmark-list-pane")
        onNode(hasText("Secret video"), useUnmergedTree = true).assertExists()
        waitFor { SECRET in asked }
    }

    // Playlists

    private fun graphWithPlaylist(vararg items: PlayItem): TestGraph = graph().also { graph ->
        runBlocking {
            val id = graph.playlistRepository.createPlaylist("Mine")
            items.forEach { graph.playlistRepository.addToPlaylist(id, it) }
        }
    }

    private fun ComposeUiTest.awaitPlaylist(count: Int) = await { onAllNodes(hasContentDescription("Mine, $count items", substring = true)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun thePlaylistGridLeavesOutABlurredCover() = runComposeUiTest(900, 1000) {
        var gate by mutableStateOf(blur)
        val graph = graphWithPlaylist(secret, open)
        setContent { TestHost(graph) { CompositionLocalProvider(LocalContentGate provides gate) { PlaylistsScreen({}, 900.dp, SectionBar("Library", null)) } } }
        awaitPlaylist(2)
        waitFor { OPEN in asked }
        assertFalse(SECRET in asked)
        gate = gate.copy(sfwMode = false)
        waitFor { SECRET in asked }
    }

    @Test fun thePlaylistGridNamesNoCreatorOfABlurredItem() = runComposeUiTest(900, 1000) {
        val graphs = listOf("iiii", "WWWW").associateWith { graphWithPlaylist(secret.copy(creatorName = it, thumbnail = null)) }
        var shown by mutableStateOf("iiii")
        var gate by mutableStateOf(blur)
        setContent {
            TestHost(graphs.getValue(shown)) {
                CompositionLocalProvider(LocalContentGate provides gate) { PlaylistsScreen({}, 900.dp, SectionBar("Library", null), key = shown) }
            }
        }

        fun drawn(name: String): IntArray {
            shown = name
            waitForIdle()
            awaitPlaylist(1)
            waitForIdle()
            val image = onNode(hasContentDescription("Mine, 1 items", substring = true)).captureToImage()
            return IntArray(image.width * image.height).also { image.readPixels(it) }
        }

        // why: the creators' line has no semantics, so the card must be drawn the same whatever they are called
        assertTrue(drawn("iiii").contentEquals(drawn("WWWW")), "the card names a blurred item's creator")
        gate = gate.copy(sfwMode = false)
        assertFalse(drawn("iiii").contentEquals(drawn("WWWW")), "the pixels do not tell two names apart")
    }

    @Test fun thePlaylistGridDoesNotCountAHiddenItem() = runComposeUiTest(900, 1000) {
        val graph = graphWithPlaylist(secret, open)
        graph.hideAdult()
        setContent { TestHost(graph) { CompositionLocalProvider(LocalContentGate provides blur.copy(style = SfwStyle.HIDE)) { PlaylistsScreen({}, 900.dp, SectionBar("Library", null)) } } }
        awaitPlaylist(1)
        waitFor { OPEN in asked }
        assertFalse(SECRET in asked)
    }

    private fun ComposeUiTest.showSynced(gate: ContentGate, vararg items: PlayItem) {
        val db = testDatabase()
        val graph = testGraph(db)
        runBlocking {
            graph.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
            val id = db.playlists().insert(Playlist(name = "Secret list", remoteSource = "yt", remoteId = "PL1", syncedAtMillis = System.currentTimeMillis(), remoteCreatorId = "UC1", remoteCreatorName = "Secret channel"))
            db.playlists().insertEntries(items.mapIndexed { i, it -> PlaylistEntry(id, it.source, it.itemId, it.type, it.title, it.url, position = i, addedAtMillis = 1, contentRating = it.contentRating) })
        }
        setContent { TestHost(graph) { CompositionLocalProvider(LocalContentGate provides gate) { PlaylistsScreen({}, 900.dp, SectionBar("Library", null)) } } }
    }

    private fun ComposeUiTest.awaitCard(name: String) = await { onAllNodes(hasContentDescription(name, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    // why: the blurred item is past the covers, so only the whole playlist can tell
    private val fourItems = arrayOf(open, open.copy(itemId = "5"), open.copy(itemId = "6"), secret)

    @Test fun aBlurredPlaylistOfASourceIsNamedNeitherInTheGridNorOnItsPageNorInItsDialog() = runComposeUiTest(900, 1200) {
        showSynced(blur, *fourItems)
        awaitCard("Adult content, blurred, 4 items")
        assertNoSecret()
        onNode(hasContentDescription("Adult content, blurred, 4 items")).performClick()
        awaitTag("detail-more")
        assertNoSecret()
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("detail-more"))).performClick()
        await { onAllNodesWithText("Delete playlist").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Delete playlist").performClick()
        await { onAllNodes(hasText("•", substring = true) and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty() }
        assertNoSecret()
    }

    @Test fun aPlaylistOfAnAdultSourceIsNotNamedUnderHide() = runComposeUiTest(900, 1200) {
        showSynced(ContentGate(sfwMode = true, style = SfwStyle.HIDE, adultSources = setOf("yt")), open)
        awaitCard("Adult content, blurred, 1 items")
        assertNoSecret()
    }

    @Test fun aPlaylistOfASourceIsNamedWithSfwModeOff() = runComposeUiTest(900, 1200) {
        showSynced(blur.copy(sfwMode = false), *fourItems)
        awaitCard("Secret list, 4 items")
    }

    @Test fun theSaveToPlaylistDialogLeavesOutABlurredCover() = runComposeUiTest(900, 1000) {
        var gate by mutableStateOf(blur)
        val graph = graphWithPlaylist(secret, open)
        setContent { TestHost(graph) { CompositionLocalProvider(LocalContentGate provides gate) { SaveToPlaylistScreen(open, wide = true) {} } } }
        awaitPlaylist(2)
        waitFor { OPEN in asked }
        assertFalse(SECRET in asked)
        gate = gate.copy(sfwMode = false)
        waitFor { SECRET in asked }
    }

    @Test fun theSaveToPlaylistDialogDoesNotCountAHiddenItem() = runComposeUiTest(900, 1000) {
        val graph = graphWithPlaylist(secret, open)
        graph.hideAdult()
        setContent { TestHost(graph) { CompositionLocalProvider(LocalContentGate provides blur.copy(style = SfwStyle.HIDE)) { SaveToPlaylistScreen(open, wide = true) {} } } }
        awaitPlaylist(1)
        assertFalse(SECRET in asked)
    }
}
