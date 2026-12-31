package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagePuller
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagedList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TYPING_PAUSE_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The order of the feed queries (FeedDao's NEWEST_FIRST): newest first, undated last, ties by source and id. */
internal val newestFirst: Comparator<FeedItem> = compareBy<FeedItem> { it.publishedAtMillis == null }
    .thenByDescending { it.publishedAtMillis }.thenByDescending { it.fetchedAtMillis }.thenBy { it.source }.thenBy { it.itemId }

/** The order of the Recent queries (FeedDao's RECENT_FIRST) at [nowMillis]: by recency, ties by source and id. */
internal fun recentFirst(nowMillis: Long): Comparator<FeedItem> = compareByDescending<FeedItem> { it.recentAtMillis(nowMillis) }.thenBy { it.source }.thenBy { it.itemId }

/** The order the query of this filter reads in. */
private val FeedFilter.order: Comparator<FeedItem> get() = recentNowMillis?.let(::recentFirst) ?: newestFirst

/**
 * The Feed's list: [items] is the newest [limit] items of the current filter and text, and the limit grows by [FEED_PAGE] as the end is reached.
 * Newer items written above never push shown ones out: the limit grows by as many first.
 * The feed is local, so it is never busy. Not thread-safe: call from one dispatcher (the UI's).
 */
public class FeedPager(
    scope: CoroutineScope,
    private val feed: (FeedFilter, String, Int) -> Flow<List<FeedItem>>,
    autoload: Flow<Boolean> = flowOf(true),
    limit: Int = FEED_PAGE,
) : PagedList {
    private data class Query(val filter: FeedFilter, val text: String, val limit: Int)

    private val query = MutableStateFlow<Query?>(null)
    private val itemsFlow = MutableStateFlow<List<FeedItem>?>(null)
    private val watching = MutableStateFlow(true)
    private var filter: FeedFilter? = null
    private var text = ""
    private var shownFor: Pair<FeedFilter, String>? = null
    private var readText: String? = null
    private val puller = PagePuller(scope, autoload, pull = ::grow)

    /** How many items the list asks for now. */
    public var limit: Int = limit
        private set

    /** Null until the first query answers, so the first frame can be a skeleton and not "nothing here". */
    public val items: StateFlow<List<FeedItem>?> = itemsFlow.asStateFlow()

    init {
        scope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            combine(query.filterNotNull(), watching) { q, on -> q.takeIf { on } }
                .flatMapLatest { q -> if (q == null) emptyFlow() else read(q).map { q to it } }
                .collect { (q, rows) -> show(q, rows) }
        }
    }

    override val end: StateFlow<ListEnd> get() = puller.end
    override val loaded: StateFlow<Int> get() = puller.loaded
    override val more: StateFlow<Boolean> get() = puller.more
    override fun nearEnd(): Unit = puller.nearEnd()
    override fun loadMore(): Unit = puller.loadMore()

    /**
     * Stops the query while the Feed is not on screen and keeps [items] as they were, so a pager that outlives its screen (#433) does not
     * re-read the feed on every write and shows its last page at once when the screen comes back; [resume] reads it again.
     */
    public fun pause() {
        watching.value = false
    }

    public fun resume() {
        watching.value = true
    }

    // why: each letter typed is another query over the whole feed, so the next one waits for a pause; picks, paging and a restored text do not
    private fun read(q: Query): Flow<List<FeedItem>> = flow {
        if (q.text.isNotBlank() && readText != null && q.text != readText) delay(TYPING_PAUSE_MILLIS)
        readText = q.text
        emitAll(feed(q.filter, q.text, q.limit))
    }

    /** A different filter or [text] (matched in titles, channel names and series titles) starts over at one page; the first call keeps a restored [limit]. */
    public fun setFilter(filter: FeedFilter, text: String = "") {
        if (filter == this.filter && text == this.text) return
        if (this.filter != null) limit = FEED_PAGE
        this.filter = filter
        this.text = text
        query.value = Query(filter, text, limit)
        sync()
    }

    private fun grow() {
        val f = filter ?: return
        limit += FEED_PAGE
        query.value = Query(f, text, limit)
        sync()
    }

    private fun show(q: Query, rows: List<FeedItem>) {
        val shown = itemsFlow.value
        // why: the list would jump under the reader if the oldest shown items fell past the limit, so the bigger read replaces this one
        if (shown != null && shownFor == (q.filter to q.text) && pushesOut(shown, rows, q)) {
            val known = shown.mapTo(HashSet()) { it.source to it.itemId }
            limit = q.limit + rows.count { (it.source to it.itemId) !in known }.coerceAtLeast(1)
            query.value = q.copy(limit = limit)
            return
        }
        shownFor = q.filter to q.text
        itemsFlow.value = rows
        sync()
    }

    private fun pushesOut(shown: List<FeedItem>, rows: List<FeedItem>, q: Query) = shown.isNotEmpty() && rows.size >= q.limit && q.filter.order.compare(rows.last(), shown.last()) < 0

    // why: a full page means more may exist; the next one is asked for only once this one has arrived
    private fun sync() = puller.update(itemsFlow.value.let { it != null && it.size >= limit }, false, itemsFlow.value?.size ?: 0)
}
