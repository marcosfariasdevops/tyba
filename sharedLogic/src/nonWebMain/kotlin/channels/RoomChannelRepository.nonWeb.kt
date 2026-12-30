package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BUSY_GAP_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Cached
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.UpNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.storeDetails
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.toFeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.rememberCreatorIds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.listed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private fun Creator.toInfo(source: String, avatarFallback: String? = null) = ChannelInfo(source, id, name, url, avatar ?: avatarFallback, banner, description, subscribers, hasUploads = true, tabs = tabs.ifEmpty { listOf(CreatorTab.VIDEOS) }, tags = tags)

// why: reads the subscription row itself for canHide, since SubscriptionRepository asks this one whether a source opens creator pages
internal class RoomChannelRepository(
    private val db: TybaDatabase,
    private val sourceCalls: SourceCalls,
    private val feedWrites: FeedWrites,
    private val gatekeeper: ContentGatekeeper,
    private val prefs: PrefStore,
    private val pacers: Pacers,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : ChannelRepository {

    override suspend fun cachedInfo(source: String, creatorId: String): ChannelInfo? = sourceCalls.read(CacheEntry.channelHeader(source, creatorId))?.value?.toInfo(source)?.copy(creatorId = creatorId)

    override suspend fun cachedTab(source: String, creatorId: String, tab: CreatorTab): TabPage? = sourceCalls.read(CacheEntry.channelTab(source, creatorId, tab))?.value

    override suspend fun tab(source: String, creatorId: String, tab: CreatorTab, cursor: String?): TabPage {
        val page = sourceCalls.callSource(source) { rt ->
            when (tab) {
                CreatorTab.VIDEOS -> rt.uploads(creatorId, cursor).let { TabPage(items = it.items, nextCursor = it.nextCursor) }
                CreatorTab.SHORTS, CreatorTab.LIVE -> rt.tabItems(creatorId, tab, cursor).let { TabPage(items = it.items, nextCursor = it.nextCursor) }
                CreatorTab.PLAYLISTS -> rt.playlists(creatorId, cursor).let { TabPage(playlists = it.items, nextCursor = it.nextCursor) }
                CreatorTab.COMMUNITY -> rt.posts(creatorId, cursor).let { TabPage(posts = it.items, nextCursor = it.nextCursor) }
            }
        }
        if (cursor == null) sourceCalls.write(CacheEntry.channelTab(source, creatorId, tab), page)
        if (cursor == null && tab == CreatorTab.VIDEOS) countAsCheck(source, creatorId, Page(page.items, page.nextCursor))
        return page
    }

    // why: opening a subscribed channel's page always refreshes it (smart updates), so its first uploads page is that check
    private suspend fun countAsCheck(source: String, creatorId: String, page: Page<Item>) {
        val sub = db.subscriptions().get(source, creatorId) ?: return
        val now = clock()
        feedWrites.store(page.items.map { it.toFeedItem(sub, now) }, at = now, checked = mapOf(sub.key to page.listed()))
        db.subscriptions().setRefreshed(source, creatorId, now, null)
    }

    override suspend fun remotePlaylist(source: String, playlistId: String, cursor: String?): Page<Item> = sourceCalls.callSource(source) { it.playlist(playlistId, cursor) }

    override suspend fun supportsCreator(source: String): Boolean = source != RSS_SOURCE && Capability.CREATOR in sourceCalls.capabilitiesOf(source)

    override suspend fun info(source: String, creatorId: String, fallbackName: String?): ChannelInfo {
        val sub = db.subscriptions().get(source, creatorId)
        val local = ChannelInfo(source, creatorId, sub?.name ?: fallbackName ?: creatorId, url = sub?.url, avatar = sub?.avatar)
        // why: with no account here the stored items are what there is to show, as for a source without channel pages
        sourceCalls.lacks(source, creatorId)?.let { return local.copy(lacks = diagnoseSourceError(it)) }
        if (!supportsCreator(source)) return local
        // why: a header fetched here, or on a synced device, within the day stands in for the source (docs/network.md)
        val entry = CacheEntry.channelHeader(source, creatorId)
        val cached = sourceCalls.read(entry)?.let { Cached(it.value.toInfo(source).copy(creatorId = creatorId, media = sourceCalls.media(source)?.place(creatorId)), it.fresh) }
        if (cached?.fresh == true) return cached.value.let { it.copy(avatar = it.avatar ?: local.avatar) }
        return runCatchingExceptions {
            val c = sourceCalls.callSourceOrNull(source) { it.creator(creatorId) } ?: return local
            sourceCalls.write(entry, c)
            if (sub != null) {
                storeDetails(db, clock, source, creatorId, c)
            } else if (db.mediaLinks().membersFor(source, creatorId).any { it.kind == SubscriptionKind.CHANNEL }) {
                rememberCreatorIds(db, clock, source, c, creatorId)
            }
            c.toInfo(source, local.avatar).copy(creatorId = creatorId, media = sourceCalls.media(source)?.place(creatorId))
        }.getOrElse { e ->
            val msg = e.errorText()
            cached?.value?.copy(error = msg)
                ?: local.copy(hasUploads = true, tabs = listOf(CreatorTab.VIDEOS), error = msg, media = sourceCalls.media(source)?.place(creatorId))
        }
    }

    override fun lacks(source: String, creatorId: String): Flow<SourceErrorKind?> = sourceCalls.lacks.map { lacks -> lacks(source, creatorId)?.let(::diagnoseSourceError) }.distinctUntilChanged()

    override suspend fun uploads(source: String, creatorId: String, cursor: String?): Page<Item> = sourceCalls.callSource(source) { it.uploads(creatorId, cursor) }

    override fun localItems(source: String, creatorId: String): Flow<List<FeedItem>> = gatekeeper.gatedOnPage(db.feed().observeByCreator(source, creatorId))

    override fun visibleLocalItems(source: String, creatorId: String): Flow<List<FeedItem>> = combine(localItems(source, creatorId), distractions()) { items, d -> items.filterNot { d.hides(Surface.CHANNEL_PAGE, it.candidate()) } }

    override fun tabs(scope: CoroutineScope, source: String, creatorId: String): ChannelTabs = ChannelTabs(
        scope,
        { sourceCalls.read(CacheEntry.channelTab(source, creatorId, it)) },
        { t, c -> tab(source, creatorId, t, c) },
        distractions(),
        prefs.pref(autoloadPref(AutoloadList.CHANNEL)),
        { sourceBusy(source) },
    )

    override fun media(scope: CoroutineScope, source: String, creatorId: String): ChannelMedia = ChannelMedia(
        scope,
        { filter, oldestFirst, cursor -> sourceCalls.media(source)?.page(creatorId, filter, oldestFirst, cursor) ?: MediaPage(emptyList(), null) },
        prefs.pref(autoloadPref(AutoloadList.CHANNEL)),
        { sourceBusy(source) },
    )

    override fun works(scope: CoroutineScope, source: String, creatorId: String): ChannelWorks {
        val of = sourceCalls.works(source)
        return ChannelWorks(scope, of?.works(creatorId) ?: flowOf(null)) { further -> of?.read(creatorId, further) }
    }

    override fun ads(scope: CoroutineScope, source: String, creatorId: String): ChannelAds = ChannelAds(scope, sourceCalls.ads(source), creatorId, clock)

    override fun videoAds(scope: CoroutineScope, playing: Flow<PlayItem?>): VideoAds = VideoAds(scope, sourceCalls::ads, playing, clock)

    override fun mediaCreators(): Flow<Map<String, List<CreatorRef>>> = sourceCalls.mediaCreators

    override fun mediaOfAll(scope: CoroutineScope, source: String, filter: MediaFilter): ChannelMedia {
        val of = sourceCalls.media(source)
        val joint = JointMedia({ of?.creators?.first()?.map { it.id }.orEmpty() }) { id, f, oldestFirst, cursor -> of?.page(id, f, oldestFirst, cursor) ?: MediaPage(emptyList(), null) }
        return ChannelMedia(scope, joint::page, prefs.pref(autoloadPref(AutoloadList.CHANNEL)), { sourceBusy(source) }, filter)
    }

    override fun distractions(): Flow<Distractions> = combine(
        prefs.distractions(),
        prefs.pref(HiddenChannelsPref),
        db.subscriptions().observe().map { subs -> subs.mapTo(HashSet()) { it.key } }.distinctUntilChanged(),
    ) { rules, hiddenChannels, subscribed ->
        rules.copy(channels = hiddenChannels.map { it.key }.filterNot { it in subscribed }.toSet())
    }.distinctUntilChanged()

    override fun upNext(detail: Detail?, sourceKey: String): Flow<UpNext> = distractions().map { it.upNext(detail, sourceKey) }

    override suspend fun addHiddenWord(word: HiddenWord) {
        val w = word.copy(text = word.text.trim())
        w.validate()
        val now = prefs.prefValue(HiddenWordsPref)
        if (w !in now) prefs.set(HiddenWordsPref, now + w)
    }

    override suspend fun removeHiddenWord(word: HiddenWord): Unit = prefs.set(HiddenWordsPref, prefs.prefValue(HiddenWordsPref) - word)

    override suspend fun hide(channel: HiddenChannel) {
        val now = prefs.prefValue(HiddenChannelsPref)
        if (now.none { it.key == channel.key }) prefs.set(HiddenChannelsPref, now + channel)
    }

    override suspend fun unhide(key: SubKey): Unit = prefs.set(HiddenChannelsPref, prefs.prefValue(HiddenChannelsPref).filterNot { it.key == key })

    override fun canHide(source: String, creatorId: String): Flow<Boolean> = combine(db.subscriptions().observe().map { subs -> subs.any { it.source == source && it.creatorId == creatorId } }.distinctUntilChanged(), prefs.pref(HiddenChannelsPref)) { subscribed, hidden -> !subscribed && hidden.none { it.key == SubKey(source, creatorId) } }
        .distinctUntilChanged()

    override fun sourceBusy(source: String): Boolean {
        val ext = parseSourceKey(source).first
        return pacers.blockedFor(ext) > 0 || pacers.autoGap(ext) >= BUSY_GAP_MILLIS
    }
}
