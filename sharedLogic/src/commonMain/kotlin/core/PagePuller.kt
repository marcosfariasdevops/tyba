package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the foot of a paged list shows. */
public enum class ListEnd {
    /** No more pages, or one is loading: nothing to show. */
    NONE,

    /** The next page loads by itself when the end is near. */
    AUTO,

    /** A "Load more" button asks for the next page. */
    BUTTON,

    /** The source is under heavy load: a button says so and asks for the next page. */
    BUSY,
}

/** A list that pages in. The UI only detects that the end is near and calls [nearEnd]; the policy is core's. */
public interface PagedList {
    public val end: StateFlow<ListEnd>

    /** Items fetched so far, before Distractions hide any; changes whenever a page lands. */
    public val loaded: StateFlow<Int>

    /** More pages exist, whether one is loading now or not; placeholders hold their place while this is true. */
    public val more: StateFlow<Boolean>

    /** The end is in view, or a page landed while it stays in view: pulls the next page when [end] is [ListEnd.AUTO]. */
    public fun nearEnd()

    /** The "Load more" button: pulls the next page now, even when paused. */
    public fun loadMore()
}

/**
 * The one page-pull policy: autoload pulls when the end is near, a button otherwise, and a source under heavy load stops at
 * a button until the next page arrives. The owning list feeds it with [update] and gets its page pulled through [pull].
 * With [firstPageIgnoresBusy] a busy source does not stop the first page.
 * Nothing is pulled near the end before [autoload]'s first value: a [nearEnd] that comes earlier waits for it.
 * Not thread-safe: call from one dispatcher (the UI's).
 */
public class PagePuller(
    scope: CoroutineScope,
    autoload: Flow<Boolean>,
    private val busy: () -> Boolean = { false },
    private val firstPageIgnoresBusy: Boolean = false,
    private val pull: () -> Unit,
) : PagedList {
    /** Null until the setting is read; [end] is [ListEnd.AUTO] meanwhile, so no button shows and goes. */
    private var auto: Boolean? = null

    /** The end came near before the setting was read, and no page was asked for since. */
    private var nearUnread = false
    private var hasMore = false
    private var loading = false
    private var count = 0
    private var paused = false
    private val endFlow = MutableStateFlow(ListEnd.NONE)
    private val loadedFlow = MutableStateFlow(0)
    private val moreFlow = MutableStateFlow(false)

    init {
        scope.launch {
            autoload.collect {
                auto = it
                refresh()
                if (nearUnread) {
                    nearUnread = false
                    nearEnd()
                }
            }
        }
    }

    override val end: StateFlow<ListEnd> = endFlow.asStateFlow()
    override val loaded: StateFlow<Int> = loadedFlow.asStateFlow()
    override val more: StateFlow<Boolean> = moreFlow.asStateFlow()

    /** The owning list's state: more pages exist, one is loading, and [loaded] items are fetched. */
    public fun update(hasMore: Boolean, loading: Boolean, loaded: Int) {
        this.hasMore = hasMore
        this.loading = loading
        // why: the pause lasts until the next page arrives
        if (loaded != count) paused = false
        if (loading) nearUnread = false
        count = loaded
        loadedFlow.value = loaded
        moreFlow.value = hasMore
        refresh()
    }

    private fun first() = firstPageIgnoresBusy && count == 0

    private fun refresh() {
        endFlow.value = when {
            !hasMore || loading -> ListEnd.NONE
            paused -> ListEnd.BUSY
            auto == false -> ListEnd.BUTTON
            else -> ListEnd.AUTO
        }
    }

    override fun nearEnd() {
        if (endFlow.value != ListEnd.AUTO) return
        if (auto == null) {
            nearUnread = true
            return
        }
        // why: a source under load would only refuse more calls
        if (!first() && busy()) {
            paused = true
            refresh()
        } else {
            pull()
        }
    }

    override fun loadMore() {
        paused = false
        nearUnread = false
        refresh()
        pull()
    }
}
