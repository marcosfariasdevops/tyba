package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Channels and their pages (docs/library.md): a channel's header and tabs from its source, its items from the feed, source playlists,
 * the Distractions switches and the hidden words and channels that filter what the lists show, and whether a list loads its next page by itself.
 */
public interface ChannelRepository {
    /** The cached header, or null. hasUploads = true, tabs from the cached Creator (VIDEOS when it had none). */
    public suspend fun cachedInfo(source: String, creatorId: String): ChannelInfo?

    /** The cached first page of [tab], or null. */
    public suspend fun cachedTab(source: String, creatorId: String, tab: CreatorTab): TabPage?

    /** Fetches one page; VIDEOS -> uploads(), SHORTS/LIVE -> tabItems(), PLAYLISTS -> playlists(), COMMUNITY -> posts(). With cursor == null the result replaces the cached first page. [ExtensionRejected] when the extension is not installed. */
    public suspend fun tab(source: String, creatorId: String, tab: CreatorTab, cursor: String? = null): TabPage

    /** One page of a source playlist (opened from the Playlists tab); not cached. */
    public suspend fun remotePlaylist(source: String, playlistId: String, cursor: String? = null): Page<Item>

    /** Whether [source] is an installed extension that can open a creator page. */
    public suspend fun supportsCreator(source: String): Boolean

    /** The channel's header: from the source when it can open a creator page (cached for the day), else from the subscription, else [fallbackName]. */
    public suspend fun info(source: String, creatorId: String, fallbackName: String? = null): ChannelInfo

    /** One page of the channel's uploads from its source. */
    public suspend fun uploads(source: String, creatorId: String, cursor: String? = null): Page<Item>

    /** The channel's own items from the subscriptions' feed. */
    public fun localItems(source: String, creatorId: String): Flow<List<FeedItem>>

    /** A channel's own items from the subscriptions' feed, without the Shorts and lives the user hid. */
    public fun visibleLocalItems(source: String, creatorId: String): Flow<List<FeedItem>>

    /** The paged tabs of a channel's page, held in [scope]. */
    public fun tabs(scope: CoroutineScope, source: String, creatorId: String): ChannelTabs

    /** The Distractions switches, hidden words and hidden channels (a subscription overrides a hidden channel), updated on every change. */
    public fun distractions(): Flow<Distractions>

    /** The related items of [detail] as the user may see them. */
    public fun upNext(detail: Detail?, sourceKey: String = ""): Flow<UpNext>

    /** Adds [word] (trimmed) unless the same entry is there; throws [IllegalArgumentException] when it does not [HiddenWord.validate]. */
    public suspend fun addHiddenWord(word: HiddenWord)

    public suspend fun removeHiddenWord(word: HiddenWord)

    /** Hides [channel] from search, Explore and Up next; a subscription to it overrides this while it lasts. */
    public suspend fun hide(channel: HiddenChannel)

    public suspend fun unhide(key: SubKey)

    /** Whether "Hide this channel" is offered: not subscribed (unsubscribing is the tool there) and not hidden already. */
    public fun canHide(source: String, creatorId: String): Flow<Boolean>

    /** Whether [list] loads its next page by itself ([autoloadPref]). */
    public fun autoload(list: AutoloadList): Flow<Boolean>

    /** [source] (an extension id or a source key) is refusing or pacing calls (its rate limit backed off), so lists stop loading from it by themselves. */
    public fun sourceBusy(source: String): Boolean
}

private fun Creator.toInfo(source: String, avatarFallback: String? = null) = ChannelInfo(source, id, name, url, avatar ?: avatarFallback, banner, description, subscribers, hasUploads = true, tabs = tabs.ifEmpty { listOf(CreatorTab.VIDEOS) }, tags = tags)

// why: takes Library for what is not a channel row: the source cache, the extensions it calls, the feed store, the content gate, prefs and the source pacers
internal class RoomChannelRepository(private val library: Library) : ChannelRepository {
    private val db get() = library.db

    override suspend fun cachedInfo(source: String, creatorId: String): ChannelInfo? = library.read(CacheEntry.channelHeader(source, creatorId))?.value?.toInfo(source)?.copy(creatorId = creatorId)

    override suspend fun cachedTab(source: String, creatorId: String, tab: CreatorTab): TabPage? = library.read(CacheEntry.channelTab(source, creatorId, tab))?.value

    override suspend fun tab(source: String, creatorId: String, tab: CreatorTab, cursor: String?): TabPage {
        val page = library.callSource(source) { rt ->
            when (tab) {
                CreatorTab.VIDEOS -> rt.uploads(creatorId, cursor).let { TabPage(items = it.items, nextCursor = it.nextCursor) }
                CreatorTab.SHORTS, CreatorTab.LIVE -> rt.tabItems(creatorId, tab, cursor).let { TabPage(items = it.items, nextCursor = it.nextCursor) }
                CreatorTab.PLAYLISTS -> rt.playlists(creatorId, cursor).let { TabPage(playlists = it.items, nextCursor = it.nextCursor) }
                CreatorTab.COMMUNITY -> rt.posts(creatorId, cursor).let { TabPage(posts = it.items, nextCursor = it.nextCursor) }
            }
        }
        if (cursor == null) library.write(CacheEntry.channelTab(source, creatorId, tab), page)
        if (cursor == null && tab == CreatorTab.VIDEOS) countAsCheck(source, creatorId, page.items)
        return page
    }

