package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.normalizedExternalIds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import okio.ByteString
import okio.IOException

// why: an extension's id starts with a letter or a digit (requireLoadable), so nothing installed, restored or synced can have an id with this mark
private const val BUILT_IN_MARK = '@'

private val BUILT_IN_ID = Regex("$BUILT_IN_MARK[a-z0-9][a-z0-9.-]{0,63}")

/**
 * Whether [source] (an id or a [sourceKey]) belongs to the app's own [BuiltInSources]. The id alone decides, never what is installed or
 * registered, so an extension's row under such an id is never opened and a built-in source that is gone is not looked for among extensions.
 */
public fun isBuiltInSource(source: String): Boolean = namesBuiltIn(source) && parseSourceKey(source).first != LOCAL_SOURCE

/** Whether [name] is kept for the app: a built-in id or [LOCAL_SOURCE], which an extension may not name as one it speaks for. */
internal fun namesBuiltIn(name: String): Boolean = name.startsWith(BUILT_IN_MARK)

/**
 * Sources the app has itself, written in Kotlin, under one [id] as an extension has its own (docs/extensions.md). They are the app's code, so
 * they have no signature, trust, domain allowlist or relay. Whoever provides them adds them to Koin under a type of its own, bound to this one
 * (`single { MySources(get()) } bind BuiltInSources::class`); [SourceCalls] then opens them by id for every repository.
 *
 * A creator id of theirs holds no colon, and the id of a work, such as a series, begins with it and a colon, so whatever knows only the work finds the creator.
 */
public interface BuiltInSources {
    /** `@` and then what an extension's id may have, such as `@name`; [LOCAL_SOURCE] and [TORRENT_SOURCE] are taken. */
    public val id: String

    /**
     * The sources there are now, again on each change; empty while the feature is off. It emits as soon as it is collected, since every gated
     * list waits for it, and it never throws, since that would fail those lists. An entry's `extensionId` is [id].
     */
    public val sources: Flow<List<BrowseSource>>

    /**
     * What the content gate goes by: [sources], and those the person chose that are away for now, as after a sign-out. What was stored of
     * them stays as sensitive as they are. The same rules as for [sources].
     */
    public val rated: Flow<List<BrowseSource>> get() = sources

    /** Whether the pages and headers it answers may be stored, which also sends them to the paired devices (docs/network.md). Without it the keys of its sources stay on this device too. */
    public val keepsPages: Boolean get() = true

    /**
     * Opens [sourceId], one of [sources], for a call or a batch, which closes it. It is null for a call that names only an item, a creator or
     * a work (a feed refresh, a download), so [id] alone has to be enough to find one. Such an id may be of a source that is not in [sources]
     * any more, or come from sync, a backup or a watch together host: the provider itself refuses what the person has not picked.
     *
     * Every item carries a rating, whatever its source's audience: a stored row keeps only [id], also on a device where the feature is off and
     * nothing else tells its audience. One without counts by the most adult audience among [sources] ([byIdAlone]).
     *
     * A call must end by itself: no limit is set on it here.
     */
    public suspend fun open(sourceId: String?): ExtensionRuntime?

    /**
     * What this device lacks to answer for a creator, for the person to set up, as a [BuiltInFailure]; without a creator, for any. Null when it
     * lacks nothing, or when it cannot be set up here, which reads as an extension that is not installed. Again on each change, as [sources].
     */
    public val lacks: Flow<(creatorId: String?) -> IOException?> get() = flowOf { null }

    /**
     * What plays [itemId] when it reaches the players through the app rather than from an address of its own: the caller closes
     * [ResolvedMedia.arriving]. Null when it plays as a source's streams do, through [open]. It is never asked for a download.
     */
    public suspend fun play(itemId: String): ResolvedMedia? = null

    /**
     * [itemId] as a file the provider saves by itself, no taller than [height] where there is a choice (null: as it was published), with
     * its sound only when [audioOnly] and it can. Null when it downloads as a source's streams, pages or books do, through [open].
     */
    public suspend fun file(itemId: String, height: Int?, audioOnly: Boolean): SourceFile? = null

    /** The picture of an item or a page named by [url] when it is an address of the provider's own; null for one on the web. */
    public suspend fun picture(url: String): ByteString? = null

