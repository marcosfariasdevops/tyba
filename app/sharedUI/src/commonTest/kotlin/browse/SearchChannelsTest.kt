package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.channels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_channels_see_all
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SearchChannelsTest : UiTest() {
    private fun video(creator: String) = SourcedItem("s", Item("v$creator", ContentType.VIDEO, "t", "u", CreatorRef(creator, "Name $creator")))
    private fun sub(id: String, name: String) = Subscription("s", id, name)
    private fun ids(l: List<ChannelRoute>) = l.map { it.creatorId }

    @Test
    fun matchingSubsFirstThenResultCreatorsDeduplicated() {
        val subs = listOf(sub("x", "Cat Videos"), sub("y", "Dogs"), sub("b", "cat b"))
        val items = listOf(video("a"), video("b"), video("a"))
        assertEquals(listOf("x", "b", "a"), ids(searchChannels(items, subs, "cat", listOf("s"))))
    }

    @Test
    fun emptyQueryMatchesNoSubscription() {
        assertEquals(listOf("a"), ids(searchChannels(listOf(video("a")), listOf(sub("x", "Cat")), "", listOf("s"))))
    }

    @Test
    fun onlyChannelsOfTheScopedSourcesAreListed() {
        val subs = listOf(Subscription("tw", "t1", "Cat Twitch"), Subscription("yt", "y1", "Cat YouTube"))
        val items = listOf(SourcedItem("yt", video("a").item), video("b"))
        assertEquals(listOf("t1", "b"), ids(searchChannels(items, subs, "cat", listOf("tw", "s"))))
        assertEquals(listOf("y1", "a"), ids(searchChannels(items, subs, "cat", listOf("yt"))))
    }

    @Test
    fun withoutSubscribedDropsOnlyThatSourcesFollowedCreator() {
        val subs = listOf(sub("a", "Name a"))
        val other = SourcedItem("o", video("a").item)
        val noCreator = SourcedItem("s", Item("nc", ContentType.VIDEO, "t", "u"))
        val kept = withoutSubscribed(listOf(video("a"), video("b"), other, noCreator), subs)
        assertEquals(listOf(video("b"), other, noCreator), kept)
    }

    @Test
    fun hideSubscribedListsNoSubscriptionAndNoSubscribedCreator() {
        val subs = listOf(sub("x", "Cat Videos"), sub("a", "Name a"))
        val items = listOf(video("a"), video("b"))
        assertEquals(listOf("b"), ids(searchChannels(items, subs, "cat", listOf("s"), hideSubscribed = true)))
        assertEquals(listOf("x", "a", "b"), ids(searchChannels(items, subs, "cat", listOf("s"), hideSubscribed = false)))
    }

    @Test
    fun theStripStandsBeforeTheFirstGroupThatNamesAChannel() {
        val plain = SourcedItem("p", Item("p1", ContentType.COMIC, "t", "u"))
        val groups = listOf("p" to listOf(plain), "s" to listOf(video("a"), video("b")))
        val items = groups.flatMap { it.second }
        fun place(subs: List<Subscription>, query: String) = stripPlace(searchChannels(items, subs, query, listOf("p", "s")).first(), groups, subs, query)
        assertEquals(1, place(emptyList(), "cat"))
        assertEquals(1, place(listOf(sub("a", "Dogs")), "cat"))
        assertEquals(0, place(listOf(sub("x", "Cat Videos")), "cat"))
        assertEquals(0, place(listOf(sub("b", "Cat b")), "cat"))
    }

    @Test
    fun stripShowsCountAndOpens() = runComposeUiTest {
        var all = 0
        val stack = NavState()
        val channels = (1..25).map { ChannelRoute("s", "c$it", "Chan $it") }
        setContent { TestHost(testGraph(), shell = testShell(stack = stack)) { ChannelStrip(channels) { all++ } } }
        val label = runBlocking { getString(Res.string.search_channels_see_all, 25) }
        onNodeWithText(label).performClick()
        assertEquals(1, all)
        onNodeWithText("Chan 1").performClick()
        assertEquals(channels[0], stack.channels.lastOrNull())
    }
}
