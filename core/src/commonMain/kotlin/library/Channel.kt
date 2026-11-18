package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.core.extension.openRuntime
import io.gitlab.marcosfariasdev.tyba.core.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** why: callers cannot tell from the fields alone. [hasUploads]: the source can page this channel's uploads ([channelUploads]); otherwise show [localChannelItems]. [error]: creator() failed and the rest is from the subscription. */
public data class ChannelInfo(
    val source: String, val creatorId: String, val name: String,
    val url: String? = null, val avatar: String? = null, val banner: String? = null,
    val description: String? = null, val subscribers: Long? = null,
    val hasUploads: Boolean = false, val error: String? = null,
)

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
        val c = openRuntime(source)?.use { it.creator(creatorId) } ?: return local
        ChannelInfo(source, creatorId, c.name, c.url, c.avatar ?: local.avatar, c.banner, c.description, c.subscribers, hasUploads = true)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        local.copy(hasUploads = true, error = e.message ?: e::class.simpleName ?: "error")
    }
}

public suspend fun Library.channelUploads(source: String, creatorId: String, cursor: String? = null): Page<Item> =
    (openRuntime(source) ?: throw ExtensionRejected("extension not installed: $source")).use { it.uploads(creatorId, cursor) }

public fun Library.localChannelItems(source: String, creatorId: String): Flow<List<FeedItem>> =
    db.feed().observeByCreator(source, creatorId)

public fun Library.subscription(source: String, creatorId: String): Flow<Subscription?> =
    db.subscriptions().observe().map { subs -> subs.firstOrNull { it.source == source && it.creatorId == creatorId } }.distinctUntilChanged()

// why: feed items and group memberships go with the row through the foreign-key cascade
public suspend fun Library.unsubscribe(source: String, creatorId: String) {
    db.subscriptions().delete(source, creatorId)
}
