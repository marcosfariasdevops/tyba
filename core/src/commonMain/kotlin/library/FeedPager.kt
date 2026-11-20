package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * The Feed's list: [items] is the newest [limit] items of the current filter, and the limit grows by [FEED_PAGE] as the end is reached.
 * The feed is local, so it is never busy. Not thread-safe: call from one dispatcher (the UI's).
 */
public class FeedPager(
    scope: CoroutineScope,
    private val feed: (FeedFilter, Int) -> Flow<List<FeedItem>>,
    autoload: Flow<Boolean> = flowOf(true),
    limit: Int = FEED_PAGE,
) : PagedList {
    private val query = MutableStateFlow<Pair<FeedFilter, Int>?>(null)
    private val itemsFlow = MutableStateFlow<List<FeedItem>?>(null)
    private var filter: FeedFilter? = null
    private val puller = PagePuller(scope, autoload, pull = ::grow)

    /** How many items the list asks for now. */
    public var limit: Int = limit
        private set

    /** Null until the first query answers, so the first frame can be a skeleton and not "nothing here". */
    public val items: StateFlow<List<FeedItem>?> = itemsFlow.asStateFlow()

    init {
        scope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            query.filterNotNull().flatMapLatest { (f, l) -> feed(f, l) }.collect { itemsFlow.value = it; sync() }
        }
    }

    override val end: StateFlow<ListEnd> get() = puller.end
    override val loaded: StateFlow<Int> get() = puller.loaded
    override fun nearEnd(): Unit = puller.nearEnd()
    override fun loadMore(): Unit = puller.loadMore()

    /** A different filter starts over at one page; the first call keeps a restored [limit]. */
    public fun setFilter(filter: FeedFilter) {
        if (filter == this.filter) return
        if (this.filter != null) limit = FEED_PAGE
        this.filter = filter
        query.value = filter to limit
        sync()
    }

    private fun grow() {
        val f = filter ?: return
        limit += FEED_PAGE
        query.value = f to limit
        sync()
    }

    // why: a full page means more may exist; the next one is asked for only once this one has arrived
    private fun sync() = puller.update(itemsFlow.value.let { it != null && it.size >= limit }, false, itemsFlow.value?.size ?: 0)
}

public fun Library.feedPager(scope: CoroutineScope, limit: Int = FEED_PAGE): FeedPager =
    FeedPager(scope, ::feed, autoload(AutoloadList.FEED), limit)
