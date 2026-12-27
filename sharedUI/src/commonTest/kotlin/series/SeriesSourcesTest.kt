package io.gitlab.marcosfariasdev.tyba.sharedui.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.EntryPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SourceListing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.Work
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkCopy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame

/** What the page of a work knows of its sources while its flows stop and start over (docs/library.md). */
@OptIn(ExperimentalCoroutinesApi::class)
class SeriesSourcesTest : UiTest() {
    private val home = WorkKey("s.ext", "m")
    private val other = WorkKey("t.ext", "n")

    // why: both sources use one item id, for other entries
    private fun row(source: WorkKey, number: Double) = WorkRow(EntryPlace(1, number), listOf(WorkCopy(source, Item("e", ContentType.VIDEO, "Episode", "https://v.test/e", entry = EntryRef(source.seriesId, "Title", "s1", 1, number)))))

    private fun info(key: WorkKey) = WorkSourceInfo(key, "Title", "https://v.test/${key.seriesId}", null, ContentType.VIDEO)

    @Test fun theMergedEntriesAreStillKnownWhenTheFlowsStartOver() = runTest {
        val graph = testGraph()
        graph.get<WorkSourceRepository>().join(info(home), info(other))
        val whole = WorkEntries(listOf(row(home, 1.0), row(other, 2.0)), listOf(SourceListing(home, 1), SourceListing(other, 1)))
        val part = WorkEntries(listOf(row(home, 1.0)), listOf(SourceListing(home, 1), SourceListing(other, null)))
        val answers = MutableStateFlow(whole)
        val works = object : WorkRepository by graph.get() {
            override fun entries(key: WorkKey, retries: Flow<*>): Flow<WorkEntries> = answers
        }
        val title = Series(home.seriesId, "Title", "https://v.test/m", type = ContentType.VIDEO)
        val series = MutableStateFlow<Series?>(title)
        // why: the test stops the flows itself: a time-out of theirs is set on whichever thread their last work ended, which a virtual clock does not wait for
        val sharing = MutableStateFlow(SharingCommand.START)
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val sources = SeriesSources(home, works, graph.get(), graph.seriesRepository, graph.inbox, series, flowOf(0), flowOf(emptyMap()), backgroundScope, SharingStarted { sharing }, dispatcher)
        val listing = assertNotNull(sources.state.first { it.listing != null }.listing)
        val entry = Item(assertNotNull(listing.idOf(other.source, "e")), ContentType.VIDEO, "Episode", "https://v.test/e")
        val seen = mutableSetOf(listing)
        backgroundScope.launch(dispatcher, CoroutineStart.UNDISPATCHED) { sources.state.map { it.listing }.collect { seen += assertNotNull(it) } }

        sharing.value = SharingCommand.STOP
        answers.subscriptionCount.first { it == 0 }
        series.value = null
        answers.value = part
        sharing.value = SharingCommand.START
        sources.state.first { it.refreshing }
        assertEquals("t.ext" to "e", sources.play(entry).run { source to itemId })

        series.value = title
        answers.value = whole
        sources.state.first { !it.refreshing }
        assertEquals(setOf(listing), seen)
    }

    @Test fun ratingsReadAgainTheSameBuildNoListing() = runTest {
        val graph = testGraph()
        graph.get<WorkSourceRepository>().join(info(home), info(other))
        val whole = WorkEntries(listOf(row(home, 1.0), row(other, 2.0)), listOf(SourceListing(home, 1), SourceListing(other, 1)))
        val works = object : WorkRepository by graph.get() {
            override fun entries(key: WorkKey, retries: Flow<*>): Flow<WorkEntries> = flowOf(whole)
            override fun related(series: WorkSourceInfo): Flow<List<Work>> = flowOf(emptyList())
        }
        val series = flowOf(Series(home.seriesId, "Title", "https://v.test/m", type = ContentType.VIDEO))
        // why: a StateFlow would not emit an equal map twice, as a history write makes the saved works do
        val ratings = MutableSharedFlow<Map<SubKey, ContentRating>>(replay = 1).apply { emit(emptyMap()) }
        // why: the page builds its listing on this dispatcher, and an equal one would leave the state as it was
        val test = StandardTestDispatcher(testScheduler)
        var builds = 0
        val dispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                builds++
                test.dispatch(context, block)
            }
        }
        val sources = SeriesSources(home, works, graph.get(), graph.seriesRepository, graph.inbox, series, flowOf(0), ratings, backgroundScope, SharingStarted.Eagerly, dispatcher)
        sources.state.first { it.listing != null }
        testScheduler.runCurrent()
        val listing = sources.state.value.listing
        val built = builds

        ratings.emit(emptyMap())
        testScheduler.runCurrent()
        assertEquals(1, ratings.subscriptionCount.value)
        assertSame(listing, sources.state.value.listing)
        assertEquals(built, builds)
    }
}
