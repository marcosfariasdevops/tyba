package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.DownloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_add_to_queue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_open_in_browser
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_play_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_mark_watched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_mark_played
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_mark_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_artist
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_audio_only
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_author
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_rate
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_read_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_thumbnail
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_dislike
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_like
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_liked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_unlike
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_watch_later_add
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_video
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/ui.md, the item menu: plain items by type of media, with what has choices of its own behind a submenu; a menu with a mouse, a sheet on touch. */
@OptIn(ExperimentalTestApi::class)
class ItemMenuTest : UiTest() {
    private fun s(r: StringResource) = runBlocking { getString(r) }

    private val video = PlayItem("test", "v", ContentType.VIDEO, "Title", "https://x/v", creatorId = "c", creatorName = "Chan")

    /** The menu of [item] over the app's own actions: the desktop's popup, or the touch sheet with [sheet]. */
    private fun ComposeUiTest.menu(item: PlayItem, sheet: Boolean = false) {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(rail = !sheet), desktop = !sheet) { ItemMenu(true, {}, item, remember { testItemActions(graph).menuEvents() }) } }
        waitForIdle()
    }

    /** The menu of [item] offered [offers], opened with a click, or in keyboard mode with [byKey]; what it does goes to [done], and picking or dismissing closes it. */
    private fun ComposeUiTest.menuOf(offers: List<ItemAction>, done: MutableList<ItemAction>, sheet: Boolean = false, direction: LayoutDirection = LayoutDirection.Ltr, byKey: Boolean = false, item: PlayItem = video) {
        val graph = testGraph()
        val keyboard = KeyboardMode()
        val events = ItemMenuEvents({ _, _ -> flowOf(offers) }, { _, _ -> offers }, { _, a -> null.also { done += a } }, { _, _ -> })
        var open by mutableStateOf(false)
        setContent {
            TestHost(graph, shell = testShell(rail = !sheet), desktop = !sheet) {
                keyboard.Capture()
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Box {
                        Button({ open = true }) { Text("Opener") }
                        ItemMenu(open, { open = false }, item, events)
                    }
                }
            }
        }
        if (byKey) {
            runOnIdle {
                keyboard.use()
                open = true
            }
        } else {
            onNodeWithText("Opener").performClick()
        }
        waitForIdle()
    }

    private fun ComposeUiTest.row(r: StringResource): SemanticsNodeInteraction = onNode(hasText(s(r)) and hasClickAction())

    private fun ComposeUiTest.shows(r: StringResource, times: Int) = onAllNodesWithText(s(r)).assertCountEquals(times)

    // why: a submenu is a window of its own, so only the screen has both
    private fun SemanticsNodeInteraction.boundsOnScreen() = fetchSemanticsNode().let { Rect(it.positionOnScreen, it.size.toSize()) }

    /** Presses [key] in the window that has the item [r], whatever has the focus there. */
    // why: an open menu holds the focus itself until a key is pressed, which no node says; the Android host opens it in touch mode, where no item can take the focus
    private fun ComposeUiTest.press(r: StringResource, key: Key) {
        row(r).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private val rated = listOf(ItemAction.Builtin(BuiltinPlaylist.LIKED, false), ItemAction.Builtin(BuiltinPlaylist.DISLIKED, false), ItemAction.OpenInBrowser)
    private val formats = listOf(ItemAction.Download(DownloadOffer.AVAILABLE), ItemAction.Download(DownloadOffer.AVAILABLE, audioOnly = true))

    @Test
    fun aComicMenuOffersNoQueueNorVotesNorThumbnail() = runComposeUiTest {
        menu(PlayItem("test", "c", ContentType.COMIC, "Ch 1", "https://x/c", creatorName = "Manga"))
        listOf(CoreRes.string.item_menu_rate, CoreRes.string.playlists_like, CoreRes.string.feed_add_to_queue, CoreRes.string.feed_play_next, CoreRes.string.playlists_watch_later_add, CoreRes.string.item_menu_thumbnail)
            .forEach { shows(it, 0) }
        row(CoreRes.string.item_mark_read).assertExists()
    }

    @Test
    fun aVideoMenuNamesWhatItDoes() = runComposeUiTest {
        menu(video)
        listOf(
            CoreRes.string.feed_play_next,
            CoreRes.string.feed_add_to_queue,
            CoreRes.string.playlists_watch_later_add,
            CoreRes.string.history_mark_watched,
            CoreRes.string.item_menu_rate,
            CoreRes.string.item_menu_thumbnail,
            CoreRes.string.channel_open,
            CoreRes.string.feed_open_in_browser,
        ).forEach { row(it).assertExists() }
    }

    @Test
    fun soundIsPlayedAndNamesItsMaker() {
        val makers = mapOf(ContentType.MUSIC to CoreRes.string.item_menu_artist, ContentType.PODCAST to CoreRes.string.channel_open, ContentType.AUDIOBOOK to CoreRes.string.item_menu_author)
        for ((type, maker) in makers) {
            runComposeUiTest {
                menu(video.copy(type = type))
                row(CoreRes.string.item_mark_played).assertExists()
                row(maker).assertExists()
                shows(CoreRes.string.item_menu_thumbnail, 0)
            }
        }
    }

    @Test
    fun anEpisodeSaysItsPlaceAndLeadsToItsSeries() = runComposeUiTest {
        menu(video.copy(durationSeconds = 1440, entry = EntryRef("s", "Series", "s2", 2, 2.0)))
        onNodeWithText("S2 E2 · 24:00").assertExists()
        row(CoreRes.string.series_open).assertExists()
    }

    @Test
    fun aVideoIsLikedFromItsRating() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(rail = true), desktop = true) { ItemMenu(true, {}, video, remember { testItemActions(graph).menuEvents() }) } }
        row(CoreRes.string.item_menu_rate).performClick()
        row(CoreRes.string.playlists_dislike).assertExists()
        row(CoreRes.string.playlists_like).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(s(CoreRes.string.playlists_unlike)).fetchSemanticsNodes().isNotEmpty() }
        // why: the first level says how the video is rated, as its rating is a step away
        onNodeWithText(s(CoreRes.string.playlists_liked), useUnmergedTree = true).assertExists()
    }

    @Test
    fun aSongsWholeDownloadIsNotCalledAVideo() = runComposeUiTest {
        menuOf(formats, mutableListOf(), item = video.copy(type = ContentType.MUSIC))
        row(CoreRes.string.dlmenu_download).performClick()
        waitForIdle()
        shows(CoreRes.string.type_video, 0)
        onNodeWithText("Original file").assertExists()
        row(CoreRes.string.item_menu_audio_only).assertExists()
    }

    @Test
    fun theFormatsOfADownloadOpenBesideIt() = runComposeUiTest {
        val done = mutableListOf<ItemAction>()
        menuOf(formats, done)
        shows(CoreRes.string.item_menu_audio_only, 0)
        val opener = row(CoreRes.string.dlmenu_download)
        val width = opener.getBoundsInRoot().width
        assertTrue(width <= 280.dp, "the menu is $width wide")
        val beside = opener.boundsOnScreen()
        opener.performClick()
        waitForIdle()
        row(CoreRes.string.type_video).assertExists()
        assertTrue(row(CoreRes.string.item_menu_audio_only).boundsOnScreen().let { it.left >= beside.right || it.right <= beside.left }, "the submenu covers its item")
        row(CoreRes.string.item_menu_audio_only).performClick()
        waitForIdle()
        assertEquals(listOf<ItemAction>(formats[1]), done)
        shows(CoreRes.string.dlmenu_download, 0)
    }

    @Test
    fun onTouchTheFormatsOpenInPlace() = runComposeUiTest(400, 800) {
        val done = mutableListOf<ItemAction>()
        menuOf(formats, done, sheet = true)
        val opener = row(CoreRes.string.dlmenu_download)
        opener.performClick()
        waitForIdle()
        val under = row(CoreRes.string.type_video).getBoundsInRoot()
        assertTrue(under.top >= opener.getBoundsInRoot().bottom - 1.dp, "the choices are not under their item")
        opener.performClick()
        waitForIdle()
        shows(CoreRes.string.type_video, 0)
        opener.performClick()
        waitForIdle()
        row(CoreRes.string.type_video).performScrollTo().performClick()
        waitForIdle()
        assertEquals(listOf<ItemAction>(formats[0]), done)
    }

    /** A menu opened with a click or a touch lights no item, and its first one takes the first key. */
    @Test
    fun theKeyboardWalksTheMenuAndItsSubmenu() = runComposeUiTest {
        val done = mutableListOf<ItemAction>()
        menuOf(rated, done)
        press(CoreRes.string.item_menu_rate, Key.DirectionDown)
        row(CoreRes.string.item_menu_rate).assertIsFocused()
        press(CoreRes.string.item_menu_rate, Key.DirectionDown)
        row(CoreRes.string.item_menu_thumbnail).assertIsFocused()
        press(CoreRes.string.item_menu_thumbnail, Key.DirectionUp)
        row(CoreRes.string.item_menu_rate).assertIsFocused()
        press(CoreRes.string.item_menu_rate, Key.DirectionUp)
        row(CoreRes.string.feed_open_in_browser).assertIsFocused()
        press(CoreRes.string.feed_open_in_browser, Key.DirectionDown)
        row(CoreRes.string.item_menu_rate).assertIsFocused()
        press(CoreRes.string.item_menu_rate, Key.DirectionRight)
        row(CoreRes.string.playlists_like).assertIsFocused()
        press(CoreRes.string.playlists_like, Key.DirectionLeft)
        shows(CoreRes.string.playlists_like, 0)
        row(CoreRes.string.item_menu_rate).assertIsFocused()
        press(CoreRes.string.item_menu_rate, Key.DirectionRight)
        press(CoreRes.string.playlists_like, Key.DirectionDown)
        row(CoreRes.string.playlists_dislike).assertIsFocused()
        press(CoreRes.string.playlists_dislike, Key.Enter)
        assertEquals(listOf(rated[1]), done)
    }

    @Test
    fun escapeClosesTheSubmenuFirst() = runComposeUiTest {
        menuOf(rated, mutableListOf())
        press(CoreRes.string.item_menu_rate, Key.DirectionDown)
        press(CoreRes.string.item_menu_rate, Key.DirectionRight)
        row(CoreRes.string.playlists_like).assertIsFocused()
        press(CoreRes.string.playlists_like, Key.Escape)
        shows(CoreRes.string.playlists_like, 0)
        row(CoreRes.string.item_menu_rate).assertIsFocused()
        press(CoreRes.string.item_menu_rate, Key.Escape)
        shows(CoreRes.string.item_menu_rate, 0)
    }

    @Test
    fun rightToLeftTheKeysOfASubmenuSwap() = runComposeUiTest {
        menuOf(rated, mutableListOf(), direction = LayoutDirection.Rtl)
        press(CoreRes.string.item_menu_rate, Key.DirectionDown)
        press(CoreRes.string.item_menu_rate, Key.DirectionRight)
        shows(CoreRes.string.playlists_like, 0)
        press(CoreRes.string.item_menu_rate, Key.DirectionLeft)
        row(CoreRes.string.playlists_like).assertExists()
    }

    @Test
    fun aMenuOpenedByKeyStartsAtItsFirstItem() = runComposeUiTest {
        menuOf(rated, mutableListOf(), byKey = true)
        row(CoreRes.string.item_menu_rate).assertIsFocused()
    }

    @Test
    fun inASheetTheKeysWalkTheItemsAndOpenASubmenuInPlace() = runComposeUiTest(400, 900) {
        val done = mutableListOf<ItemAction>()
        menuOf(rated, done, sheet = true)
        press(CoreRes.string.item_menu_rate, Key.DirectionDown)
        row(CoreRes.string.item_menu_rate).assertIsFocused()
        // why: the sheet's handle is before the first item, and the keys do not leave the items for it
        press(CoreRes.string.item_menu_rate, Key.DirectionUp)
        row(CoreRes.string.item_menu_rate).assertIsFocused()
        press(CoreRes.string.item_menu_rate, Key.DirectionRight)
        press(CoreRes.string.item_menu_rate, Key.DirectionDown)
        row(CoreRes.string.playlists_like).assertIsFocused()
        press(CoreRes.string.playlists_like, Key.DirectionUp)
        press(CoreRes.string.item_menu_rate, Key.DirectionLeft)
        shows(CoreRes.string.playlists_like, 0)
        press(CoreRes.string.item_menu_rate, Key.DirectionRight)
        press(CoreRes.string.item_menu_rate, Key.DirectionDown)
        press(CoreRes.string.playlists_like, Key.DirectionDown)
        press(CoreRes.string.playlists_dislike, Key.Enter)
        assertEquals(listOf(rated[1]), done)
    }

    @Test
    fun escapeClosesASheet() = runComposeUiTest(400, 900) {
        menuOf(rated, mutableListOf(), sheet = true)
        press(CoreRes.string.item_menu_rate, Key.Escape)
        shows(CoreRes.string.item_menu_rate, 0)
    }

    @Test
    fun aSheetOpensWithEveryItemInReach() = runComposeUiTest(400, 900) {
        menu(video, sheet = true)
        val end = row(CoreRes.string.feed_open_in_browser).getBoundsInRoot()
        assertTrue(end.bottom <= 900.dp, "the last item ends at ${end.bottom}")
    }

    @Test
    fun aMenuTallerThanTheWindowScrolls() = runComposeUiTest(700, 300) {
        menu(video)
        row(CoreRes.string.feed_open_in_browser).performScrollTo()
        val end = row(CoreRes.string.feed_open_in_browser).getBoundsInRoot()
        assertTrue(end.bottom <= 300.dp, "the last item ends at ${end.bottom}")
    }

    @Test
    fun aChaptersVersionsAreBehindReadIn() = runComposeUiTest {
        val graph = testGraph()
        val entry = EntryTranslations(
            "1",
            listOf(
                Item("a", ContentType.COMIC, "Ch 1", "https://x/a", language = "en", group = "First Scans"),
                Item("b", ContentType.COMIC, "Ch 1", "https://x/b", language = "pt-BR", group = "Second Scans"),
            ),
        )
        val opened = mutableListOf<String>()
        setContent {
            TestHost(graph, shell = testShell(rail = true), desktop = true) {
                ItemMenu(
                    true,
                    {},
                    PlayItem("test", "a", ContentType.COMIC, "Ch 1", "https://x/a"),
                    remember { testItemActions(graph).menuEvents() },
                    menuSection = { dismiss -> EntryLanguagesSection(entry, "test", comic = true, ItemStatuses.EMPTY, dismiss) { opened += it.itemId } },
                )
            }
        }
        onNodeWithText("2 versions", substring = true, useUnmergedTree = true).assertExists()
        onAllNodesWithText("Second Scans").assertCountEquals(0)
        onNode(hasText(s(CoreRes.string.item_menu_read_in)) and hasClickAction()).performClick()
        waitForIdle()
        onNode(hasText("Second Scans") and hasClickAction()).performClick()
        waitForIdle()
        assertEquals(listOf("b"), opened)
    }
}