    // why: opening a subscribed channel's page always refreshes it (smart updates), so its first uploads page is that check
    private suspend fun countAsCheck(source: String, creatorId: String, items: List<Item>) {
        val sub = db.subscriptions().get(source, creatorId) ?: return
        val now = library.clock()
        library.feedWrites.store(items.map { it.toFeedItem(sub, now) })
        db.subscriptions().setRefreshed(source, creatorId, now, null)
    }

    override suspend fun remotePlaylist(source: String, playlistId: String, cursor: String?): Page<Item> = library.callSource(source) { it.playlist(playlistId, cursor) }

    override suspend fun supportsCreator(source: String): Boolean {
        if (source == RSS_SOURCE) return false
        val ext = db.extensions().installed(source) ?: return false
        return try {
            Capability.CREATOR in ext.parsedManifest().capabilities
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Exception) {
            false
        }
    }

    override suspend fun info(source: String, creatorId: String, fallbackName: String?): ChannelInfo {
        val sub = db.subscriptions().get(source, creatorId)
        val local = ChannelInfo(source, creatorId, sub?.name ?: fallbackName ?: creatorId, url = sub?.url, avatar = sub?.avatar)
        if (!supportsCreator(source)) return local
        // why: a header fetched here, or on a synced device, within the day stands in for the source (docs/network.md)
        val entry = CacheEntry.channelHeader(source, creatorId)
        val cached = library.read(entry)?.let { Cached(it.value.toInfo(source).copy(creatorId = creatorId), it.fresh) }
        if (cached?.fresh == true) return cached.value.let { it.copy(avatar = it.avatar ?: local.avatar) }
        return try {
            val c = library.callSourceOrNull(source) { it.creator(creatorId) } ?: return local
            library.write(entry, c)
            if (sub != null) {
                db.storeDetails(library.clock, source, creatorId, c)
            } else if (db.mediaLinks().membersFor(source, creatorId).any { it.kind == SubscriptionKind.CHANNEL }) {
                db.rememberCreatorIds(library.clock, source, c, creatorId)
            }
            c.toInfo(source, local.avatar).copy(creatorId = creatorId)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            val msg = e.errorText()
            cached?.value?.copy(error = msg)
                ?: local.copy(hasUploads = true, tabs = listOf(CreatorTab.VIDEOS), error = msg)
        }
    }

    override suspend fun uploads(source: String, creatorId: String, cursor: String?): Page<Item> = library.callSource(source) { it.uploads(creatorId, cursor) }

    override fun localItems(source: String, creatorId: String): Flow<List<FeedItem>> = library.gated(db.feed().observeByCreator(source, creatorId))

    override fun visibleLocalItems(source: String, creatorId: String): Flow<List<FeedItem>> = combine(localItems(source, creatorId), distractions()) { items, d -> items.filterNot { d.hides(Surface.CHANNEL_PAGE, it.candidate()) } }

    override fun tabs(scope: CoroutineScope, source: String, creatorId: String): ChannelTabs = ChannelTabs(
        scope,
        { library.read(CacheEntry.channelTab(source, creatorId, it)) },
        { t, c -> tab(source, creatorId, t, c) },
        distractions(),
        autoload(AutoloadList.CHANNEL),
        { sourceBusy(source) },
    )

    override fun distractions(): Flow<Distractions> = combine(
        combine(library.prefs.pref(HideShortsPref), library.prefs.pref(HideLivesPref), library.prefs.pref(HideUpNextPref), library.prefs.pref(HideExploreFeedsPref), library.prefs.pref(HideMembersOnlyPref)) { s, l, u, e, m -> listOf(s, l, u, e, m) },
        library.prefs.pref(HiddenWordsPref),
        library.prefs.pref(HiddenChannelsPref),
        db.subscriptions().observe().map { subs -> subs.mapTo(HashSet()) { it.key } }.distinctUntilChanged(),
    ) { b, words, hiddenChannels, subscribed ->
        Distractions(b[0], b[1], b[2], b[3], b[4], words, hiddenChannels.map { it.key }.filterNot { it in subscribed }.toSet())
    }.distinctUntilChanged()

    override fun upNext(detail: Detail?, sourceKey: String): Flow<UpNext> = distractions().map { it.upNext(detail, sourceKey) }

    override suspend fun addHiddenWord(word: HiddenWord) {
        val w = word.copy(text = word.text.trim())
        w.validate()
        val now = library.prefs.prefValue(HiddenWordsPref)
        if (w !in now) library.prefs.set(HiddenWordsPref, now + w)
    }

    override suspend fun removeHiddenWord(word: HiddenWord): Unit = library.prefs.set(HiddenWordsPref, library.prefs.prefValue(HiddenWordsPref) - word)

    override suspend fun hide(channel: HiddenChannel) {
        val now = library.prefs.prefValue(HiddenChannelsPref)
        if (now.none { it.key == channel.key }) library.prefs.set(HiddenChannelsPref, now + channel)
    }

    override suspend fun unhide(key: SubKey): Unit = library.prefs.set(HiddenChannelsPref, library.prefs.prefValue(HiddenChannelsPref).filterNot { it.key == key })

    override fun canHide(source: String, creatorId: String): Flow<Boolean> = combine(library.subscriptions.of(source, creatorId), library.prefs.pref(HiddenChannelsPref)) { sub, hidden -> sub == null && hidden.none { it.key == SubKey(source, creatorId) } }
        .distinctUntilChanged()

    override fun autoload(list: AutoloadList): Flow<Boolean> = library.prefs.pref(autoloadPref(list))

    override fun sourceBusy(source: String): Boolean {
        val ext = parseSourceKey(source).first
        return library.pacers.blockedFor(ext) > 0 || library.pacers.autoGap(ext) >= BUSY_GAP_MILLIS
    }
}
