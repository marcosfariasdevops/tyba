package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MediaLinkViewModel over a test library (docs/ui.md): the page of the route's link, its actions, the state that survives process death in its SavedStateHandle, the open member's own page and the layout. */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaLinkViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val clips = Subscription("other", "clips", "Alpha clips")
    private val db = testDatabase()
    private val graph = testGraph(db)

    private suspend fun link(): Long {
        db.subscriptions().insertIgnore(listOf(alpha, clips))
        return graph.mediaLinkRepository.newMediaLink(alpha.asMember(), clips.asMember())
    }

    private fun TestScope.viewModel(id: Long, handle: SavedStateHandle = SavedStateHandle()): MediaLinkViewModel = testMediaLinkViewModel(graph, MediaLinkRoute(id), handle).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
        backgroundScope.launch { vm.items.collect {} }
    }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun startsLoadingOnTheRecentTab() = runTest {
        val vm = testMediaLinkViewModel(graph, MediaLinkRoute(link())).also { made += it }
        assertTrue(vm.uiState.value.loading)
        assertEquals(RECENT_TAB, vm.uiState.value.tabKey)
    }

    @Test fun loadsTheRoutesLinkWithItsMembers() = runTest {
        val vm = viewModel(link())
        val loaded = vm.uiState.first { !it.loading }
        assertEquals("Alpha", loaded.page?.link?.name)
        assertEquals(2, loaded.page?.members?.size)
    }

    @Test fun aLinkThatIsGoneIsReported() = runTest {
        val vm = viewModel(999)
        assertTrue(vm.uiState.first { it.gone }.gone)
    }

    @Test fun renameChangesTheLinkName() = runTest {
        val vm = viewModel(link())
        vm.rename("Both")
        assertEquals("Both", vm.uiState.first { it.page?.link?.name == "Both" }.page?.link?.name)
    }

    @Test fun theTabAndTheOpenDialogAreRestoredFromTheSavedState() = runTest {
        val id = link()
        val handle = SavedStateHandle()
        val vm = viewModel(id, handle)
        vm.selectTab("rss/CHANNEL/https://h/alpha")
        vm.showEditMembers(true)
        val restored = viewModel(id, handle.restored()).uiState.first { it.editing }
        assertEquals("rss/CHANNEL/https://h/alpha", restored.tabKey)
        assertTrue(restored.editing)
    }

    @Test fun unlinkingTheLastButOneMemberRemovesTheLink() = runTest {
        val id = link()
        val vm = viewModel(id)
        val key = vm.uiState.first { !it.loading }.page!!.link.members.first().key
        vm.unlink(key)
        assertTrue(vm.uiState.first { it.gone }.gone)
    }

    @Test fun recentHasNoMemberPage() = runTest {
        val vm = viewModel(link())
        vm.uiState.first { !it.loading }
        assertNull(vm.items.value.member)
    }

    @Test fun aChannelTabLoadsThatChannelsPage() = runTest {
        val vm = viewModel(link())
        vm.selectTab("rss/CHANNEL/https://h/alpha")
        val member = vm.items.first { it.member?.channel != null }.member
        assertEquals(MemberKey("rss", SubscriptionKind.CHANNEL, "https://h/alpha"), member?.key)
        assertEquals("Alpha", member?.channel?.name)
    }

    @Test fun aChannelWhoseSourceListsNoUploadsShowsItsStoredItems() = runTest {
        val id = link()
        db.feed().upsertAll(
            listOf(
                FeedItem(alpha.source, "a1", alpha.creatorId, alpha.name, ContentType.VIDEO, "Alpha upload", "https://h/a1", publishedAtMillis = 2, fetchedAtMillis = 2),
                FeedItem(clips.source, "c1", clips.creatorId, clips.name, ContentType.VIDEO, "Clips upload", "https://h/c1", publishedAtMillis = 1, fetchedAtMillis = 1),
            ),
        )
        val vm = viewModel(id)
        vm.selectTab("rss/CHANNEL/https://h/alpha")
        // why: no extension is installed for rss here, so the channel has no uploads of its own and its page is what the feed stored for it alone
        val member = vm.items.first { !it.member?.local.isNullOrEmpty() }.member
        assertEquals(listOf("a1"), member?.local?.map { it.play.itemId })
        assertNull(member?.hiddenBy)
    }

    @Test fun aSeriesTabLoadsThatSeries() = runTest {
        val saga = Subscription("s.ext", "saga", "Saga", kind = SubscriptionKind.SERIES)
        db.subscriptions().insertIgnore(listOf(alpha, saga))
        val id = graph.mediaLinkRepository.newMediaLink(alpha.asMember(), saga.asMember())
        val vm = viewModel(id)
        vm.selectTab("s.ext/SERIES/saga")
        val member = vm.items.first { it.member?.series != null }.member
        assertEquals(MemberKey("s.ext", SubscriptionKind.SERIES, "saga"), member?.key)
        assertNull(member?.channel)
    }

    @Test fun aSeriesTabDrawsTheStoredHeaderWhileTheSourceIsAsked() = runTest {
        val saga = Subscription("s.ext", "saga", "Saga", kind = SubscriptionKind.SERIES)
        db.subscriptions().insertIgnore(listOf(alpha, saga))
        // why: written long ago, so the source is asked again, which never answers here
        db.channelCache().put(ChannelCacheEntry("s.ext", "saga", "series", """{"id":"saga","title":"Stored","url":"https://s.test/saga","type":"comic"}""", 0))
        val waiting = object : SeriesRepository by graph.seriesRepository {
            override suspend fun info(source: String, seriesId: String): SeriesInfo = awaitCancellation()
        }
        val vm = testMediaLinkViewModel(graph, MediaLinkRoute(graph.mediaLinkRepository.newMediaLink(alpha.asMember(), saga.asMember())), series = waiting)
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
        vm.selectTab("s.ext/SERIES/saga")
        assertEquals("Stored", vm.items.first { it.member?.series != null }.member?.series?.series?.title)
    }

    @Test fun aRefreshFetchesAnUnfollowedMemberThatFailedAgain() = runTest {
        db.subscriptions().insertIgnore(listOf(alpha))
        val id = graph.mediaLinkRepository.newMediaLink(alpha.asMember(), Subscription("t.ext", "c", "Lantern Films").asMember())
        val vm = viewModel(id)
        assertNotNull(vm.uiState.first { s -> s.page?.members.orEmpty().any { it.error != null } }.page)
        val code = """globalThis.extension = { async creator(id) { return { id, name: "Lantern Films", url: "https://t.test/c" }; }, async uploads() { return { items: [{ id: "v1", type: "video", title: "First film", url: "https://t.test/v1" }] }; } };"""
        val manifest = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["creator"]}"""
        graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test"))
        vm.refresh()
        val page = vm.uiState.first { it.page?.recent.orEmpty().isNotEmpty() }.page
        assertEquals(listOf("First film"), page?.recent?.map { it.item.title })
        assertTrue(page?.members.orEmpty().all { it.error == null })
    }

    private suspend fun installLampSeries() {
        val code = """globalThis.extension = { async series(id) { return { id, title: "Night lamps", url: "https://t.test/s", contentRating: "erotica", sections: [] }; } };"""
        val manifest = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["creator"]}"""
        graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test"))
    }

    @Test fun theRatingASeriesTabLoadsCountsForThePageFromThenOn() = runTest {
        installLampSeries()
        val night = Subscription("t.ext", "night", "Night lamps", kind = SubscriptionKind.SERIES)
        db.subscriptions().insertIgnore(listOf(alpha, night))
        val vm = viewModel(graph.mediaLinkRepository.newMediaLink(alpha.asMember(), night.asMember()))
        fun MediaLinkUiState.rating() = page?.members?.firstOrNull { it.view.key == night.memberKey }?.rating
        val before = vm.uiState.first { !it.loading }
        assertNull(before.rating())
        assertFalse(before.ratingPending)
        val states = mutableListOf<MediaLinkUiState>()
        backgroundScope.launch { vm.uiState.collect { states += it } }
        vm.selectTab("t.ext/SERIES/night")
        assertFalse(vm.uiState.first { it.rating() == ContentRating.EROTICA }.ratingPending)
        // why: between the tab and its header the page must not pass for its source's default
        assertTrue(states.filter { it.tabKey != RECENT_TAB && it.rating() == null }.all { it.ratingPending })
        vm.selectTab(RECENT_TAB)
        assertEquals(ContentRating.EROTICA, vm.uiState.first { it.tabKey == RECENT_TAB }.rating())
    }

    @Test fun aSeriesThatFailsToLoadStopsTheWaitForItsRating() = runTest {
        val saga = Subscription("s.ext", "saga", "Saga", kind = SubscriptionKind.SERIES)
        db.subscriptions().insertIgnore(listOf(alpha, saga))
        val vm = viewModel(graph.mediaLinkRepository.newMediaLink(alpha.asMember(), saga.asMember()))
        vm.uiState.first { !it.loading }
        vm.selectTab("s.ext/SERIES/saga")
        assertNotNull(vm.items.first { it.member?.series != null }.member?.series?.error)
        assertFalse(vm.uiState.first { it.tabKey == "s.ext/SERIES/saga" && !it.ratingPending }.loading)
    }

    @Test fun theViewButtonsPickIsStoredAsTheChannelLayout() = runTest {
        val vm = viewModel(link())
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.items.first { it.density.list }.density.list)
        assertEquals(FeedDensity(list = true), graph.prefs.pref(LayoutScreen.CHANNEL.pref).first { it != null })
    }
}
