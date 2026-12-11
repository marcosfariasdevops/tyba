package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

/** One media link member with its items, for [copyGroups]; [type] is the member's content type, null to take each item's own. */
public data class MemberItems(val key: MemberKey, val type: ContentType?, val items: List<FeedItem>)

/**
 * The copies among [members]' items (ADR 0006 "Copies"): groups of two or more items that are one thing on several sources, at most one
 * item per source. Channel members on different sources match videos by [matchGroups] (docs/library.md). Series members of the same content type
 * on different sources match entries by their non-null [io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef.number], sections ignored; a
 * source with two entries of one number gives only its newest. Members on one source, a channel and a series, or two series of different
 * types never match.
 */
public fun copyGroups(members: List<MemberItems>): List<List<FeedItem>> {
    val videos = matchGroups(members.filter { it.key.kind == SubscriptionKind.CHANNEL }.flatMap { it.items }.distinctBy { it.source to it.itemId })
    val newest = compareBy<FeedItem>({ it.publishedAtMillis ?: Long.MIN_VALUE }, { it.fetchedAtMillis }, { it.itemId })
    val entries = members.filter { it.key.kind == SubscriptionKind.SERIES }
        .flatMap { m -> m.items.mapNotNull { i -> i.entry?.number?.let { n -> Triple(m.type ?: i.type, n, i) } } }
        .groupBy({ it.first to it.second }, { it.third })
        .values.mapNotNull { same ->
            val one = same.distinctBy { it.source to it.itemId }.groupBy { it.source }.values.map { it.maxWith(newest) }
            if (one.size >= 2) one.sortedWith(compareBy({ it.source }, { it.itemId })) else null
        }
    return videos + entries
}
