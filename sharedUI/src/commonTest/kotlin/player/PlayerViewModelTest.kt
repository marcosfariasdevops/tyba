package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.Votes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentSurfaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerPanelWidthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.torrentLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguagesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours

/** PlayerViewModel (docs/ui.md) over the in-memory repositories of testGraph(): the reads follow the item the screen shows, the writes reach the stores. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private fun item(id: String) = PlayItem("s", id, ContentType.VIDEO, id, "u")

    private fun TestScope.viewModel(graph: TestGraph, streams: StreamRepository = graph.streams) = PlayerViewModel(
        graph.queueRepository,
        graph.bookmarkRepository,
        streams,
        graph.extensions,
        graph.subscriptions,
        graph.groups,
        graph.seriesRepository,
        graph.history,
        graph.watchTogether,
        graph.prefs,
        graph.mediaLinkRepository,
        testItemActions(graph),
        LinkTrustUseCase(graph.linkResolver, graph.gatekeeper),
        AutoloadUseCase(graph.channels),
        TitleLanguagesUseCase(graph.sourceCalls),
        graph.channels,
        graph.get(),
    ).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
    }

    // why: the test library has no source that answers, so the comment calls and the votes come from here; the rest is the library's
    private class TestStreams(base: StreamRepository) : StreamRepository by base {
        val sorts = mutableMapOf<String, CompletableDeferred<List<CommentSort>>>()

        /** How many times the captions were asked for; the first [captionFailures] answers have no line, as a request that failed. */
        var captionAsks = 0
        var captionFailures = 0

        override suspend fun captionLines(captions: Subtitle, headers: Map<String, String>): List<TranscriptCue> = if (++captionAsks <= captionFailures) emptyList() else listOf(TranscriptCue(0, 1_000, captions.language))

        override fun commentSurfaces(source: String, sourceId: String?, live: Boolean): Flow<CommentSurfaces> = flowOf(CommentSurfaces(below = Surface()))

        // why: a source a test gives no sorts offers none, so its comments still load
        override suspend fun commentSorts(source: String, sourceId: String?): List<CommentSort> = sorts[source]?.await() ?: emptyList()

        override fun commentThreads(scope: CoroutineScope, source: String, sourceId: String?, itemId: String, sort: CommentSort?): CommentThreads = CommentThreads(scope, flowOf(false)) { Page(emptyList()) }

        override suspend fun dislikeVotes(item: PlayItem): Votes = Votes(likes = 10, dislikes = 2)
    }

    @Test fun anotherSourcesCommentSortsLoadAgainBeforeTheThreads() = runTest {
        val graph = testGraph()
        val streams = TestStreams(graph.streams)
        streams.sorts["s1"] = CompletableDeferred(listOf(CommentSort.TOP))
        val next = CompletableDeferred<List<CommentSort>>()
        streams.sorts["s2"] = next
        val vm = viewModel(graph, streams)
        vm.show(NowPlaying(PlayItem("s1", "a", ContentType.VIDEO, "a", "u"), loading = false))
        vm.uiState.first { it.comments.sorts == listOf(CommentSort.TOP) && it.comments.below != null }
        vm.show(NowPlaying(PlayItem("s2", "b", ContentType.VIDEO, "b", "u"), loading = false))
        // why: the first item's sorts must not stand in for the second's, or the threads below would load once with them and again after
        vm.uiState.first { it.comments.sorts == null && it.comments.below == null }
        next.complete(listOf(CommentSort.NEWEST))
        vm.uiState.first { it.comments.sorts == listOf(CommentSort.NEWEST) && it.comments.below != null }
    }

    @Test fun dislikeVotesShowOnlyWithReturnYouTubeDislikeOn() = runTest {
        val graph = testGraph()
        val vm = viewModel(graph, TestStreams(graph.streams))
        vm.show(NowPlaying(item("a"), loading = false))
        assertNull(vm.uiState.first { it.comments.surfaces != null }.votes)
        graph.prefs.set(IntegrationSwitch.RYD.pref, true)
        assertEquals(Votes(likes = 10, dislikes = 2), vm.uiState.first { it.votes != null }.votes)
    }

    @Test fun theAudioPageReadsCaptionsInTheLanguageOfTheUser() = runTest {
        val graph = testGraph()
        val vm = viewModel(graph, TestStreams(graph.streams))
        backgroundScope.launch { vm.captions.collect {} }
        val streams = Streams(listOf(Stream("https://x/a.mp3", StreamKind.PROGRESSIVE)), subtitles = listOf(Subtitle("https://x/en.vtt", "en"), Subtitle("https://x/pt.vtt", "pt")))
        val n = NowPlaying(item("a").copy(type = ContentType.PODCAST), loading = false, streams = streams)
        vm.readCaptions(n)
        assertEquals("en", vm.captions.first { it.isNotEmpty() }.single().text)
        graph.prefs.set(SubtitlesLanguagePref, "pt")
        vm.captions.first { it.singleOrNull()?.text == "pt" }
        vm.readCaptions(null)
        vm.captions.first { it.isEmpty() }
    }

    private val captioned = NowPlaying(
        item("a").copy(type = ContentType.PODCAST),
        loading = false,
        streams = Streams(listOf(Stream("https://x/a.mp3", StreamKind.PROGRESSIVE)), subtitles = listOf(Subtitle("https://x/en.vtt", "en"))),
    )

    @Test fun captionsThatFailedAreAskedForAgain() = runTest {
        val graph = testGraph()
        val streams = TestStreams(graph.streams).also { it.captionFailures = 2 }
        val vm = viewModel(graph, streams)
        backgroundScope.launch { vm.captions.collect {} }
        vm.readCaptions(captioned)
        assertEquals("en", vm.captions.first { it.isNotEmpty() }.single().text)
        assertEquals(3, streams.captionAsks)
    }

    @Test fun captionsThatKeepFailingAreGivenUp() = runTest {
        val graph = testGraph()
        val streams = TestStreams(graph.streams).also { it.captionFailures = Int.MAX_VALUE }
        val vm = viewModel(graph, streams)
        backgroundScope.launch { vm.captions.collect {} }
        vm.readCaptions(captioned)
        delay(1.hours)
        assertEquals(4, streams.captionAsks)
    }

    @Test fun theQueueIsListedAndCleared() = runTest {
        val graph = testGraph()
        graph.queueRepository.enqueue(item("a"))
        graph.queueRepository.enqueue(item("b"))
        val vm = viewModel(graph)
        assertEquals(listOf("a", "b"), vm.uiState.first { it.queue.size == 2 }.queue.map { it.itemId })
        vm.clearQueue()
        vm.uiState.first { it.queue.isEmpty() }
    }

    @Test fun bookmarksFollowTheItemShownAndTakeEdits() = runTest {
        val graph = testGraph()
        graph.bookmarkRepository.add(item("a"), 1_000L, "intro")
        val vm = viewModel(graph)
        vm.show(NowPlaying(item("a"), loading = false))
        val mark = vm.uiState.first { it.bookmarks.isNotEmpty() }.bookmarks.single()
        vm.setBookmarkNote(mark.id, "opening")
        assertEquals("opening", vm.uiState.first { it.bookmarks.singleOrNull()?.note == "opening" }.bookmarks.single().note)
        vm.show(NowPlaying(item("b"), loading = false))
        vm.uiState.first { it.bookmarks.isEmpty() }
        vm.addBookmark(item("b"), 2_000L, "")
        assertEquals(2_000L, vm.uiState.first { it.bookmarks.isNotEmpty() }.bookmarks.single().positionMillis)
        vm.deleteBookmark(vm.uiState.value.bookmarks.single().id)
        vm.uiState.first { it.bookmarks.isEmpty() }
    }

    @Test fun aNewItemClosesTheSubscribeDialog() = runTest {
        val vm = viewModel(testGraph())
        val target = ChannelTarget("s", CreatorRef("UC1", "Alice"))
        vm.show(NowPlaying(item("a"), loading = false))
        vm.showSubscribe(target)
        assertEquals(target, vm.uiState.first { it.subscribing != null }.subscribing)
        vm.show(NowPlaying(item("a"), loading = true))
        assertEquals(target, vm.uiState.value.subscribing, "the same item, loaded further, keeps the dialog")
        vm.show(NowPlaying(item("b"), loading = false))
        assertNull(vm.uiState.first { it.subscribing == null }.subscribing)
    }

    @Test fun theItemsChannelsAndWhatPlaysNextFollowTheItemShown() = runTest {
        val vm = viewModel(testGraph())
        val a = item("a").copy(creatorId = "UC1", creatorName = "Alice")
        vm.show(NowPlaying(a, loading = false, detail = Detail(Item("a", ContentType.VIDEO, "a", "u"), related = listOf(Item("r", ContentType.VIDEO, "r", "u")))))
        assertEquals(listOf("UC1"), vm.uiState.first { it.channelTargets.isNotEmpty() }.channelTargets.map { it.creator.id })
        assertEquals(listOf("r"), vm.uiState.first { it.upNext.items.isNotEmpty() }.upNext.items.map { it.id })
        vm.show(NowPlaying(item("b"), loading = false))
        vm.uiState.first { it.channelTargets.isEmpty() && it.upNext.items.isEmpty() }
    }

    @Test fun settingsReadTheStoreAndWriteToIt() = runTest {
        val graph = testGraph()
        graph.prefs.set(PlayerPanelWidthPref, 2)
        val vm = viewModel(graph)
        vm.uiState.first { it.settings.panelWidth == 2 }
        vm.setPanelWidth(1)
        vm.setCommentsMode(CommentsMode.OVERLAY)
        graph.prefs.pref(PlayerPanelWidthPref).first { it == 1 }
        graph.prefs.pref(CommentsModePref).first { it == CommentsMode.OVERLAY }
        assertEquals(CommentsMode.OVERLAY, vm.uiState.first { it.settings.commentsMode == CommentsMode.OVERLAY }.settings.commentsMode)
    }

    @Test fun aTorrentsCoverComesFromItsOwnVideo() = runTest {
        val graph = testGraph()
        val (one, two) = listOf("a", "b").map { checkNotNull(torrentLink("magnet:?xt=urn:btih:${it.repeat(40)}")) }
        listOf(one, two).forEach { graph.get<AddedTorrents>().add(it) }
        val vm = viewModel(graph)
        val screen = object : Screenshots {
            var pictures = 0

            override suspend fun save(): String? = null

            override suspend fun picture(): ByteArray = (byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(13)).also { pictures++ }
        }
        val engine = MutableStateFlow(EngineState(playing = true, rendered = true, positionMillis = 1_000))
        fun show(link: TorrentLink) = vm.show(NowPlaying(PlayItem(TORRENT_SOURCE, "${link.id}/H.mkv", ContentType.VIDEO, "H", link.magnet), loading = false))
        show(one)
        val keeping = backgroundScope.launch { vm.keepCovers(engine, screen) }
        runCurrent()
        show(two)
        engine.value = engine.value.copy(positionMillis = 400_000)
        assertNotNull(graph.artwork.customCover(TORRENT_SOURCE, two.id).first { it != null })
        assertNull(graph.artwork.customCover(TORRENT_SOURCE, one.id).first())
        assertEquals(1, screen.pictures)
        keeping.cancel()
    }
}
