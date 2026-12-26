package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagePuller
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagedList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What one piece of a channel's media is, whatever source it comes from. */
public enum class MediaKind { PICTURE, VIDEO, AUDIO, FILE }

/** What the media of a channel is narrowed to; [kind] is null for all of it. */
public enum class MediaFilter(public val kind: MediaKind?) {
    ALL(null),
    PICTURES(MediaKind.PICTURE),
    VIDEOS(MediaKind.VIDEO),
    AUDIO(MediaKind.AUDIO),
    FILES(MediaKind.FILE),
}

/** One picture, video, sound or file of a [MediaPost]. */
public data class MediaPiece(
    val id: String,
    val kind: MediaKind,
    /** A name to show where there is no picture, and to read aloud. */
    val title: String,
    val contentRating: ContentRating,
    /** The small picture; null when there is none. */
    val thumbnail: String? = null,
    /** The whole picture of a [MediaKind.PICTURE]. */
    val picture: String? = null,
    val durationSeconds: Long? = null,
    val sizeBytes: Long? = null,
    /** What the players or the readers open; null for a picture and for a file nothing in the app opens. */
    val item: Item? = null,
    /** False where its publisher forbids that a copy of it stays. */
    val mayBeKept: Boolean = true,
)

/** What a channel published at once: one piece, or the pieces of an album in their order. */
public data class MediaPost(
    val id: String,
    val publishedAtMillis: Long,
    /** What is written with it; empty when nothing is. */
    val text: String,
    val pieces: List<MediaPiece>,
    val url: String? = null,
    /** The chapter an album is in a channel of comics. */
    val chapter: Item? = null,
    /** Who published it, for a list of more than one creator. */
    val creator: CreatorRef? = null,
)

public data class MediaPage(val posts: List<MediaPost>, val nextCursor: String?)

/** Whether a creator's page opens on its media or only has it as one of its tabs. */
public enum class MediaPlace { FIRST, TAB }

/** A source whose creators mix kinds of media in one stream, which its page can show whole. */
public interface MediaSource {
    /** The creators that the person chose, in their order, for a place that shows all of them; empty when the source has no such choice. */
    public val creators: Flow<List<CreatorRef>> get() = flowOf(emptyList())

    /** Null for a creator without such a list. */
    public suspend fun place(creatorId: String): MediaPlace?

    /** One page, by date. An album is never split between two. */
    public suspend fun page(creatorId: String, filter: MediaFilter, oldestFirst: Boolean, cursor: String?): MediaPage
}

/** A failure of a [MediaSource] that says that its creator does not let the person in, now or any more. */
public interface ChannelClosed

/** How a channel's page draws its media: tiles by day, or each post whole. */
public enum class MediaLayout { GRID, TIMELINE }

public val MediaLayoutPref: Pref<MediaLayout> = enumPref("device.channel.media", PrefScope.DEVICE, MediaLayout.GRID)

/** [posts] is null until the first page of this [filter] and order arrives. */
public data class MediaState(
    val filter: MediaFilter = MediaFilter.ALL,
    val oldestFirst: Boolean = false,
    val posts: List<MediaPost>? = null,
    val loading: Boolean = false,
    /** What is on its way is a further page. */
    val loadingMore: Boolean = false,
    val error: String? = null,
    /** What failed is a further page. */
    val moreFailed: Boolean = false,
    /** What failed says that the channel does not let the person in ([ChannelClosed]). */
    val closed: Boolean = false,
)

/** The media of one channel, in pages. Not thread-safe: call from one dispatcher (the UI's). */
public class ChannelMedia(
    private val scope: CoroutineScope,
    private val fetch: suspend (filter: MediaFilter, oldestFirst: Boolean, cursor: String?) -> MediaPage,
    autoload: Flow<Boolean> = flowOf(true),
    busy: () -> Boolean = { false },
    filter: MediaFilter = MediaFilter.ALL,
) : PagedList {
    private val stateFlow = MutableStateFlow(MediaState(filter))
    private val puller = PagePuller(scope, autoload, busy) { load(more = true) }
    private var cursor: String? = null
    private var loading: Job? = null

    public val state: StateFlow<MediaState> = stateFlow.asStateFlow()
    override val end: StateFlow<ListEnd> get() = puller.end
    override val loaded: StateFlow<Int> get() = puller.loaded
    override val more: StateFlow<Boolean> get() = puller.more
    override fun nearEnd() {
        // why: the end coming into view again would ask a source that has just failed, over and over
        if (stateFlow.value.error == null) puller.nearEnd()
    }

    override fun loadMore(): Unit = puller.loadMore()

    /** Loads the first page unless it is there or on its way. */
    public fun start() {
        val now = stateFlow.value
        if (now.posts == null && !now.loading && now.error == null) load(more = false)
    }

    /** Lists [filter] in the other or the same order, from its first page. */
    public fun show(filter: MediaFilter, oldestFirst: Boolean) {
        val now = stateFlow.value
        if (now.filter == filter && now.oldestFirst == oldestFirst) return
        loading?.cancel()
        cursor = null
        change { MediaState(filter, oldestFirst) }
        load(more = false)
    }

    /** Asks for the first page again; what is shown stays until it lands. */
    public fun refresh() {
        loading?.cancel()
        load(more = false)
    }

    private fun change(transform: (MediaState) -> MediaState) {
        stateFlow.update(transform)
        val now = stateFlow.value
        puller.update(cursor != null, now.loading, now.posts?.size ?: 0)
    }

    private fun load(more: Boolean) {
        if (more && (cursor == null || stateFlow.value.loading)) return
        val asked = stateFlow.value
        change { it.copy(loading = true, loadingMore = more, error = null, moreFailed = false, closed = false) }
        loading = scope.launch {
            runCatchingExceptions { fetch(asked.filter, asked.oldestFirst, cursor.takeIf { more }) }.fold(
                onSuccess = { page ->
                    cursor = page.nextCursor
                    change { it.copy(posts = (if (more) it.posts.orEmpty() + page.posts else page.posts).distinctBy(MediaPost::id), loading = false, loadingMore = false) }
                },
                onFailure = { e -> change { it.copy(loading = false, loadingMore = false, error = e.errorText(), moreFailed = more, closed = e is ChannelClosed) } },
            )
        }
    }
}
