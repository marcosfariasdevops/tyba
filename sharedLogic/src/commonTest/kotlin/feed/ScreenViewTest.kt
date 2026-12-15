package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelUploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TabPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TabState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TabView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.feedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searching
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.uploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.view
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val oneItem = listOf(FeedItem("rss", "i", "c", "C", ContentType.VIDEO, "t", "u"))
private val oneSub = listOf(Subscription("rss", "c", "C"))

class ScreenViewTest {
    @Test fun feedViewNamesTheFirstReasonForAnEmptyFeed() {
        data class Case(val items: List<FeedItem>?, val subs: List<Subscription>?, val narrowed: Boolean, val hideWatched: Boolean, val want: FeedView)
        listOf(
            Case(null, oneSub, false, false, FeedView.LOADING),
            Case(oneItem, null, false, false, FeedView.LOADING),
            Case(null, null, true, true, FeedView.LOADING),
            Case(emptyList(), emptyList(), true, true, FeedView.NO_SUBSCRIPTIONS),
            Case(emptyList(), oneSub, true, true, FeedView.FILTERED_EMPTY),
            Case(emptyList(), oneSub, false, true, FeedView.ALL_WATCHED),
            Case(emptyList(), oneSub, false, false, FeedView.NO_ITEMS),
            Case(oneItem, emptyList(), true, true, FeedView.ITEMS),
            Case(oneItem, oneSub, false, false, FeedView.ITEMS),
        ).forEach { c -> assertEquals(c.want, feedView(c.items, c.subs, c.narrowed, c.hideWatched), c.toString()) }
    }

    @Test fun tabViewCountsEachTabsOwnKind() {
        val items = TabPage(items = listOf(Item("a", ContentType.VIDEO, "a", "u")))
        val playlists = TabPage(playlists = listOf(PlaylistRef("p", "P", "u")))
        val posts = TabPage(posts = listOf(Post("x", "u")))
        data class Case(val state: TabState, val tab: CreatorTab, val want: TabView)
        listOf(
            Case(TabState(), CreatorTab.VIDEOS, TabView.LOADING),
            Case(TabState(), CreatorTab.COMMUNITY, TabView.LOADING),
            Case(TabState(page = TabPage()), CreatorTab.VIDEOS, TabView.EMPTY),
            Case(TabState(page = items, loaded = 1), CreatorTab.VIDEOS, TabView.ITEMS),
            Case(TabState(page = items, loaded = 1), CreatorTab.SHORTS, TabView.ITEMS),
            Case(TabState(page = TabPage(), loaded = 2), CreatorTab.LIVE, TabView.ITEMS),
            Case(TabState(page = items, loaded = 0), CreatorTab.VIDEOS, TabView.EMPTY),
            Case(TabState(page = items, loaded = 1), CreatorTab.PLAYLISTS, TabView.EMPTY),
            Case(TabState(page = playlists), CreatorTab.PLAYLISTS, TabView.PLAYLISTS),
            Case(TabState(page = items, loaded = 1), CreatorTab.COMMUNITY, TabView.EMPTY),
            Case(TabState(page = posts), CreatorTab.COMMUNITY, TabView.POSTS),
        ).forEach { c -> assertEquals(c.want, c.state.view(c.tab), c.toString()) }
    }

    @Test fun channelUploadsComeFromTheSourceOnlyWhenItListsThem() {
        assertEquals(ChannelUploads.UNKNOWN, (null as ChannelInfo?).uploads)
        assertEquals(ChannelUploads.LOCAL, ChannelInfo("rss", "c", "C").uploads)
        assertEquals(ChannelUploads.REMOTE, ChannelInfo("rss", "c", "C", hasUploads = true).uploads)
    }

    @Test fun browseViewLeavesExploreOnlyForASearch() {
        val hit = listOf(SourcedItem("rss", Item("a", ContentType.VIDEO, "a", "u")))
        data class Case(val state: SearchState, val exploreHidden: Boolean, val want: BrowseView)
        listOf(
            Case(SearchState(), false, BrowseView.EXPLORE),
            Case(SearchState(), true, BrowseView.EXPLORE_HIDDEN),
            Case(SearchState(loading = true), true, BrowseView.LOADING),
            Case(SearchState(loading = true, error = "x"), false, BrowseView.LOADING),
            Case(SearchState(error = "x"), false, BrowseView.FAILED),
            Case(SearchState(results = emptyList()), false, BrowseView.NO_RESULTS),
            Case(SearchState(results = emptyList(), loading = true), false, BrowseView.RESULTS),
            Case(SearchState(results = emptyList(), error = "x"), false, BrowseView.RESULTS),
            Case(SearchState(results = emptyList(), loaded = 3), false, BrowseView.RESULTS),
            Case(SearchState(results = hit, loaded = 1), true, BrowseView.RESULTS),
        ).forEach { c -> assertEquals(c.want, c.state.view(c.exploreHidden), c.toString()) }
    }

    @Test fun onlyExploreViewsAreNotSearching() {
        assertFalse(BrowseView.EXPLORE.searching)
        assertFalse(BrowseView.EXPLORE_HIDDEN.searching)
        listOf(BrowseView.LOADING, BrowseView.FAILED, BrowseView.NO_RESULTS, BrowseView.RESULTS).forEach { assertTrue(it.searching, it.name) }
    }
}
