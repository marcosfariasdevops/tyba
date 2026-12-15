package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DismissedLinksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Fetched
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MatchIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MemberContinue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SUGGEST_ITEMS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.installOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.linkRows
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.nameCandidates
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.rememberUrlId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.seriesCandidates
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.seriesSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.seriesType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.suggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toFeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.uploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.view
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.withEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.withCachedSeriesRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Media links (ADR 0006 and docs/library.md): the links and their members, a link's page, the copies matched across its members, the
 * source order copies are picked in, and the suggested links.
 */
public interface MediaLinkRepository {
    /** Every media link with its members, kept up to date. */
    public fun mediaLinks(): Flow<MediaLinks>

    /** Media link [id]; null once it is gone. */
    public fun mediaLink(id: Long): Flow<MediaLinkView?>

    /**
     * Makes a new media link of [a] and [b] and returns its id: named after [a], with [a]'s avatar. Never merges with an existing one, so
     * either may be in other links too. Throws [IllegalArgumentException] when both are the same member.
     */
    public suspend fun newMediaLink(a: NewMember, b: NewMember): Long

    /** Appends [member] to media link [id]; a member already in it stays where it is. Throws [IllegalArgumentException] for an unknown id. */
    public suspend fun addToMediaLink(id: Long, member: NewMember)

    /** Takes [key] out of media link [id]; a link left with fewer than two members goes, with its matches and group ticks. */
    public suspend fun removeFromMediaLink(id: Long, key: MemberKey)

    /** Moves [key] to index [to] (clamped) of media link [id]'s members. */
    public suspend fun moveMember(id: Long, key: MemberKey, to: Int)

    /** Renames media link [id] to [name], trimmed; throws [IllegalArgumentException] for a blank one. */
    public suspend fun renameMediaLink(id: Long, name: String)

    /** Shows [key]'s avatar for media link [id]. */
    public suspend fun setMediaLinkAvatar(id: Long, key: MemberKey)

    /** The feed items of media link [id]'s followed members, of any kind, newest first, Distractions applied. */
    public fun mediaLinkUploads(id: Long): Flow<List<FeedItem>>

    /**
     * Media link [id]'s page; null when the link does not exist. Each unfollowed, non-reference member is fetched once per collection (ADR
     * 0071 "An unfollowed member lives on the page only"), through the source cache (docs/network.md), and its cached name and avatar refreshed.
     */
    public fun mediaLinkPage(id: Long): Flow<MediaLinkPage?>

    /**
     * Follows member [key] of media link [id] with no groups ticked: a channel through [SubscriptionRepository.subscribe], a series through
     * [SeriesRepository.info] and [SeriesRepository.followSeries]. Throws [IllegalArgumentException] for a reference member or one not in the link.
     */
    public suspend fun followMember(id: Long, key: MemberKey)

    /** Unfollows member [key]: removes its subscription; it stays in media link [id] as an unfollowed member (ADR 0006). */
    public suspend fun unfollowMember(id: Long, key: MemberKey)

    /** The other copies of an item over its media links (ADR 0006), for the channel list (docs/library.md). */
    public suspend fun channelCopies(source: String, itemId: String): List<FeedItem>

    /** Every media link's matches, as the Feed applies them. */
    public fun matchIndex(): Flow<MatchIndex>

    /** Only media link [linkId]'s matches, for its page (ADR 0006). */
    public fun matchIndex(linkId: Long): Flow<MatchIndex>

    /** Every source in the order copies are picked in: the stored order, then RSS and the extensions in install order. */
    public fun sourceOrder(): Flow<List<String>>

    /** Stores [order] as the source order and picks every media link's copies again. */
    public suspend fun setSourceOrder(order: List<String>)

    /** Media link [id] plays its copies from [source] when it has one there; null follows the source order. */
    public suspend fun setPreferredSource(id: Long, source: String?)

    /** Rebuilds the match groups of every media link; a change to links, the source order or a sync batch calls it. */
    public suspend fun rematchAll()

    /**
     * Pairs of subscriptions that look like one channel or one work (ADR 0006 and docs/library.md): channel pairs with matching videos and series pairs
     * with similar titles, the most evidence first, then by the first one's name.
     */
    public fun linkSuggestions(): Flow<List<LinkSuggestion>>