    /** The pictures, videos, sounds and files its creators publish, in one list; null when it has no such list. */
    public val media: MediaSource? get() = null

    /** The works it finds among what its creators publish; null when it has none, or says itself what belongs to a work. */
    public val works: WorkSource? get() = null

    /** The ads its service has the app show; null for one that has none. */
    public val ads: AdSource? get() = null
}

/** The registered [BuiltInSources], by id. */
public class BuiltInSourceRegistry internal constructor(
    // why: lazy, since a provider may take a repository that is built over this
    providers: Lazy<List<BuiltInSources>>,
) {
    private val byId: Map<String, BuiltInSources> by lazy {
        val all = providers.value
        for (p in all) require(BUILT_IN_ID.matches(p.id) && p.id != LOCAL_SOURCE && p.id != TORRENT_SOURCE) { "not a built-in source id: ${p.id}" }
        all.associateBy { it.id }.also { require(it.size == all.size) { "two providers share a built-in source id: ${all.map { p -> p.id }}" } }
    }

    /** Every built-in source there is now, again on each change. */
    public val sources: Flow<List<BrowseSource>>
        get() = all { it.sources }

    /** See [BuiltInSources.rated]. */
    internal val rated: Flow<List<BrowseSource>> get() = all { it.rated }

    /** The sources of [id] now; empty when it is not registered. */
    internal suspend fun of(id: String): List<BrowseSource> = byId[id]?.let { it.own(it.sources) }?.first().orEmpty()

    /** See [BuiltInSources.picture]. */
    internal suspend fun picture(source: String, url: String): ByteString? = byId[parseSourceKey(source).first]?.picture(url)

    /** See [BuiltInSources.media]. */
    internal fun media(source: String): MediaSource? = byId[parseSourceKey(source).first]?.media

    /** See [BuiltInSources.works]. */
    internal fun works(source: String): WorkSource? = byId[parseSourceKey(source).first]?.works

    /** See [BuiltInSources.ads]. */
    internal fun ads(source: String): AdSource? = byId[parseSourceKey(source).first]?.ads

    /** The creators chosen in each source that has any ([MediaSource.creators]), by its id. */
    internal val mediaCreators: Flow<Map<String, List<CreatorRef>>>
        get() = byId.values.mapNotNull { p -> p.media?.let { m -> m.creators.map { p.id to it } } }.let { all -> if (all.isEmpty()) flowOf(emptyMap()) else combine(all) { each -> each.filter { it.second.isNotEmpty() }.toMap() } }

    /** Whether the pages of [source], an id or a [sourceKey], may be stored; an extension's always. */
    internal fun keepsPages(source: String): Boolean = byId[parseSourceKey(source).first]?.keepsPages != false

    /** See [BuiltInSources.play]; null too for a [source] that is not here now. */
    internal suspend fun play(source: String, itemId: String): ResolvedMedia? = parseSourceKey(source).first.let { id -> if (of(id).isEmpty()) null else byId.getValue(id).play(itemId) }

    /** See [BuiltInSources.file]; null too for a [source] that is not here now. */
    internal suspend fun file(source: String, itemId: String, height: Int?, audioOnly: Boolean): SourceFile? = parseSourceKey(source).first.let { id -> if (of(id).isEmpty()) null else byId.getValue(id).file(itemId, height, audioOnly) }

    /** Opens [sourceId] of [id]; null when it is not there now. */
    internal suspend fun open(id: String, sourceId: String?): ExtensionRuntime? = if (of(id).pick(sourceId) == null) null else byId.getValue(id).open(sourceId)

    /** See [BuiltInSources.lacks]. */
    internal val lacks: Flow<(source: String, creatorId: String?) -> IOException?>
        get() = if (byId.isEmpty()) {
            flowOf { _, _ -> null }
        } else {
            combine(byId.values.map { p -> p.lacks.map { p.id to it } }) { all ->
                val byProvider = all.toMap()
                return@combine { source: String, creatorId: String? -> byProvider[parseSourceKey(source).first]?.invoke(creatorId) }
            }
        }

    internal suspend fun lacks(source: String, creatorId: String?): IOException? = byId[parseSourceKey(source).first]?.lacks?.first()?.invoke(creatorId)

    private fun all(which: (BuiltInSources) -> Flow<List<BrowseSource>>) = if (byId.isEmpty()) flowOf(emptyList()) else combine(byId.values.map { it.own(which(it)) }) { it.toList().flatten() }

    // why: a provider speaks only for its own id
    private fun BuiltInSources.own(sources: Flow<List<BrowseSource>>): Flow<List<BrowseSource>> = sources.map { all -> all.filter { it.extensionId == id } }
}

