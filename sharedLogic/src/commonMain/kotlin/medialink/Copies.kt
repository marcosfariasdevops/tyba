package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SourceEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.matchKnown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.newestRelease

/** One media link member with its items, for [copyGroups]; [type] is the member's content type, null to take each item's own. */
public data class MemberItems(val key: MemberKey, val type: ContentType?, val items: List<FeedItem>)

/**
 * The copies among [members]' items (ADR 0006 "Copies"): groups of two or more items that are one thing on several sources, at most one
 * item per source. Channel members on different sources match videos by [matchGroups] (docs/library.md). Series members of the same content type
 * on different sources match entries by section and non-null [io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef.number], from what the feed holds, as the
 * sources of a work do ([matchKnown]): a comic chapter without a section matches the only section that has its number, and an episode without one joins
 * only season 1. A source with
 * two entries of one place gives only its newest. Members on one source, a channel and a series, or two series of different types never match.
 */
public fun copyGroups(members: List<MemberItems>): List<List<FeedItem>> {
    val videos = matchGroups(members.filter { it.key.kind == SubscriptionKind.CHANNEL }.flatMap { it.items }.distinctBy { it.source to it.itemId })
    val entries = members.filter { it.key.kind == SubscriptionKind.SERIES }
        .flatMap { m -> m.items.filter { it.entry?.number != null }.map { (m.type ?: it.type) to it } }
        .groupBy({ it.first }, { it.second })
        .entries.flatMap { (type, own) -> entryCopies(own, video = !type.readable) }
    return videos + entries
}

/** The groups of the numbered entries [items], all of one type. */
private fun entryCopies(items: List<FeedItem>, video: Boolean): List<List<FeedItem>> {
    val byId = items.groupBy { it.source }.mapValues { (_, own) -> own.associateBy { it.itemId } }
    val listed = byId.map { (source, own) -> SourceEntries(source, own.values.map { WorkEntry(it.itemId, it.entry?.section, it.entry?.number) }) }
    return matchKnown(listed, emptyMap(), video).filter { it.items.size >= 2 }
        .map { row -> row.items.map { (source, ids) -> ids.map(byId.getValue(source)::getValue).maxWith(newestRelease) }.sortedBy { it.source } }
}