    /**
     * Series [key]'s content type, as [seriesType] reads it: the most common type of its stored feed items, else the type cached on its
     * member rows; null for a channel, a reference member, or a series nothing is known of.
     */
    public suspend fun seriesTypeOf(key: MemberKey): ContentType?

    /** Never suggests [s]'s pair again. */
    public suspend fun dismissLinkSuggestion(s: LinkSuggestion)
}

/**
 * Media links over their tables, with what is not a media link row from its own owner: the subscriptions and series a member follows, the
 * extension calls and page cache of an unfollowed member, the distractions and the prefs a page reads. Koin builds it in `repositoryModule`.
 */
internal class RoomMediaLinkRepository(
    private val db: TybaDatabase,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    private val copies: Copies,
    private val channelRepository: ChannelRepository,
    private val seriesRepository: SeriesRepository,
    private val subscriptionRepository: SubscriptionRepository,
    private val sourceCalls: SourceCalls,
    private val prefs: PrefStore,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher]. */
    private val defaultDispatcher: CoroutineDispatcher,
) : MediaLinkRepository {

    override fun mediaLinks(): Flow<MediaLinks> = combine(db.linkRows(), db.subscriptions().observe()) { (l, m), subs -> mediaLinks(l, m, subs) }

    override fun mediaLink(id: Long): Flow<MediaLinkView?> = mediaLinks().map { it.byId(id) }.distinctUntilChanged()

    override suspend fun newMediaLink(a: NewMember, b: NewMember): Long = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            require(a.key != b.key) { "Cannot link a member with itself" }
            val id = db.mediaLinks().insert(
                MediaLink(name = a.name, avatarSource = a.key.source, avatarKind = a.key.kind, avatarRefId = a.key.refId, createdAtMillis = clock()),
            )
            db.mediaLinks().addMembers(listOf(a.row(id, 0), b.row(id, 1)))
            db.rememberUrlId(clock, a.key, a.url)
            db.rememberUrlId(clock, b.key, b.url)
            copies.rematchMediaLinks(listOf(id))
            id
        }
    }

    override suspend fun addToMediaLink(id: Long, member: NewMember) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                requireNotNull(db.mediaLinks().get(id)) { "No media link $id" }
                val members = db.mediaLinks().members(id)
                if (members.any { it.key == member.key }) return@immediateTransaction
                db.mediaLinks().addMembers(listOf(member.row(id, (members.maxOfOrNull { it.position } ?: -1) + 1)))
                db.rememberUrlId(clock, member.key, member.url)
                copies.rematchMediaLinks(listOf(id))
            }
        }
    }

    override suspend fun removeFromMediaLink(id: Long, key: MemberKey) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                db.mediaLinks().removeMember(id, key.source, key.kind, key.refId)
                db.mediaLinks().prune()
                copies.rematchMediaLinks(listOf(id))
            }
        }
    }

    override suspend fun moveMember(id: Long, key: MemberKey, to: Int) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val members = db.mediaLinks().members(id).toMutableList()
                val from = members.indexOfFirst { it.key == key }
                if (from < 0) return@immediateTransaction
                val m = members.removeAt(from)
                members.add(to.coerceIn(0, members.size), m)
                db.mediaLinks().putMembers(members.mapIndexed { i, it -> it.copy(position = i) })
            }
        }
    }

    override suspend fun renameMediaLink(id: Long, name: String) {
        val n = name.trim()
        require(n.isNotEmpty()) { "Name is blank" }
        db.mediaLinks().rename(id, n)
    }

    override suspend fun setMediaLinkAvatar(id: Long, key: MemberKey) {
        db.mediaLinks().setAvatar(id, key.source, key.kind, key.refId)
    }

    override fun mediaLinkUploads(id: Long): Flow<List<FeedItem>> = combine(db.mediaLinks().observeUploads(id), channelRepository.distractions()) { items, d -> items.filterNot { d.hides(Surface.MEDIA_LINK_PAGE, it.candidate()) } }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun mediaLinkPage(id: Long): Flow<MediaLinkPage?> = channelFlow {
        val fetched = MutableStateFlow<Map<MemberKey, Fetched>>(emptyMap())
        val link = mediaLink(id)
        launch {
            val started = HashSet<MemberKey>()
            link.collect { view ->
                for (m in view?.members.orEmpty()) {
                    if (m.followed || m.key.isReference || !started.add(m.key)) continue
                    launch {
                        val f = fetchUnfollowed(m.member)
                        fetched.update { it + (m.key to f) }
                    }
                }
            }
        }
        val continues = link.map { v -> v?.members.orEmpty().filter { it.key.kind == SubscriptionKind.SERIES && !it.key.isReference }.map { it.key to it.member.type } }
            .distinctUntilChanged()
            .flatMapLatest { series ->
                if (series.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    combine(series.map { (key, type) -> seriesRepository.seriesContinue(key.source, key.refId).map { c -> c?.let { MemberContinue(key, type, it) } } }) { it.filterNotNull() }
                }
            }
        combine(link, mediaLinkUploads(id), fetched, channelRepository.distractions(), sourceOrder(), continues) { args ->
            @Suppress("UNCHECKED_CAST")
            val view = args[0] as MediaLinkView?

            @Suppress("UNCHECKED_CAST")
            val uploads = args[1] as List<FeedItem>

            @Suppress("UNCHECKED_CAST")
            val got = args[2] as Map<MemberKey, Fetched>
            val d = args[3] as Distractions

            @Suppress("UNCHECKED_CAST")
            val order = args[4] as List<String>

            @Suppress("UNCHECKED_CAST")
            val next = args[5] as List<MemberContinue>
            view?.let { page(it, uploads, got, d, order, next) }
        }.distinctUntilChanged().collect { send(it) }
    }

    /** An unfollowed member's first page: a channel's first uploads page, a series' latest section's first page; never throws. */
    private suspend fun fetchUnfollowed(member: MediaLinkMember): Fetched = try {
        when (member.kind) {
            SubscriptionKind.CHANNEL -> fetchChannel(member)
            SubscriptionKind.SERIES -> fetchSeries(member)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        Fetched(emptyList(), e.errorText())
    }

    private suspend fun fetchChannel(member: MediaLinkMember): Fetched {
        val info = channelRepository.info(member.source, member.refId, member.name)
        if (info.error == null) refreshMember(member, info.name, info.avatar)
        val page = sourceCalls.read(CacheEntry.channelTab(member.source, member.refId, CreatorTab.VIDEOS))?.takeIf { it.fresh }?.value
            ?: channelRepository.tab(member.source, member.refId, CreatorTab.VIDEOS)
        val sub = Subscription(member.source, member.refId, info.name.ifBlank { member.name }, kind = SubscriptionKind.CHANNEL)
        val now = clock()
        return Fetched(page.items.map { it.toFeedItem(sub, now) }, null)
    }

    private suspend fun fetchSeries(member: MediaLinkMember): Fetched {
        val info = seriesRepository.info(member.source, member.refId)
        val series = info.series
        if (info.error == null) refreshMember(member, series.title, series.poster)
        val section = series.sections.lastOrNull() ?: return Fetched(emptyList(), info.error)
        val page = sourceCalls.read(CacheEntry.section(member.source, member.refId, section.id))?.takeIf { it.fresh }?.value
            ?.withCachedSeriesRating(series.contentRating, prefs.prefValue(MaxContentRatingPref))
            ?: seriesRepository.sectionEntries(member.source, member.refId, section.id, series = series)
        val title = series.title.ifBlank { member.name }
        val sub = Subscription(member.source, member.refId, title, kind = SubscriptionKind.SERIES)
        val now = clock()
        val ref = EntryRef(series.id, series.title, section.id, section.number)
        return Fetched(page.items.map { it.withEntry(ref).toFeedItem(sub, now).copy(creatorName = title) }, null)
    }

    // why: a blank name or a missing avatar from the source keeps what the row had, and an unchanged row is not written (it would wake the page)
    private suspend fun refreshMember(member: MediaLinkMember, name: String, avatar: String?) {
        val n = name.ifBlank { member.name }
        val a = avatar?.takeIf { it.isNotBlank() } ?: member.avatar
        if (n != member.name || a != member.avatar) db.mediaLinks().setMemberDetails(member.source, member.kind, member.refId, n, a)
    }

    override suspend fun followMember(id: Long, key: MemberKey) {
        require(!key.isReference) { "A reference member cannot be followed" }
        val member = requireNotNull(db.mediaLinks().members(id).firstOrNull { it.key == key }) { "No member $key in media link $id" }
        when (key.kind) {
            SubscriptionKind.CHANNEL -> {
                val name = member.name.ifBlank { channelRepository.info(key.source, key.refId).name }
                subscriptionRepository.subscribe(key.source, CreatorRef(key.refId, name, member.avatar), emptySet())
            }

            SubscriptionKind.SERIES -> {
                val info = seriesRepository.info(key.source, key.refId)
                // why: a failed call with nothing cached hands back a placeholder named after the id; the member row knows better
                val series = if (info.error != null && info.series.url.isEmpty() && info.series.title == key.refId) {
                    Series(key.refId, member.name, member.url.orEmpty(), poster = member.avatar, type = member.type ?: ContentType.VIDEO)
                } else {
                    info.series
                }
                seriesRepository.followSeries(key.source, series, emptySet())
            }
        }
    }

    override suspend fun unfollowMember(id: Long, key: MemberKey) {
        if (key.isReference) return
        if (db.subscriptions().get(key.source, key.refId)?.kind != key.kind) return
        subscriptionRepository.remove(key.source, key.refId)
    }

    override suspend fun channelCopies(source: String, itemId: String): List<FeedItem> = db.matches().copiesOf(source, itemId)

    override fun matchIndex(): Flow<MatchIndex> = db.matches().observe().map(::MatchIndex)

    override fun matchIndex(linkId: Long): Flow<MatchIndex> = db.matches().observeFor(linkId).map(::MatchIndex)

    override fun sourceOrder(): Flow<List<String>> = combine(prefs.pref(SourceOrderPref), db.extensions().observeInstalled()) { stored, exts -> sourceOrder(stored, installOrder(exts)) }.distinctUntilChanged()

    override suspend fun setSourceOrder(order: List<String>) {
        prefs.set(SourceOrderPref, order.distinct())
        rematchAll()
    }

    override suspend fun setPreferredSource(id: Long, source: String?) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                db.mediaLinks().setPreferredSource(id, source)
                copies.rematchMediaLinks(listOf(id))
            }
        }
    }

    override suspend fun rematchAll(): Unit = copies.rematchAll()

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    override fun linkSuggestions(): Flow<List<LinkSuggestion>> = combine(db.subscriptions().observe(), db.linkRows(), prefs.pref(DismissedLinksPref), copies.feedChanges()) { subs, (c, m), dismissed, _ ->
        Triple(subs, mediaLinks(c, m, subs), dismissed)
    }.mapLatest { (subs, links, dismissed) ->
        val cache = HashMap<SubKey, List<FeedItem>>()
        suspend fun items(s: Subscription) = cache.getOrPut(s.key) { db.feed().recent(s.source, s.creatorId, SUGGEST_ITEMS) }
        val channels = nameCandidates(subs, links, dismissed).mapNotNull { p -> suggestion(p, items(p.first), items(p.second)) }
        val types = HashMap<SubKey, ContentType?>()
        suspend fun type(s: Subscription) = types.getOrPut(s.key) { seriesType(s, items(s), links) }
        val series = seriesCandidates(subs, links, dismissed).mapNotNull { p ->
            seriesSuggestion(p, items(p.first), items(p.second), type(p.first), type(p.second))
        }
        (channels + series).sortedWith(compareByDescending<LinkSuggestion> { it.weight }.thenBy { it.a.name.lowercase() })
    }.flowOn(defaultDispatcher)

    override suspend fun seriesTypeOf(key: MemberKey): ContentType? {
        if (key.kind != SubscriptionKind.SERIES || key.isReference) return null
        return db.feed().recent(key.source, key.refId, SUGGEST_ITEMS).groupingBy { it.type }.eachCount().maxByOrNull { it.value }?.key
            ?: db.mediaLinks().membersFor(key.source, key.refId).firstNotNullOfOrNull { m -> m.type.takeIf { m.kind == key.kind } }
    }

    override suspend fun dismissLinkSuggestion(s: LinkSuggestion) {
        prefs.set(DismissedLinksPref, prefs.prefValue(DismissedLinksPref) + s.key)
    }
}