/** The source [sourceId] names; the first one without it, as an extension's default source is. */
internal fun List<BrowseSource>.pick(sourceId: String?): BrowseSource? = firstOrNull { sourceId == null || it.sourceId == sourceId }

/** One entry per id, an extension's or a built-in one, with the most adult audience among its sources: what counts where only the id is known, as in a stored row. */
internal fun List<BrowseSource>.byIdAlone(): List<BrowseSource> = groupBy { it.extensionId }.values.map { own -> own.maxBy { it.audience }.copy(sourceId = null) }

/**
 * [source] under the host rules a [QuickJsRuntime] applies to its own results: [filter] (the age limit and the reading languages) on every
 * list, then the text picking of [SourceCalls]. Every call that returns [Item], [Detail] or [Series] is overridden here.
 * It picks no image size: a built-in source gives the one `thumbnail` to show.
 */
internal class HostedBuiltIn(
    private val source: ExtensionRuntime,
    private val filter: ContentFilter,
    private val onItems: suspend (List<Item>) -> List<Item>,
    private val onDetail: suspend (Detail) -> Detail,
    private val onSeries: suspend (Series) -> Series,
) : ExtensionRuntime by source {
    override suspend fun search(query: String, cursor: String?): Page<Item> = hosted(source.search(query, cursor))
    override suspend fun feed(cursor: String?, section: String?): Page<Item> = hosted(source.feed(cursor, section))
    override suspend fun uploads(creatorId: String, cursor: String?): Page<Item> = hosted(source.uploads(creatorId, cursor))
    override suspend fun tabItems(creatorId: String, tab: CreatorTab, cursor: String?): Page<Item> = hosted(source.tabItems(creatorId, tab, cursor))
    override suspend fun playlist(playlistId: String, cursor: String?): Page<Item> = hosted(source.playlist(playlistId, cursor))
    override suspend fun tagged(tagId: String, cursor: String?): Page<Item> = hosted(source.tagged(tagId, cursor))
    override suspend fun posts(creatorId: String, cursor: String?): Page<Post> = source.posts(creatorId, cursor).pickVideos(onItems)
    override suspend fun series(id: String, languages: List<String>?): Series = onSeries(source.series(id, languages).let { it.copy(externalIds = it.externalIds.normalizedExternalIds()) })
    override suspend fun creator(id: String): Creator = source.creator(id).let { it.copy(externalIds = it.externalIds.normalizedExternalIds()) }

    override suspend fun section(seriesId: String, sectionId: String, cursor: String?, languages: List<String>?, seriesRating: ContentRating?): Page<Item> {
        val page = source.section(seriesId, sectionId, cursor, languages, seriesRating)
        val rated = if (seriesRating == null) page else page.copy(items = page.items.map { it.copy(contentRating = it.contentRating ?: seriesRating) })
        return hosted(rated, if (languages == null) filter else filter.copy(readingLanguages = languages))
    }

    override suspend fun detail(id: String): Detail = source.detail(id).let { d -> onDetail(d.copy(related = d.related.filter(filter::keeps))) }

    private suspend fun hosted(page: Page<Item>, by: ContentFilter = filter): Page<Item> = page.copy(items = onItems(page.items.filter(by::keeps)))
}

/** [Post.video] of every post through [pick], in one call. */
internal suspend fun Page<Post>.pickVideos(pick: suspend (List<Item>) -> List<Item>): Page<Post> {
    val videos = items.mapNotNull { it.video }
    if (videos.isEmpty()) return this
    val chosen = pick(videos).iterator()
    return copy(items = items.map { post -> post.video?.let { post.copy(video = chosen.next()) } ?: post })
}
