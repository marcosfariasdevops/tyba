package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map

/** A media link's page (ADR 0006 "The page"): its header, a Continue per series member, the merged Recent list and each member's state. */
public data class MediaLinkPage(
    val link: MediaLinkView,
    /** One per series member, followed or not, that has history in its series ([SeriesRepository.seriesContinue], docs/library.md), in member order. */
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
 * worked, and always for followed and reference members.
 */
public data class MemberState(val view: MemberView, val loading: Boolean, val error: String?)

internal class Fetched(val items: List<FeedItem>, val error: String?)

internal fun page(
    view: MediaLinkView,
    uploads: List<FeedItem>,
    fetched: Map<MemberKey, Fetched>,
    d: Distractions,
    order: List<String>,
    continues: List<MemberContinue>,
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
        MemberState(m, loading = pending, error = f?.error)
    }
    return MediaLinkPage(view, continues.filter { c -> view.members.any { it.key == c.key } }, recent(members, order, view.link.preferredSource), states)
}

private fun recent(members: List<MemberItems>, order: List<String>, preferredSource: String?): List<RecentItem> {
    val owner = HashMap<ItemKey, MemberKey>()
    val all = ArrayList<FeedItem>()
    for (m in members) for (i in m.items) if (owner.putIfAbsent(ItemKey(i.source, i.itemId), m.key) == null) all += i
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

/** An unfollowed member's first page: a channel's first uploads page, a series' latest section's first page; never throws. */
internal suspend fun Library.fetchUnfollowed(member: MediaLinkMember): Fetched = try {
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

private suspend fun Library.fetchChannel(member: MediaLinkMember): Fetched {
    val info = channels.info(member.source, member.refId, member.name)
    if (info.error == null) refreshMember(member, info.name, info.avatar)
    val page = read(CacheEntry.channelTab(member.source, member.refId, CreatorTab.VIDEOS))?.takeIf { it.fresh }?.value
        ?: channels.tab(member.source, member.refId, CreatorTab.VIDEOS)
    val sub = Subscription(member.source, member.refId, info.name.ifBlank { member.name }, kind = SubscriptionKind.CHANNEL)
    val now = clock()
    return Fetched(page.items.map { it.toFeedItem(sub, now) }, null)
}

private suspend fun Library.fetchSeries(member: MediaLinkMember): Fetched {
    val info = seriesRepository.info(member.source, member.refId)
    val series = info.series
    if (info.error == null) refreshMember(member, series.title, series.poster)
    val section = series.sections.lastOrNull() ?: return Fetched(emptyList(), info.error)
    val page = read(CacheEntry.section(member.source, member.refId, section.id))?.takeIf { it.fresh }?.value
        ?.withCachedSeriesRating(series.contentRating, prefValue(MaxContentRatingPref))
        ?: seriesRepository.sectionEntries(member.source, member.refId, section.id, series = series)
    val title = series.title.ifBlank { member.name }
    val sub = Subscription(member.source, member.refId, title, kind = SubscriptionKind.SERIES)
    val now = clock()
    val ref = EntryRef(series.id, series.title, section.id, section.number)
    return Fetched(page.items.map { it.withEntry(ref).toFeedItem(sub, now).copy(creatorName = title) }, null)
}

// why: a blank name or a missing avatar from the source keeps what the row had, and an unchanged row is not written (it would wake the page)
private suspend fun Library.refreshMember(member: MediaLinkMember, name: String, avatar: String?) {
    val n = name.ifBlank { member.name }
    val a = avatar?.takeIf { it.isNotBlank() } ?: member.avatar
    if (n != member.name || a != member.avatar) db.mediaLinks().setMemberDetails(member.source, member.kind, member.refId, n, a)
}
