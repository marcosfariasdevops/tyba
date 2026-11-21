package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.callSource
import io.gitlab.marcosfariasdev.tyba.core.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.core.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.core.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/** why: callers cannot tell from the fields alone. [hasUploads]: the source can page this channel's uploads ([channelUploads]); otherwise show [localChannelItems]. [error]: creator() failed and the rest is from the subscription. [tags]: the source's tags for the channel (API 1.22.0). */
public data class ChannelInfo(
    val source: String, val creatorId: String, val name: String,
    val url: String? = null, val avatar: String? = null, val banner: String? = null,
    val description: String? = null, val subscribers: Long? = null,
    val hasUploads: Boolean = false, val error: String? = null,
    /** Tabs the page shows, in order. A creator that reports none gets [CreatorTab.VIDEOS] when [hasUploads]; local-only channels get none. */
    val tabs: List<CreatorTab> = emptyList(),
    val tags: List<String> = emptyList(),
)

/** One page of a channel tab: [items] for Videos/Shorts/Live, [playlists] for Playlists, [posts] for Community. */
@Serializable
public data class TabPage(
    val items: List<Item> = emptyList(),
    val playlists: List<PlaylistRef> = emptyList(),
    val posts: List<Post> = emptyList(),
    val nextCursor: String? = null,
)

private fun CreatorTab.cacheKey() = "tab:" + when (this) {
    CreatorTab.VIDEOS -> "videos"
    CreatorTab.SHORTS -> "shorts"
    CreatorTab.LIVE -> "live"
    CreatorTab.PLAYLISTS -> "playlists"
    CreatorTab.COMMUNITY -> "community"
}

// why: a row that fails to decode (older schema of the JSON) counts as absent
private suspend inline fun <reified T> Library.cacheGet(source: String, creatorId: String, key: String): T? {
    val row = db.channelCache().get(source, creatorId, key) ?: return null
    return try {
        lenientJson.decodeFromString<T>(row.json)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

private suspend inline fun <reified T> Library.cachePut(source: String, creatorId: String, key: String, value: T) =
    db.channelCache().put(ChannelCacheEntry(source, creatorId, key, lenientJson.encodeToString(value), clock()))

private fun Creator.toInfo(source: String, avatarFallback: String? = null) =
    ChannelInfo(source, id, name, url, avatar ?: avatarFallback, banner, description, subscribers, hasUploads = true, tabs = tabs.ifEmpty { listOf(CreatorTab.VIDEOS) }, tags = tags)

/** The cached header, or null. hasUploads = true, tabs from the cached Creator (VIDEOS when it had none). */
public suspend fun Library.cachedChannelInfo(source: String, creatorId: String): ChannelInfo? =
    cacheGet<Creator>(source, creatorId, "creator")?.toInfo(source)?.copy(creatorId = creatorId)

/** The cached first page of [tab], or null. */
public suspend fun Library.cachedTab(source: String, creatorId: String, tab: CreatorTab): TabPage? =
    cacheGet<TabPage>(source, creatorId, tab.cacheKey())

/** Fetches one page; VIDEOS -> uploads(), SHORTS/LIVE -> tabItems(), PLAYLISTS -> playlists(), COMMUNITY -> posts(). With cursor == null the result replaces the cached first page. ExtensionRejected when the extension is not installed. */
public suspend fun Library.channelTab(source: String, creatorId: String, tab: CreatorTab, cursor: String? = null): TabPage {
    val page = callSource(source) { rt ->
        when (tab) {
            CreatorTab.VIDEOS -> rt.uploads(creatorId, cursor).let { TabPage(items = it.items, nextCursor = it.nextCursor) }
            CreatorTab.SHORTS, CreatorTab.LIVE -> rt.tabItems(creatorId, tab, cursor).let { TabPage(items = it.items, nextCursor = it.nextCursor) }
            CreatorTab.PLAYLISTS -> rt.playlists(creatorId, cursor).let { TabPage(playlists = it.items, nextCursor = it.nextCursor) }
            CreatorTab.COMMUNITY -> rt.posts(creatorId, cursor).let { TabPage(posts = it.items, nextCursor = it.nextCursor) }
        }
    }
    if (cursor == null) cachePut(source, creatorId, tab.cacheKey(), page)
    if (cursor == null && tab == CreatorTab.VIDEOS) countAsCheck(source, creatorId, page.items)
    return page
}

// why: opening a subscribed channel's page always refreshes it (smart updates), so its first uploads page is that check
private suspend fun Library.countAsCheck(source: String, creatorId: String, items: List<Item>) {
    val sub = db.subscriptions().get(source, creatorId) ?: return
    val now = clock()
    storeFeed(items.map { it.toFeedItem(sub, now) })
    db.subscriptions().setRefreshed(source, creatorId, now, null)
}

/** One page of a source playlist (opened from the Playlists tab); not cached. */
public suspend fun Library.remotePlaylist(source: String, playlistId: String, cursor: String? = null): Page<Item> =
    callSource(source) { it.playlist(playlistId, cursor) }

public suspend fun Library.supportsCreator(source: String): Boolean {
    if (source == RSS_SOURCE) return false
    val ext = db.extensions().installed(source) ?: return false
    return try {
        Capability.CREATOR in ext.parsedManifest().capabilities
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }
}

public suspend fun Library.channelInfo(source: String, creatorId: String, fallbackName: String? = null): ChannelInfo {
    val sub = db.subscriptions().get(source, creatorId)
    val local = ChannelInfo(source, creatorId, sub?.name ?: fallbackName ?: creatorId, url = sub?.url, avatar = sub?.avatar)
    if (!supportsCreator(source)) return local
    return try {
        val c = callSourceOrNull(source) { it.creator(creatorId) } ?: return local
        cachePut(source, creatorId, "creator", c)
        if (sub != null) storeDetails(source, creatorId, c)
        c.toInfo(source, local.avatar).copy(creatorId = creatorId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val msg = e.errorText()
        cachedChannelInfo(source, creatorId)?.copy(error = msg)
            ?: local.copy(hasUploads = true, tabs = listOf(CreatorTab.VIDEOS), error = msg)
    }
}

public suspend fun Library.channelUploads(source: String, creatorId: String, cursor: String? = null): Page<Item> =
    callSource(source) { it.uploads(creatorId, cursor) }

public fun Library.localChannelItems(source: String, creatorId: String): Flow<List<FeedItem>> =
    db.feed().observeByCreator(source, creatorId)
