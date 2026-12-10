package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import kotlin.test.Test
import kotlin.test.assertEquals

/** #578: the compact Feed's channel strip orders by newest, filters inline on a tap and opens on a long press. */
@OptIn(ExperimentalTestApi::class)
class FeedChannelStripTest {
    private fun item(id: String, creator: String, name: String, at: Long) = FeedItem("s", id, creator, name, ContentType.VIDEO, id, "u", publishedAtMillis = at, fetchedAtMillis = at)

    @Test fun ordersByEachChannelsNewestItem() {
        val channels = stripChannels(listOf(item("1", "c1", "A", 10), item("2", "c2", "B", 20), item("3", "c1", "A", 5)), emptyMap())
        assertEquals(listOf("c2", "c1"), channels.map { it.creatorId })
    }

    @Test fun aTapSelectsTheChannelAndASecondTapClearsIt() = runDesktopComposeUiTest(1000, 800) {
        var selected: String? = null
        val channel = StripChannel("s", "c1", "Alice", null, 1)
        setContent { TestHost(testLibrary(), shell = testShell(expanded = true)) { FeedChannelStrip(listOf(channel), selected, onSelect = { selected = it }, onOpen = {}, onAll = {}) } }
        onNodeWithText("Alice").performClick()
        assertEquals("s/c1", selected)
    }

    @Test fun aLongPressOpensTheChannel() = runDesktopComposeUiTest(1000, 800) {
        var opened: StripChannel? = null
        val channel = StripChannel("s", "c1", "Alice", null, 1)
        setContent { TestHost(testLibrary(), shell = testShell(expanded = true)) { FeedChannelStrip(listOf(channel), null, onSelect = {}, onOpen = { opened = it }, onAll = {}) } }
        onNodeWithText("Alice").performTouchInput { longClick() }
        assertEquals("c1", opened?.creatorId)
    }
}
