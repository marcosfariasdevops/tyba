package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref

public data class FeedFilter(
    val groupId: Long? = null,
    val types: Set<ContentType> = emptySet(),
    val sources: Set<String> = emptySet(),
    /** Source categories (API 1.6.0) to keep, matched per item or per channel by the [CategoryMode]; an item whose category is not known yet is left out. */
    val categories: Set<String> = emptySet(),
    /** Upload frequencies to keep, by the channel's stored gap ([uploadFrequency]). */
    val frequencies: Set<UploadFrequency> = emptySet(),
    /** Only these subscriptions' items, with every other pick (and the group's members) still applying; empty keeps every subscription. */
    val subscriptions: Set<SubKey> = emptySet(),
)

public fun Group.includes(source: String, member: Boolean): Boolean = (allChannels || member) && (sources.isEmpty() || source in sources)

/** How many items the feed shows at first; the screen asks for this many more each time it scrolls near the end. */
public const val FEED_PAGE: Int = 200

/** Feed › Hide watched: leaves out items whose history says finished. */
public val HideWatchedPref: Pref<Boolean> = boolPref("feed.hideWatched", PrefScope.SYNCED, false)

internal fun Item.toFeedItem(sub: Subscription, now: Long): FeedItem = FeedItem(
    sub.source, id, sub.creatorId, creator?.name ?: sub.name, type, title, url, thumbnail, durationSeconds, publishedAtMillis, now, membersOnly = membersOnly, short = short, entry = entry, thumbnails = thumbnails, creators = creators, thumbnailVariants = thumbnailVariants, contentRating = contentRating, releaseKind = releaseKind,
)
