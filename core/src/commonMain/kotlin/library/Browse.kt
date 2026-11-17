package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.core.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.core.extension.openRuntime
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import kotlinx.coroutines.CancellationException

private suspend fun Library.runtime(source: String): ExtensionRuntime =
    openRuntime(source) ?: throw ExtensionRejected("extension not installed: $source")

public suspend fun Library.search(source: String, query: String, cursor: String? = null): Page<Item> =
    runtime(source).use { it.search(query, cursor) }

public fun Item.toPlayItem(source: String): PlayItem =
    PlayItem(source, id, type, title, url, creator?.id, creator?.name, thumbnail, durationSeconds)

// why: without fetching uploads now, a new subscription shows nothing in the feed until the next full refresh
public suspend fun Library.subscribe(source: String, creator: CreatorRef) {
    val now = clock()
    val sub = db.subscriptions().get(source, creator.id)
        ?: Subscription(source, creator.id, creator.name, avatar = creator.avatar, addedAtMillis = now).also { db.subscriptions().upsert(it) }
    val error = try {
        runtime(source).use { rt -> db.feed().upsertAll(rt.uploads(creator.id).items.map { it.toFeedItem(sub, now) }) }
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e.message ?: e::class.simpleName ?: "error"
    }
    db.subscriptions().setRefreshed(source, creator.id, now, error)
}
