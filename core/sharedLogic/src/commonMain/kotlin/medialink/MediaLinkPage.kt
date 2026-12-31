package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesContinue
import kotlinx.coroutines.flow.map

/** A media link's page (ADR 0006 "The page"): its header, a Continue per series member, the merged Recent list and each member's state. */
public data class MediaLinkPage(
    val link: MediaLinkView,
    /** One per series member, followed or not, that has history in its series ([seriesContinue], docs/library.md), in member order. */
    val continues: List<MemberContinue>,
    /** Every member's items newest first, each copy group once from its preferred copy. */
    val recent: List<RecentItem>,
    /** Every member, in member order. */
    val members: List<MemberState>,
)

/** What series member [key] (of content type [type]) carries on with. */
public data class MemberContinue(val key: MemberKey, val type: ContentType?, val next: SeriesContinue)

/** One row of Recent: [item] of [member], and the copies of it on the link's other members that it stands for. */
public data class RecentItem(val item: FeedItem, val member: MemberKey, val otherCopies: List<FeedItem>)

/**
 * A member on the page. [loading]: an unfollowed member whose first page is being fetched. [error]: that fetch failed; null when it
 * worked, and always for followed and reference members. [rating]: a series' own age rating as last read from its source; null when it is
 * not known, and for a channel, which has none, so its source's default counts.
 */
public data class MemberState(val view: MemberView, val loading: Boolean, val error: String?, val rating: ContentRating? = null)

internal class Fetched(val items: List<FeedItem>, val error: String?)

internal fun page(
    view: MediaLinkView,
    uploads: List<FeedItem>,
    fetched: Map<MemberKey, Fetched>,
    d: Distractions,
    order: List<String>,
    continues: List<MemberContinue>,
    ratings: Map<MemberKey, ContentRating> = emptyMap(),
): MediaLinkPage {
    val bySub = uploads.groupBy { SubKey(it.source, it.creatorId) }
    val members = view.members.map { m ->
        val items = when {
            m.key.isReference -> emptyList()
            m.followed -> bySub[m.key.subKey].orEmpty()
            else -> fetched[m.key]?.items.orEmpty().filterNot { d.hides(Surface.MEDIA_LINK_PAGE, it.candidate()) }
        }
        MemberItems(m.key, m.member.type, items)
    }
    val states = view.members.map { m ->
        val f = if (m.followed || m.key.isReference) null else fetched[m.key]
        val pending = !m.followed && !m.key.isReference && f == null
        MemberState(m, loading = pending, error = f?.error, rating = ratings[m.key])
    }
    return MediaLinkPage(view, continues.filter { c -> view.members.any { it.key == c.key } }, recent(members, order, view.link.preferredSource), states)
}

private fun recent(members: List<MemberItems>, order: List<String>, preferredSource: String?): List<RecentItem> {
    val owner = HashMap<ItemKey, MemberKey>()
    val all = ArrayList<FeedItem>()
    for (m in members) {
        for (i in m.items) {
            val key = ItemKey(i.source, i.itemId)
            if (key !in owner) {
                owner[key] = m.key
                all += i
            }
        }
    }
    val others = HashMap<ItemKey, MutableList<FeedItem>>()
    val yields = HashSet<ItemKey>()
    for (g in copyGroups(members)) {
        val shown = preferredCopy(g, order, preferredSource)
        val key = ItemKey(shown.source, shown.itemId)
        g.filter { it !== shown }.forEach { yields += ItemKey(it.source, it.itemId) }
        others.getOrPut(key) { ArrayList() } += g.filter { it !== shown }
    }
    val newest = compareByDescending<FeedItem> { it.publishedAtMillis ?: Long.MIN_VALUE }.thenByDescending { it.fetchedAtMillis }
    return all.filter { ItemKey(it.source, it.itemId) !in yields || ItemKey(it.source, it.itemId) in others }
        .sortedWith(newest)
        .map { i ->
            val key = ItemKey(i.source, i.itemId)
            RecentItem(i, owner.getValue(key), others[key].orEmpty().filter { ItemKey(it.source, it.itemId) != key }.distinctBy { ItemKey(it.source, it.itemId) })
        }
}
